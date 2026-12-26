import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 15 (#12): Accessible Web Navigation and Sign-In E2E validation.
// Runs against a disposable local stack (EDUTRACK_DISPOSABLE=yes).
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 15 accessible web navigation, keyboard flow and sign-in", { skip: !run, timeout: 120000 }, async (t) => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } });
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));

  // 1. Signed-out landing: semantic landmarks, skip link works via keyboard, no admin clutter or 401 errors
  await page.goto(base + "/");
  await page.getByRole("heading", { name: "Welcome to EduTrack", level: 1 }).waitFor();
  assert.equal(await page.title(), "Welcome — EduTrack");
  assert.equal(await page.locator("header").count(), 1);
  assert.equal(await page.locator("nav[aria-label='Main navigation']").count(), 1);
  assert.equal(await page.locator("main#main-content").count(), 1);
  assert.equal(await page.locator("footer").count(), 1);
  assert.equal(await page.getByRole("navigation").getByRole("link", { name: "Students" }).count(), 0);
  assert.equal(await page.getByRole("navigation").getByRole("link", { name: "API Status" }).count(), 0);

  // Skip link keyboard activation
  await page.keyboard.press("Tab");
  const skipFocused = await page.evaluate(() => document.activeElement?.classList.contains("skip-link"));
  assert.equal(skipFocused, true, "First Tab must focus the Skip to main content link");
  await page.keyboard.press("Enter");
  const mainFocused = await page.evaluate(() => document.activeElement?.id === "main-content");
  assert.equal(mainFocused, true, "Activating skip link must move focus to #main-content");

  // 2. Accessible Sign-In: field-level validation, password toggle, input preservation on auth failure
  await page.goto(base + "/login");
  assert.equal(await page.title(), "Sign In — EduTrack");
  await page.locator("form button[type=submit]").click();
  await page.locator("#login-email-error").waitFor();
  await page.locator("#login-password-error").waitFor();
  assert.equal(await page.locator("#login-email").getAttribute("aria-invalid"), "true");
  assert.equal(await page.evaluate(() => document.activeElement?.id), "login-email");

  // Show/hide password toggle
  const passwordInput = page.locator("#login-password");
  assert.equal(await passwordInput.getAttribute("type"), "password");
  await page.getByRole("button", { name: "Show", exact: true }).click();
  assert.equal(await passwordInput.getAttribute("type"), "text");
  await page.getByRole("button", { name: "Hide", exact: true }).click();
  assert.equal(await passwordInput.getAttribute("type"), "password");

  // Invalid credentials preserve entered email and display alert
  await page.locator("#login-email").fill("teacher@edutrack.local");
  await passwordInput.fill("WrongPassword!");
  await page.locator("form button[type=submit]").click();
  await page.locator("main [role=alert]").first().waitFor();
  assert.equal(await page.locator("#login-email").inputValue(), "teacher@edutrack.local");

  // 3. Teacher sign-in: lands on My Classes, sees only teaching nav, reaches Gradebook by keyboard
  await page.getByRole("button", { name: "Fill TEACHER", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  await page.getByRole("heading", { name: "My Classes", level: 1 }).waitFor();
  assert.equal(await page.title(), "My Classes — EduTrack");

  const teacherNavLinks = await page.locator("nav a").allTextContents();
  assert.deepEqual(teacherNavLinks, ["EduTrack", "My Classes", "Workspace", "Calendar", "Gradebook", "Analytics"]);

  // Genuine keyboard navigation (Tab until Gradebook, verify visible focus outline, then Enter)
  const gradebookLink = page.getByRole("navigation").getByRole("link", { name: "Gradebook", exact: true });
  await page.locator(".brand").focus();
  for (let i = 0; i < 6; i++) {
    await page.keyboard.press("Tab");
    const isGradebook = await gradebookLink.evaluate((el) => el === document.activeElement);
    if (isGradebook) break;
  }
  assert.ok(await gradebookLink.evaluate((el) => el === document.activeElement && getComputedStyle(el).outlineStyle !== "none"));
  await page.keyboard.press("Enter");
  await page.waitForURL(base + "/gradebook");
  await page.getByRole("heading", { name: "Gradebook & Report Cards", level: 1 }).waitFor();
  assert.equal(await page.title(), "Gradebook & Report Cards — EduTrack");

  // Responsive viewport checks: 320px, 360px, 1015x954 (notebook) and 1366x768 with zero horizontal overflow
  for (const [width, height] of [[320, 768], [360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    await page.goto(base + "/");
    await page.getByRole("heading", { name: "My Classes", level: 1 }).waitFor();
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }
  await page.setViewportSize({ width: 1366, height: 768 });

  // 4. Student and Guardian role separation
  await page.getByRole("button", { name: "Sign out", exact: true }).click();
  await page.waitForURL(base + "/login");
  await page.getByRole("button", { name: "Fill STUDENT", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  await page.getByRole("heading", { name: "My Progress", level: 1 }).waitFor();
  assert.deepEqual(await page.locator("nav a").allTextContents(), ["EduTrack", "My Progress", "Gradebook", "Analytics"]);

  await page.getByRole("button", { name: "Sign out", exact: true }).click();
  await page.getByRole("button", { name: "Fill GUARDIAN", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  await page.getByRole("heading", { name: "My Dependents", level: 1 }).waitFor();
  assert.deepEqual(await page.locator("nav a").allTextContents(), ["EduTrack", "My Dependents", "Gradebook", "Analytics"]);

  // 5. Return-to-destination after manager sign-in from protected route
  await page.getByRole("button", { name: "Sign out", exact: true }).click();
  await page.goto(base + "/teachers/new");
  await page.locator("main a", { hasText: "Sign in" }).click();
  await page.waitForURL(base + "/login");
  await page.getByRole("button", { name: "Fill MANAGER", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/teachers/new");
  await page.getByRole("heading", { name: "Add Teacher", level: 1 }).waitFor();

  assert.deepEqual(errors, []);
});
