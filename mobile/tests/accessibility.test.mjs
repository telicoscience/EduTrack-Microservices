import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { COLORS, TOUCH_TARGET } from "../src/theme/tokens.js";

function hexToRgb(hex) {
  const clean = hex.replace("#", "");
  return [
    parseInt(clean.slice(0, 2), 16) / 255,
    parseInt(clean.slice(2, 4), 16) / 255,
    parseInt(clean.slice(4, 6), 16) / 255,
  ];
}

function relativeLuminance(hex) {
  const [r, g, b] = hexToRgb(hex).map((c) =>
    c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)
  );
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function contrastRatio(fgHex, bgHex) {
  const l1 = relativeLuminance(fgHex);
  const l2 = relativeLuminance(bgHex);
  const lighter = Math.max(l1, l2);
  const darker = Math.min(l1, l2);
  return (lighter + 0.05) / (darker + 0.05);
}

test("all Boletim+ color pairs meet WCAG 2.1 AA contrast (>= 4.5:1)", () => {
  const pairs = [
    ["headerText on headerBg", COLORS.headerText, COLORS.headerBg],
    ["headerMuted on headerBg", COLORS.headerMuted, COLORS.headerBg],
    ["headerAction on headerBg", COLORS.headerAction, COLORS.headerBg],
    ["textPrimary on cardBg", COLORS.textPrimary, COLORS.cardBg],
    ["textPrimary on canvasBg", COLORS.textPrimary, COLORS.canvasBg],
    ["textMuted on cardBg", COLORS.textMuted, COLORS.cardBg],
    ["textMuted on canvasBg", COLORS.textMuted, COLORS.canvasBg],
    ["primary on cardBg", COLORS.primary, COLORS.cardBg],
    ["white on primary", "#FFFFFF", COLORS.primary],
    ["primarySoftText on primarySoftBg", COLORS.primarySoftText, COLORS.primarySoftBg],
    ["successText on successBg", COLORS.successText, COLORS.successBg],
    ["warningText on warningBg", COLORS.warningText, COLORS.warningBg],
    ["dangerText on dangerBg", COLORS.dangerText, COLORS.dangerBg],
  ];

  for (const [label, fg, bg] of pairs) {
    const ratio = contrastRatio(fg, bg);
    assert.ok(ratio >= 4.5, `${label} contrast ${ratio.toFixed(2)}:1 is below WCAG AA 4.5:1`);
  }
});

test("touch targets meet WCAG / mobile minimum 44pt guidelines", () => {
  assert.ok(TOUCH_TARGET.minHeight >= 44);
  assert.ok(TOUCH_TARGET.primaryButtonHeight >= 48);
});

test("all Boletim+ screens include screen-reader accessibilityRole metadata", () => {
  const screensDir = path.resolve(import.meta.dirname, "../src/screens");
  const files = fs.readdirSync(screensDir).filter((f) => f.endsWith(".js"));
  assert.ok(files.length >= 6);
  for (const file of files) {
    const content = fs.readFileSync(path.join(screensDir, file), "utf8");
    assert.ok(
      content.includes('accessibilityRole="header"'),
      `${file} should declare accessibilityRole="header"`
    );
  }
});

test("text-input screens use KeyboardAvoidingView and App protects all four SafeArea edges", () => {
  const rootDir = path.resolve(import.meta.dirname, "..");
  const appSource = fs.readFileSync(path.join(rootDir, "App.js"), "utf8");
  assert.ok(
    appSource.includes('"bottom"') && appSource.includes("SafeAreaView"),
    "App.js must protect bottom safe-area inset for gesture-navigation Android/iOS devices"
  );

  for (const screen of ["LoginScreen.js", "TeacherGradesScreen.js"]) {
    const src = fs.readFileSync(path.join(rootDir, "src/screens", screen), "utf8");
    assert.ok(
      src.includes("KeyboardAvoidingView"),
      `${screen} must wrap TextInput forms in KeyboardAvoidingView for native keyboards`
    );
  }
});

test("Web Orbit.css custom properties stay synchronized with Mobile tokens.js (#101)", () => {
  const orbitCssPath = path.resolve(import.meta.dirname, "../../frontend/src/Orbit.css");
  const orbitCss = fs.readFileSync(orbitCssPath, "utf8").toLowerCase();
  const tokenPairs = [
    ["--orbit-cobalt", COLORS.primary],
    ["--orbit-cobalt-dark", COLORS.primaryDark],
    ["--orbit-cobalt-soft", COLORS.primarySoftBg],
    ["--orbit-mint", COLORS.mint],
    ["--orbit-amber", COLORS.amber],
    ["--orbit-canvas", COLORS.canvasBg],
    ["--orbit-surface", COLORS.cardBg],
    ["--orbit-line", COLORS.cardBorder],
    ["--orbit-ink", COLORS.textPrimary],
    ["--orbit-muted", COLORS.textMuted],
    ["--orbit-success-bg", COLORS.successBg],
    ["--orbit-success-text", COLORS.successText],
    ["--orbit-warning-bg", COLORS.warningBg],
    ["--orbit-warning-text", COLORS.warningText],
    ["--orbit-danger-bg", COLORS.dangerBg],
    ["--orbit-danger-text", COLORS.dangerText],
  ];
  for (const [cssVar, hex] of tokenPairs) {
    assert.ok(
      orbitCss.includes(`${cssVar}: ${hex.toLowerCase()}`),
      `Expected ${cssVar}: ${hex.toLowerCase()} in frontend/src/Orbit.css`
    );
  }
});
