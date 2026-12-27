import { test } from "node:test";
import assert from "node:assert/strict";
import { env } from "node:process";
import { chromium } from "playwright";

// Run against a locally served Expo Web export. Every API call uses synthetic fixtures.
test("Boletim+ Orbit role screens", { skip: env.EDUTRACK_DISPOSABLE !== "yes" }, async t => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH || undefined });
  t.after(() => browser.close());
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const errors = [];
  page.on("pageerror", e => errors.push(e.message));
  page.setDefaultTimeout(5000);
  const students = [{ id: 1, name: "Ana Martins", grade: "8A" }, { id: 2, name: "Lucas Martins", grade: "6B" }];
  const grades = students.map(({ id }, i) => ({
    id, studentId: id, activityId: 1, activityType: "EXAM", activityTitle: "Fractions quiz",
    activityMaxScore: 10, score: [8.5, 7][i], status: "PUBLISHED",
  }));
  const data = {
    "/students": students, "/students/me": students[0],
    "/guardians/me/students": students.map(s => ({ studentId: s.id, studentName: s.name, status: "ACTIVE" })),
    "/teachers/me/assignments": [{ id: 1, classroomId: 1, subjectId: 1, academicPeriodId: 1,
      classroomName: "8A", subjectName: "Mathematics", academicPeriodName: "Semester 2", academicPeriodCode: "S2" }],
    "/subjects": [{ id: 1, name: "Mathematics" }],
    "/academic-periods": [{ id: 1, name: "Semester 2" }],
    "/activities": [{ id: 1, title: "Fractions quiz", maxScore: 10, status: "PUBLISHED" }],
    "/classrooms/1/enrollments": students.map(s => ({ studentId: s.id, status: "ACTIVE" })),
    "/grades": grades,
  };
  for (const g of grades) {
    data["/report-cards/student/" + g.studentId] = { studentId: g.studentId, subjects: [{
      subjectId: 1, academicPeriodId: 1, publicationStatus: "FINAL", academicResult: "APPROVED",
      regularAverage: g.score, finalAverage: g.score, gradedCount: 1, missingCount: 0, zeroCount: 0,
      grades: [g], policy: { name: "Semester grading", code: "SG", policyVersion: 1, passingScore: 6, roundingScale: 2, roundingStrategy: "HALF_UP", averageStrategy: "MEAN" },
    }] };
  }
  await page.route(/^http:\/\/localhost:808[1-6]\//, async route => {
    const req = route.request(), path = new URL(req.url()).pathname;
    const headers = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "Content-Type,Authorization" };
    if (req.method() === "OPTIONS") return route.fulfill({ status: 204, headers });
    if (path === "/auth/login") {
      const role = req.postDataJSON().email.split("@")[0].toUpperCase();
      return route.fulfill({ headers, json: { accessToken: "demo", user: { role, fullName: role === "TEACHER" ? "Helena Costa" : "Maria Martins" } } });
    }
    assert.ok(data[path], path);
    await route.fulfill({ headers, json: data[path] });
  });
  const click = name => page.getByText(name, { exact: true }).first().click();
  async function capture(name, marker) {
    await page.getByText(marker).first().waitFor();
    await page.evaluate(() => document.fonts.ready);
    await page.mouse.move(0, 0);
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    if (env.ORBIT_CAPTURE) await page.screenshot({ path: env.ORBIT_CAPTURE + "/" + name + ".png" });
  }
  for (const role of ["Teacher", "Student", "Guardian"]) {
    await page.goto("http://127.0.0.1:8088");
    if (role === "Teacher") await capture("login", "Demo accounts");
    await click(role);
    await click("Sign in");
    if (role === "Teacher") {
      await capture("teacher-classes", "Mathematics");
      await click("Grades");
      await page.getByLabel("Grade for Ana Martins").waitFor();
      await capture("teacher-grades", "PUBLISHED");
      await click("‹ Back");
      await click("Performance");
      await capture("teacher-performance", "Ana Martins");
    } else if (role === "Student") {
      await capture("student-subjects", "Mathematics");
      await click("Mathematics");
      await capture("student-detail", "Fractions quiz");
    } else {
      await capture("guardian-dependents", "Lucas Martins");
      await click("Ana Martins");
      await capture("guardian-report", "Mathematics");
      await click("Switch student");
      await page.getByText(/Lucas Martins/).first().click();
      await page.getByText(/7\.0/).first().waitFor();
      assert.equal(await page.getByText(/8\.5/).count(), 0);
    }
  }
  assert.deepEqual(errors, []);
});
