import { test } from "node:test";
import assert from "node:assert/strict";
import { chromium } from "playwright";
import { getNavigationItems } from "../src/navigation/roleNavigation.js";
import { env } from "node:process";

const base = env.EDUTRACK_WEB_URL || "http://localhost:5173";
async function open(
  t,
  role = "MANAGER",
  report = () => ({
    items: [],
    totalAssignments: 0,
    assignmentsNeedingAttention: 0,
    refreshedAt: new Date().toISOString(),
  }),
) {
  const browser = await chromium.launch({
    executablePath: env.CHROMIUM_PATH || undefined,
  });
  t.after(() => browser.close());
  const page = await browser.newPage({
    viewport: { width: 1440, height: 960 },
  });
  page.setDefaultTimeout(5000);
  await page.addInitScript((role) => {
    localStorage.setItem("edutrack_access_token", "synthetic");
    localStorage.setItem(
      "edutrack_auth_user",
      JSON.stringify({ role, id: 1, email: "demo@example.invalid" }),
    );
  }, role);
  await page.route("**/*", (route) => {
    const request = route.request();
    if (!["fetch", "xhr"].includes(request.resourceType()))
      return route.continue();
    const data = request.url().includes("/reports/supervision/overview")
      ? report()
      : [];
    return route.fulfill({
      status: data ? 200 : 503,
      json: data || {},
      headers: { "Access-Control-Allow-Origin": "*" },
    });
  });
  return page;
}
async function fits(page) {
  await page.evaluate(() => document.fonts.ready);
  assert.equal(
    await page.evaluate(
      () => document.documentElement.scrollWidth - innerWidth,
    ),
    0,
  );
}
test("manager destinations, menu focus, deep link and sign out", async (t) => {
  const p = await open(t);
  await p.goto(base + "/students");
  await p.reload();
  await p.locator(".rail a[aria-current=page]").waitFor();
  assert.deepEqual(
    (
      await p
        .locator(".rail a")
        .evaluateAll((nodes) => nodes.map((n) => n.pathname))
    ).sort(),
    getNavigationItems("MANAGER")
      .map((i) => i.to)
      .sort(),
  );
  for (const width of [320, 390, 720]) {
    await p.setViewportSize({ width, height: 800 });
    const menu = p.getByRole("button", { name: "Menu" });
    await menu.click();
    assert.equal(await p.locator("dialog a:visible").count(), 11);
    await p.keyboard.press("Tab");
    assert.ok(
      await p.evaluate(() => document.activeElement.closest("dialog") !== null),
    );
    await fits(p);
    await p.keyboard.press("Escape");
    assert.ok(await menu.evaluate((el) => el === document.activeElement));
  }
  await p.getByRole("button", { name: "Menu" }).click();
  await p.locator('dialog a[href="/"]').click();
  await p.waitForURL(base + "/");
  await p.locator("dialog").waitFor({ state: "hidden" });
  await p.getByRole("button", { name: "Sair" }).click();
  await p.waitForURL(base + "/login");
  assert.equal(
    await p.evaluate(() => localStorage.getItem("edutrack_access_token")),
    null,
  );
});
for (const role of ["TEACHER", "STUDENT", "GUARDIAN"])
  test(role + " cannot open manager forms", async (t) => {
    const p = await open(t, role);
    await p.goto(base + "/students/new");
    await p.getByRole("heading", { name: "Access Restricted" }).waitFor();
    assert.equal(await p.locator(".management").count(), 0);
    assert.equal(
      await p.locator("nav .nav-links a").count(),
      getNavigationItems(role).length,
    );
  });
