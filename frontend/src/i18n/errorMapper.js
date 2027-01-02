// Maps structured backend error codes & HTTP statuses to localized UI messages (Sprint 31 — #108).

import { createTranslator, DEFAULT_WEB_LOCALE, FALLBACK_LOCALE } from "./core.js";
import { WEB_CATALOGS } from "./catalogs.js";

const KNOWN_CODES = new Set([
  "NETWORK_UNAVAILABLE",
  "UNAUTHORIZED",
  "FORBIDDEN",
  "NOT_FOUND",
  "VALIDATION_FAILED",
  "CONFLICT",
  "GRADE_VERSION_CONFLICT",
  "ATTENDANCE_DIARY_CLOSED",
  "ACCOUNT_LOCKED",
  "INVALID_CREDENTIALS",
  "SERVICE_UNAVAILABLE",
]);

export function inferBackendErrorCode(status, problem = null) {
  const explicit = problem?.errorCode || problem?.code;
  if (explicit && KNOWN_CODES.has(explicit)) {
    return explicit;
  }
  const msg = String(problem?.message || "").toLowerCase();
  if (msg.includes("stale grade version") || msg.includes("optimistic") || msg.includes("version conflict")) {
    return "GRADE_VERSION_CONFLICT";
  }
  if (msg.includes("diary") && msg.includes("closed")) {
    return "ATTENDANCE_DIARY_CLOSED";
  }
  if (msg.includes("temporarily locked")) {
    return "ACCOUNT_LOCKED";
  }
  if (msg.includes("invalid email or password")) {
    return "INVALID_CREDENTIALS";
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

export function localizeApiError({ status, problem = null, locale = DEFAULT_WEB_LOCALE } = {}) {
  const t = createTranslator(WEB_CATALOGS, locale, FALLBACK_LOCALE);
  const code = inferBackendErrorCode(status, problem);
  const key = `errors.${code}`;
  return {
    code,
    message: t(key, { status: status ?? "" }),
  };
}
