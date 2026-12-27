import assert from "node:assert/strict";
import { env } from "node:process";
import { test } from "node:test";
import { chromium } from "playwright";

const base = "http://localhost:5173";
test("Orbit role journeys and published report isolation", { skip: env.EDUTRACK_DISPOSABLE !== "yes", timeout: 90000 }, async t => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  const page = await browser.newPage({ viewport: { width: 1280, height: 820 } });
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on("pageerror", e => errors.push(e.message));
  const names = ["Mathematics", "Science", "History"];
  const students = ["Ana Martins", "Lucas Martins", "Former student"];
  const calls = [];
  const mock = (path, response) => page.route("http://localhost:" + path, async route => {
    const headers = { "Access-Control-Allow-Origin": base, "Access-Control-Allow-Headers": "Authorization,Content-Type" };
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers });
    const json = typeof response === "function" ? await response(new URL(route.request().url())) : response;
    await route.fulfill({ json, headers });
  });
  await mock("8082/teachers/me/assignments", ["8A", "7B", "6C"].map((classroomName, i) => ({
    id: i + 1, classroomName, classroomId: i + 1, classroomShift: "Morning", subjectId: i % 2 + 1,
    subjectName: names[i % 2], academicPeriodId: 1, academicPeriodName: "Semester 2", status: "ACTIVE",
  })));
  await mock("8082/subjects", names.map((name, i) => ({ id: i + 1, name })));
  await mock("8082/academic-periods", [{ id: 1, name: "Semester 2" }]);
  await mock("8081/students/me", { id: 1, name: students[0] });
  await mock("8081/guardians/me/students", students.map((studentName, i) => ({
    studentId: i + 1, studentName, studentRegistration: "ST-10" + i, status: i === 2 ? "REVOKED" : "ACTIVE",
  })));
  let hold;
  await mock("8084/report-cards/student/**", async url => {
    const studentId = Number(url.pathname.split("/").pop());
    calls.push([studentId, url.search]);
    if (studentId === 1 && hold) await hold;
    const averages = studentId === 1 ? [8.5, 9, 7] : [0, null];
    return { studentId, publishedOnly: true, subjects: averages.map((finalAverage, i) => ({
      subjectId: i + 1, academicPeriodId: 1, classroomId: 1, finalAverage,
      grades: ["Individual quiz", "Practice set", "Group project", "Unreleased"].map((activityTitle, j) => ({
        studentId, id: j + 1, activityTitle, score: i || studentId !== 1 ? finalAverage : [8.5, 9, 8][j],
        activityWeight: 1, activityMaxScore: 10, status: j === 3 ? "DRAFT" : "PUBLISHED",
      })),
    })) };
  });
  async function login(role) {
    await page.goto(base + "/login");
    await page.getByRole("button", { name: "Fill " + role, exact: true }).click();
    await page.locator("form button[type=submit]").click();
    await page.waitForURL(base + "/");
  }
  const signOut = () => page.getByRole("button", { name: "Sign out" }).click();
  async function capture(name) {
    await page.mouse.move(0, 0);
    await page.evaluate(() => document.fonts.ready);
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    if (env.ORBIT_CAPTURE) await page.screenshot({ path: env.ORBIT_CAPTURE + "/" + name + ".png", fullPage: true });
  }
  await login("TEACHER");
  await page.getByText("8A · Mathematics").waitFor();
  await capture("teacher");
  await page.getByRole("link", { name: /^Attendance for 8A/ }).click();
  await page.waitForURL(base + "/workspace/1?module=attendance");
  await page.getByRole("tab", { name: "Attendance", selected: true }).waitFor();
  await page.getByText("← My Classes").click();
  await page.getByRole("link", { name: /^Grades for 7B/ }).click();
  await page.waitForURL(base + "/workspace/2?module=grades");
  await page.getByRole("tab", { name: "Grades", selected: true }).waitFor();
  await signOut();
  await login("STUDENT");
  await page.getByText("Mathematics").waitFor();
  await capture("student");
  await page.getByText("Mathematics").click();
  await page.getByText("Practice set").waitFor();
  assert.equal(await page.getByText("Unreleased").count(), 0);
  await capture("activities");
  await page.goto(base + "/gradebook?student=2");
  await page.getByText("8.5 →").waitFor();
  assert.ok(calls.every(([id]) => id === 1));
  await signOut();
  await login("GUARDIAN");
  await page.getByText(students[0]).waitFor();
  await capture("guardian");
  assert.equal(await page.getByText(students[2]).count(), 0);
  await page.goto(base + "/?student=3");
  await page.getByText("This student is unavailable.").waitFor();
  let release;
  hold = new Promise(resolve => { release = resolve; });
  const request = page.waitForRequest("**/report-cards/student/1?publishedOnly=true");
  await page.getByText(students[0]).click();
  await request;
  await page.getByText("← My Students").click();
  await page.getByText(students[1]).click();
  await page.getByText("0.0 →").waitFor();
  release();
  await page.getByText("Pending →").waitFor();
  assert.equal(await page.getByText("8.5 →").count(), 0);
  await page.setViewportSize({ width: 375, height: 812 });
  await capture("family-mobile");
  await page.getByText("← My Students").click();
  await page.getByText("Linked students").waitFor();
  await capture("guardian-mobile");
  assert.ok(calls.every(([id, query]) => [1, 2].includes(id) && query === "?publishedOnly=true"));
  assert.deepEqual(errors, []);
});
