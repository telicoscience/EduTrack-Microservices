import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 19 (#16): Daily Attendance Roll Call (F01) and Term Attendance Grid (F02) with keyboard shortcuts & single-day isolation.
const base = env.EDUTRACK_WEB_URL || "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 19 daily attendance roll call, keyboard shortcuts, bulk day and term grid isolation", { skip: !run, timeout: 120000 }, async (t) => {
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

  // In-memory synthetic attendance state (isolated from real databases)
  const sessionsByDate = new Map([
    [
      "2026-04-10",
      {
        sessionId: 1,
        attendanceDate: "2026-04-10",
        teachingPeriods: 2,
        notes: "Day 1",
        records: { 501: { status: "PRESENT", justification: null }, 502: { status: "PRESENT", justification: null } },
      },
    ],
  ]);
  let nextSessionId = 2;

  function buildGridResponse() {
    const orderedDates = Array.from(sessionsByDate.values()).sort((a, b) => a.attendanceDate.localeCompare(b.attendanceDate));
    const dateColumns = orderedDates.map((s) => {
      const vals = Object.values(s.records);
      return {
        sessionId: s.sessionId,
        attendanceDate: s.attendanceDate,
        teachingPeriods: s.teachingPeriods,
        notes: s.notes,
        presentCount: vals.filter((v) => v.status === "PRESENT").length,
        absentCount: vals.filter((v) => v.status === "ABSENT").length,
        excusedCount: vals.filter((v) => v.status === "EXCUSED").length,
        lateCount: vals.filter((v) => v.status === "LATE").length,
      };
    });
    const totalRecordedPeriods = orderedDates.reduce((acc, s) => acc + s.teachingPeriods, 0);
    const students = [501, 502].map((studentId) => {
      const recordsByDate = {};
      let recorded = 0;
      let present = 0;
      let absent = 0;
      let excused = 0;
      let late = 0;
      for (const s of orderedDates) {
        const cell = s.records[studentId];
        if (cell) {
          recordsByDate[s.attendanceDate] = cell;
          recorded += s.teachingPeriods;
          if (cell.status === "PRESENT") present += s.teachingPeriods;
          if (cell.status === "ABSENT") absent += s.teachingPeriods;
          if (cell.status === "EXCUSED") excused += s.teachingPeriods;
          if (cell.status === "LATE") late += s.teachingPeriods;
        }
      }
      const pct = recorded > 0 ? Math.round(((recorded - absent) / recorded) * 10000) / 100 : null;
      const below = pct !== null && pct < 75;
      return {
        studentId,
        totalRecordedPeriods: recorded,
        presentPeriods: present,
        absentPeriods: absent,
        excusedPeriods: excused,
        latePeriods: late,
        attendancePercentage: pct,
        belowThreshold: below,
        thresholdReason: below ? `Attendance ${pct.toFixed(2)}% is below minimum 75.00%` : null,
        recordsByDate,
      };
    });
    return {
      teachingAssignmentId: 101,
      classroomId: 11,
      classroomLabel: "NORTH · 8th Grade A (Morning, 2026)",
      schoolCode: "NORTH",
      subjectId: 21,
      subjectLabel: "Mathematics (MAT-101)",
      academicPeriodId: 31,
      academicPeriodCode: "2026-S1",
      periodStartDate: "2026-02-01",
      periodEndDate: "2026-06-30",
      minimumAttendancePercentage: 75,
      denominatorUnit: "TEACHING_PERIODS",
      formulaDescription: "Attendance rate = ((recordedPeriods - unexcusedAbsentPeriods) / recordedPeriods) * 100.",
      totalRecordedSessions: orderedDates.length,
      totalRecordedPeriods,
      dates: dateColumns,
      students,
    };
  }

  // Mock teacher sign-in so this E2E runs deterministically even without identity-service up
  await page.route("http://localhost:8085/auth/login", async (route) => {
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: cors });
      return;
    }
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
    if (req.method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: cors });
      return;
    }
    if (url.endsWith("/teachers/me/assignments")) {
      await route.fulfill({ status: 200, headers: cors, json: [{ id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" }] });
      return;
    }
    if (url.endsWith("/classrooms")) {
      await route.fulfill({ status: 200, headers: cors, json: [{ id: 11, schoolCode: "NORTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 }] });
      return;
    }
    if (url.endsWith("/subjects")) {
      await route.fulfill({ status: 200, headers: cors, json: [{ id: 21, code: "MAT-101", name: "Mathematics", active: true }] });
      return;
    }
    if (url.endsWith("/academic-periods")) {
      await route.fulfill({ status: 200, headers: cors, json: [{ id: 31, code: "2026-S1", name: "1st Semester", schoolYear: 2026, status: "ACTIVE" }] });
      return;
    }
    if (url.includes("/classrooms/11/enrollments")) {
      await route.fulfill({ status: 200, headers: cors, json: [{ id: 1, studentId: 501, status: "ACTIVE" }, { id: 2, studentId: 502, status: "ACTIVE" }] });
      return;
    }
    if (url.includes("/calendar-events")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 9, active: true, eventDate: "2026-04-18", eventType: "MAKE_UP_SATURDAY", title: "Make-Up Saturday #1", teachingPeriods: 4 }],
      });
      return;
    }
    if (url.endsWith("/attendance/assignments/101/grid")) {
      await route.fulfill({ status: 200, headers: cors, json: buildGridResponse() });
      return;
    }
    if (req.method() === "PUT" && url.endsWith("/attendance/assignments/101/daily")) {
      const body = req.postDataJSON();
      const records = {};
      body.entries.forEach((e) => { records[e.studentId] = { status: e.status, justification: e.justification || null }; });
      const existing = sessionsByDate.get(body.attendanceDate);
      sessionsByDate.set(body.attendanceDate, {
        sessionId: existing?.sessionId || nextSessionId++,
        attendanceDate: body.attendanceDate,
        teachingPeriods: body.teachingPeriods,
        notes: body.notes,
        records,
      });
      const vals = Object.values(records);
      await route.fulfill({
        status: 200,
        headers: cors,
        json: {
          id: sessionsByDate.get(body.attendanceDate).sessionId,
          attendanceDate: body.attendanceDate,
          teachingPeriods: body.teachingPeriods,
          presentCount: vals.filter((v) => v.status === "PRESENT").length,
          absentCount: vals.filter((v) => v.status === "ABSENT").length,
          excusedCount: vals.filter((v) => v.status === "EXCUSED").length,
          lateCount: vals.filter((v) => v.status === "LATE").length,
          entries: body.entries,
        },
      });
      return;
    }
    if (req.method() === "POST" && url.endsWith("/attendance/assignments/101/daily/bulk")) {
      const body = req.postDataJSON();
      const records = { 501: { status: body.defaultStatus, justification: null }, 502: { status: body.defaultStatus, justification: null } };
      const existing = sessionsByDate.get(body.attendanceDate);
      sessionsByDate.set(body.attendanceDate, {
        sessionId: existing?.sessionId || nextSessionId++,
        attendanceDate: body.attendanceDate,
        teachingPeriods: body.teachingPeriods,
        notes: body.notes,
        records,
      });
      await route.fulfill({
        status: 200,
        headers: cors,
        json: {
          id: sessionsByDate.get(body.attendanceDate).sessionId,
          attendanceDate: body.attendanceDate,
          teachingPeriods: body.teachingPeriods,
          entries: [{ studentId: 501, status: body.defaultStatus }, { studentId: 502, status: body.defaultStatus }],
        },
      });
      return;
    }
    await route.continue();
  });

  await page.route("http://localhost:8081/students", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [
        { id: 501, name: "Ana Silva", registration: "REG-01" },
        { id: 502, name: "Bruno Costa", registration: "REG-02" },
      ],
    });
  });
  await page.route("http://localhost:8083/activities*", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [] });
  });
  await page.route("http://localhost:8084/**", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: [] });
  });

  // 1. Sign in as TEACHER and open Teacher Workspace Attendance tab directly
  await page.goto(base + "/login");
  await page.getByRole("button", { name: "Preencher conta de Professor", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");

  await page.goto(base + "/workspace/101?module=attendance");
  await page.getByRole("heading", { name: /Frequência — Mathematics/ }).waitFor();

  // 2. Daily Roll Call (F01): pick Make-Up Saturday 2026-04-18 -> shows calendar banner + auto-fills 4 teaching periods
  await page.locator('input[name="attendanceDate"]').fill("2026-04-18");
  await page.getByText(/MAKE_UP_SATURDAY — Make-Up Saturday #1/).waitFor();
  assert.equal(await page.locator('input[name="attendancePeriods"]').inputValue(), "4");

  // P0 IHC: unrecorded students start in UNRECORDED ("Sem registro"), never inferred as PRESENT
  const anaSelect = page.getByLabel("Frequência de Ana Silva em 2026-04-18");
  const brunoSelect = page.getByLabel("Frequência de Bruno Costa em 2026-04-18");
  assert.equal(await anaSelect.inputValue(), "UNRECORDED");
  assert.equal(await brunoSelect.inputValue(), "UNRECORDED");

  // Keyboard shortcut: focus Bruno's status selector, press 'f' (Falta), mark remaining as Present via preview
  await brunoSelect.focus();
  await page.keyboard.press("f");
  assert.equal(await brunoSelect.inputValue(), "ABSENT");
  await page.getByRole("button", { name: /Marcar sem registro como Presente \(1\)/ }).click();
  await page.getByRole("button", { name: /Confirmar presença coletiva \(1\)/ }).click();
  assert.equal(await anaSelect.inputValue(), "PRESENT");
  assert.equal(await brunoSelect.inputValue(), "ABSENT");

  await page.getByRole("button", { name: "Salvar Chamada" }).click();
  await page.getByText(/Chamada salva para 2026-04-18 \(1 presentes, 1 faltas/).waitFor();

  // 3. Switch to Term Attendance Grid (F02): Bruno has 33.3% (2/6 periods) -> flagged below 75%
  await page.getByRole("button", { name: /Grade do Período \(2 aulas\)/ }).click();
  await page.getByText(/Attendance 33\.33% is below minimum 75\.00%/).waitFor();

  // 4. Correct ONLY Bruno on 2026-04-18 to EXCUSED in the grid -> Day 1 (2026-04-10) stays PRESENT and Bruno rises to 100.0%
  const gridCell = page.getByLabel("Frequência na grade de Bruno Costa em 2026-04-18");
  await gridCell.selectOption("EXCUSED");
  await page.getByText(/Frequência de Bruno Costa atualizada em 2026-04-18/).waitFor();
  assert.equal(sessionsByDate.get("2026-04-10").records[502].status, "PRESENT");
  assert.equal(await page.getByText(/Attendance 33\.33% is below minimum/).count(), 0);

  // 5. Responsive check: zero page overflow at 320px, 360px, 1015x954 and 1366x768 (wide grid stays contained!)
  for (const [width, height] of [[320, 768], [360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});
