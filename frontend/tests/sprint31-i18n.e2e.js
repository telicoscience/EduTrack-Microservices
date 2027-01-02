/**
 * Sprint 31 (#105, #108) — Multi-locale E2E, live switching, ARIA labels, and 360px overflow safety
 * (including pseudo-localized long strings via ?lang=x-pseudo).
 */

import test from "node:test";
import assert from "node:assert/strict";
import process from "node:process";
import { chromium } from "playwright";
import AxeBuilder from "@axe-core/playwright";

const WEB_URL = process.env.EDUTRACK_WEB_URL || "http://127.0.0.1:5180";

test("Sprint 31 i18n: live language switching updates <html lang>, labels, ARIA, and keeps zero overflow at 360px", async () => {
  const browser = await chromium.launch();
  try {
    const context = await browser.newContext({ viewport: { width: 360, height: 800 } });
    const page = await context.newPage();

    await page.goto(`${WEB_URL}/login`, { waitUntil: "networkidle" });

    // Default pt-BR
    assert.equal(await page.evaluate(() => document.documentElement.lang), "pt-BR");
    const switcher = page.locator(".lang-switcher select");
    await switcher.waitFor({ state: "visible" });

    // Switch live to en-US
    await switcher.selectOption("en-US");
    assert.equal(await page.evaluate(() => document.documentElement.lang), "en-US");
    assert.equal(await switcher.getAttribute("aria-label"), "Select interface language");
    await page.getByRole("heading", { name: "Sign in" }).waitFor({ state: "visible" });
    const overflowEn = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
    assert.ok(overflowEn <= 1, `Expected 0 horizontal overflow in en-US at 360px, got ${overflowEn}px`);

    // Switch live to es
    await switcher.selectOption("es");
    assert.equal(await page.evaluate(() => document.documentElement.lang), "es");
    assert.equal(await switcher.getAttribute("aria-label"), "Seleccionar idioma de la interfaz");
    await page.getByRole("heading", { name: "Ingresar" }).waitFor({ state: "visible" });
    const overflowEs = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
    assert.ok(overflowEs <= 1, `Expected 0 horizontal overflow in es at 360px, got ${overflowEs}px`);

    // Accessibility check in Spanish
    const axeEs = await new AxeBuilder({ page }).analyze();
    const seriousEs = axeEs.violations.filter((v) => ["critical", "serious"].includes(v.impact));
    assert.equal(seriousEs.length, 0, `Unexpected serious/critical a11y violations in es: ${JSON.stringify(seriousEs.map((v) => v.id))}`);

    // Pseudo-localized (~35% expanded strings) overflow safety at 360px
    await page.goto(`${WEB_URL}/login?lang=x-pseudo`, { waitUntil: "networkidle" });
    const headingText = await page.locator("h1").textContent();
    assert.ok(headingText && headingText.includes("["), `Expected pseudo-localized heading, got: ${headingText}`);
    const overflowPseudo = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
    assert.ok(overflowPseudo <= 1, `Expected 0 horizontal overflow in x-pseudo at 360px, got ${overflowPseudo}px`);
  } finally {
    await browser.close();
  }
});
