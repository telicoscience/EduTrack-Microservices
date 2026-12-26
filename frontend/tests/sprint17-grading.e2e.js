import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 17 (#14): Draft Recovery, Keyboard Grade Entry, Retry, 409 Conflict Reconciliation & Deliberate Publishing.
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 17 keyboard grading grid, local draft recovery, retry, 409 conflict and explicit publish", { skip: !run, timeout: 120000 }, async (t) => {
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

  const cors = { "Access-Control-Allow-Origin": base };
  const serverGrades = new Map([
    [
      801,
      {
        id: 801,
        studentId: 501,
        activityId: 701,
        activityTitle: "Unit 1 Exam",
        score: 7.0,
        activityMaxScore: 10,
        status: "DRAFT",
        version: 1,
      },
    ],
  ]);
  let nextGradeId = 802;
  let failNextPost = true;
  let conflictNextPutOn801 = true;

  await page.route("http://localhost:8082/teachers/me/assignments", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" }],
    });
  });
  await page.route("http://localhost:8082/classrooms", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 11, schoolCode: "NORTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 }],
    });
  });
  await page.route("http://localhost:8082/subjects", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [{ id: 21, code: "MAT-101", name: "Mathematics", active: true }] });
  });
  await page.route("http://localhost:8082/academic-periods", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [{ id: 31, code: "2026-S1", name: "1st Semester", schoolYear: 2026, status: "ACTIVE" }] });
  });
  await page.route("http://localhost:8081/students", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [
        { id: 501, name: "Ana Silva", registration: "REG-01" },
        { id: 502, name: "Bruno Costa", registration: "REG-02" },
        { id: 503, name: "Carla Dias", registration: "REG-03" },
      ],
    });
  });
  await page.route("http://localhost:8082/classrooms/11/enrollments*", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [
        { id: 1, studentId: 501, status: "ACTIVE" },
        { id: 2, studentId: 502, status: "ACTIVE" },
        { id: 3, studentId: 503, status: "ACTIVE" },
      ],
    });
  });
  await page.route("http://localhost:8083/activities*", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 701, title: "Unit 1 Exam", type: "EXAM", maxScore: 10, dueDate: "2026-04-10", status: "PUBLISHED" }],
    });
  });
  await page.route("http://localhost:8084/analytics/overview*", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: { passingThreshold: 6 } });
  });
  await page.route("http://localhost:8084/grades**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: { ...cors, "Access-Control-Allow-Methods": "GET,POST,PUT,OPTIONS", "Access-Control-Allow-Headers": "Authorization,Content-Type" } });
      return;
    }
    if (req.method() === "GET") {
      const idMatch = url.match(/\/grades\/(\d+)$/);
      if (idMatch) {
        const g = serverGrades.get(Number(idMatch[1]));
        await route.fulfill({ status: g ? 200 : 404, headers: cors, json: g || { message: "Not found" } });
        return;
      }
      await route.fulfill({ status: 200, headers: cors, json: Array.from(serverGrades.values()) });
      return;
    }
    if (req.method() === "POST") {
      if (failNextPost) {
        failNextPost = false;
        await route.fulfill({ status: 503, headers: cors, json: { message: "Temporary connection drop" } });
        return;
      }
      const body = req.postDataJSON();
      const created = {
        id: nextGradeId++,
        studentId: body.studentId,
        activityId: body.activityId,
        activityTitle: "Unit 1 Exam",
        score: body.score,
        activityMaxScore: 10,
        status: body.status || "DRAFT",
        version: 0,
      };
      serverGrades.set(created.id, created);
      await route.fulfill({ status: 201, headers: cors, json: created });
      return;
    }
    if (req.method() === "PUT") {
      const id = Number(url.match(/\/grades\/(\d+)$/)[1]);
      const current = serverGrades.get(id);
      const body = req.postDataJSON();
      if (id === 801 && conflictNextPutOn801) {
        conflictNextPutOn801 = false;
        // Simulate Boletim+ Mobile updating grade 801 to v2 before Web saved
        serverGrades.set(801, { ...current, score: 6.5, version: 2 });
        await route.fulfill({
          status: 409,
          headers: cors,
          json: { message: "Optimistic lock version mismatch" },
        });
        return;
      }
      if (body.expectedVersion != null && body.expectedVersion !== current.version) {
        await route.fulfill({ status: 409, headers: cors, json: { message: "Version mismatch" } });
        return;
      }
      const updated = {
        ...current,
        score: body.score,
        status: body.status || current.status,
        version: current.version + 1,
      };
      serverGrades.set(id, updated);
      await route.fulfill({ status: 200, headers: cors, json: updated });
      return;
    }
    await route.continue();
  });

  // 1. Open Teacher Workspace Grades Grid
  await page.goto(base + "/workspace/101?module=grades");
  const anaInput = page.getByLabel("Score for Ana Silva in Unit 1 Exam");
  const brunoInput = page.getByLabel("Score for Bruno Costa in Unit 1 Exam");
  const carlaInput = page.getByLabel("Score for Carla Dias in Unit 1 Exam");
  await anaInput.waitFor();

  // 2. Keyboard-only entry: edit Ana -> Enter moves focus to Bruno -> enter explicit 0 -> ArrowDown moves to Carla (leave blank)
  await anaInput.focus();
  await anaInput.fill("9.5");
  await page.keyboard.press("Enter");
  assert.equal(await page.evaluate(() => document.activeElement?.getAttribute("aria-label")), "Score for Bruno Costa in Unit 1 Exam");
  await brunoInput.fill("0");
  await page.keyboard.press("ArrowDown");
  assert.equal(await page.evaluate(() => document.activeElement?.getAttribute("aria-label")), "Score for Carla Dias in Unit 1 Exam");
  assert.equal(await carlaInput.inputValue(), "");

  // 3. Reload the page BEFORE saving -> drafts must be recovered from scoped localStorage!
  await page.reload();
  await anaInput.waitFor();
  await page.getByText("Recovered 2 unsaved draft(s) from this browser").waitFor();
  assert.equal(await anaInput.inputValue(), "9.5");
  assert.equal(await brunoInput.inputValue(), "0");

  // 4. Save pending drafts -> Ana triggers 409 Conflict (Mobile edit v2 = 6.50), Bruno triggers 503 network error
  await page.getByRole("button", { name: /Save pending drafts \(2\)/ }).click();
  await page.getByText("Version conflict").waitFor();
  await page.getByText("Failed — Retry").waitFor();

  // Teacher's typed values are preserved on both conflict and failure!
  assert.equal(await anaInput.inputValue(), "9.5");
  assert.equal(await brunoInput.inputValue(), "0");
  await page.getByText("Server value: 6.50 (DRAFT, v2)").waitFor();

  // 5. Reconcile Ana's conflict by overwriting with v2, and Retry Bruno's failed 0 score
  await page.getByRole("button", { name: "Save my value (v2)" }).click();
  await page.getByText("Reconciled and saved your value for Ana Silva.").waitFor();
  await page.getByRole("button", { name: "Retry" }).click();
  await page.getByText("Saved grade for Bruno Costa.").waitFor();
  assert.equal(serverGrades.get(801).score, 9.5);
  assert.equal(serverGrades.get(801).version, 3);
  assert.equal(serverGrades.get(802).score, 0);

  // 6. Explicit deliberate publication flow: preview dialog -> Confirm publish -> only 2 saved DRAFTs become PUBLISHED; Carla stays blank
  await page.getByRole("button", { name: "Publish draft grades (2)" }).click();
  await page.getByRole("dialog").waitFor();
  await page.getByRole("button", { name: "Confirm publish (2)" }).click();
  await page.getByText("Published 2 grade(s).").waitFor();
  assert.equal(serverGrades.get(801).status, "PUBLISHED");
  assert.equal(serverGrades.get(802).status, "PUBLISHED");
  assert.equal(serverGrades.size, 2);

  // 7. Zero horizontal overflow at 360px, 1015x954 and 1366x768
  for (const [width, height] of [[360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  // 8. Sign-out purges all local grade drafts
  await anaInput.fill("8.0");
  const draftCountBeforeLogout = await page.evaluate(() =>
    Object.keys(localStorage).filter((k) => k.startsWith("edutrack_grade_draft:")).length
  );
  assert.equal(draftCountBeforeLogout, 1);
  await page.getByRole("button", { name: "Sign out" }).click();
  await page.waitForURL(base + "/login");
  const draftCountAfterLogout = await page.evaluate(() =>
    Object.keys(localStorage).filter((k) => k.startsWith("edutrack_grade_draft:")).length
  );
  assert.equal(draftCountAfterLogout, 0);

  assert.deepEqual(errors, []);
});
