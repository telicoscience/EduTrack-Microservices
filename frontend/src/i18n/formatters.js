// Centralized regional formatters (Sprint 31 — #106).
// REST API wire formats remain ISO-8601 and standard JSON numbers; this module handles UI display & input parsing only.

import { normalizeLocale, PSEUDO_LOCALE } from "./core.js";

function effectiveIntlLocale(locale, fallback = "pt-BR") {
  const norm = normalizeLocale(locale, fallback);
  return norm === PSEUDO_LOCALE ? "en-US" : norm;
}

/**
 * Formats a date-only ISO string (YYYY-MM-DD) without UTC->local day drift in negative offsets
 * (e.g. America/Sao_Paulo). Never uses `new Date('YYYY-MM-DD')` directly in local timezone.
 */
export function formatDateOnly(isoDate, locale = "pt-BR", options = {}) {
  if (!isoDate || typeof isoDate !== "string") return "—";
  const match = isoDate.trim().match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!match) return isoDate;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const utcDate = new Date(Date.UTC(year, month - 1, day, 12, 0, 0));
  if (Number.isNaN(utcDate.getTime())) return isoDate;

  const intlLocale = effectiveIntlLocale(locale);
  return new Intl.DateTimeFormat(intlLocale, {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    timeZone: "UTC",
    ...options,
  }).format(utcDate);
}

/**
 * Formats an ISO-8601 timestamp with an explicit IANA time zone (default America/Sao_Paulo).
 */
export function formatDateTime(isoInstant, locale = "pt-BR", timeZone = "America/Sao_Paulo") {
  if (!isoInstant) return "—";
  const date = isoInstant instanceof Date ? isoInstant : new Date(isoInstant);
  if (Number.isNaN(date.getTime())) return "—";
  const intlLocale = effectiveIntlLocale(locale);
  return new Intl.DateTimeFormat(intlLocale, {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    timeZone,
  }).format(date);
}

export function formatNumber(value, locale = "pt-BR", { minimumFractionDigits = 0, maximumFractionDigits = 2 } = {}) {
  if (value === null || value === undefined || value === "") return "—";
  const num = Number(value);
  if (Number.isNaN(num)) return "—";
  return new Intl.NumberFormat(effectiveIntlLocale(locale), {
    minimumFractionDigits,
    maximumFractionDigits,
  }).format(num);
}

export function formatScore(value, locale = "pt-BR", decimals = 1, { scaleMode = "POINTS" } = {}) {
  if (value === null || value === undefined || value === "") return "—";
  const num = Number(value);
  if (Number.isNaN(num)) return "—";
  const formatted = formatNumber(num, locale, {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
  return scaleMode === "PERCENTAGE" ? `${formatted}%` : formatted;
}

export function formatPercent(value, locale = "pt-BR", decimals = 1) {
  if (value === null || value === undefined || value === "") return "—";
  const num = Number(value);
  if (Number.isNaN(num)) return "—";
  return `${formatNumber(num, locale, {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  })}%`;
}

/**
 * Parses teacher decimal input accepting both comma and dot across all locales.
 * Preserves blank -> null (pending) distinctly from explicit 0 / 0,0 / 0.0.
 */
export function parseLocalizedDecimal(raw) {
  if (raw === null || raw === undefined) {
    return { valid: true, value: null };
  }
  const trimmed = String(raw).trim();
  if (trimmed === "") {
    return { valid: true, value: null };
  }
  const normalized = trimmed.replace(",", ".");
  if (!/^-?\d+(\.\d{1,2})?$/.test(normalized)) {
    return { valid: false, value: null };
  }
  const num = Number(normalized);
  if (Number.isNaN(num)) {
    return { valid: false, value: null };
  }
  return { valid: true, value: Number(num.toFixed(2)) };
}

export function formatPlural(count, forms, locale = "pt-BR") {
  const num = Number(count);
  const category = new Intl.PluralRules(effectiveIntlLocale(locale)).select(num);
  const template = forms[category] ?? forms.other ?? "";
  return template.replace(/\{\{count\}\}/g, formatNumber(num, locale, { maximumFractionDigits: 0 }));
}

const TERM_PATTERNS = {
  "pt-BR": { B: (n) => `${n}º bim.`, T: (n) => `${n}º tri.`, S: (n) => `${n}º sem.`, Q: (n) => `${n}º trim.` },
  "en-US": { B: (n) => `Term ${n}`, T: (n) => `Tri ${n}`, S: (n) => `Sem ${n}`, Q: (n) => `Q${n}` },
  es: { B: (n) => `${n}.º bim.`, T: (n) => `${n}.º tri.`, S: (n) => `${n}.º sem.`, Q: (n) => `${n}.º trim.` },
};

export function formatTermShortLabel(period, index = 0, locale = "pt-BR") {
  const loc = effectiveIntlLocale(locale);
  const dict = TERM_PATTERNS[loc] || TERM_PATTERNS["pt-BR"];
  if (!period) return dict.B(index + 1);
  const code = String(period.code || "").toUpperCase();
  const name = String(period.name || "").trim();
  const match =
    code.match(/([BTSQ])([1-4])$/) ||
    (name.match(/^([1-4])[º°.]?\s*(bim|tri|sem|trim|quarter|term)/i)
      ? [
          null,
          name.match(/^([1-4])[º°.]?\s*(bim|tri|sem|trim|quarter|term)/i)[2][0].toUpperCase(),
          name.match(/^([1-4])[º°.]?\s*(bim|tri|sem|trim|quarter|term)/i)[1],
        ]
      : null);
  if (match && dict[match[1]]) {
    return dict[match[1]](match[2]);
  }
  return name || code || dict.B(index + 1);
}

const CALENDAR_EVENT_GLOSSARY = {
  "pt-BR": {
    SCHOOL_DAY: "Dia letivo",
    HOLIDAY: "Feriado",
    RECESS: "Recesso",
    MAKEUP_SATURDAY: "Sábado letivo",
    EXAM_DAY: "Dia de avaliação",
    PEDAGOGICAL_MEETING: "Conselho / reunião pedagógica",
  },
  "en-US": {
    SCHOOL_DAY: "School day",
    HOLIDAY: "Holiday",
    RECESS: "Recess",
    MAKEUP_SATURDAY: "Make-up Saturday",
    EXAM_DAY: "Assessment day",
    PEDAGOGICAL_MEETING: "Faculty meeting",
  },
  es: {
    SCHOOL_DAY: "Día lectivo",
    HOLIDAY: "Feriado",
    RECESS: "Receso",
    MAKEUP_SATURDAY: "Sábado lectivo",
    EXAM_DAY: "Día de evaluación",
    PEDAGOGICAL_MEETING: "Reunión pedagógica",
  },
};

export function formatCalendarEventLabel(eventType, locale = "pt-BR") {
  const loc = effectiveIntlLocale(locale);
  const glossary = CALENDAR_EVENT_GLOSSARY[loc] || CALENDAR_EVENT_GLOSSARY["en-US"];
  return glossary[eventType] || String(eventType || "");
}
