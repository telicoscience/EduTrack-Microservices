import assert from "node:assert/strict";
import { mkdir } from "node:fs/promises";
import { env } from "node:process";
import { test as nodeTest } from "node:test";
import { chromium } from "playwright";

export function test(name, options, body) {
  if (typeof options === "function") {
    body = options;
    options = {};
  }
  return nodeTest(name, options, async (t) => {
    const browser = await chromium.launch({
      executablePath: env.CHROMIUM_PATH || undefined,
    });
    try {
      const context = await browser.newContext();
      await context.tracing.start({
        screenshots: true,
        snapshots: true,
        sources: true,
      });
      const page = await context.newPage();
      const errors = [];
      page.on("pageerror", (err) => errors.push(err.message));
      // Only the Vite origin and routes explicitly intercepted by the specs are allowed.
      const origin = new URL(env.EDUTRACK_WEB_URL || "http://localhost:5173")
        .origin;
      await context.route("**/*", (route) =>
        new URL(route.request().url()).origin === origin
          ? route.continue()
          : route.abort(),
      );
      try {
        await body(t, page);
        assert.deepEqual(errors, []);
        assert.ok(
          await page.evaluate(
            () => document.documentElement.scrollWidth <= innerWidth,
          ),
          "Page overflow",
        );
        await context.tracing.stop();
      } catch (error) {
        const dir =
          "test-results/" + name.replace(/[^a-z0-9]+/gi, "-").slice(0, 75);
        await mkdir(dir, { recursive: true });
        await page
          .screenshot({
            path: dir + "/failure.png",
            fullPage: true,
            timeout: 5000,
          })
          .catch((e) => t.diagnostic(e.message));
        await context.tracing.stop({ path: dir + "/trace.zip" });
        throw error;
      }
    } finally {
      await browser.close();
    }
  });
}
