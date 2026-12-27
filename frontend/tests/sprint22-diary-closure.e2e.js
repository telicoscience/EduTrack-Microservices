import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 22 (#19): Class Diary Closure (CW05) & Actionable Reminders (R07) — blockers, navigation link, submit confirmation.
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 22 diary closure checklist, actionable reminder navigation and explicit submit confirmation", { skip: !run, timeout: 120000 }, async (t) => {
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

  let closureState = {
    teachingAssignmentId: 101,
    assignmentLabel: "NORTH · 8th Grade A — Mathematics",
    status: "OPEN",
    readyToSubmit: false,
    enrolledStudentsCount: 2,
    attendanceSessionsCount: 0,
    attendancePeriodsRecorded: 0,
    recordedJournalCount: 1,
    draftJournalCount: 0,
    belowThresholdStudentsCount: 0,
    blockerCount: 1,
    warningCount: 0,
    reminders: [
      {
        teachingAssignmentId: 101,
        code: "MISSING_ATTENDANCE",
        severity: "BLOCKER",
        title: "No attendance sessions recorded",
        detail: "Record at least one daily attendance session before submitting.",
        targetModule: "attendance",
        actionLabel: "Open Attendance",
      },
    ],
  };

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
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" }] });
    }
    if (url.endsWith("/classrooms")) {
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 11, schoolCode: "NORTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 }] });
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
    if (url.includes("/attendance/assignments/101/grid")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: {
          periodStartDate: "2026-02-01",
          periodEndDate: "2026-06-30",
          minimumAttendancePercentage: 75,
          denominatorUnit: "TEACHING_PERIODS",
          totalRecordedSessions: 0,
          totalRecordedPeriods: 0,
          dates: [],
          students: [],
        },
      });
    }
    if (url.includes("/calendar-events")) {
      return route.fulfill({ status: 200, headers: cors, json: [] });
    }
    if (req.method() === "GET" && url.endsWith("/diary-closures/assignments/101")) {
      return route.fulfill({ status: 200, headers: cors, json: closureState });
    }
    if (req.method() === "POST" && url.endsWith("/diary-closures/assignments/101/submit")) {
      closureState = { ...closureState, status: "SUBMITTED", submittedAt: "2026-06-30T12:00:00Z", submittedByEmail: "teacher@edutrack.local" };
      return route.fulfill({ status: 200, headers: cors, json: closureState });
    }
    return route.continue();
  });

  await page.route("http://localhost:8081/students", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [{ id: 501, name: "Ana Silva", registration: "REG-01" }] });
  });
  await page.route("http://localhost:8083/**", async (route) => route.fulfill({ status: 200, headers: cors, json: [] }));
  await page.route("http://localhost:8084/**", async (route) => route.fulfill({ status: 200, headers: cors, json: [] }));

  await page.goto(base + "/login");
  await page.getByRole("button", { name: "Fill TEACHER", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");

  // 1. Open Diary Closure tab -> Submit disabled due to BLOCKER; clicking actionable reminder jumps directly to Attendance!
  await page.goto(base + "/workspace/101?module=closure");
  await page.getByText("No attendance sessions recorded").waitFor();
  assert.equal(await page.getByRole("button", { name: "Submit Diary for Closure" }).isDisabled(), true);

  await page.getByRole("button", { name: "Open Attendance" }).click();
  assert.equal(await page.getByRole("tab", { name: "Attendance" }).getAttribute("aria-selected"), "true");

  // 2. Simulate blocker resolved -> return to Diary Closure -> Submit opens confirmation modal -> SUBMITTED
  closureState = {
    ...closureState,
    readyToSubmit: true,
    attendanceSessionsCount: 1,
    attendancePeriodsRecorded: 2,
    blockerCount: 0,
    reminders: [],
  };
  await page.getByRole("tab", { name: "Diary Closure" }).click();
  await page.getByText("All closure checks passed.").waitFor();
  await page.getByRole("button", { name: "Submit Diary for Closure" }).click();
  await page.getByRole("dialog").waitFor();
  await page.getByRole("button", { name: "Confirm" }).click();
  await page.getByText("Diary Status: SUBMITTED").waitFor();

  for (const [width, height] of [[320, 768], [360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});
