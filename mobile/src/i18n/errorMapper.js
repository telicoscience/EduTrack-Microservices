// Maps structured backend error codes & HTTP statuses to localized Boletim+ Mobile messages (Sprint 31 — #108).

import { createTranslator, DEFAULT_MOBILE_LOCALE, FALLBACK_LOCALE } from "./core.js";
import enUS from "./locales/en-US.js";
import ptBR from "./locales/pt-BR.js";
import es from "./locales/es.js";

const CATALOGS = { "en-US": enUS, "pt-BR": ptBR, es };

const KNOWN_CODES = new Set([
  "NETWORK_UNAVAILABLE",
  "UNAUTHORIZED",
  "FORBIDDEN",
  "NOT_FOUND",
  "VALIDATION_FAILED",
  "CONFLICT",
  "GRADE_VERSION_CONFLICT",
  "ATTENDANCE_DIARY_CLOSED",
  "SERVICE_UNAVAILABLE",
]);

export function inferMobileErrorCode(status, problem = null) {
  const explicit = problem?.errorCode || problem?.code;
  if (explicit && KNOWN_CODES.has(explicit)) return explicit;
  const msg = String(problem?.message || "").toLowerCase();
  if (msg.includes("stale grade version") || msg.includes("version conflict")) {
    return "GRADE_VERSION_CONFLICT";
  }
  if (msg.includes("diary") && msg.includes("closed")) {
    return "ATTENDANCE_DIARY_CLOSED";
  }
  if (status === 0 || status === undefined || status === null) return "NETWORK_UNAVAILABLE";
  if (status === 401) return "UNAUTHORIZED";
  if (status === 403) return "FORBIDDEN";
  if (status === 404) return "NOT_FOUND";
  if (status === 400 || status === 422) return "VALIDATION_FAILED";
  if (status === 409) return "CONFLICT";
  if (status === 503) return "SERVICE_UNAVAILABLE";
  return "HTTP_GENERIC";
}

export function localizeMobileApiError({ status, problem = null, locale = DEFAULT_MOBILE_LOCALE } = {}) {
  const t = createTranslator(CATALOGS, locale, FALLBACK_LOCALE);
  const code = inferMobileErrorCode(status, problem);
  return {
    code,
    message: t(`errors.${code}`, { status: status ?? "" }),
  };
}
