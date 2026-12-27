import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Sprint 21 (#18): Reusable Teaching Plans, Searchable BNCC Picker and Strictly-Draft Plan Application.
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("sprint 21 BNCC skill search, reusable teaching plan creation and draft-only application", { skip: !run, timeout: 120000 }, async (t) => {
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

  const plans = [];
  let nextPlanId = 901;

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
    if (url.includes("/bncc-skills")) {
      const skills = [
        { id: 1, code: "EF08MA07", knowledgeArea: "Mathematics", subjectCode: "MAT", gradeLevel: "8th Grade", description: "Associate linear equation with line in Cartesian plane.", active: true },
        { id: 2, code: "EF08MA08", knowledgeArea: "Mathematics", subjectCode: "MAT", gradeLevel: "8th Grade", description: "Solve systems of two first-degree equations.", active: true },
      ];
      const q = new URL(url).searchParams.get("query")?.toLowerCase() || "";
      return route.fulfill({
        status: 200,
        headers: cors,
        json: skills.filter((s) => !q || s.code.toLowerCase().includes(q) || s.description.toLowerCase().includes(q)),
      });
    }
    if (req.method() === "GET" && url.includes("/teaching-plans")) {
      return route.fulfill({ status: 200, headers: cors, json: plans });
    }
    if (req.method() === "POST" && url.endsWith("/teaching-plans")) {
      const body = req.postDataJSON();
      const created = { id: nextPlanId++, ...body, active: true };
      plans.push(created);
      return route.fulfill({ status: 201, headers: cors, json: created });
    }
    if (req.method() === "POST" && url.endsWith("/apply/preview")) {
      const body = req.postDataJSON();
      return route.fulfill({
        status: 200,
        headers: cors,
        json: {
          planId: 901,
          planTitle: "Cartesian Linear Equations",
          createsDraftOnly: true,
          recordsTaughtLesson: false,
          canApply: true,
          eligibleTargets: body.targets.map((t) => ({ ...t, assignmentLabel: "NORTH · 8th Grade A — Mathematics" })),
          conflicts: [],
        },
      });
    }
    if (req.method() === "POST" && url.endsWith("/apply")) {
      return route.fulfill({
        status: 201,
        headers: cors,
        json: {
          createdCount: 1,
          skippedCount: 0,
          createsDraftOnly: true,
          recordsTaughtLesson: false,
          createdDraftEntries: [{ id: 601, status: "DRAFT" }],
          skippedConflicts: [],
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

  await page.goto(base + "/workspace/101?module=plans");
  await page.getByRole("heading", { name: /Reusable Teaching Plans & BNCC/ }).waitFor();

  // Search BNCC, select EF08MA07, create reusable plan
  await page.locator('input[name="bnccSearch"]').fill("EF08MA07");
  await page.getByLabel(/EF08MA07/).check();
  await page.locator('input[name="planTitle"]').fill("Cartesian Linear Equations");
  await page.locator('textarea[name="planOutline"]').fill("Slope-intercept form and graphing exercises.");
  await page.getByRole("button", { name: "Save Reusable Plan" }).click();
  await page.getByText(/Saved reusable teaching plan "Cartesian Linear Equations"/).waitFor();

  // Apply plan as DRAFT only
  await page.getByRole("button", { name: "Apply as Draft" }).click();
  await page.locator('input[name="applyPlanDate"]').fill("2026-04-15");
  await page.getByRole("button", { name: "Preview plan application" }).click();
  await page.getByText("DRAFT only").waitFor();
  await page.getByRole("button", { name: "Confirm & Create 1 Draft(s)" }).click();
  await page.getByText(/as DRAFT lesson journal entries \(not marked taught\)/).waitFor();

  for (const [width, height] of [[320, 768], [360, 768], [1015, 954], [1366, 768]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});
