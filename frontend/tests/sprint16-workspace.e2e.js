import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 16 (#13): Teacher Workspace and Class Switching E2E validation (read-only + mocked multi-class switch).
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 16 teacher workspace, class switching hygiene and unsaved-edit dialog", { skip: !run, timeout: 120000 }, async (t) => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } });
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));

  // Sign in as TEACHER against live identity-service
  await page.goto(base + "/login");
  await page.getByRole("button", { name: "Fill TEACHER", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  await page.getByRole("heading", { name: "My Classes", level: 1 }).waitFor();

  // Stub two similar classes across two schools (NORTH 8th A Math vs SOUTH 8th A Math) with an artificial delay on class 1
  const cors = { "Access-Control-Allow-Origin": base };
  let releaseSlowClass1;
  const slowClass1 = new Promise((resolve) => { releaseSlowClass1 = resolve; });

  await page.route("http://localhost:8082/teachers/me/assignments", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [
        { id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" },
        { id: 102, teacherId: 1, classroomId: 12, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" },
      ],
    });
  });
  await page.route("http://localhost:8082/classrooms", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [
        { id: 11, schoolCode: "NORTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 },
        { id: 12, schoolCode: "SOUTH", grade: "8th Grade", name: "A", shift: "Afternoon", schoolYear: 2026 },
      ],
    });
  });
  await page.route("http://localhost:8082/subjects", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 21, code: "MAT-101", name: "Mathematics", active: true }],
    });
  });
  await page.route("http://localhost:8082/academic-periods", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 31, code: "2026-S1", name: "1st Semester", schoolYear: 2026, status: "ACTIVE" }],
    });
  });
  await page.route("http://localhost:8081/students", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [
        { id: 501, name: "North Student Ana", registration: "N-001" },
        { id: 502, name: "South Student Bruno", registration: "S-002" },
      ],
    });
  });
  await page.route("http://localhost:8082/classrooms/11/enrollments*", async (route) => {
    await slowClass1;
    await route.fulfill({ status: 200, headers: cors, json: [{ id: 1, studentId: 501, status: "ACTIVE" }] });
  });
  await page.route("http://localhost:8082/classrooms/12/enrollments*", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [{ id: 2, studentId: 502, status: "ACTIVE" }] });
  });
  await page.route("http://localhost:8083/activities*", async (route) => {
    const isClass12 = route.request().url().includes("classroomId=12");
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: isClass12 ? 702 : 701, title: isClass12 ? "South Exam" : "North Exam", type: "EXAM", maxScore: 10, dueDate: "2026-04-10", status: "PUBLISHED" }],
    });
  });
  await page.route("http://localhost:8084/grades*", async (route) => {
    const isClass12 = route.request().url().includes("classroomId=12");
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: isClass12 ? 802 : 801, studentId: isClass12 ? 502 : 501, activityId: isClass12 ? 702 : 701, activityTitle: isClass12 ? "South Exam" : "North Exam", score: isClass12 ? 9.5 : 6.0, activityMaxScore: 10, status: "DRAFT" }],
    });
  });
  await page.route("http://localhost:8084/analytics/overview*", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: { meanScore: 9.5, medianScore: 9.5, gradedCount: 1, missingCount: 0, zeroCount: 0, passingThreshold: 6, distribution: { passingRatePercent: 100 }, dataQuality: { qualityStatus: "NEEDS_ATTENTION" } } });
  });

  // Open Workspace directly on Roster module while Class 11 (NORTH) request is still pending
  await page.goto(base + "/workspace/101?module=roster");
  const switcher = page.getByLabel("Switch active class");
  await switcher.waitFor();

  // Switch immediately to Class 12 (SOUTH) BEFORE Class 11 resolves -> late response from Class 11 must NEVER overwrite Class 12
  await switcher.selectOption("102");
  await page.getByText("South Student Bruno").waitFor();
  releaseSlowClass1();
  await page.waitForTimeout(300);
  assert.equal(await page.getByText("South Student Bruno").count(), 1);
  assert.equal(await page.getByText("North Student Ana").count(), 0);
  // Active module stayed open on Roster (Flow F05)
  assert.equal(await page.getByRole("tab", { name: "Roster" }).getAttribute("aria-selected"), "true");

  // Keyboard ArrowLeft moves to Grades tab
  await page.getByRole("tab", { name: "Roster" }).focus();
  await page.keyboard.press("ArrowLeft");
  assert.equal(await page.getByRole("tab", { name: "Grades" }).getAttribute("aria-selected"), "true");
  await page.getByLabel("Score for South Student Bruno in South Exam").waitFor();

  // Unsaved-edits guard: type a score in the class grade grid, try switching back to Class 101 -> dialog opens
  const southInput = page.getByLabel("Score for South Student Bruno in South Exam");
  await southInput.fill("8.5");
  await switcher.selectOption("101");
  await page.getByRole("dialog").waitFor();
  assert.equal(await page.evaluate(() => document.activeElement?.textContent), "Stay and keep editing");

  // Escape cancels and preserves draft + class 102
  await page.keyboard.press("Escape");
  assert.equal(await page.getByRole("dialog").count(), 0);
  assert.equal(await southInput.inputValue(), "8.5");
  assert.equal(await switcher.inputValue(), "102");

  // Try switching again and confirm Discard -> switches cleanly to Class 101 (NORTH)
  await switcher.selectOption("101");
  await page.getByRole("button", { name: "Discard edits and switch class" }).click();
  await page.getByLabel("Score for North Student Ana in North Exam").waitFor();
  assert.equal(await switcher.inputValue(), "101");
  assert.equal(await page.getByLabel("Score for North Student Ana in North Exam").inputValue(), "6");

  // Zero horizontal overflow at 360px, 1015x954 and 1366x768
  for (const [width, height] of [[360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});
