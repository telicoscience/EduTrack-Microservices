// Shared lightweight i18n engine (ADR 0008 — Sprint 31 #104).
// Zero runtime dependencies; relies on standard ECMAScript Intl APIs.

export const SUPPORTED_LOCALES = ["pt-BR", "en-US", "es"];
export const DEFAULT_WEB_LOCALE = "pt-BR";
export const FALLBACK_LOCALE = "en-US";
export const PSEUDO_LOCALE = "x-pseudo";
export const LOCALE_STORAGE_KEY = "edutrack_locale";

const PSEUDO_MAP = {
  a: "á", e: "é", i: "í", o: "ó", u: "ú",
  A: "Á", E: "É", I: "Í", O: "Ó", U: "Ú",
};

export function normalizeLocale(raw, fallback = DEFAULT_WEB_LOCALE) {
  if (!raw || typeof raw !== "string") return fallback;
  const cleaned = raw.trim();
  if (cleaned === PSEUDO_LOCALE) return PSEUDO_LOCALE;
  const lower = cleaned.toLowerCase();
  if (lower === "pt" || lower.startsWith("pt-")) return "pt-BR";
  if (lower === "en" || lower.startsWith("en-")) return "en-US";
  if (lower === "es" || lower.startsWith("es-")) return "es";
  return fallback;
}

/**
 * Pseudo-localizes text (~35% length expansion) while preserving {{placeholders}}
 * so responsive overflow tests catch clipped buttons/headings on 360px viewports.
 */
export function pseudoLocalize(template) {
  if (typeof template !== "string" || !template) return "";
  const parts = template.split(/(\{\{[^}]+\}\})/g);
  const transformed = parts
    .map((part) => {
      if (part.startsWith("{{") && part.endsWith("}}")) return part;
      return part.replace(/[aeiouAEIOU]/g, (ch) => PSEUDO_MAP[ch] || ch);
    })
    .join("");
  const padLen = Math.max(2, Math.ceil(template.length * 0.35));
  return `[${transformed} ${"~".repeat(Math.min(padLen, 14))}]`;
}

export function interpolate(template, params = {}) {
  if (typeof template !== "string") return "";
  return template.replace(/\{\{(\w+)\}\}/g, (_, key) => {
    const val = params[key];
    return val === undefined || val === null ? "" : String(val);
  });
}

export function createTranslator(catalogs, locale = DEFAULT_WEB_LOCALE, fallbackLocale = FALLBACK_LOCALE) {
  const effective = normalizeLocale(locale, fallbackLocale);
  const isPseudo = effective === PSEUDO_LOCALE;
  const primaryCatalog = isPseudo ? (catalogs[fallbackLocale] || {}) : (catalogs[effective] || {});
  const fallbackCatalog = catalogs[fallbackLocale] || {};

  return function t(key, params = {}) {
    const rawTemplate =
      Object.prototype.hasOwnProperty.call(primaryCatalog, key)
        ? primaryCatalog[key]
        : Object.prototype.hasOwnProperty.call(fallbackCatalog, key)
          ? fallbackCatalog[key]
          : key;
    const resolved = isPseudo && rawTemplate !== key ? pseudoLocalize(rawTemplate) : rawTemplate;
    return interpolate(resolved, params);
  };
}

export function readStoredLocale(storage, { sharedDevice = false, defaultLocale = DEFAULT_WEB_LOCALE } = {}) {
  if (sharedDevice || !storage) return defaultLocale;
  try {
    const saved = storage.getItem(LOCALE_STORAGE_KEY);
    return saved ? normalizeLocale(saved, defaultLocale) : defaultLocale;
  } catch {
    return defaultLocale;
  }
}

export function persistLocale(storage, locale, { sharedDevice = false } = {}) {
  if (sharedDevice || !storage) return false;
  try {
    storage.setItem(LOCALE_STORAGE_KEY, normalizeLocale(locale));
    return true;
  } catch {
    return false;
  }
}
