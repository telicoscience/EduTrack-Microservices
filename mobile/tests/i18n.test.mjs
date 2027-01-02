import test from "node:test";
import assert from "node:assert/strict";
import { createTranslator, normalizeLocale, PSEUDO_LOCALE } from "../src/i18n/core.js";
import {
  formatDateOnly,
  formatLocalizedScore,
  formatPlural,
  parseLocalizedDecimal,
} from "../src/i18n/formatters.js";
import { localizeMobileApiError } from "../src/i18n/errorMapper.js";

test("mobile i18n core normalizes locales, interpolates, and falls back deterministically", () => {
  assert.equal(normalizeLocale("pt-BR"), "pt-BR");
  assert.equal(normalizeLocale("es-AR"), "es");
  assert.equal(normalizeLocale("unknown"), "en-US");

  const catalogs = {
    "en-US": { "auth.signOut": "Sign out", "grades.max": "Max: {{max}}" },
    "pt-BR": { "auth.signOut": "Sair" },
  };
  const tPt = createTranslator(catalogs, "pt-BR");
  assert.equal(tPt("auth.signOut"), "Sair");
  assert.equal(tPt("grades.max", { max: "10,0" }), "Max: 10,0");

  const tPseudo = createTranslator(catalogs, PSEUDO_LOCALE);
  assert.ok(tPseudo("grades.max", { max: "10" }).includes("10"));
});

test("mobile regional formatters handle dates without UTC drift, decimals, and plurals", () => {
  assert.equal(formatDateOnly("2026-08-15", "pt-BR"), "15/08/2026");
  assert.equal(formatDateOnly("2026-08-15", "en-US"), "08/15/2026");
  assert.equal(formatLocalizedScore(8.5, "pt-BR", 1), "8,5");
  assert.equal(formatLocalizedScore(8.5, "en-US", 1), "8.5");
  assert.equal(formatLocalizedScore(85, "en-US", 1, { scaleMode: "PERCENTAGE" }), "85.0%");
  assert.deepEqual(parseLocalizedDecimal("0,0"), { valid: true, value: 0 });
  assert.deepEqual(parseLocalizedDecimal(""), { valid: true, value: null });
  assert.equal(formatPlural(1, { one: "{{count}} pending", other: "{{count}} pending" }, "en-US"), "1 pending");
});

test("mobile errorMapper localizes structured backend error codes across en-US, pt-BR, and es", () => {
  const en = localizeMobileApiError({ status: 409, problem: { errorCode: "ATTENDANCE_DIARY_CLOSED" }, locale: "en-US" });
  const pt = localizeMobileApiError({ status: 409, problem: { errorCode: "ATTENDANCE_DIARY_CLOSED" }, locale: "pt-BR" });
  const es = localizeMobileApiError({ status: 409, problem: { errorCode: "ATTENDANCE_DIARY_CLOSED" }, locale: "es" });
  assert.equal(en.code, "ATTENDANCE_DIARY_CLOSED");
  assert.ok(en.message.toLowerCase().includes("closed"));
  assert.ok(pt.message.toLowerCase().includes("fechado"));
  assert.ok(es.message.toLowerCase().includes("cerrado"));
});
