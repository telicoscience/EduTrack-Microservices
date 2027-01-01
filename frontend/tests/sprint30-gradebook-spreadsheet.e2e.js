import assert from "node:assert/strict";
import { env } from "node:process";
import AxeBuilder from "@axe-core/playwright";
import { test } from "./browser.js";

const base = env.EDUTRACK_WEB_URL || "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("Sprint 30 #182: 4-term spreadsheet gradebook, 30 students, identical names, closed term, Escape cancel, paste, 320px/720px/1440px + axe", { skip: !run, timeout: 120000 }, async (t, page) => {
  await page.setViewportSize({ width: 1440, height: 960 });
  page.setDefaultTimeout(8000);

  const cors = {
    "Access-Control-Allow-Origin": base,
    "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Authorization,Content-Type,Idempotency-Key",
  };

  // Synthetic 30-student roster with two identical names ("Ana Silva")
  const students = Array.from({ length: 30 }, (_, idx) => ({
    id: 501 + idx,
    name: idx < 2 ? "Ana Silva" : `Estudante Sintético ${String(idx + 1).padStart(2, "0")}`,
    registration: `2026-${String(idx + 1).padStart(3, "0")}`,
  }));

  const serverGradesByPeriod = {
    31: students.map((s, idx) => ({
      id: 1000 + idx,
      studentId: s.id,
      activityId: 100,
      activityType: "EXAM",
      activityWeight: 1,
      score: idx === 0 ? 8.0 : idx === 1 ? 6.0 : 7.0,
      excused: false,
      status: "PUBLISHED",
      version: 1,
    })),
    32: [
      {
        id: 2001,
        studentId: 501,
        activityId: 200,
        activityType: "EXAM",
        activityWeight: 1,
        score: 7.0,
        excused: false,
        status: "DRAFT",
        version: 1,
      },
      {
        id: 2003,
        studentId: 503,
        activityId: 200,
        activityType: "EXAM",
        activityWeight: 1,
        score: null,
        excused: true,
        status: "PUBLISHED",
        version: 1,
      },
    ],
    33: [],
  };

  const writtenStudentIds = [];

  await page.addInitScript(() => {
    localStorage.setItem("edutrack_access_token", "tok-tea-182");
    localStorage.setItem(
      "edutrack_auth_user",
      JSON.stringify({ id: "20", email: "teacher@edutrack.local", fullName: "Prof. Helena", role: "TEACHER", linkedEntityId: 1 })
    );
  });

  await page.route("http://localhost:8081/**", async (route) => {
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    await route.fulfill({ status: 200, headers: cors, json: students });
  });

  await page.route("http://localhost:8082/**", async (route) => {
    const url = route.request().url();
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    if (url.endsWith("/teachers/me/assignments")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [
          { id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" },
          { id: 102, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 32, status: "ACTIVE" },
          { id: 103, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 33, status: "ACTIVE" },
          // Period 34 intentionally NOT assigned to this teacher -> must stay locked
        ],
      });
    }
    if (url.endsWith("/classrooms")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 11, schoolCode: "HORIZONTE", grade: "8º Ano", name: "B", shift: "Manhã", schoolYear: 2026 }],
      });
    }
    if (url.endsWith("/subjects")) {
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 21, code: "MAT-8", name: "Matemática", active: true }] });
    }
    if (url.endsWith("/academic-periods")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [
          { id: 31, code: "2026-B1", name: "1º Bimestre", schoolYear: 2026, startDate: "2026-02-01", status: "CLOSED" },
          { id: 32, code: "2026-B2", name: "2º Bimestre", schoolYear: 2026, startDate: "2026-04-15", status: "ACTIVE" },
          { id: 33, code: "2026-B3", name: "3º Bimestre", schoolYear: 2026, startDate: "2026-08-01", status: "ACTIVE" },
          { id: 34, code: "2026-B4", name: "4º Bimestre", schoolYear: 2026, startDate: "2026-10-01", status: "PLANNED" },
        ],
      });
    }
    if (url.includes("/classrooms/11/enrollments")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: students.map((s, i) => ({ id: i + 1, studentId: s.id, status: "ACTIVE" })),
      });
    }
    await route.fulfill({ status: 200, headers: cors, json: [] });
  });

  await page.route("http://localhost:8083/**", async (route) => {
    const url = route.request().url();
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    if (url.includes("academicPeriodId=31")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 100, title: "Prova 1º Bim", type: "EXAM", status: "PUBLISHED", maxScore: 10, weight: 1, dueDate: "2026-03-20" }],
      });
    }
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 200, title: "Prova 2º Bim", type: "EXAM", status: "PUBLISHED", maxScore: 10, weight: 1, dueDate: "2026-05-20" }],
    });
  });

  await page.route("http://localhost:8084/**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    if (url.includes("/analytics/overview")) {
      return route.fulfill({ status: 200, headers: cors, json: { passingThreshold: 6, gradedCount: 2, missingCount: 28, zeroCount: 0 } });
    }
    if (req.method() === "POST" && url.endsWith("/grades/batch")) {
      const { items } = req.postDataJSON();
      const saved = items.map((it) => {
        writtenStudentIds.push(it.studentId);
        const existingIdx = serverGradesByPeriod[32].findIndex((g) => g.studentId === it.studentId && g.activityId === it.activityId);
        const record = {
          id: existingIdx >= 0 ? serverGradesByPeriod[32][existingIdx].id : 2500 + it.studentId,
          studentId: it.studentId,
          activityId: it.activityId,
          activityType: "EXAM",
          activityWeight: 1,
          score: it.score,
          excused: Boolean(it.excused),
          status: it.status || "DRAFT",
          version: existingIdx >= 0 ? serverGradesByPeriod[32][existingIdx].version + 1 : 1,
        };
        if (existingIdx >= 0) serverGradesByPeriod[32][existingIdx] = record;
        else serverGradesByPeriod[32].push(record);
        return record;
      });
      return route.fulfill({ status: 200, headers: cors, json: { totalCount: items.length, savedCount: saved.length, failedCount: 0, saved, failed: [] } });
    }
    if (url.includes("academicPeriodId=31")) return route.fulfill({ status: 200, headers: cors, json: serverGradesByPeriod[31] });
    if (url.includes("academicPeriodId=32")) return route.fulfill({ status: 200, headers: cors, json: serverGradesByPeriod[32] });
    return route.fulfill({ status: 200, headers: cors, json: [] });
  });

  // Open 2º Bimestre (assignment 102)
  await page.goto(`${base}/workspace/102?module=grades`);
  await page.locator(".grade-sheet-table").waitFor();

  // Verify exact column headers for 4-term year
  const headers = await page.locator(".grade-sheet-table thead th").allInnerTexts();
  assert.equal(headers.length, 8);
  assert.match(headers[0], /Estudante/i);
  assert.match(headers[1], /1º bim\./i);
  assert.match(headers[2], /2º bim\./i);
  assert.match(headers[3], /3º bim\./i);
  assert.match(headers[4], /4º bim\./i);
  assert.match(headers[5], /Média anual/i);
  assert.match(headers[6], /Recuperação/i);
  assert.match(headers[7], /Média final/i);

  // Verify 30 rows rendered + identical names disambiguated by registration
  assert.equal(await page.locator(".grade-sheet-table tbody tr").count(), 30);
  await page.getByText(/Matr\. 2026-001 · homônimo/).waitFor();
  await page.getByText(/Matr\. 2026-002 · homônimo/).waitFor();

  // Verify closed 1º bim. and unassigned 4º bim. are read-only, while 2º bim. is editable before hover
  assert.ok(await page.locator(".grade-sheet-table tbody tr").first().locator(".sheet-cell-readonly").count() >= 5);
  assert.ok(await page.locator(".grade-sheet-table tbody tr").first().locator("button.sheet-cell-editable").count() === 2);

  // Clicking 2º bim. cell for first Ana Silva focuses #score-501 directly
  await page.getByRole("button", { name: /Abrir avaliações de Ana Silva \(2026-001\) em 2º bim\./ }).click();
  assert.equal(await page.evaluate(() => document.activeElement?.id), "score-501");

  // Type 9,5 then press Escape -> cancels edit back to 7
  await page.locator("#score-501").fill("9,5");
  await page.keyboard.press("Escape");
  assert.equal(await page.locator("#score-501").inputValue(), "7");

  // Keyboard-only entry: edit #score-501 -> 8,5, press Enter -> #score-502 -> 0
  await page.locator("#score-501").fill("8,5");
  await page.keyboard.press("Enter");
  assert.equal(await page.evaluate(() => document.activeElement?.id), "score-502");
  await page.locator("#score-502").fill("0");

  await page.getByRole("button", { name: /Salvar rascunho \(2\)/ }).click();
  await page.getByText(/2 nota\(s\) salva\(s\)/).waitFor();

  // Reload and verify only students 501 and 502 changed (plus excused 503 stayed untouched)
  assert.deepEqual(writtenStudentIds.sort((a, b) => a - b), [501, 502]);
  await page.reload();
  await page.locator("#score-501").waitFor();
  assert.equal(await page.locator("#score-501").inputValue(), "8,5");
  assert.equal(await page.locator("#score-502").inputValue(), "0");

  // Invalid paste validation
  await page.getByText("Colar notas em lote por matrícula (CSV / planilha)").click();
  await page.locator("textarea").fill("2026-004;15\n9999-999;8,0");
  await page.getByRole("button", { name: "Visualizar prévia da colagem" }).click();
  await page.getByText(/Matrículas não encontradas: 1 · Notas inválidas: 1/).waitFor();

  // Switch to closed 1º bimestre (assignment 101) -> verify read-only protection
  await page.locator("#workspace-class-switcher").selectOption("101");
  await page.getByText(/Período encerrado \(somente leitura\)/).waitFor();
  assert.equal(await page.locator("#score-501").isDisabled(), true);

  if (env.SPRINT30_CAPTURE) {
    await page.locator("#workspace-class-switcher").selectOption("102");
    await page.locator(".grade-sheet-table").waitFor();
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: `${env.SPRINT30_CAPTURE}/sprint30-gradebook-spreadsheet.png`, fullPage: true });
  }

  // Responsive + axe-core WCAG 2.2 AA check across 320px, 720px (200% reflow), 1440px
  for (const [width, height] of [[320, 800], [720, 480], [1440, 960]]) {
    await page.setViewportSize({ width, height });
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `Overflow at ${width}px`);
    const axe = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"])
      .analyze();
    const blocking = axe.violations.filter((v) => ["critical", "serious"].includes(v.impact));
    assert.deepEqual(blocking, [], `Axe violations at ${width}px: ${JSON.stringify(blocking)}`);
  }
});
