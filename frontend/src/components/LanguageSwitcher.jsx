import { useI18n } from "../i18n/I18nContext";
import { PSEUDO_LOCALE } from "../i18n/core";

const OPTIONS = [
  { code: "pt-BR", label: "PT-BR" },
  { code: "en-US", label: "EN-US" },
  { code: "es", label: "ES" },
];

export default function LanguageSwitcher({ compact = false }) {
  const { locale, setLocale, t } = useI18n();
  const value = locale === PSEUDO_LOCALE ? "en-US" : locale;

  return (
    <label className={compact ? "lang-switcher lang-switcher-compact" : "lang-switcher"}>
      <span className="sr-only">{t("common.language")}</span>
      <select
        aria-label={t("common.languageSwitcherAria")}
        value={value}
        onChange={(e) => setLocale(e.target.value)}
      >
        {OPTIONS.map((opt) => (
          <option key={opt.code} value={opt.code}>
            {opt.label}
          </option>
        ))}
      </select>
    </label>
  );
}
