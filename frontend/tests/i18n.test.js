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
