import { test } from "node:test";
import assert from "node:assert/strict";
import { chromium } from "playwright";
import { getNavigationItems } from "../src/navigation/roleNavigation.js";
import { env } from "node:process";

const base = env.EDUTRACK_WEB_URL || "http://localhost:5173";
async function open(
  t,
  role = "MANAGER",
  report = () => ({
    items: [],
    totalAssignments: 0,
    assignmentsNeedingAttention: 0,
    refreshedAt: new Date().toISOString(),
  }),
) {
  const browser = await chromium.launch({
    executablePath: env.CHROMIUM_PATH || undefined,
  });
  t.after(() => browser.close());
  const page = await browser.newPage({
    viewport: { width: 1440, height: 960 },
  });
  page.setDefaultTimeout(5000);
  await page.addInitScript((role) => {
    localStorage.setItem("edutrack_access_token", "synthetic");
    localStorage.setItem(
      "edutrack_auth_user",
      JSON.stringify({ role, id: 1, email: "demo@example.invalid" }),
    );
  }, role);
  await page.route("**/*", (route) => {
    const request = route.request();
    if (!["fetch", "xhr"].includes(request.resourceType()))
      return route.continue();
    const data = request.url().includes("/reports/supervision/overview")
      ? report()
      : Array.from(
          {
            length:
              { "/students": 328, "/classrooms": 12, "/teachers": 18 }[
                new URL(request.url()).pathname
              ] || 0,
          },
          (_, i) => ({ id: i + 1, name: "Demo " + i }),
        );
    return route.fulfill({
      status: data ? 200 : 503,
      json: data || {},
      headers: { "Access-Control-Allow-Origin": "*" },
    });
  });
  return page;
}
async function fits(page) {
  await page.evaluate(() => document.fonts.ready);
  assert.equal(
    await page.evaluate(
      () => document.documentElement.scrollWidth - innerWidth,
    ),
    0,
  );
}
test("manager destinations, menu focus, deep link and sign out", async (t) => {
  const p = await open(t);
  await p.goto(base + "/students");
  await p.reload();
  await p.locator(".rail a[aria-current=page]").waitFor();
  assert.deepEqual(
    (
      await p
        .locator(".rail a")
        .evaluateAll((nodes) => nodes.map((n) => n.pathname))
    ).sort(),
    getNavigationItems("MANAGER")
      .map((i) => i.to)
      .sort(),
  );
  for (const width of [320, 390, 720]) {
    await p.setViewportSize({ width, height: 800 });
    const menu = p.getByRole("button", { name: "Menu" });
    await menu.click();
    assert.equal(await p.locator("dialog a:visible").count(), 11);
    await p.keyboard.press("Tab");
    assert.ok(
      await p.evaluate(() => document.activeElement.closest("dialog") !== null),
    );
    await fits(p);
    await p.keyboard.press("Escape");
    assert.ok(await menu.evaluate((el) => el === document.activeElement));
  }
  await p.getByRole("button", { name: "Menu" }).click();
  await p.locator('dialog a[href="/"]').click();
  await p.waitForURL(base + "/");
  await p.locator("#manager-menu").waitFor({ state: "hidden" });
  await p.getByRole("button", { name: "Sair" }).click();
  await p.waitForURL(base + "/login");
  assert.equal(
    await p.evaluate(() => localStorage.getItem("edutrack_access_token")),
    null,
  );
});
for (const role of ["TEACHER", "STUDENT", "GUARDIAN"])
  test(role + " cannot open manager forms", async (t) => {
    const p = await open(t, role);
    await p.goto(base + "/students/new");
    await p.getByRole("heading", { name: "Access Restricted" }).waitFor();
    assert.equal(await p.locator(".management").count(), 0);
    assert.equal(
      await p.locator("nav .nav-links a").count(),
      getNavigationItems(role).length,
    );
  });

function fixture() {
  const items = Array.from({ length: 24 }, (_, k) => ({
    assignmentId: k + 1,
    classroomLabel: k < 2 ? "8º A" : "7º B",
    subjectLabel: ["Matemática", "Ciências", "Português"][k % 3],
    academicPeriodCode: "2027-S1",
    teacherName: ["Ana Souza", "Júlia Rocha", "Caio Lima"][k % 3],
    recordedPeriods: k === 0 ? 18 : 20,
    plannedPeriods: 20,
    makeupPeriods: k === 1 ? null : 0,
    unrecordedPeriods: k === 0 ? 2 : 0,
    diaryStatus: "OPEN",
    attentionReasons:
      [
        ["2 aula(s) letiva(s) prevista(s) sem chamada registrada"],
        ["1 aula(s) com chamada sem conteúdo registrado"],
        [
          "1 estudante(s) abaixo da frequência mínima",
          "3 aula(s) com chamada sem conteúdo registrado",
        ],
      ][k] || [],
  }));
  return {
    items,
    totalAssignments: 24,
    assignmentsNeedingAttention: 3,
    refreshedAt: "2027-03-15T11:42:00Z",
  };
}

test("read-only queue, search, details and stale refresh", async (t) => {
  let report = fixture();
  const page = await open(t, "MANAGER", () => report);
  const writes = [];
  page.on("request", (r) => {
    if (!["GET", "OPTIONS"].includes(r.method())) writes.push(r.method());
  });
  await page.goto(base);
  const meter = page.locator("meter");
  await meter.waitFor();
  assert.equal(await meter.getAttribute("value"), "3");
  assert.equal(await meter.getAttribute("max"), "24");
  await page
    .locator(".directory-value")
    .filter({ hasText: /^[0-9]+$/ })
    .nth(2)
    .waitFor();
  for (const width of [1440, 390, 320, 720]) {
    await page.setViewportSize({ width, height: 960 });
    await fits(page);
    if (env.EDUTRACK_CAPTURE && [1440, 390].includes(width))
      await page.screenshot({
        path: env.EDUTRACK_CAPTURE + "/manager-" + width + ".png",
        fullPage: true,
      });
  }
  await page.getByText("Ver pendências", { exact: false }).click();
  assert.equal(
    await page.evaluate(() => document.activeElement.textContent),
    "Diários de classe",
  );
  const search = page.getByRole("searchbox");
  await search.fill("julia");
  const details = page.getByRole("button", { name: /Detalhes de/ });
  assert.equal(await details.count(), 1);
  await details.click();
  await page.getByText(/Reposições: —/).waitFor();
  const refresh = () =>
    page.getByRole("button", { name: /Atualizar relatório/ }).click();
  const timestamp = page.locator("time");
  report = null;
  await refresh();
  await page.getByText(/dados desatualizados/).waitFor();
  assert.equal(
    await timestamp.getAttribute("datetime"),
    "2027-03-15T11:42:00Z",
  );
  report = fixture();
  report.items[0].attentionReasons = [];
  report.assignmentsNeedingAttention = 2;
  await refresh();
  await page.getByText("Pendentes (2)").waitFor();
  assert.equal(await details.getAttribute("aria-expanded"), "true");
  await search.fill("8º A");
  assert.equal(await details.count(), 1);
  await page.getByText("Todos (24)").click();
  assert.equal(await details.count(), 2);
  await page.getByLabel("Motivo").selectOption({ label: "Frequência baixa" });
  await page.getByText("Limpar filtros").click();
  assert.equal(await details.count(), 24);
  await page.getByLabel("Motivo").selectOption({ label: "Sem conteúdo" });
  assert.equal(await details.count(), 2);
  assert.equal(await meter.getAttribute("value"), "2");
  assert.deepEqual(writes, []);
});

test("distinguish unavailable, malformed, empty and healthy data", async (t) => {
  let report = null;
  const page = await open(t, "MANAGER", () => report);
  await page.goto(base);
  await page.getByText(/Supervisão indisponível/).waitFor();
  const refresh = () =>
    page.getByRole("button", { name: /Atualizar relatório/ }).click();
  report = { ...fixture(), totalAssignments: 1 };
  await refresh();
  await page.getByText(/Indicadores inconsistentes/).waitFor();
  assert.equal(await page.locator("meter").count(), 0);
  report = {
    ...fixture(),
    totalAssignments: 0,
    items: [],
    assignmentsNeedingAttention: 0,
  };
  await refresh();
  await page.getByText(/Nenhuma atribuição docente ativa/).waitFor();
  report = fixture();
  report.assignmentsNeedingAttention = 0;
  report.items.forEach((i) => (i.attentionReasons = []));
  report.items[0].teacherName = "Nome muito longo ".repeat(12);
  await refresh();
  await page.getByText("Nenhuma pendência").waitFor();
  await page.setViewportSize({ width: 320, height: 800 });
  await fits(page);
  assert.equal(await page.locator("meter").getAttribute("value"), "0");
});

test("isolated directory retry and keyboard access to all five shortcuts", async (t) => {
  const page = await open(t);
  let failed = true;
  const calls = {};
  await page.route(/\/((teachers)|(classrooms)|(students))$/, (route) => {
    const key = new URL(route.request().url()).pathname;
    calls[key] = (calls[key] ?? 0) + 1;
    const bad = failed && key === "/teachers";
    return route.fulfill({
      status: bad ? 503 : 200,
      json: Array(key === "/students" ? 1234 : 0).fill({ id: 1 }),
      headers: { "Access-Control-Allow-Origin": "*" },
    });
  });
  await page.goto(base);
  const retry = page.getByRole("button", {
    name: /Tentar novamente · Docentes/,
  });
  await retry.waitFor();
  await page.getByText("1234", { exact: true }).waitFor();
  await page
    .locator(".directory-value")
    .filter({ hasText: /^0$/ })
    .first()
    .waitFor();
  const before = { ...calls };
  failed = false;
  await retry.click();
  await page
    .locator(".directory-value")
    .filter({ hasText: /^0$/ })
    .nth(1)
    .waitFor();
  assert.deepEqual(calls, { ...before, "/teachers": before["/teachers"] + 1 });
  for (const width of [320, 390, 720, 1440]) {
    await page.setViewportSize({ width, height: 850 });
    const trigger = page.getByRole("button", { name: "Novo cadastro" });
    await trigger.focus();
    await page.keyboard.press("Enter");
    const dialog = page.getByRole("dialog");
    await dialog.waitFor();
    assert.deepEqual(
      await dialog
        .locator("a")
        .evaluateAll((links) => links.map((a) => a.pathname)),
      ["/students/new", "/classrooms/new", "/teachers/new"],
    );
    await fits(page);
    await page.keyboard.press("Escape");
    assert.ok(await trigger.evaluate((el) => el === document.activeElement));
  }
  assert.deepEqual(
    await page
      .locator(".directory-tools a")
      .evaluateAll((links) => links.map((a) => a.pathname)),
    ["/students/search", "/calendar"],
  );
});
