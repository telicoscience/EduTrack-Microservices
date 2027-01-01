import {accessibility} from "./accessibility.js";
import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "./browser.js";

// Boletim+ IHC Hardening E2E: validates real React UI against mocked microservices in Chromium.
const base = env.EDUTRACK_WEB_URL || "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("Boletim+ IHC P0/P1 hardening: shared device, GOV.UK errors, 207 batch, UNRECORDED attendance, synced date, read-only supervision, formula", { skip: !run, timeout: 120000 }, async (t,page) => {
  await page.setViewportSize({width:1440,height:960});
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));

  const cors = {
    "Access-Control-Allow-Origin": base,
    "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Authorization,Content-Type,Idempotency-Key",
  };

  let attendanceWriteCount = 0;
  let partialBatchTriggered = false;
  const serverGrades = new Map();
  let nextGradeId = 900;
  let currentRole = "TEACHER";

  await page.route("http://localhost:8085/auth/login", async (route) => {
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: cors });
      return;
    }
    const body = route.request().postDataJSON();
    if (body.email.startsWith("manager")) {
      currentRole = "MANAGER";
      await route.fulfill({
        status: 200,
        headers: cors,
        json: { accessToken: "tok-mgr", user: { id: "10", email: body.email, fullName: "Diretora Marina", role: "MANAGER" } },
      });
      return;
    }
    if (body.email.startsWith("guardian")) {
      await route.fulfill({headers:cors,json:{accessToken:"tok-family",user:{id:40,role:"GUARDIAN",email:body.email,linkedEntityId:50}}});
      return;
    }
    if (body.email.startsWith("student")) {
      currentRole = "STUDENT";
      await route.fulfill({
        status: 200,
        headers: cors,
        json: { accessToken: "tok-stu", user: { id: "30", email: body.email, fullName: "Ana Silva", role: "STUDENT", linkedEntityId: 501 } },
      });
      return;
    }
    currentRole = "TEACHER";
    await route.fulfill({
      status: 200,
      headers: cors,
      json: { accessToken: "tok-tea", user: { id: "20", email: body.email, fullName: "Prof. Helena", role: "TEACHER", linkedEntityId: 1 } },
    });
  });

  await page.route("http://localhost:8081/**", async (route) => {
    const url = route.request().url();
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: cors });
      return;
    }
    if(url.endsWith("/guardians/me/students")){
      await route.fulfill({headers:cors,json:[{studentId:501,studentName:"Ana Silva",status:"ACTIVE"}]});
      return;
    }
    if (url.endsWith("/students/me")) {
      await route.fulfill({ status: 200, headers: cors, json: { id: 501, name: "Ana Silva", registration: "2026-001" } });
      return;
    }
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [
        { id: 501, name: "Ana Silva", registration: "2026-001" },
        { id: 502, name: "Bruno Costa", registration: "2026-002" },
        { id: 503, name: "Carla Dias", registration: "2026-003" },
      ],
    });
  });

  await page.route("http://localhost:8082/**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: cors });
      return;
    }
    if(url.endsWith("/diary-closures/assignments/101")){
      await route.fulfill({headers:cors,json:{status:"OPEN",readyToSubmit:true,checklist:[],warningCount:0,attendancePeriodsRecorded:2,attendanceSessionsCount:1,enrolledStudentsCount:3,recordedJournalCount:1,draftJournalCount:0}});
      return;
    }
    if (url.endsWith("/teachers/me/assignments") || url.includes("/teaching-assignments")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" }],
      });
      return;
    }
    if (url.endsWith("/teachers")) {
      await route.fulfill({ status: 200, headers: cors, json: [{ id: 1, name: "Prof. Helena", active: true }] });
      return;
    }
    if (url.endsWith("/classrooms")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 11, schoolCode: "HORIZONTE", grade: "8º Ano", name: "B", shift: "Manhã", schoolYear: 2026 }],
      });
      return;
    }
    if (url.endsWith("/subjects")) {
      await route.fulfill({ status: 200, headers: cors, json: [{ id: 21, code: "MAT-8", name: "Matemática", active: true }] });
      return;
    }
    if (url.endsWith("/academic-periods")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 31, code: "2026-B4", name: "4º Bimestre", schoolYear: 2026, status: "ACTIVE" }],
      });
      return;
    }
    if (url.includes("/classrooms/11/enrollments")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: [
          { id: 1, studentId: 501, status: "ACTIVE" },
          { id: 2, studentId: 502, status: "ACTIVE" },
          { id: 3, studentId: 503, status: "ACTIVE" },
        ],
      });
      return;
    }
    if (url.includes("/calendar-events")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: [{
          id: 77,
          active: true,
          eventDate: "2026-11-03",
          eventType: "INSTRUCTIONAL_DAY",
          title: "Terça com horário de segunda",
          teachingPeriods: 2,
          referenceWeekday: "MONDAY",
          replacesDate: "2026-11-02",
        }],
      });
      return;
    }
    if (url.endsWith("/attendance/assignments/101/grid")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: {
          teachingAssignmentId: 101,
          classroomId: 11,
          classroomLabel: "HORIZONTE · 8º Ano B (Manhã, 2026)",
          schoolCode: "HORIZONTE",
          subjectId: 21,
          subjectLabel: "Matemática (MAT-8)",
          academicPeriodId: 31,
          academicPeriodCode: "2026-B4",
          periodStartDate: "2026-10-01",
          periodEndDate: "2026-12-20",
          minimumAttendancePercentage: 75,
          denominatorUnit: "TEACHING_PERIODS",
          totalRecordedSessions: 0,
          totalRecordedPeriods: 0,
          dates: [],
          students: [],
        },
      });
      return;
    }
    if (req.method() === "PUT" && url.endsWith("/attendance/assignments/101/daily")) {
      attendanceWriteCount++;
      const body = req.postDataJSON();
      await route.fulfill({
        status: 200,
        headers: cors,
        json: {
          id: 1,
          attendanceDate: body.attendanceDate,
          teachingPeriods: body.teachingPeriods,
          presentCount: body.entries.filter((e) => e.status === "PRESENT").length,
          absentCount: body.entries.filter((e) => e.status === "ABSENT").length,
          excusedCount: 0,
          lateCount: 0,
          entries: body.entries,
        },
      });
      return;
    }
    if (url.includes("/lesson-journals/assignments/101")) {
      await route.fulfill({ status: 200, headers: cors, json: [] });
      return;
    }
    if (url.includes("/reports/supervision/overview")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: {
          refreshedAt: new Date().toISOString(),
          requestedByEmail: "manager@edutrack.local",
          readOnly: true,
          totalAssignments: 1,
          assignmentsNeedingAttention: 1,
          items: [{
            assignmentId: 101,
            classroomId: 11,
            schoolCode: "HORIZONTE",
            classroomLabel: "HORIZONTE · 8º Ano B (Manhã, 2026)",
            subjectLabel: "Matemática (MAT-8)",
            teacherName: "Prof. Helena",
            academicPeriodId: 31,
            academicPeriodCode: "2026-B4",
            plannedPeriods: 10,
            recordedPeriods: 8,
            makeupPeriods: 2,
            unrecordedPeriods: 2,
            recordedJournals: 4,
            studentsBelowThreshold: 1,
            diaryStatus: "OPEN",
            attentionReasons: ["2 aula(s) letiva(s) prevista(s) sem chamada registrada"],
          }],
        },
      });
      return;
    }
    await route.fulfill({ status: 200, headers: cors, json: [] });
  });

  await page.route("http://localhost:8083/activities*", async (route) => {
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 701, title: "Prova Bimestral", type: "EXAM", maxScore: 10, weight: 2, dueDate: "2026-11-10", status: "PUBLISHED" }],
    });
  });

  await page.route("http://localhost:8084/**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: cors });
      return;
    }
    if (url.includes("/analytics/overview")) {
      await route.fulfill({ status: 200, headers: cors, json: { passingThreshold: 6 } });
      return;
    }
    if (url.includes("/report-cards/student/501")) {
      await route.fulfill({
        status: 200,
        headers: cors,
        json: {
          studentId: 501,
          studentName: "Ana Silva",
          studentRegistration: "2026-001",
          publishedOnly: true,
          overallAverage: 8.5,
          subjects: [{
            academicPeriodId: 31,
            subjectId: 21,
            classroomId: 11,
            regularAverage: 8.5,
            recoveryScore: null,
            finalAverage: 8.5,
            gradedCount: 1,
            missingCount: 0,
            zeroCount: 0,
            draftCount: 0,
            publicationStatus: "FINAL",
            academicResult: "APPROVED",
            policy: {
              code: "POL-2026",
              name: "Política Escolar 2026",
              policyVersion: 1,
              passingScore: 6,
              averageStrategy: "WEIGHTED_AVERAGE",
              recoveryStrategy: "REPLACE_IF_HIGHER",
            },
            grades: [
              { id: 1, studentId: 501, activityId: 701, activityTitle: "Prova Bimestral", activityType: "EXAM", activityMaxScore: 10, activityWeight: 2, score: 8.5, excused: false, status: "PUBLISHED" },
              { id: 2, studentId: 501, activityId: 702, activityTitle: "Trabalho Extra", activityType: "ASSIGNMENT", activityMaxScore: 10, activityWeight: 1, score: null, excused: true, status: "PUBLISHED" },
            ],
          }],
        },
      });
      return;
    }
    if (req.method() === "POST" && url.endsWith("/grades/batch")) {
      const { items } = req.postDataJSON();
      if (!partialBatchTriggered) {
        partialBatchTriggered = true;
        const saved = items.slice(0, 2).map((item) => {
          const rec = { id: nextGradeId++, studentId: item.studentId, activityId: item.activityId, score: item.score, excused: Boolean(item.excused), status: "DRAFT", version: 0 };
          serverGrades.set(rec.studentId, rec);
          return rec;
        });
        const failed = [{ index: 2, studentId: items[2].studentId, activityId: items[2].activityId, status: 503, error: "Service Unavailable", message: "Instabilidade temporária" }];
        await route.fulfill({
          status: 207,
          headers: cors,
          json: { totalCount: 3, savedCount: 2, failedCount: 1, partialSuccess: true, saved, failed },
        });
        return;
      }
      const saved = items.map((item) => {
        const rec = { id: nextGradeId++, studentId: item.studentId, activityId: item.activityId, score: item.score, excused: Boolean(item.excused), status: "DRAFT", version: 0 };
        serverGrades.set(rec.studentId, rec);
        return rec;
      });
      await route.fulfill({
        status: 200,
        headers: cors,
        json: { totalCount: items.length, savedCount: saved.length, failedCount: 0, partialSuccess: false, saved, failed: [] },
      });
      return;
    }
    if (req.method() === "GET" && url.includes("/grades")) {
      await route.fulfill({ status: 200, headers: cors, json: Array.from(serverGrades.values()) });
      return;
    }
    await route.fulfill({ status: 200, headers: cors, json: [] });
  });

  // 1. Login em modo Computador compartilhado -> 0 chaves em localStorage (navegação SPA sem reload)
  await page.goto(base + "/login");
  const {audit,finish}=accessibility(page);
  await page.locator('#login-email').waitFor();
  await audit("login");
  await page.getByRole("button", { name: "Preencher conta de Professor" }).click();
  await page.locator("#login-shared-device").check();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");

  await page.getByRole("link", { name: /Notas/ }).first().click();
  await page.waitForURL(/\/workspace\/101\?module=grades/);
  await page.getByText("Computador compartilhado ativo").waitFor();

  await page.locator("#score-501").waitFor();
  await audit("grades");
  // 2. Digitar 7,5 / 11 (inválido) / 0 -> Sumário de erros GOV.UK focado + âncora ao campo
  await page.locator("#score-501").fill("7,5");
  await page.locator("#score-502").fill("11");
  await page.locator("#score-503").fill("0");
  assert.equal(await page.evaluate(() => localStorage.length), 0, "Shared device mode must write 0 keys to localStorage");

  await page.getByRole("button", { name: /Salvar rascunho \(3\)/ }).click();
  await page.locator("#grade-error-summary-title").waitFor();
  await page.getByRole("link", { name: /Bruno Costa/ }).click();
  assert.equal(await page.evaluate(() => document.activeElement?.id), "score-502");

  // 3. Corrigir para 8,0 e enviar lote parcial 207 (2 salvas, 1 pendente) -> reenviar somente a pendente
  await page.locator("#score-502").fill("8,0");
  await page.getByRole("button", { name: /Salvar rascunho \(3\)/ }).click();
  await page.getByText(/2 de 3 notas salvas\. Revisar as 1 pendente/).waitFor();
  await page.getByRole("button", { name: /Salvar rascunho \(1\)/ }).click();
  await page.getByText(/1 nota\(s\) salva\(s\) às/).waitFor();
  assert.equal(serverGrades.size, 3);

  // 4. Frequência: padrão UNRECORDED ("Sem registro"), prévia + desfazer na ação coletiva, sincronização de data com Conteúdos
  await page.getByRole("tab", { name: "Frequência" }).click();
  await page.locator('input[name="attendanceDate"]').fill("2026-11-03");
  await page.getByText(/repõe 2026-11-02/).waitFor();

  const anaSel = page.getByLabel("Frequência de Ana Silva em 2026-11-03");
  const brunoSel = page.getByLabel("Frequência de Bruno Costa em 2026-11-03");
  await audit("attendance");
  assert.equal(await anaSel.inputValue(), "UNRECORDED");
  assert.equal(await brunoSel.inputValue(), "UNRECORDED");

  // Marca falta para Ana e aplica ação coletiva nos demais com prévia e desfazer
  await anaSel.selectOption("ABSENT");
  await page.getByRole("button", { name: /Marcar sem registro como Presente \(2\)/ }).click();
  await page.getByText(/2 estudante\(s\) em Sem registro serão marcados como Presente/).waitFor();
  await page.getByRole("button", { name: /Confirmar presença coletiva \(2\)/ }).click();
  assert.equal(await anaSel.inputValue(), "ABSENT");
  assert.equal(await brunoSel.inputValue(), "PRESENT");
  await page.getByRole("button", { name: "Desfazer ação coletiva" }).click();
  assert.equal(await brunoSel.inputValue(), "UNRECORDED");
  assert.equal(await anaSel.inputValue(), "ABSENT");
  await page.getByRole("button", { name: /Marcar sem registro como Presente \(2\)/ }).click();
  await page.getByRole("button", { name: /Confirmar presença coletiva \(2\)/ }).click();
  await page.getByRole("button", { name: "Salvar Chamada" }).click();
  await page.getByText(/Chamada salva para 2026-11-03 \(2 presentes, 1 faltas/).waitFor();
  assert.equal(attendanceWriteCount, 1);

  // Trocar para aba Conteúdos mantém exatamente 2026-11-03
  await page.getByRole("tab", { name: "Conteúdos" }).click();
  await page.getByText(/Data sincronizada com a aba Frequência: 2026-11-03/).waitFor();
  assert.equal(await page.locator('input[name="lessonDate"]').inputValue(), "2026-11-03");

  await audit("journal");
  await page.getByRole("tab",{name:"Fechamento"}).click();
  await page.getByText(/Diary Status: OPEN/).waitFor();
  await audit("closure");
  // 5. Direção: Supervisão read-only gera 0 escritas de frequência
  await page.getByRole("button", { name: "Sair" }).click();
  await page.getByRole("button", { name: /Preencher conta de Direção/ }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  assert.equal(currentRole, "MANAGER");
  await page.getByText(/Supervisão dos diários/).waitFor();
  await page.getByRole("button", { name: "Atualizar relatório (somente leitura)" }).click();
  await page.getByText(/HORIZONTE · 8º Ano B/).waitFor();
  assert.equal(attendanceWriteCount, 1, "Supervision refresh must execute 0 attendance writes");

  await audit("manager");
  await page.locator(".directory-tools a[href='/calendar']").click();
  await page.waitForURL(base+"/calendar");
  await page.locator("main h1").waitFor();
  await audit("calendar");
  // 6. Estudante: "Como minha média foi calculada?" + Dispensado (excused)
  await page.getByRole("button", { name: "Sair" }).click();
  await page.getByRole("button", { name: /Preencher conta de Estudante/ }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");
  await page.getByRole("link", { name: /Matemática/ }).click();
  await page.getByText("Como minha média foi calculada?").click();
  await page.getByText(/8,5 × 2/).waitFor();
  await page.getByText("Dispensado").first().waitFor();

  await audit("student");
  await page.getByRole("button",{name:"Sair"}).click();
  await page.getByRole("button",{name:/Preencher conta de Responsável/}).click();
  await page.locator("form button[type=submit]").click();
  await page.getByText("Ana Silva").first().waitFor();
  await audit("guardian");
  await finish();
  // 7. Responsividade sem overflow em 360px, 768px e 1440px
  for (const [width, height] of [[360, 780], [768, 900], [1440, 900]]) {
    await page.setViewportSize({ width, height });
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    assert.ok(scrollWidth <= width, `Overflow at ${width}x${height}: scrollWidth=${scrollWidth}`);
  }

  assert.deepEqual(errors, []);
});

test("Issue #44 regression: Attendance stays accessible when activity-service returns 401 and grade-service returns 403", { skip: !run, timeout: 120000 }, async (t,page) => {
  await page.setViewportSize({width:1440,height:960});
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));

  const cors = {
    "Access-Control-Allow-Origin": base,
    "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Authorization,Content-Type,Idempotency-Key",
  };

  await page.route("http://localhost:8085/auth/login", async (route) => {
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: cors });
      return;
    }
    await route.fulfill({
      status: 200,
      headers: cors,
      json: {
        accessToken: "tok-tea-44",
        user: { id: "20", email: "teacher@edutrack.local", fullName: "Prof. Helena", role: "TEACHER", linkedEntityId: 1 },
      },
    });
  });

  await page.route("http://localhost:8081/**", async (route) => {
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    await route.fulfill({
      status: 200,
      headers: cors,
      json: [{ id: 501, name: "Ana Silva", registration: "2026-001" }],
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
        json: [{ id: 101, teacherId: 1, classroomId: 11, subjectId: 21, academicPeriodId: 31, status: "ACTIVE" }],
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
        json: [{ id: 31, code: "2026-B4", name: "4º Bimestre", schoolYear: 2026, status: "ACTIVE" }],
      });
    }
    if (url.includes("/classrooms/11/enrollments")) {
      return route.fulfill({ status: 200, headers: cors, json: [{ id: 1, studentId: 501, status: "ACTIVE" }] });
    }
    if (url.endsWith("/attendance/assignments/101/grid")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: {
          teachingAssignmentId: 101,
          classroomId: 11,
          classroomLabel: "HORIZONTE · 8º Ano B (Manhã, 2026)",
          schoolCode: "HORIZONTE",
          subjectId: 21,
          subjectLabel: "Matemática (MAT-8)",
          academicPeriodId: 31,
          academicPeriodCode: "2026-B4",
          periodStartDate: "2026-10-01",
          periodEndDate: "2026-12-20",
          minimumAttendancePercentage: 75,
          denominatorUnit: "TEACHING_PERIODS",
          totalRecordedSessions: 0,
          totalRecordedPeriods: 0,
          dates: [],
          students: [],
        },
      });
    }
    await route.fulfill({ status: 200, headers: cors, json: [] });
  });

  // activity-service fails with 401; grade-service fails with 403
  await page.route("http://localhost:8083/**", async (route) => {
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    await route.fulfill({ status: 401, headers: cors, json: { message: "Authentication required" } });
  });
  await page.route("http://localhost:8084/**", async (route) => {
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    await route.fulfill({ status: 403, headers: cors, json: { message: "Forbidden for grades" } });
  });

  await page.goto(base + "/login");
  await page.getByRole("button", { name: "Preencher conta de Professor" }).click();
  await page.locator("form button[type=submit]").click();
  await page.waitForURL(base + "/");

  // Open Attendance directly from My Classes -> MUST render Attendance without showing "Authentication required"
  await page.getByRole("link", { name: /Frequência/ }).first().click();
  await page.waitForURL(/\/workspace\/101\?module=attendance/);
  await page.getByRole("heading", { name: /Frequência — Matemática/ }).waitFor();
  assert.equal(await page.getByText(/HTTP 401/).count(), 0);

  // Switch to Activities -> clearly differentiates HTTP 401 with direct re-login button
  await page.getByRole("tab", { name: "Avaliações" }).click();
  await page.getByText(/HTTP 401/).first().waitFor();
  await page.getByRole("link", { name: "Entrar novamente" }).waitFor();

  // Switch to Analytics -> clearly differentiates HTTP 403 (forbidden, NOT 401 re-login)
  await page.getByRole("tab", { name: "Indicadores" }).click();
  await page.getByText(/Acesso negado para este módulo \(HTTP 403\)/).waitFor();
  assert.equal(await page.getByRole("link", { name: "Entrar novamente" }).count(), 0);

  assert.deepEqual(errors, []);
});
