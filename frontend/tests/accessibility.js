import AxeBuilder from "@axe-core/playwright";
import { writeFile, mkdir } from "node:fs/promises";
import assert from "node:assert/strict";

export function accessibility(page) {
  const failures = [],
    checks = [];
  async function audit(screen) {
    const original = page.viewportSize();
    for (const [width, zoom] of [
      [1440, 1],
      [360, 1],
      [320, 1],
      [720, 2],
    ]) {
      await page.setViewportSize({ width, height: Math.round(960 / zoom) });
      await page.evaluate(() => document.fonts.ready);
      // Start from the document, then use the real keyboard to reach the skip link.
      await page.locator("body").evaluate((body) => {
        body.tabIndex = -1;
        body.focus();
        body.removeAttribute("tabindex");
      });
      await page.keyboard.press("Tab");
      const focus = await page.evaluate(() => {
        const el = document.activeElement;
        const rect = el.getBoundingClientRect();
        const style = getComputedStyle(el);
        return (
          el.matches(".skip-link:focus-visible") &&
          rect.left >= 0 &&
          rect.right <= innerWidth &&
          rect.top >= 0 &&
          rect.bottom <= innerHeight &&
          style.outlineStyle !== "none" &&
          parseFloat(style.outlineWidth) >= 2
        );
      });
      await page.keyboard.press("Enter");
      const skip = await page.evaluate(
        () => document.activeElement.id === "main-content",
      );
      const result = await new AxeBuilder({ page })
        .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"])
        .analyze();
      const violations = result.violations.filter((v) =>
        ["critical", "serious"].includes(v.impact),
      );
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - innerWidth,
      );
      const issues = violations.map((v) => [
        v.id,
        v.nodes.slice(0, 3).map((n) => n.target),
        v.nodes[0].failureSummary,
      ]);
      if (!focus || !skip) issues.push(["keyboard", focus, skip]);
      checks.push({
        screen,
        width,
        zoom,
        focus,
        skip,
        overflow,
        passed: result.passes.length,
        manualReview: result.incomplete.map((v) => ({
          id: v.id,
          targets: v.nodes.map((n) => n.target),
        })),
        violations: result.violations.map((v) => [v.id, v.impact]),
      });
      if (overflow > 0) issues.push(["overflow", overflow]);
      if (issues.length) {
        console.log(screen, width, JSON.stringify(issues));
        failures.push({ screen, width, issues });
      }
    }
    await page.setViewportSize(original);
  }
  async function finish() {
    await mkdir("test-results", { recursive: true });
    await writeFile(
      "test-results/accessibility.json",
      JSON.stringify({ checks, failures }, null, 2),
    );
    const rows = checks
      .map(
        (c) =>
          `<tr><th>${c.screen}</th><td>${c.width}</td><td>${c.passed}</td><td>${c.violations.length}</td><td>${c.manualReview.length}</td><td>${c.overflow}</td><td>${c.focus && c.skip}</td></tr>`,
      )
      .join("");
    await writeFile(
      "test-results/accessibility.html",
      `<!doctype html><meta charset="utf-8"><title>EduTrack accessibility</title>
    <style>body{font:16px system-ui;color:#14234a;margin:3rem}td,th{padding:.5rem;border-bottom:1px solid #dae3f0;text-align:left}</style>
    <h1>EduTrack accessibility</h1><p>720 CSS pixels represent the layout at 200% of 1440. Manual checks remain necessary.</p>
    <table><thead><tr><th>Screen</th><th>CSS px</th><th>Passed</th><th>Violations</th><th>Manual review</th><th>Overflow px</th><th>Skip link</th></tr></thead><tbody>${rows}</tbody></table>`,
    );
    assert.equal(checks.length, 36);
    assert.equal(failures.length, 0, "See test-results/accessibility.json");
  }
  return { audit, finish };
}
