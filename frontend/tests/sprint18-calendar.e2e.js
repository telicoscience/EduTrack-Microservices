import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 18 (#15): School Calendar & Batch Make-Up Classes (Flow F07 preview -> conflict skip -> confirm + teacher read-only).
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 18 school calendar batch make-up preview, conflict handling and teacher read-only view", { skip: !run, timeout: 120000 }, async (t) => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } });
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));

  const cors = { "Access-Control-Allow-Origin": base };
  const events = [
    {
      id: 1,
      academicPeriodId: 31,
      academicPeriodCode: "2026-S1",
      academicPeriodName: "1st Semester",
      classroomId: null,
      classroomLabel: "School-wide",
      schoolCode: "SOUTH",
      scope: "SCHOOL_WIDE",
      eventDate: "2026-04-18",
      eventType: "HOLIDAY",
      title: "South City Anniversary",
      description: "Municipal holiday",
      teachingPeriods: 0,
      active: true,
      countsAsAttendance: false,
      countsAsLessonJournal: false,
    },
  ];
  let nextEventId = 2;

  const classrooms = [
    { id: 11, schoolCode: "NORTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 },
    { id: 12, schoolCode: "NORTH", grade: "8th Grade", name: "B", shift: "Afternoon", schoolYear: 2026 },
    { id: 13, schoolCode: "SOUTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 },
  ];

  await page.route("http://localhost:8082/academic-periods", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 31, code: "2026-S1", name: "1st Semester", schoolYear: 2026, startDate: "2026-02-01", endDate: "2026-06-30", status: "ACTIVE" }],
    });
  });
  await page.route("http://localhost:8082/classrooms", async (route) => {
    await route.fulfill({ status: 200, headers: cors, json: classrooms });
  });
  await page.route("http://localhost:8082/calendar-events**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: { ...cors, "Access-Control-Allow-Methods": "GET,POST,DELETE,OPTIONS", "Access-Control-Allow-Headers": "Authorization,Content-Type" } });
      return;
    }
    if (req.method() === "GET") {
      const includeInactive = url.includes("includeInactive=true");
      await route.fulfill({
        status: 200,
        headers: cors,
        json: events.filter((e) => includeInactive || e.active),
      });
      return;
    }
    if (req.method() === "POST" && url.endsWith("/batch-makeup/preview")) {
      const body = req.postDataJSON();
      const eligibleTargets = [];
      const conflicts = [];
      for (const cid of body.classroomIds) {
        const cls = classrooms.find((c) => c.id === cid);
        if (cls.schoolCode === "SOUTH") {
          conflicts.push({
            classroomId: cid,
            classroomLabel: "SOUTH · 8th Grade A (Morning, 2026)",
            reason: "Date conflicts with active school-wide HOLIDAY (South City Anniversary)",
          });
        } else {
          eligibleTargets.push({
            classroomId: cid,
            schoolCode: cls.schoolCode,
            classroomLabel: `${cls.schoolCode} · ${cls.grade} ${cls.name} (${cls.shift}, ${cls.schoolYear})`,
            shift: cls.shift,
            schoolYear: cls.schoolYear,
          });
        }
      }
      await route.fulfill({
        status: 200,
        headers: cors,
        json: {
          academicPeriodId: 31,
          academicPeriodLabel: "1st Semester (2026-S1)",
          eventDate: body.eventDate,
          eventType: body.eventType,
          title: body.title,
          teachingPeriods: body.teachingPeriods,
          countsAsAttendance: false,
          countsAsLessonJournal: false,
          canApply: eligibleTargets.length > 0 && (body.skipConflicts || conflicts.length === 0),
          eligibleTargets,
          conflicts,
        },
      });
      return;
    }
    if (req.method() === "POST" && url.endsWith("/batch-makeup")) {
      const body = req.postDataJSON();
      const createdEvents = [];
      for (const cid of body.classroomIds) {
        const cls = classrooms.find((c) => c.id === cid);
        if (cls.schoolCode === "SOUTH") continue;
        const created = {
          id: nextEventId++,
          academicPeriodId: 31,
          academicPeriodCode: "2026-S1",
          academicPeriodName: "1st Semester",
          classroomId: cid,
          classroomLabel: `${cls.schoolCode} · ${cls.grade} ${cls.name} (${cls.shift}, ${cls.schoolYear})`,
          schoolCode: cls.schoolCode,
          scope: "CLASSROOM",
          eventDate: body.eventDate,
          eventType: body.eventType,
          title: body.title,
          description: body.description,
          teachingPeriods: body.teachingPeriods,
          active: true,
          countsAsAttendance: false,
          countsAsLessonJournal: false,
        };
        events.push(created);
        createdEvents.push(created);
      }
      await route.fulfill({
        status: 201,
        headers: cors,
        json: {
          createdCount: createdEvents.length,
          skippedCount: body.classroomIds.length - createdEvents.length,
          countsAsAttendance: false,
          countsAsLessonJournal: false,
          createdEvents,
          skippedConflicts: [],
        },
      });
      return;
    }
    if (req.method() === "DELETE") {
      const id = Number(url.match(/\/calendar-events\/(\d+)$/)[1]);
      const target = events.find((e) => e.id === id);
      target.active = false;
      await route.fulfill({ status: 200, headers: cors, json: target });
      return;
    }
    await route.continue();
  });

  // 1. Sign in as MANAGER and navigate to /calendar
  await page.goto(base + "/login");
  await page.getByRole("button", { name: "Fill MANAGER", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  await page.getByRole("navigation").getByRole("link", { name: "Calendar", exact: true }).click();
  await page.waitForURL(base + "/calendar");
  await page.getByRole("heading", { name: "School Calendar & Make-Up Classes", level: 1 }).waitFor();
  assert.equal(await page.title(), "School Calendar & Make-Up Classes — EduTrack");
  await page.getByText("South City Anniversary").waitFor();

  // 2. Batch Make-Up Saturday preview across all 3 classes -> SOUTH shows holiday conflict
  await page.locator('input[name="batchDate"]').fill("2026-04-18");
  await page.locator('input[name="batchTitle"]').fill("Make-Up Saturday #1");
  await page.locator('input[name="batchTeachingPeriods"]').fill("4");
  await page.getByRole("button", { name: "Select all (3)" }).click();
  await page.getByRole("button", { name: "Preview affected classes" }).click();

  await page.getByText("Eligible classrooms (2):").waitFor();
  await page.getByText("Conflicts detected (1):").waitFor();
  const confirmBtn = page.getByRole("button", { name: "Confirm & Create (2 events)" });
  assert.equal(await confirmBtn.isDisabled(), true, "Confirm must stay disabled until conflicts are skipped or removed");

  // 3. Check skip conflicts -> Confirm becomes enabled -> creates 2 NORTH events cleanly
  await page.getByLabel("Skip conflicting classrooms and create only eligible targets").check();
  await confirmBtn.click({ trial: true }); // Wait for the updated preview to enable confirmation.
  assert.equal(await confirmBtn.isDisabled(), false);
  await confirmBtn.click();
  await page.getByText(/Created 2 calendar event\(s\) \(1 skipped\)/).waitFor();
  assert.equal(await page.getByText("Make-Up Saturday #1").count(), 2);

  // 4. Soft-cancel one event and verify Show cancelled events reveals it
  await page.getByRole("button", { name: "Cancel" }).first().click();
  await page.waitForTimeout(200);
  assert.equal(await page.getByText("South City Anniversary").count(), 0);
  await page.getByLabel("Show cancelled events").check();
  await page.getByText("South City Anniversary").waitFor();

  // 5. Sign out and sign in as TEACHER -> Calendar is strictly read-only
  await page.getByRole("button", { name: "Sign out" }).click();
  await page.waitForURL(base + "/login");
  await page.getByRole("button", { name: "Fill TEACHER", exact: true }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  await page.getByRole("navigation").getByRole("link", { name: "Calendar", exact: true }).click();
  await page.waitForURL(base + "/calendar");
  await page.getByText(/Read-only school calendar view \(TEACHER\)/).waitFor();
  assert.equal(await page.getByRole("button", { name: "Preview affected classes" }).count(), 0);
  assert.equal(await page.getByRole("button", { name: "Cancel" }).count(), 0);

  // 6. Responsive viewports: 320px, 360px, 1015x954, 1366x768 with zero horizontal overflow
  for (const [width, height] of [[320, 768], [360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});
