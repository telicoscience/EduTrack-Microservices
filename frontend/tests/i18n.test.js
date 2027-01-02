import test from "node:test";
import assert from "node:assert/strict";
import {
  createTranslator,
  normalizeLocale,
  persistLocale,
  PSEUDO_LOCALE,
  pseudoLocalize,
  readStoredLocale,
} from "../src/i18n/core.js";
import {
  formatCalendarEventLabel,
  formatDateOnly,
  formatDateTime,
  formatPlural,
  formatScore,
  formatTermShortLabel,
  parseLocalizedDecimal,
} from "../src/i18n/formatters.js";
import { inferBackendErrorCode, localizeApiError } from "../src/i18n/errorMapper.js";

function memoryStorage() {
  const map = new Map();
  return {
    getItem: (k) => (map.has(k) ? map.get(k) : null),
    setItem: (k, v) => map.set(k, String(v)),
    removeItem: (k) => map.delete(k),
  };
}

test("normalizeLocale resolves language prefixes and preserves x-pseudo", () => {
  assert.equal(normalizeLocale("pt"), "pt-BR");
  assert.equal(normalizeLocale("pt-PT"), "pt-BR");
  assert.equal(normalizeLocale("en"), "en-US");
  assert.equal(normalizeLocale("es-MX"), "es");
  assert.equal(normalizeLocale(PSEUDO_LOCALE), PSEUDO_LOCALE);
  assert.equal(normalizeLocale("fr-FR", "pt-BR"), "pt-BR");
});

test("createTranslator supports interpolation, fallback to en-US, and pseudo-localization", () => {
  const catalogs = {
    "en-US": { "common.hello": "Hello {{name}}", "common.onlyEn": "Fallback text" },
    "pt-BR": { "common.hello": "Olá {{name}}" },
  };
  const tPt = createTranslator(catalogs, "pt-BR");
  assert.equal(tPt("common.hello", { name: "Ana" }), "Olá Ana");
  assert.equal(tPt("common.onlyEn"), "Fallback text");
  assert.equal(tPt("missing.key"), "missing.key");

  const tPseudo = createTranslator(catalogs, PSEUDO_LOCALE);
  const rendered = tPseudo("common.hello", { name: "Ana" });
  assert.ok(rendered.includes("Ana"), "placeholders must survive pseudo-localization");
  assert.ok(rendered.length > "Hello Ana".length, "pseudo-localized string must expand");
  assert.ok(pseudoLocalize("Save").startsWith("["));
});

test("locale persistence respects shared-device privacy mode", () => {
  const storage = memoryStorage();
  assert.equal(persistLocale(storage, "es", { sharedDevice: true }), false);
  assert.equal(readStoredLocale(storage, { sharedDevice: true, defaultLocale: "pt-BR" }), "pt-BR");

  assert.equal(persistLocale(storage, "es", { sharedDevice: false }), true);
  assert.equal(readStoredLocale(storage, { sharedDevice: false, defaultLocale: "pt-BR" }), "es");
  assert.equal(readStoredLocale(storage, { sharedDevice: true, defaultLocale: "pt-BR" }), "pt-BR");
});

test("regional formatters render dates without UTC drift, respect time zones, decimals, plurals, and glossaries", () => {
  assert.equal(formatDateOnly("2026-03-01", "pt-BR"), "01/03/2026");
  assert.equal(formatDateOnly("2026-03-01", "en-US"), "03/01/2026");
  assert.equal(formatDateOnly("2026-03-01", "es"), "01/03/2026");

  // 2026-03-01T02:30:00Z is 2026-02-28 23:30 in America/Sao_Paulo (-03:00)
  const spTime = formatDateTime("2026-03-01T02:30:00Z", "pt-BR", "America/Sao_Paulo");
  assert.ok(spTime.includes("28/02/2026") && spTime.includes("23:30"), `Unexpected SP datetime: ${spTime}`);
  const utcTime = formatDateTime("2026-03-01T02:30:00Z", "en-US", "UTC");
  assert.ok(utcTime.includes("03/01/2026"), `Unexpected UTC datetime: ${utcTime}`);

  assert.equal(formatScore(7.5, "pt-BR", 1), "7,5");
  assert.equal(formatScore(7.5, "en-US", 1), "7.5");
  assert.equal(formatScore(82.5, "en-US", 1, { scaleMode: "PERCENTAGE" }), "82.5%");
  assert.equal(formatScore(0, "pt-BR", 1), "0,0");
  assert.equal(formatScore(null, "pt-BR", 1), "—");

  assert.deepEqual(parseLocalizedDecimal(""), { valid: true, value: null });
  assert.deepEqual(parseLocalizedDecimal("0"), { valid: true, value: 0 });
  assert.deepEqual(parseLocalizedDecimal("0,0"), { valid: true, value: 0 });
  assert.deepEqual(parseLocalizedDecimal("7,55"), { valid: true, value: 7.55 });
  assert.deepEqual(parseLocalizedDecimal("7.55"), { valid: true, value: 7.55 });
  assert.equal(parseLocalizedDecimal("abc").valid, false);

  assert.equal(formatPlural(1, { one: "{{count}} estudante", other: "{{count}} estudantes" }, "pt-BR"), "1 estudante");
  assert.equal(formatPlural(3, { one: "{{count}} student", other: "{{count}} students" }, "en-US"), "3 students");

  assert.equal(formatTermShortLabel({ code: "2026-B2" }, 1, "pt-BR"), "2º bim.");
  assert.equal(formatTermShortLabel({ code: "2026-B2" }, 1, "en-US"), "Term 2");
  assert.equal(formatTermShortLabel({ code: "2026-S1" }, 0, "es"), "1.º sem.");
  assert.equal(formatCalendarEventLabel("MAKEUP_SATURDAY", "en-US"), "Make-up Saturday");
  assert.equal(formatCalendarEventLabel("MAKEUP_SATURDAY", "es"), "Sábado lectivo");
});

test("backend error codes map cleanly to localized pt-BR, en-US, and es messages", () => {
  assert.equal(inferBackendErrorCode(409, { message: "Stale grade version: expected 1" }), "GRADE_VERSION_CONFLICT");
  assert.equal(inferBackendErrorCode(409, { errorCode: "ATTENDANCE_DIARY_CLOSED" }), "ATTENDANCE_DIARY_CLOSED");
  assert.equal(inferBackendErrorCode(401, { message: "Invalid email or password" }), "INVALID_CREDENTIALS");

  const pt = localizeApiError({ status: 409, problem: { errorCode: "GRADE_VERSION_CONFLICT" }, locale: "pt-BR" });
  const en = localizeApiError({ status: 409, problem: { errorCode: "GRADE_VERSION_CONFLICT" }, locale: "en-US" });
  const es = localizeApiError({ status: 409, problem: { errorCode: "GRADE_VERSION_CONFLICT" }, locale: "es" });

  assert.equal(pt.code, "GRADE_VERSION_CONFLICT");
  assert.ok(pt.message.includes("outra sessão"));
  assert.ok(en.message.includes("another session"));
  assert.ok(es.message.includes("otra sesión"));
});
