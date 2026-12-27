import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

test("School login and manager navigation at narrow widths", { skip: env.EDUTRACK_DISPOSABLE !== "yes" }, async t => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  const page = await browser.newPage({ viewport: { width: 320, height: 760 } });
  const fits = async () => assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  const button = name => page.getByRole("button", { name, exact: true });
  await page.goto("http://localhost:5173/login");
  await page.getByLabel("Email *").waitFor();
  await page.evaluate(() => document.fonts.ready);
  await fits();
  await button("Fill MANAGER").click();
  await button("Sign in").click();
  await page.getByText("School overview").waitFor();
  await page.getByText("API online").nth(2).waitFor();
  for (const width of [320, 375, 768, 1024]) {
    await page.setViewportSize({ width, height: 800 });
    await fits();
    await button("Menu").click();
    assert.equal(await page.locator("nav .nav-links a:visible").count(), 11);
    await fits();
    await button("Close").click();
  }
  await button("Menu").click();
  await page.getByRole("navigation").getByText("Students", { exact: true }).click();
  await page.getByRole("heading", { name: "Students" }).waitFor();
  assert.equal(await button("Menu").getAttribute("aria-expanded"), "false");
});
