import React, { createContext, useCallback, useContext, useMemo, useState } from "react";
import {
  createTranslator,
  DEFAULT_MOBILE_LOCALE,
  FALLBACK_LOCALE,
  normalizeLocale,
  SUPPORTED_LOCALES,
} from "./core";
import enUS from "./locales/en-US";
import ptBR from "./locales/pt-BR";
import es from "./locales/es";

export const MOBILE_CATALOGS = {
  "en-US": enUS,
  "pt-BR": ptBR,
  es,
};

const I18nContext = createContext(null);

export function I18nProvider({ children, initialLocale = DEFAULT_MOBILE_LOCALE }) {
  const [locale, setLocaleState] = useState(() => normalizeLocale(initialLocale, DEFAULT_MOBILE_LOCALE));

  const setLocale = useCallback((next) => {
    setLocaleState(normalizeLocale(next, DEFAULT_MOBILE_LOCALE));
  }, []);

  const cycleLocale = useCallback(() => {
    setLocaleState((current) => {
      const idx = SUPPORTED_LOCALES.indexOf(current);
      return SUPPORTED_LOCALES[(idx + 1) % SUPPORTED_LOCALES.length];
    });
  }, []);

  const t = useMemo(() => createTranslator(MOBILE_CATALOGS, locale, FALLBACK_LOCALE), [locale]);
  const value = useMemo(() => ({ locale, setLocale, cycleLocale, t }), [locale, setLocale, cycleLocale, t]);

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n() {
  const ctx = useContext(I18nContext);
  if (ctx) return ctx;
  return {
    locale: DEFAULT_MOBILE_LOCALE,
    setLocale: () => {},
    cycleLocale: () => {},
    t: createTranslator(MOBILE_CATALOGS, DEFAULT_MOBILE_LOCALE, FALLBACK_LOCALE),
  };
}
