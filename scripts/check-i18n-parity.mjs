#!/usr/bin/env node
/**
 * CI gate for Sprint 31 (#105, #108):
 * Enforces 100% key and {{placeholder}} parity across pt-BR, en-US, and es
 * in both EduTrack Web (frontend) and Boletim+ Mobile (mobile).
 */

import path from "node:path";
import { pathToFileURL } from "node:url";

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), "..");

const SUITES = [
  {
    name: "EduTrack Web",
    dir: path.join(ROOT, "frontend", "src", "i18n", "locales"),
    locales: ["pt-BR", "en-US", "es"],
  },
  {
    name: "Boletim+ Mobile",
    dir: path.join(ROOT, "mobile", "src", "i18n", "locales"),
    locales: ["en-US", "pt-BR", "es"],
  },
];

function extractPlaceholders(str) {
  return [...String(str).matchAll(/\{\{(\w+)\}\}/g)].map((m) => m[1]).sort();
}

const errors = [];

for (const suite of SUITES) {
  const loaded = {};
  for (const loc of suite.locales) {
    const fileUrl = pathToFileURL(path.join(suite.dir, `${loc}.js`)).href;
    const mod = await import(fileUrl);
    loaded[loc] = mod.default || {};
  }

  const allKeys = new Set();
  for (const loc of suite.locales) {
    for (const key of Object.keys(loaded[loc])) {
      allKeys.add(key);
    }
  }

  if (allKeys.size === 0) {
    errors.push(`${suite.name}: empty translation catalog`);
    continue;
  }

  const baseLocale = suite.locales[0];
  for (const key of [...allKeys].sort()) {
    const baseVal = loaded[baseLocale][key];
    const basePlaceholders = baseVal !== undefined ? extractPlaceholders(baseVal).join(",") : null;

    for (const loc of suite.locales) {
      const val = loaded[loc][key];
      if (val === undefined || String(val).trim() === "") {
        errors.push(`${suite.name} [${loc}]: missing or empty key "${key}"`);
        continue;
      }
      if (basePlaceholders !== null) {
        const currentPlaceholders = extractPlaceholders(val).join(",");
        if (currentPlaceholders !== basePlaceholders) {
          errors.push(
            `${suite.name} [${loc}]: placeholder mismatch for "${key}" (expected [${basePlaceholders}], got [${currentPlaceholders}])`
          );
        }
      }
    }
  }
}

if (errors.length > 0) {
  for (const err of errors) {
    console.error(`[i18n-parity ERROR] ${err}`);
  }
  process.exit(1);
}

console.log("OK: 100% translation key and placeholder parity verified across pt-BR, en-US, and es (Web + Mobile).");
