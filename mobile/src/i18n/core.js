// Shared lightweight i18n engine for Boletim+ Mobile (ADR 0008 — Sprint 31 #104).
// Mirrors frontend/src/i18n/core.js with zero external runtime dependencies.

export const SUPPORTED_LOCALES = ["en-US", "pt-BR", "es"];
export const DEFAULT_MOBILE_LOCALE = "en-US";
export const FALLBACK_LOCALE = "en-US";
export const PSEUDO_LOCALE = "x-pseudo";
export const LOCALE_STORAGE_KEY = "boletim_plus_locale";

const PSEUDO_MAP = {
  a: "á", e: "é", i: "í", o: "ó", u: "ú",
  A: "Á", E: "É", I: "Í", O: "Ó", U: "Ú",
};

export function normalizeLocale(raw, fallback = DEFAULT_MOBILE_LOCALE) {
  if (!raw || typeof raw !== "string") return fallback;
  const cleaned = raw.trim();
  if (cleaned === PSEUDO_LOCALE) return PSEUDO_LOCALE;
  const lower = cleaned.toLowerCase();
  if (lower === "pt" || lower.startsWith("pt-")) return "pt-BR";
  if (lower === "en" || lower.startsWith("en-")) return "en-US";
  if (lower === "es" || lower.startsWith("es-")) return "es";
  return fallback;
}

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

export function createTranslator(catalogs, locale = DEFAULT_MOBILE_LOCALE, fallbackLocale = FALLBACK_LOCALE) {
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
