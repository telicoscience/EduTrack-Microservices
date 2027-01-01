import { test } from "./browser.js";
test("artifact-probe", async (t, page) => {
  await page.setContent("<h1>Synthetic failure capture</h1>");
  throw new Error("Intentional artifact check");
});
