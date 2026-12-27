import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 23 (#20): Accessible Attendance & Diary Reports (Flow F08 — intentional preview verification before export).
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 23 accessible attendance and diary report preview verification before CSV/HTML export", { skip: !run, timeout: 120000 }, async (t) => {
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

  let exportCalls = [];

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
    if (url.includes("/reports/assignments/101/diary/export")) {
      exportCalls.push(url);
      return route.fulfill({ status: 200, headers: { ...cors, "Content-Type": "text/csv;charset=utf-8" }, body: "Section,Field1\nMETADATA,NORTH\n" });
    }
    if (url.includes("/reports/assignments/101/diary")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: {
          generatedAt: "2026-06-30T12:00:00Z",
          generatedByEmail: "teacher@edutrack.local",
          privacyNotice: "LGPD minimized report: excludes student CPF, home addresses, phone numbers, and guardian personal data.",
          teachingAssignmentId: 101,
          schoolCode: "NORTH",
          classroomLabel: "NORTH · 8th Grade A (Morning, 2026)",
          subjectLabel: "Mathematics (MAT-101)",
          teacherName: "Prof. Helena",
          academicPeriodCode: "2026-S1",
          periodStartDate: "2026-02-01",
          periodEndDate: "2026-06-30",
          diaryStatus: "SUBMITTED",
          minimumAttendancePercentage: 75,
          denominatorUnit: "TEACHING_PERIODS",
          formulaDescription: "Attendance rate = ((recordedPeriods - unexcusedAbsentPeriods) / recordedPeriods) * 100.",
          totalAttendanceSessions: 2,
          totalRecordedPeriods: 4,
          totalRecordedLessons: 2,
          belowThresholdStudentsCount: 0,
          attendanceDates: [],
          attendanceStudents: [
            { studentId: 501, totalRecordedPeriods: 4, presentPeriods: 4, absentPeriods: 0, excusedPeriods: 0, latePeriods: 0, attendancePercentage: 100, belowThreshold: false, thresholdReason: null },
          ],
          lessonJournals: [
            { id: 1, lessonDate: "2026-04-10", teachingPeriods: 2, status: "RECORDED", topic: "Linear Equations", contentSummary: "Worked examples", bnccCodes: "EF08MA07" },
          ],
          calendarEvents: [],
        },
      });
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

  await page.goto(base + "/workspace/101?module=reports");
  await page.getByRole("heading", { name: /Accessible Attendance & Diary Report/ }).waitFor();
  await page.getByText(/LGPD minimized report/).waitFor();
  await page.getByText("Linear Equations").waitFor();

  // Flow F08: Export buttons stay disabled until teacher explicitly verifies the preview!
  const csvBtn = page.getByRole("button", { name: "Export CSV (UTF-8)" });
  const htmlBtn = page.getByRole("button", { name: "Export Accessible HTML" });
  assert.equal(await csvBtn.isDisabled(), true);
  assert.equal(await htmlBtn.isDisabled(), true);

  await page.getByLabel(/I verified the school, class/).check();
  assert.equal(await csvBtn.isDisabled(), false);
  assert.equal(await htmlBtn.isDisabled(), false);

  await csvBtn.click();
  await page.getByText(/Exported accessible CSV report/).waitFor();
  assert.equal(exportCalls.length, 1);

  for (const [width, height] of [[320, 768], [360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});
