import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

// Use only a disposable, empty test stack with demo users. No cleanup on shared data.
const base = "http://localhost:5173";
const run = env.EDUTRACK_DISPOSABLE === "yes";

test("manager classroom and teacher gradebook baseline", { skip: !run, timeout: 120000 }, async t => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  console.log("Chromium", browser.version());
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } });
  page.setDefaultTimeout(8000);
  const button = name => page.getByRole("button", { name, exact: true });
  const input = name => page.locator(`[name="${name}"]`);
  const visible = text => page.getByText(text, { exact: true }).waitFor();
  const errors = [];
  page.on("pageerror", e => errors.push(e.message));

  async function login(role) {
    await page.goto(base + "/login");
    await button("Fill " + role).click();
    await page.locator("form button[type=submit]").click();
    await button("Sign out").waitFor();
    return page.evaluate(() => localStorage.getItem("edutrack_access_token"));
  }
  async function api(token, port, path, data, status = data ? 201 : 200) {
    const response = await page.request.fetch(`http://localhost:${port}${path}`, {
      method: data ? "POST" : "GET", data,
      headers: token ? { Authorization: "Bearer " + token } : {},
    });
    console.log(path, response.status());
    assert.equal(response.status(), status, path);
    return response.json();
  }
  async function submit(name, path, status = 201) {
    const awaited = page.waitForResponse(r => new URL(r.url()).pathname === path &&
      ["POST", "PATCH"].includes(r.request().method()));
    await button(name).click();
    const response = await awaited;
    console.log(name, response.status());
    assert.equal(response.status(), status);
    return response.json();
  }
  const manager = await login("MANAGER");
  for (const [port, path] of [[8081, "/students"], [8082, "/classrooms"],
    [8082, "/academic-periods"], [8082, "/subjects"], [8082, "/teachers"]]) {
    assert.deepEqual(await api(manager, port, path), [], "Requires empty test data");
  }
  const roster = [];
  for (const name of ["A", "B"]) {
    roster.push(await api(manager, 8081, "/students",
      { name: "Synthetic " + name, registration: "QA36-" + name, status: "Active" }, 200));
  }
  const { id: classroomId } = await api(manager, 8082, "/classrooms",
    { name: "QA36", grade: "8th", schoolYear: 2026, shift: "Morning", capacity: 1 }, 200);
  const url = base + "/classrooms/" + classroomId;
  await page.getByRole("link", { name: "Classrooms", exact: true }).click();
  const details = page.getByRole("link", { name: "View Details" });
  await details.click();
  await visible("No teachers assigned.");
  await page.getByText("No active teachers.", { exact: false }).waitFor();
  assert.ok(await button("Assign teacher").isDisabled());
  await page.locator(".back-link").focus();
  await page.keyboard.press("Tab");
  const period = page.getByLabel("Enrollment period");
  assert.ok(await period.evaluate(el => el === document.activeElement &&
    getComputedStyle(el).outlineStyle !== "none"));
  await page.locator("summary").focus();
  await page.keyboard.press("Enter");
  await input("startDate").waitFor();
  const forms = page.locator("details form");
  await forms.first().locator('[name="name"]').fill("Mathematics");
  await forms.first().locator('[name="code"]').fill("QA36-M");
  const { id: subjectId } = await submit("Add subject", "/subjects");
  await forms.last().locator('[name="name"]').fill("Test period");
  await forms.last().locator('[name="code"]').fill("QA36-P");
  await input("startDate").fill("2026-01-01");
  await input("endDate").fill("2025-12-31");
  await submit("Add period", "/academic-periods", 400);
  await forms.last().getByRole("alert").waitFor();
  await input("endDate").fill("2026-12-31");
  const { id: academicPeriodId } = await submit("Add period", "/academic-periods");
  const context = { classroomId, academicPeriodId };
  await period.selectOption(String(academicPeriodId));
  await visible("No students enrolled.");
  await input("studentId").selectOption(String(roster[0].id));
  const enrollment = await submit("Enroll student", "/enrollments");
  await visible("1 / 1 enrolled");
  assert.ok(await button("Enroll student").isDisabled());
  assert.equal(await input("studentId").locator(`option[value="${roster[0].id}"]`).count(), 0);
  await api(manager, 8082, "/enrollments", { ...context, studentId: roster[0].id }, 409);
  await api(manager, 8082, "/enrollments", { ...context, studentId: roster[1].id }, 409);

  const { user } = await api(null, 8085, "/auth/login",
    { email: "teacher@edutrack.local", password: "Teacher123!" }, 200);
  const { id: teacherId } = await api(manager, 8082, "/teachers", {
    employeeCode: "QA36-T", name: "Synthetic Lee", email: user.email, identityUserId: String(user.id),
  });
  await api(manager, 8082, "/teachers", {
    employeeCode: "QA33-OFF", name: "Inactive", email: "off@example.org", active: false,
  });
  const directory = "http://localhost:8082/teachers?activeOnly=true";
  let resume;
  const hold = new Promise(resolve => { resume = resolve; });
  await page.route(directory, async route => {
    await hold;
    await route.abort();
  });
  await page.reload({ waitUntil: "domcontentloaded" });
  await visible("Loading teachers…");
  assert.ok(await button("Assign teacher").isDisabled());
  resume();
  await button("Retry teachers").waitFor();
  assert.ok(await button("Assign teacher").isDisabled());
  await page.unroute(directory);
  await button("Retry teachers").click();
  await input("subjectId").selectOption(String(subjectId));
  await input("periodId").selectOption(String(academicPeriodId));
  assert.equal(await input("teacherId").locator("option").count(), 2);
  assert.ok(await input("teacherId").evaluate(el => el.validity.valueMissing));
  await input("teacherId").selectOption({ label: "Synthetic Lee · QA36-T" });
  const assignment = await submit("Assign teacher", "/teaching-assignments");
  await page.reload();
  await page.locator(".academic-row").getByText("Synthetic Lee · QA36-T").waitFor();
  assert.equal(assignment.teacherId, teacherId);
  await visible("Mathematics");
  await period.selectOption(String(academicPeriodId));
  await visible("1 / 1 enrolled");
  await page.locator("summary").click();
  for (const width of [1366, 360]) {
    await page.setViewportSize({ width, height: 768 });
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth), width);
    await input("teacherId").focus();
    await page.keyboard.press("Tab");
    assert.ok(await button("Assign teacher").evaluate(el => el === document.activeElement &&
      getComputedStyle(el).outlineStyle !== "none"));
    assert.equal(await page.locator("main input, main select").evaluateAll(
      fields => fields.filter(el => !el.labels.length).length), 0);
    if (env.QA36_SCREENSHOTS === "yes") {
      await page.screenshot({ path: `qa36-${width}.png`, fullPage: true });
    }
  }
  await page.setViewportSize({ width: 1366, height: 768 });
  page.once("dialog", dialog => dialog.accept());
  const cancelled = await submit("Withdraw Synthetic A · QA36-A", "/enrollments/" + enrollment.id + "/status", 200);
  assert.equal(cancelled.status, "CANCELLED");
  await page.reload();
  await period.selectOption(String(academicPeriodId));
  await visible("No students enrolled.");
  const history = await api(manager, 8082, "/enrollments/student/" + roster[0].id + "/history");
  assert.ok(history.some(item => item.id === enrollment.id && item.status === "CANCELLED"));
  await api(manager, 8082, "/enrollments", { ...context, studentId: roster[1].id });

  // Register an academic teacher without provisioning an identity.
  const teachers = page.getByRole("link", { name: "Teachers", exact: true });
  await teachers.click();
  await page.getByRole("link", { name: "Add Teacher" }).click();
  const fields = { name: "Synthetic Lee", employeeCode: "qa34-t",
    email: "Lee@example.org", specialization: "Science" };
  await page.setViewportSize({ width: 360, height: 768 });
  for (const [key, value] of Object.entries(fields)) await input(key).fill(value);
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth), 360);
  if (env.QA36_SCREENSHOTS === "yes") await page.screenshot({ path: "qa34-form.png", fullPage: true });
  for (const [key, invalid] of [["name", "   "], ["employeeCode", " "], ["email", "invalid"]]) {
    await input(key).fill(invalid);
    await button("Save Teacher").click();
    assert.ok(await input(key).evaluate(el => !el.validity.valid));
    await input(key).fill(fields[key]);
  }
  const registered = await submit("Save Teacher", "/teachers");
  assert.equal(registered.identityUserId, null);
  assert.equal(registered.active, true);
  await visible(`Synthetic Lee registered. Teacher ID ${registered.id}.`);
  await page.reload();
  await visible("QA34-T");
  await visible("lee@example.org");
  await page.setViewportSize({ width: 1366, height: 768 });
  if (env.QA36_SCREENSHOTS === "yes") await page.screenshot({ path: "qa34-directory.png", fullPage: true });
  await page.getByRole("link", { name: "Add Teacher" }).click();
  for (const [key, value] of Object.entries(fields)) await input(key).fill(value);
  await submit("Save Teacher", "/teachers", 409);
  await page.getByRole("alert").filter({ hasText: /employee code is already registered/i }).waitFor();
  await input("employeeCode").fill("QA34-B");
  await submit("Save Teacher", "/teachers", 409);
  await page.getByRole("alert").filter({ hasText: /email is already registered/i }).waitFor();
  assert.equal(await input("specialization").inputValue(), fields.specialization);
  assert.equal(await input("name").inputValue(), fields.name);
  await api(null, 8085, "/auth/login", { email: registered.email, password: "Example123!" }, 401);
  const science = await api(manager, 8082, "/subjects", { name: "Science", code: "QA34-S" });
  await page.goto(url);
  await input("subjectId").selectOption(String(science.id));
  await input("periodId").selectOption(String(academicPeriodId));
  await input("teacherId").selectOption({ label: "Synthetic Lee · QA34-T" });
  assert.equal(await input("teacherId").locator("option").count(), 3);
  const second = await submit("Assign teacher", "/teaching-assignments");
  assert.equal(second.teacherId, registered.id);
  await page.reload();
  await page.locator(".academic-row").filter({ hasText: "Science" })
    .getByText("Synthetic Lee · QA34-T").waitFor();

  // Hold only the classroom GET to inspect loading, then simulate a service outage.
  let release;
  const pending = new Promise(resolve => { release = resolve; });
  const endpoint = "http://localhost:8082/classrooms/" + classroomId;
  await page.route(endpoint, async route => {
    await pending;
    await route.fulfill({ status: 503, json: { message: "QA36 unavailable" },
      headers: { "Access-Control-Allow-Origin": base } });
  });
  await page.reload({ waitUntil: "domcontentloaded" });
  await visible("Loading classroom…");
  release();
  await visible("QA36 unavailable");
  assert.equal(await page.locator("main form").count(), 0);
  await page.unroute(endpoint);
  await button("Sign out").click();
  await page.goto(url);
  await page.getByRole("alert").waitFor();

  await page.goto(base + "/teachers/new");
  await page.getByRole("alert").filter({ hasText: "Sign in" }).waitFor();
  assert.equal(await page.locator("main form").count(), 0);

  for (const role of ["STUDENT", "GUARDIAN", "TEACHER"]) {
    const token = await login(role);
    await page.goto(base + "/classrooms");
    await button("Refresh").waitFor();
    await page.waitForFunction(() => !document.querySelector("main button")?.disabled);
    assert.equal(await details.count(), 0);
    await page.goto(url);
    await visible("Access Restricted");
    assert.equal(await page.locator("main form").count(), 0);
    assert.equal(await teachers.count(), 0);
    for (const path of ["/teachers", "/teachers/new"]) {
      await page.goto(base + path);
      await visible("Access Restricted");
      assert.equal(await page.locator("main form").count(), 0);
    }
    await api(token, 8082, "/teachers", { ...fields, employeeCode: "DENIED", email: "no@example.org" }, 403);
    await api(token, 8082, "/subjects", { name: "Rejected", code: "DENIED" }, 403);
    if (role !== "TEACHER") {
      await button("Sign out").click();
      continue;
    }
    const mine = await api(token, 8082, "/teachers/me/assignments");
    assert.deepEqual(mine.map(row => row.id), [assignment.id]);
    const activity = await api(token, 8083, "/activities", {
      ...context, subjectId, teachingAssignmentId: assignment.id, title: "QA36 exam",
      type: "EXAM", status: "PUBLISHED", maxScore: 10, dueDate: "2026-03-01",
    });
    await page.getByRole("link", { name: "Gradebook" }).click();
    await button("Save Grade").waitFor();
    await page.goto(base + "/gradebook");
    await page.getByLabel("Select student").selectOption(String(roster[1].id));
    await page.getByLabel("Activity", { exact: true }).selectOption(String(activity.id));
    await input("score").fill("8");
    const saved = await submit("Save Grade", "/grades");
    await page.reload();
    await page.getByLabel("Select student").selectOption(String(roster[1].id));
    await visible("— → 8.00");
    const grade = await api(token, 8084, "/grades/" + saved.id);
    assert.equal(grade.studentId, roster[1].id);
    assert.equal(grade.score, 8);
    assert.equal(grade.status, "DRAFT");
  }
  assert.deepEqual(errors, []);
});
