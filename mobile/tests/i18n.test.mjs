import test from "node:test";
import assert from "node:assert/strict";
import { createTranslator, normalizeLocale, PSEUDO_LOCALE } from "../src/i18n/core.js";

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
