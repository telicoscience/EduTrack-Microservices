import assert from "node:assert/strict";
import { mkdir } from "node:fs/promises";
import { env } from "node:process";
import AxeBuilder from "@axe-core/playwright";
import { test } from "./browser.js";

const base = env.EDUTRACK_WEB_URL || "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

const FOUR_PERIODS = [
  { id: 1, code: "2026-B1", name: "1º Bimestre", schoolYear: 2026, sequence: 1, status: "CLOSED", schoolCode: "HORIZONTE" },
  { id: 2, code: "2026-B2", name: "2º Bimestre", schoolYear: 2026, sequence: 2, status: "CLOSED", schoolCode: "HORIZONTE" },
  { id: 3, code: "2026-B3", name: "3º Bimestre", schoolYear: 2026, sequence: 3, status: "CLOSED", schoolCode: "HORIZONTE" },
  { id: 4, code: "2026-B4", name: "4º Bimestre", schoolYear: 2026, sequence: 4, status: "CLOSED", schoolCode: "HORIZONTE" },
];

const CLASSROOMS = [
  { id: 5, name: "B", grade: "8º Ano", shift: "Manhã", schoolYear: 2026, schoolCode: "HORIZONTE", schoolName: "E.M. Horizonte Azul" },
];

const CORE_SUBJECTS = [
  { id: 10, name: "Matemática" },
  { id: 11, name: "Ciências" },
  { id: 12, name: "Língua Portuguesa" },
];

function extractReportTableSnapshot(page) {
  return page.evaluate(() => {
    const headers = Array.from(document.querySelectorAll(".report-doc-table thead th")).map((th) =>
      th.textContent.trim()
    );
    const rows = Array.from(document.querySelectorAll(".report-doc-table tbody tr")).map((tr) => {
      const subject = tr.querySelector("th span")?.textContent?.trim() || tr.querySelector("th")?.textContent?.trim();
      const cells = Array.from(tr.querySelectorAll("td")).map((td) => td.textContent.replace(/\s+/g, " ").trim());
      return { subject, cells };
    });
    return {
      studentName: document.querySelector(".report-doc-student-name")?.textContent?.trim(),
      disclaimer: document.querySelector(".report-doc-disclaimer")?.textContent?.trim(),
      headers,
      rows,
    };
  });
}

test("Sprint 30 #184: unified on-screen, print preview & Chromium A4 PDF report card for guardian switching dependents (with/without recovery), multipage manager printout, 320px/720px/1440px + axe", { skip: !run, timeout: 120000 }, async (t, page) => {
  await page.setViewportSize({ width: 1440, height: 960 });
  page.setDefaultTimeout(8000);

  const cors = {
    "Access-Control-Allow-Origin": base,
    "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Authorization,Content-Type",
  };

  let lucasRevoked = false;

  // Dependent 101: Helena Ribeiro (WITH recovery in Matemática, plus a DRAFT subject that must never leak)
  const helenaReport = {
    studentId: 101,
    studentName: "Helena Ribeiro",
    studentRegistration: "2026-0101",
    publishedOnly: true,
    publishedAt: "2026-12-10T15:00:00Z",
    subjects: [
      {
        classroomId: 5, subjectId: 10, academicPeriodId: 1, finalAverage: 5.5, regularAverage: 5.5,
        publicationStatus: "PUBLISHED", academicResult: "BELOW_PASSING",
        policy: { code: "PADRAO", policyVersion: 1, passingScore: 6, averageStrategy: "WEIGHTED_AVERAGE", recoveryStrategy: "REPLACE_IF_HIGHER" },
        grades: [{ id: 1, studentId: 101, activityTitle: "Prova 1", activityWeight: 2, activityMaxScore: 10, score: 5.5, status: "PUBLISHED" }],
      },
      {
        classroomId: 5, subjectId: 10, academicPeriodId: 2, finalAverage: 5.0, regularAverage: 5.0,
        publicationStatus: "PUBLISHED", academicResult: "BELOW_PASSING",
        policy: { code: "PADRAO", policyVersion: 1, passingScore: 6, averageStrategy: "WEIGHTED_AVERAGE", recoveryStrategy: "REPLACE_IF_HIGHER" },
        grades: [{ id: 2, studentId: 101, activityTitle: "Prova 2", activityWeight: 2, activityMaxScore: 10, score: 5.0, status: "PUBLISHED" }],
      },
      {
        classroomId: 5, subjectId: 10, academicPeriodId: 3, finalAverage: 6.0, regularAverage: 6.0,
        publicationStatus: "PUBLISHED", academicResult: "APPROVED",
        policy: { code: "PADRAO", policyVersion: 1, passingScore: 6, averageStrategy: "WEIGHTED_AVERAGE", recoveryStrategy: "REPLACE_IF_HIGHER" },
        grades: [{ id: 3, studentId: 101, activityTitle: "Prova 3", activityWeight: 2, activityMaxScore: 10, score: 6.0, status: "PUBLISHED" }],
      },
      {
        classroomId: 5, subjectId: 10, academicPeriodId: 4, finalAverage: 5.5, regularAverage: 5.5,
        publicationStatus: "PUBLISHED", academicResult: "BELOW_PASSING",
        policy: { code: "PADRAO", policyVersion: 1, passingScore: 6, averageStrategy: "WEIGHTED_AVERAGE", recoveryStrategy: "REPLACE_IF_HIGHER" },
        grades: [
          { id: 4, studentId: 101, activityTitle: "Prova 4", activityWeight: 2, activityMaxScore: 10, score: 5.5, status: "PUBLISHED" },
          { id: 99, studentId: 101, activityTitle: "Rascunho Secreto", activityWeight: 1, activityMaxScore: 10, score: 1.0, status: "DRAFT" },
        ],
      },
      {
        classroomId: 5, subjectId: 11, academicPeriodId: 1, finalAverage: 8.5, regularAverage: 8.5,
        publicationStatus: "PUBLISHED", academicResult: "APPROVED",
        policy: { code: "PADRAO", policyVersion: 1, passingScore: 6, averageStrategy: "ARITHMETIC_AVERAGE" },
        grades: [{ id: 5, studentId: 101, activityTitle: "Lab", activityWeight: 1, activityMaxScore: 10, score: 8.5, status: "PUBLISHED" }],
      },
      {
        classroomId: 5, subjectId: 12, academicPeriodId: 1, finalAverage: 4.0, regularAverage: 4.0,
        publicationStatus: "DRAFT", academicResult: "PENDING",
        grades: [{ id: 100, studentId: 101, activityTitle: "Redação Rascunho", score: 4.0, status: "DRAFT" }],
      },
    ],
    annualResults: [
      { subjectId: 10, annualAverage: 5.5, recoveryScore: 7.5, finalAverage: 6.5, academicResult: "APPROVED_AFTER_RECOVERY", attendancePercentage: 92.5 },
    ],
  };

  // Dependent 102: Lucas Ribeiro (WITHOUT recovery — clean direct approval)
  const lucasReport = {
    studentId: 102,
    studentName: "Lucas Ribeiro",
    studentRegistration: "2026-0102",
    publishedOnly: true,
    publishedAt: "2026-12-10T15:00:00Z",
    subjects: [
      { classroomId: 5, subjectId: 10, academicPeriodId: 1, finalAverage: 8.0, regularAverage: 8.0, publicationStatus: "PUBLISHED", grades: [{ id: 21, studentId: 102, score: 8.0, status: "PUBLISHED" }] },
      { classroomId: 5, subjectId: 10, academicPeriodId: 2, finalAverage: 8.5, regularAverage: 8.5, publicationStatus: "PUBLISHED", grades: [{ id: 22, studentId: 102, score: 8.5, status: "PUBLISHED" }] },
      { classroomId: 5, subjectId: 10, academicPeriodId: 3, finalAverage: 9.0, regularAverage: 9.0, publicationStatus: "PUBLISHED", grades: [{ id: 23, studentId: 102, score: 9.0, status: "PUBLISHED" }] },
      { classroomId: 5, subjectId: 10, academicPeriodId: 4, finalAverage: 8.5, regularAverage: 8.5, publicationStatus: "PUBLISHED", grades: [{ id: 24, studentId: 102, score: 8.5, status: "PUBLISHED" }] },
    ],
    annualResults: [
      { subjectId: 10, annualAverage: 8.5, recoveryScore: null, finalAverage: 8.5, academicResult: "APPROVED", attendancePercentage: 98.0 },
    ],
  };

  // Multipage 18-subject fixture for Manager /gradebook PDF pagination check
  const manySubjects = Array.from({ length: 18 }, (_, i) => ({
    id: 200 + i,
    name: `Componente Curricular ${String(i + 1).padStart(2, "0")} — Trilha Interdisciplinar`,
  }));
  const multipageReport = {
    studentId: 300,
    studentName: "Beatriz Vasconcelos da Silva Oliveira",
    studentRegistration: "2026-0300",
    publishedOnly: true,
    publishedAt: "2026-12-12T10:00:00Z",
    subjects: manySubjects.map((s, i) => ({
      classroomId: 5,
      subjectId: s.id,
      academicPeriodId: 1,
      finalAverage: 7 + (i % 3),
      regularAverage: 7 + (i % 3),
      publicationStatus: "PUBLISHED",
      policy: { code: "PADRAO", policyVersion: 1, passingScore: 6, averageStrategy: "ARITHMETIC_AVERAGE" },
      grades: [{ id: 500 + i, studentId: 300, activityTitle: "Avaliação 1", activityWeight: 1, score: 7 + (i % 3), status: "PUBLISHED" }],
    })),
    annualResults: manySubjects.map((s, i) => ({
      subjectId: s.id,
      annualAverage: 7 + (i % 3),
      recoveryScore: null,
      finalAverage: 7 + (i % 3),
      academicResult: "APPROVED",
      attendancePercentage: 95,
    })),
  };

  await page.addInitScript(() => {
    if (!localStorage.getItem("edutrack_access_token")) {
      localStorage.setItem("edutrack_access_token", "synthetic-guardian-jwt");
      localStorage.setItem(
        "edutrack_auth_user",
        JSON.stringify({ id: 55, role: "GUARDIAN", email: "guardian@example.invalid", fullName: "Carlos Ribeiro" })
      );
    }
  });

  await page.route("**/*", (route) => {
    const req = route.request();
    const url = req.url();
    if (!["fetch", "xhr"].includes(req.resourceType())) return route.continue();
    if (req.method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });

    if (url.includes("/guardians/me/students")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [
          { studentId: 101, studentName: "Helena Ribeiro", studentRegistration: "2026-0101", status: "ACTIVE" },
          { studentId: 102, studentName: "Lucas Ribeiro", studentRegistration: "2026-0102", status: lucasRevoked ? "REVOKED" : "ACTIVE" },
        ],
      });
    }
    if (url.includes("/report-cards/student/101")) {
      return route.fulfill({ status: 200, headers: cors, json: helenaReport });
    }
    if (url.includes("/report-cards/student/102")) {
      return route.fulfill({ status: 200, headers: cors, json: lucasReport });
    }
    if (url.includes("/report-cards/student/300")) {
      return route.fulfill({ status: 200, headers: cors, json: multipageReport });
    }
    if (url.includes("/attendance/students/101/summary")) {
      return route.fulfill({ status: 200, headers: cors, json: { overallAttendancePercentage: 94.0, subjects: [{ subjectId: 11, attendancePercentage: 96.0 }] } });
    }
    if (url.includes("/attendance/students/102/summary")) {
      return route.fulfill({ status: 200, headers: cors, json: { overallAttendancePercentage: 98.0, subjects: [{ subjectId: 10, attendancePercentage: 98.0 }] } });
    }
    if (url.includes("/subjects")) {
      return route.fulfill({ status: 200, headers: cors, json: [...CORE_SUBJECTS, ...manySubjects] });
    }
    if (url.includes("/academic-periods")) {
      return route.fulfill({ status: 200, headers: cors, json: FOUR_PERIODS });
    }
    if (url.includes("/classrooms")) {
      return route.fulfill({ status: 200, headers: cors, json: CLASSROOMS });
    }
    if (url.includes("/students") && !url.includes("/me")) {
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 300, name: "Beatriz Vasconcelos da Silva Oliveira", registration: "2026-0300" }] });
    }
    if (url.includes("/activities")) {
      return route.fulfill({ status: 200, headers: cors, json: [] });
    }
    if (url.includes("/history")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 1, activityId: 10, previousScore: 5, newScore: 7, previousStatus: "DRAFT", newStatus: "PUBLISHED", changeReason: "Revisão interna", changedAt: "2026-12-01T12:00:00Z" }],
      });
    }
    return route.fulfill({ status: 200, headers: cors, json: [] });
  });

  // 1. Guardian opens Helena Ribeiro (WITH recovery)
  await page.goto(`${base}/`);
  await page.getByRole("link", { name: /Helena Ribeiro/ }).click();
  await page.locator(".school-report-document").waitFor();

  const screenSnapshot = await extractReportTableSnapshot(page);
  assert.equal(screenSnapshot.studentName, "Helena Ribeiro");
  assert.deepEqual(screenSnapshot.headers, [
    "Disciplina", "1º bim.", "2º bim.", "3º bim.", "4º bim.",
    "Média anual", "Recuperação", "Média final", "Frequência", "Situação",
  ]);
  // Alphabetical order & zero DRAFT leakage ("Língua Portuguesa" draft-only subject MUST NOT appear)
  assert.deepEqual(screenSnapshot.rows.map((r) => r.subject), ["Ciências", "Matemática"]);
  assert.equal(await page.getByText("Língua Portuguesa").count(), 0);
  assert.equal(await page.getByText("Rascunho Secreto").count(), 0);
  assert.match(screenSnapshot.disclaimer, /Não substitui o boletim ou histórico escolar oficial/i);

  // Verify Matemática recovery row exact values
  const mathRow = screenSnapshot.rows[1];
  assert.deepEqual(mathRow.cells, ["5,5", "5,0", "6,0", "5,5", "5,5", "7,5", "6,5", "92,5%", "✓ Aprovado (após rec.)"]);

  if (env.SPRINT30_CAPTURE) {
    await mkdir(env.SPRINT30_CAPTURE, { recursive: true });
    await page.screenshot({ path: `${env.SPRINT30_CAPTURE}/sprint30-report-card.png`, fullPage: true });
  }

  // 2. Toggle Print Preview (A4) -> verify exact same data, column order & disclaimer
  await page.getByRole("button", { name: "Prévia de impressão (A4)" }).click();
  await page.locator(".school-report-document.report-doc-print-preview").waitFor();
  const previewSnapshot = await extractReportTableSnapshot(page);
  assert.deepEqual(previewSnapshot, screenSnapshot);

  if (env.SPRINT30_CAPTURE) {
    await page.screenshot({ path: `${env.SPRINT30_CAPTURE}/sprint30-report-card-print-preview.png`, fullPage: true });
  }

  // 3. Emulate print media & generate Chromium A4 PDF -> verify nav/buttons hidden and valid PDF bytes
  await page.emulateMedia({ media: "print" });
  const printChecks = await page.evaluate(() => ({
    navDisplay: getComputedStyle(document.querySelector("nav")).display,
    toolbarDisplay: getComputedStyle(document.querySelector(".report-doc-toolbar")).display,
    theadDisplay: getComputedStyle(document.querySelector(".report-doc-table thead")).display,
    docVisible: getComputedStyle(document.querySelector(".school-report-document")).display !== "none",
  }));
  assert.equal(printChecks.navDisplay, "none");
  assert.equal(printChecks.toolbarDisplay, "none");
  assert.equal(printChecks.theadDisplay, "table-header-group");
  assert.equal(printChecks.docVisible, true);

  const helenaPdf = await page.pdf({ format: "A4", printBackground: true });
  assert.ok(helenaPdf.subarray(0, 5).toString("ascii") === "%PDF-", "Expected valid Chromium A4 PDF");
  assert.ok(helenaPdf.length > 5000);
  await page.emulateMedia({ media: "screen" });

  // 4. Secondary action: drill down into Matemática -> "Como minha média foi calculada?"
  await page.getByRole("link", { name: /Matemática/ }).click();
  await page.getByText("Como minha média foi calculada?").click();
  await page.getByText(/Apenas notas publicadas pelo docente/i).waitFor();
  await page.getByRole("link", { name: /Voltar ao boletim/ }).click();
  await page.locator(".school-report-document").waitFor();

  // 5. Switch to Dependent 102: Lucas Ribeiro (WITHOUT recovery) -> zero Helena data remains
  await page.getByRole("link", { name: "← Meus Dependentes" }).click();
  await page.getByRole("link", { name: /Lucas Ribeiro/ }).click();
  await page.locator(".report-doc-student-name", { hasText: "Lucas Ribeiro" }).waitFor();
  const lucasSnap = await extractReportTableSnapshot(page);
  assert.equal(lucasSnap.studentName, "Lucas Ribeiro");
  assert.deepEqual(lucasSnap.rows.map((r) => r.subject), ["Matemática"]);
  assert.deepEqual(lucasSnap.rows[0].cells, ["8,0", "8,5", "9,0", "8,5", "8,5", "—", "8,5", "98%", "✓ Aprovado"]);
  assert.equal(await page.getByText("Helena Ribeiro").count(), 0);

  // 6. Revoke Lucas link -> returning to list and attempting /?student=102 blocks access
  lucasRevoked = true;
  await page.getByRole("link", { name: "← Meus Dependentes" }).click();
  await page.goto(`${base}/?student=102`);
  await page.getByText(/não está disponível ou o vínculo foi revogado/i).waitFor();
  assert.equal(await page.locator(".school-report-document").count(), 0);

  // 7. Accessibility + responsive checks (1440px, 720px, 320px) on Helena's report card
  await page.goto(`${base}/?student=101`);
  await page.locator(".school-report-document").waitFor();
  for (const vp of [
    { width: 1440, height: 960, label: "1440px" },
    { width: 720, height: 480, label: "720px" },
    { width: 320, height: 700, label: "320px" },
  ]) {
    await page.setViewportSize({ width: vp.width, height: vp.height });
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth - innerWidth);
    assert.equal(overflow, 0, `Unexpected horizontal page overflow at ${vp.label}`);
    const axe = await new AxeBuilder({ page }).analyze();
    const serious = axe.violations.filter((v) => ["serious", "critical"].includes(v.impact));
    assert.deepEqual(serious, [], `Axe violations at ${vp.label}: ${JSON.stringify(serious)}`);
  }

  // 8. Multipage Manager /gradebook printout (18 subjects -> >= 2 PDF pages, operational form & audit hidden in print)
  await page.setViewportSize({ width: 1440, height: 960 });
  await page.evaluate(() => {
    localStorage.setItem("edutrack_access_token", "synthetic-manager-jwt");
    localStorage.setItem(
      "edutrack_auth_user",
      JSON.stringify({ id: 1, role: "MANAGER", email: "manager@example.invalid", fullName: "Direção" })
    );
  });
  await page.goto(`${base}/gradebook`);
  await page.locator(".report-doc-student-name", { hasText: "Beatriz Vasconcelos" }).waitFor();
  assert.equal(await page.locator(".report-doc-table tbody tr").count(), 18);

  await page.emulateMedia({ media: "print" });
  const mgrPrint = await page.evaluate(() => ({
    formDisplay: getComputedStyle(document.querySelector("form")).display,
    auditVisible: Array.from(document.querySelectorAll("h2")).some(
      (h) => h.textContent.includes("Audit") && getComputedStyle(h.closest(".no-print")).display !== "none"
    ),
    managerPaddingLeft: getComputedStyle(document.querySelector(".orbit.manager")).paddingLeft,
  }));
  assert.equal(mgrPrint.formDisplay, "none");
  assert.equal(mgrPrint.auditVisible, false);
  assert.equal(mgrPrint.managerPaddingLeft, "0px");

  const multiPdf = await page.pdf({ format: "A4", printBackground: true });
  const pageCount = (multiPdf.toString("latin1").match(/\/Type\s*\/Page\b/g) || []).length;
  assert.ok(pageCount >= 2, `Expected multipage A4 PDF (>=2 pages) for 18 subjects, got ${pageCount}`);
  await page.emulateMedia({ media: "screen" });
});
