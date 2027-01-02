// Centralized regional formatters for Boletim+ Mobile (Sprint 31 — #106).
// Mirrors frontend/src/i18n/formatters.js; wire formats stay ISO-8601 and standard JSON numbers.

import { normalizeLocale, PSEUDO_LOCALE } from "./core.js";

function effectiveIntlLocale(locale, fallback = "en-US") {
  const norm = normalizeLocale(locale, fallback);
  return norm === PSEUDO_LOCALE ? "en-US" : norm;
}

export function formatDateOnly(isoDate, locale = "en-US", options = {}) {
  if (!isoDate || typeof isoDate !== "string") return "—";
  const match = isoDate.trim().match(/^(\d{4})-(\d{2})-(\d{2})$/);
  if (!match) return isoDate;
  const utcDate = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3]), 12, 0, 0));
  if (Number.isNaN(utcDate.getTime())) return isoDate;
  return new Intl.DateTimeFormat(effectiveIntlLocale(locale), {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    timeZone: "UTC",
    ...options,
  }).format(utcDate);
}

export function formatDateTime(isoInstant, locale = "en-US", timeZone = "America/Sao_Paulo") {
  if (!isoInstant) return "—";
  const date = isoInstant instanceof Date ? isoInstant : new Date(isoInstant);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat(effectiveIntlLocale(locale), {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    timeZone,
  }).format(date);
}

export function formatNumber(value, locale = "en-US", { minimumFractionDigits = 0, maximumFractionDigits = 2 } = {}) {
  if (value === null || value === undefined || value === "") return "—";
  const num = Number(value);
  if (Number.isNaN(num)) return "—";
  return new Intl.NumberFormat(effectiveIntlLocale(locale), {
    minimumFractionDigits,
    maximumFractionDigits,
  }).format(num);
}

export function formatLocalizedScore(value, locale = "en-US", decimals = 1, { scaleMode = "POINTS" } = {}) {
  if (value === null || value === undefined || value === "") return "—";
  const num = Number(value);
  if (Number.isNaN(num)) return "—";
  const formatted = formatNumber(num, locale, {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
  return scaleMode === "PERCENTAGE" ? `${formatted}%` : formatted;
}

export function parseLocalizedDecimal(raw) {
  if (raw === null || raw === undefined) return { valid: true, value: null };
  const trimmed = String(raw).trim();
  if (trimmed === "") return { valid: true, value: null };
  const normalized = trimmed.replace(",", ".");
  if (!/^-?\d+(\.\d{1,2})?$/.test(normalized)) return { valid: false, value: null };
  const num = Number(normalized);
  if (Number.isNaN(num)) return { valid: false, value: null };
  return { valid: true, value: Number(num.toFixed(2)) };
}

export function formatPlural(count, forms, locale = "en-US") {
  const num = Number(count);
  const category = new Intl.PluralRules(effectiveIntlLocale(locale)).select(num);
  const template = forms[category] ?? forms.other ?? "";
  return template.replace(/\{\{count\}\}/g, formatNumber(num, locale, { maximumFractionDigits: 0 }));
}
