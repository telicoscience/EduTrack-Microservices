import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 20 (#17): Lesson Journal + Reviewed Multi-Class Copy (Flow F04) & Assessment Scheduling Lifecycle (CW04).
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 20 lesson journal, reviewed copy F04 with conflict skip, and assessment scheduling lifecycle", { skip: !run, timeout: 120000 }, async (t) => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } });
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));

  const cors = {
    "Access-Control-Allow-Origin": base,
    "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Authorization,Content-Type",
  };

  const journals = [];
  let nextJournalId = 501;
  const activities = [];
  let nextActivityId = 701;

  await page.route("http://localhost:8085/auth/login", async (route) => {
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    await route.fulfill({
      status: 200,
      headers: cors,
      json: {
        accessToken: "mock.jwt.token",
        user: { id: "201", email: "teacher@edutrack.local", fullName: "Prof. Helena", role: "TEACHER", linkedEntityId: 1 },
      },
    });
  });

  await page.route("http://localhost:8082/**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });

    if (url.endsWith("/teachers/me/assignments")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [
          { id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" },
          { id: 102, teacherId: 1, classroomId: 12, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" },
        ],
      });
    }
    if (url.endsWith("/classrooms")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [
          { id: 11, schoolCode: "NORTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 },
          { id: 12, schoolCode: "NORTH", grade: "8th Grade", name: "B", shift: "Afternoon", schoolYear: 2026 },
        ],
      });
    }
    if (url.endsWith("/subjects")) {
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 21, code: "MAT-101", name: "Mathematics", active: true }] });
    }
    if (url.endsWith("/academic-periods")) {
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 31, code: "2026-S1", name: "1st Semester", schoolYear: 2026, status: "ACTIVE" }] });
    }
    if (url.includes("/enrollments")) {
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 1, studentId: 501, status: "ACTIVE" }] });
    }
    if (url.includes("/calendar-events")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 9, active: true, eventDate: "2026-04-20", eventType: "EXAM_WINDOW", title: "Midterm Week", teachingPeriods: 4 }],
      });
    }
    if (req.method() === "GET" && url.includes("/lesson-journals/assignments/")) {
      const id = Number(url.match(/assignments\/(\d+)/)[1]);
      const includeCancelled = url.includes("includeCancelled=true");
      return route.fulfill({
        status: 200,
        headers: cors,
        json: journals.filter((j) => j.teachingAssignmentId === id && (includeCancelled || j.status !== "CANCELLED")),
      });
    }
    if (req.method() === "POST" && url.includes("/lesson-journals/assignments/")) {
      const id = Number(url.match(/assignments\/(\d+)/)[1]);
      const body = req.postDataJSON();
      const created = {
        id: nextJournalId++,
        teachingAssignmentId: id,
        lessonDate: body.lessonDate,
        teachingPeriods: body.teachingPeriods,
        topic: body.topic,
        contentSummary: body.contentSummary,
        methodology: body.methodology,
        homework: body.homework,
        bnccCodes: body.bnccCodes,
        status: body.status || "RECORDED",
        copiedFromEntryId: null,
      };
      journals.push(created);
      return route.fulfill({ status: 201, headers: cors, json: created });
    }
    if (req.method() === "POST" && url.endsWith("/copy/preview")) {
      const sourceId = Number(url.match(/lesson-journals\/(\d+)\/copy/)[1]);
      const body = req.postDataJSON();
      const eligibleTargets = [];
      const conflicts = [];
      for (const target of body.targets) {
        const exists = journals.some(
          (j) => j.teachingAssignmentId === target.teachingAssignmentId && j.lessonDate === target.lessonDate && j.status !== "CANCELLED"
        );
        const label = target.teachingAssignmentId === 101 ? "NORTH · 8th Grade A — Mathematics" : "NORTH · 8th Grade B — Mathematics";
        if (exists) {
          conflicts.push({ ...target, assignmentLabel: label, reason: `An active lesson journal entry already exists on ${target.lessonDate}` });
        } else {
          eligibleTargets.push({ ...target, assignmentLabel: label });
        }
      }
      return route.fulfill({
        status: 200,
        headers: cors,
        json: {
          sourceEntryId: sourceId,
          sourceTopic: "Linear Equations",
          targetStatus: body.targetStatus || "DRAFT",
          canApply: eligibleTargets.length > 0 && (body.skipConflicts || conflicts.length === 0),
          eligibleTargets,
          conflicts,
        },
      });
    }
    if (req.method() === "POST" && url.endsWith("/copy")) {
      const sourceId = Number(url.match(/lesson-journals\/(\d+)\/copy/)[1]);
      const source = journals.find((j) => j.id === sourceId);
      const body = req.postDataJSON();
      const createdEntries = [];
      for (const target of body.targets) {
        const exists = journals.some(
          (j) => j.teachingAssignmentId === target.teachingAssignmentId && j.lessonDate === target.lessonDate && j.status !== "CANCELLED"
        );
        if (exists) continue;
        const copy = {
          ...source,
          id: nextJournalId++,
          teachingAssignmentId: target.teachingAssignmentId,
          lessonDate: target.lessonDate,
          status: body.targetStatus || "DRAFT",
          copiedFromEntryId: sourceId,
        };
        journals.push(copy);
        createdEntries.push(copy);
      }
      return route.fulfill({
        status: 201,
        headers: cors,
        json: {
          createdCount: createdEntries.length,
          skippedCount: body.targets.length - createdEntries.length,
          createdEntries,
          skippedConflicts: [],
        },
      });
    }
    return route.continue();
  });

  await page.route("http://localhost:8081/students", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [{ id: 501, name: "Ana Silva", registration: "REG-01" }] });
  });

  await page.route("http://localhost:8083/activities**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    if (req.method() === "GET") {
      return route.fulfill({ status: 200, headers: cors, json: activities });
    }
    if (req.method() === "POST") {
      const body = req.postDataJSON();
      const created = { id: nextActivityId++, ...body };
      activities.push(created);
      return route.fulfill({ status: 201, headers: cors, json: created });
    }
    if (req.method() === "PATCH" && url.endsWith("/status")) {
      const id = Number(url.match(/activities\/(\d+)\/status/)[1]);
      const act = activities.find((a) => a.id === id);
      act.status = req.postDataJSON().status;
      return route.fulfill({ status: 200, headers: cors, json: act });
    }
    if (req.method() === "DELETE") {
      const id = Number(url.match(/activities\/(\d+)$/)[1]);
      const act = activities.find((a) => a.id === id);
      act.status = "CANCELLED";
      return route.fulfill({ status: 204, headers: cors });
    }
    return route.continue();
  });

  await page.route("http://localhost:8084/**", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [] });
  });

  // 1. Sign in as TEACHER and open Lesson Journal tab
  await page.goto(base + "/login");
  await page.getByRole("button", { name: "Fill TEACHER", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");

  await page.goto(base + "/workspace/101?module=journal");
  await page.getByRole("heading", { name: /Lesson Journal — Mathematics/ }).waitFor();

  // 2. Record a lesson entry for 2026-04-10
  await page.locator('input[name="lessonDate"]').fill("2026-04-10");
  await page.locator('input[name="lessonTopic"]').fill("Linear Equations");
  await page.locator('textarea[name="lessonContent"]').fill("Guided problem solving in pairs.");
  await page.locator('input[name="lessonBncc"]').fill("EF08MA07");
  await page.getByRole("button", { name: "Save Lesson Entry" }).click();
  await page.getByText(/Saved lesson journal \(RECORDED\) for 2026-04-10/).waitFor();

  // 3. Flow F04: Copy reviewed lesson to BOTH class 101 (conflict on same date) and class 102 (eligible) -> skip conflict -> creates DRAFT only in 102
  await page.getByRole("button", { name: "Copy" }).click();
  await page.getByRole("heading", { name: /Copy Lesson Content \(Flow F04\)/ }).waitFor();
  // Check class 101 as well so we exercise conflict detection alongside eligible class 102
  const classCheckboxes = page.locator('fieldset input[type="checkbox"]');
  await classCheckboxes.nth(0).check();
  await classCheckboxes.nth(1).check();
  await page.getByRole("button", { name: "Preview copy destinations" }).click();
  await page.getByText("Eligible destinations (1)").waitFor();
  await page.getByText("Conflicts detected (1):").waitFor();

  const confirmCopyBtn = page.getByRole("button", { name: "Confirm copy (1 entries)" });
  assert.equal(await confirmCopyBtn.isDisabled(), true);
  await page.getByLabel("Skip conflicting destinations and copy only to eligible classes").check();
  await confirmCopyBtn.click({ trial: true }); // Wait for the updated preview to enable confirmation.
  assert.equal(await confirmCopyBtn.isDisabled(), false);
  await confirmCopyBtn.click();
  await page.getByText(/Copied "Linear Equations" to 1 destination\(s\) as DRAFT \(1 skipped\)/).waitFor();
  assert.equal(journals.filter((j) => j.teachingAssignmentId === 102 && j.status === "DRAFT").length, 1);

  // 4. Switch to Activities tab (Assessment Scheduling CW04)
  await page.getByRole("tab", { name: "Activities" }).click();
  await page.getByRole("heading", { name: /Assessment Scheduling — Mathematics/ }).waitFor();

  // Schedule DRAFT exam on EXAM_WINDOW date 2026-04-20 -> shows calendar notice
  await page.locator('input[name="activityTitle"]').fill("Unit 2 Exam");
  await page.locator('input[name="activityDueDate"]').fill("2026-04-20");
  await page.getByText(/EXAM_WINDOW — Midterm Week/).waitFor();
  await page.getByRole("button", { name: "Schedule Assessment" }).click();
  await page.getByText("Unit 2 Exam").waitFor();

  // Publish DRAFT -> PUBLISHED
  await page.getByRole("button", { name: "Publish" }).click();
  await page.getByText("PUBLISHED", { exact: true }).waitFor();

  // Soft-cancel with confirmation dialog (Escape cancels dialog, Confirm cancel transitions to CANCELLED)
  await page.getByRole("button", { name: "Cancel" }).click();
  await page.getByRole("dialog").waitFor();
  await page.keyboard.press("Escape");
  assert.equal(await page.getByRole("dialog").count(), 0);
  await page.getByRole("button", { name: "Cancel" }).click();
  await page.getByRole("button", { name: "Confirm cancel" }).click();
  await page.getByText("CANCELLED", { exact: true }).waitFor();

  // 5. Responsive check: zero horizontal overflow at 320px, 360px, 1015x954 and 1366x768
  for (const [width, height] of [[320, 768], [360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});
