import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { isSharedDeviceMode } from "../api/client.js";
import {
  createTranslator,
  DEFAULT_WEB_LOCALE,
  FALLBACK_LOCALE,
  normalizeLocale,
  persistLocale,
  PSEUDO_LOCALE,
  readStoredLocale,
} from "./core.js";
import { WEB_CATALOGS } from "./catalogs.js";

const I18nContext = createContext(null);

function getSafeStorage() {
  try {
    return typeof window !== "undefined" ? window.localStorage : null;
  } catch {
    return null;
  }
}

function readInitialLocale() {
  try {
    if (typeof window !== "undefined" && window.location?.search) {
      const param = new URLSearchParams(window.location.search).get("lang");
      if (param) {
        return normalizeLocale(param, DEFAULT_WEB_LOCALE);
      }
    }
  } catch {
    // ignore URL errors in non-browser contexts
  }
  return readStoredLocale(getSafeStorage(), {
    sharedDevice: isSharedDeviceMode(),
    defaultLocale: DEFAULT_WEB_LOCALE,
  });
}

export function I18nProvider({ children, initialLocale }) {
  const [locale, setLocaleState] = useState(() =>
    initialLocale ? normalizeLocale(initialLocale, DEFAULT_WEB_LOCALE) : readInitialLocale()
  );

  const setLocale = useCallback((next) => {
    const normalized = normalizeLocale(next, DEFAULT_WEB_LOCALE);
    setLocaleState(normalized);
    if (normalized !== PSEUDO_LOCALE) {
      persistLocale(getSafeStorage(), normalized, { sharedDevice: isSharedDeviceMode() });
    }
  }, []);

  useEffect(() => {
    if (typeof document !== "undefined" && document.documentElement) {
      document.documentElement.lang = locale === PSEUDO_LOCALE ? FALLBACK_LOCALE : locale;
    }
  }, [locale]);

  const t = useMemo(() => createTranslator(WEB_CATALOGS, locale, FALLBACK_LOCALE), [locale]);

  const value = useMemo(() => ({ locale, setLocale, t }), [locale, setLocale, t]);

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

// eslint-disable-next-line react-refresh/only-export-components
export function useI18n() {
  const ctx = useContext(I18nContext);
  if (ctx) return ctx;
  const fallbackT = createTranslator(WEB_CATALOGS, DEFAULT_WEB_LOCALE, FALLBACK_LOCALE);
  return {
    locale: DEFAULT_WEB_LOCALE,
    setLocale: () => {},
    t: fallbackT,
  };
}
