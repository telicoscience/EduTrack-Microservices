import assert from "node:assert/strict";
import test from "node:test";
import { env } from "node:process";
import { randomUUID } from "node:crypto";
import { chromium } from "playwright";

const cases = [
  {
    title: "Student", path: "/students",
    fields: { registration: "0001", cpf: "00000000000", guardianName: "Demo Guardian",
      grade: "8th", classGroup: "A", shift: "Morning", status: "Inactive", averageScore: "0" },
    change: { status: "Active", attendanceRate: "97.5" },
  },
  {
    title: "Classroom", path: "/classrooms",
    fields: { grade: "8th", schoolYear: "2026", shift: "Morning", capacity: "30" },
    change: { schoolYear: "2027", capacity: "28" },
  },
];

for (const { title, path, fields, change } of cases) {
  test(`${title} create, edit, reload, cancel deletion and delete`, async t => {
    const browser = await chromium.launch({ executablePath: env.CHROMIUM_PATH });
    t.after(() => browser.close());
    const page = await browser.newPage({ baseURL: "http://localhost:5173" });
    page.setDefaultTimeout(8000);
    const name = "Demo " + randomUUID().slice(0, 12);
    const row = page.getByRole("row").filter({ hasText: name });
    const input = field => page.locator(`input[name="${field}"]`);
    const button = label => page.getByRole("button", { name: label, exact: true });
    const link = label => page.getByRole("link", { name: label, exact: true });

    await page.goto("/login");
    await page.locator('input[name="email"]').fill("manager@edutrack.local");
    await page.locator('input[name="password"]').fill("Manager123!");
    await button("Sign in").click();
    await page.waitForURL("http://localhost:5173/");
    await button("Sign out").waitFor();

    await page.goto(path);
    await link("Add " + title).click();
    await input("name").fill("   ");
    for (const [key, value] of Object.entries(fields)) await input(key).fill(value);
    await button("Create " + title).click();
    await page.getByText("Enter a name.").waitFor();
    await input("name").fill(name);
    await button("Create " + title).click();
    await row.waitFor();
    if (title === "Student") {
      await link("Search").click();
      await page.getByLabel("Student name").fill(name);
      await button("Search").click();
      await row.getByText("Inactive").waitFor();
      await row.getByText("View Details").click();
      await page.getByRole("heading", { name }).waitFor();
      await link("Edit Student").click();
      assert.equal(await input("attendanceRate").inputValue(), "");
    } else {
      await row.getByText("Edit").click();
    }
    for (const [key, value] of Object.entries(fields)) {
      assert.equal(await input(key).inputValue(), value);
    }
    for (const [key, value] of Object.entries(change)) await input(key).fill(value);
    await button("Save Changes").click();
    await row.waitFor();
    await page.reload();
    await row.getByText("Edit").click();
    const editUrl = page.url();
    for (const [key, value] of Object.entries({ ...fields, ...change })) {
      assert.equal(await input(key).inputValue(), value);
    }
    await link("Cancel").click();

    const remove = row.getByRole("button", { name: "Delete" });
    page.once("dialog", dialog => dialog.dismiss());
    await remove.click();
    await page.reload();
    await row.waitFor();
    page.once("dialog", dialog => dialog.accept());
    const deletion = page.waitForResponse(response => response.request().method() === "DELETE");
    await remove.click();
    assert.ok((await deletion).ok());
    await row.waitFor({ state: "detached" });
    await page.goto(editUrl);
    assert.match(await page.getByRole("alert").innerText(), /not found/i);
  });
}
