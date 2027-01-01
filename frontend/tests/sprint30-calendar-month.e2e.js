import assert from "node:assert/strict";
import { env } from "node:process";
import AxeBuilder from "@axe-core/playwright";
import { test } from "./browser.js";

const base = env.EDUTRACK_WEB_URL || "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("Sprint 30 #183: semantic month table calendar, 6-row month, make-up Saturday timetable, overlapping & cancelled events, Escape focus return, Mês/Lista filter parity, 503 error, 320px/720px/1440px + axe", { skip: !run, timeout: 120000 }, async (t, page) => {
  await page.setViewportSize({ width: 1440, height: 960 });
  page.setDefaultTimeout(8000);

  const cors = {
    "Access-Control-Allow-Origin": base,
    "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
    "Access-Control-Allow-Headers": "Authorization,Content-Type",
  };

  let failCalendarService = false;
  let unexpectedWriteCount = 0;

  // August 2026 is a 6-row month starting Saturday Aug 1!
  const syntheticEvents = [
    {
      id: 1,
      active: true,
      eventDate: "2026-08-15",
      eventType: "MAKE_UP_SATURDAY",
      title: "Sábado Letivo de Reposição",
      description: "Reposição de aula suspensa por chuva forte",
      referenceWeekday: "MONDAY",
      replacesDate: "2026-08-10",
      classroomLabel: "8º Ano B (Manhã)",
      schoolCode: "HORIZONTE",
      teachingPeriods: 4,
    },
    {
      id: 2,
      active: true,
      eventDate: "2026-08-15",
      eventType: "PEDAGOGICAL_MEETING",
      title: "Plantão pedagógico",
      classroomLabel: "Toda a escola",
      schoolCode: "HORIZONTE",
      teachingPeriods: 0,
    },
    {
      id: 3,
      active: true,
      eventDate: "2026-08-11",
      eventType: "HOLIDAY",
      title: "Feriado Municipal",
      classroomLabel: "Toda a escola",
      schoolCode: "HORIZONTE",
      teachingPeriods: 0,
    },
    {
      id: 4,
      active: false,
      eventDate: "2026-08-22",
      eventType: "MAKE_UP_SATURDAY",
      title: "Sábado Letivo Cancelado",
      referenceWeekday: "FRIDAY",
      classroomLabel: "8º Ano B (Manhã)",
      schoolCode: "HORIZONTE",
      teachingPeriods: 4,
    },
  ];

  await page.addInitScript(() => {
    localStorage.setItem("edutrack_access_token", "tok-tea-183");
    localStorage.setItem(
      "edutrack_auth_user",
      JSON.stringify({ id: "20", email: "teacher@edutrack.local", fullName: "Prof. Helena", role: "TEACHER", linkedEntityId: 1 })
    );
  });

  await page.route("http://localhost:8082/**", async (route) => {
    const req = route.request();
    const url = req.url();
    if (req.method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    if (!["GET", "HEAD"].includes(req.method())) {
      unexpectedWriteCount += 1;
    }
    if (url.includes("/calendar-events")) {
      if (failCalendarService) {
        return route.fulfill({ status: 503, headers: cors, json: { message: "Calendar service unavailable" } });
      }
      const includeInactive = url.includes("includeInactive=true");
      const list = includeInactive ? syntheticEvents : syntheticEvents.filter((e) => e.active);
      return route.fulfill({ status: 200, headers: cors, json: list });
    }
    if (url.endsWith("/classrooms")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 11, schoolCode: "HORIZONTE", grade: "8º Ano", name: "B", shift: "Manhã", schoolYear: 2026 }],
      });
    }
    if (url.endsWith("/academic-periods")) {
      return route.fulfill({
        status: 200,
        headers: cors,
        json: [{ id: 31, code: "2026-B3", name: "3º Bimestre", schoolYear: 2026, status: "ACTIVE", schoolCode: "HORIZONTE" }],
      });
    }
    return route.fulfill({ status: 200, headers: cors, json: [] });
  });

  await page.goto(`${base}/calendar`);
  await page.locator(".calendar-month-table").waitFor();

  // Default view is semantic month table showing August 2026 (6 rows, 7 weekday columns)
  assert.equal(await page.locator(".calendar-month-table caption").innerText(), "Agosto de 2026");
  assert.equal(await page.locator(".calendar-month-table thead th").count(), 7);
  assert.equal(await page.locator(".calendar-month-table tbody tr").count(), 6);

  // Overlapping events count shown on 15/08/2026; opening it shows "Sábado letivo · horário de segunda-feira" without manager form
  const satBtn = page.getByRole("button", { name: /2 eventos.*15\/08\/2026/ });
  await satBtn.waitFor();
  await satBtn.click();
  const detailPanel = page.locator(".calendar-detail-panel");
  await detailPanel.getByText("Sábado letivo · horário de segunda-feira").waitFor();
  await detailPanel.getByText(/10\/08\/2026/).waitFor();
  await detailPanel.getByText(/8º Ano B \(Manhã\)/).waitFor();
  await detailPanel.getByText(/Aulas previstas: 4/).waitFor();
  assert.equal(await page.locator("#calendar-manager-tools").count(), 0);

  // Escape closes detail panel and returns focus to the activating date button
  await page.keyboard.press("Escape");
  await page.locator(".calendar-detail-panel").waitFor({ state: "detached" });
  const focusedLabel = await page.evaluate(() => document.activeElement?.textContent || "");
  assert.match(focusedLabel, /15\/08\/2026/);

  // Show cancelled events -> 22/08/2026 displays cancelled make-up symbol ✕
  await page.getByLabel("Mostrar eventos cancelados").check();
  await page.getByRole("button", { name: /22\/08\/2026.*Evento cancelado/ }).waitFor();

  // Select a filter, switch to Lista -> preserves exact same 4 events & filter; switch back to Mês
  await page.getByLabel("Filtrar por escola").selectOption("HORIZONTE");
  await page.getByRole("button", { name: /Lista \(4\)/ }).click();
  assert.equal(await page.locator(".students-table tbody tr").count(), 4);
  assert.equal(await page.getByLabel("Filtrar por escola").inputValue(), "HORIZONTE");
  await page.getByRole("button", { name: "Mês", exact: true }).click();
  await page.locator(".calendar-month-table").waitFor();

  // Navigate to empty month (September 2026) -> explicit empty-month state (not confused with holiday)
  await page.getByRole("button", { name: /Próximo mês/ }).click();
  assert.equal(await page.locator(".calendar-month-table caption").innerText(), "Setembro de 2026");
  await page.getByText(/Nenhum evento cadastrado em Setembro de 2026/).waitFor();

  // Navigate back to August 2026 for screenshots & accessibility checks
  await page.getByRole("button", { name: /Mês anterior/ }).click();
  await satBtn.click();

  if (env.SPRINT30_CAPTURE) {
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: `${env.SPRINT30_CAPTURE}/sprint30-calendar-month.png`, fullPage: true });
  }

  // Responsive + axe-core WCAG 2.2 AA across 320px, 720px (200% reflow), 1440px
  for (const [width, height] of [[320, 800], [720, 480], [1440, 960]]) {
    await page.setViewportSize({ width, height });
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `Overflow at ${width}px`);
    const axe = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"])
      .analyze();
    const blocking = axe.violations.filter((v) => ["critical", "serious"].includes(v.impact));
    assert.deepEqual(blocking, [], `Axe violations at ${width}px: ${JSON.stringify(blocking)}`);
  }

  // Service unavailable 503 state shows alert + retry
  failCalendarService = true;
  await page.getByLabel("Mostrar eventos cancelados").uncheck();
  await page.getByRole("alert").filter({ hasText: /unavailable|calendário/i }).waitFor();
  assert.equal(unexpectedWriteCount, 0, "Opening dates or filtering calendar must execute 0 write requests");
});
