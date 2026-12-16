import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { env } from "node:process";
import test from "node:test";
import { chromium } from "playwright";

// Run only on disposable data. Enrollment history intentionally prevents classroom deletion.
test("manage enrollment and teaching assignments from classroom details", async t => {
  const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH });
  t.after(() => browser.close());
  const page = await browser.newPage({ baseURL: "http://localhost:5173" });
  page.setDefaultTimeout(8000);
  const suffix = randomUUID().slice(0, 8);
  const student = "Student " + suffix;
  const classroom = "Class " + suffix;
  const subject = "Mathematics " + suffix;
  const period = "Term " + suffix;
  const button = name => page.getByRole("button", { name, exact: true });
  const added = await page.request.post("http://localhost:8081/students", { data: { name: student } });
  assert.ok(added.ok());
  const room = await page.request.post("http://localhost:8082/classrooms", {
    data: { name: classroom, grade: "6th", schoolYear: 2026, capacity: 1, shift: "Morning" },
  });
  assert.ok(room.ok());
  await page.goto("/classrooms");
  await page.getByRole("row").filter({ hasText: classroom }).getByText("View Details").click();
  await page.locator("summary").click();
  await page.getByLabel("Subject name").fill(subject);
  await page.getByLabel("Code").fill(suffix);
  await button("Add subject").click();
  await page.getByText("Saved.").first().waitFor();
  await page.getByLabel("Period name").fill(period);
  await page.getByLabel("Start date").fill("2026-02-05");
  await page.getByLabel("End date").fill("2026-04-23");
  await button("Add period").click();
  await page.locator('[name="subjectId"]').selectOption({ label: subject + " · " + suffix.toUpperCase() });
  await page.locator('[name="periodId"]').selectOption({ label: period });
  await page.getByLabel("Teacher ID").fill("17");
  await button("Assign teacher").click();
  await page.getByText("Teacher #17").waitFor();
  await page.locator('[name="studentId"]').selectOption(String((await added.json()).id));
  await button("Enroll student").click();
  await page.getByText("1 / 1 enrolled").waitFor();
  assert.ok(await button("Enroll student").isDisabled());
  await page.reload();
  await page.getByText("Teacher #17").waitFor();
  await page.setViewportSize({ width: 365, height: 800 });
  const withdraw = page.getByRole("button", { name: /Withdraw/ });
  await withdraw.waitFor();
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth));
  page.once("dialog", dialog => dialog.dismiss());
  await withdraw.click();
  await page.getByRole("link", { name: new RegExp(student) }).waitFor();
  page.once("dialog", dialog => dialog.accept());
  await withdraw.click();
  await page.getByText("0 / 1 enrolled").waitFor();
  await page.reload();
  await page.getByText("No students enrolled.").waitFor();
});
