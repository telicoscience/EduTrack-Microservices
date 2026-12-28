import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  DRAFT_KEY_PREFIX,
  buildDraftKey,
  clearAllGradeDrafts,
  clearAssignmentDrafts,
  clearScopedDrafts,
  computeClassGridSummary,
  loadScopedDrafts,
  parseBatchPaste,
  parseGridScore,
  saveScopedDrafts,
} from "../src/domain/gradeDraftStore.js";
import {
  createInitialWorkspaceState,
  teacherWorkspaceReducer,
} from "../src/domain/teacherWorkspaceState.js";

function createMemoryStorage() {
  const map = new Map();
  return {
    get length() {
      return map.size;
    },
    key(index) {
      return Array.from(map.keys())[index] ?? null;
    },
    getItem(key) {
      return map.has(key) ? map.get(key) : null;
    },
    setItem(key, value) {
      map.set(key, String(value));
    },
    removeItem(key) {
      map.delete(key);
    },
  };
}

describe("gradeDraftStore", () => {
  it("scopes drafts strictly by userId, assignmentId and activityId", () => {
    const storage = createMemoryStorage();
    saveScopedDrafts(storage, 10, 101, 501, { 1: "8.5", 2: "0" });
    saveScopedDrafts(storage, 10, 102, 501, { 1: "4.0" });
    saveScopedDrafts(storage, 99, 101, 501, { 1: "9.5" });

    assert.equal(buildDraftKey(10, 101, 501), `${DRAFT_KEY_PREFIX}10:101:501`);
    assert.deepEqual(loadScopedDrafts(storage, 10, 101, 501), { 1: "8.5", 2: "0" });
    assert.deepEqual(loadScopedDrafts(storage, 10, 102, 501), { 1: "4.0" });
    assert.deepEqual(loadScopedDrafts(storage, 99, 101, 501), { 1: "9.5" });
    assert.deepEqual(loadScopedDrafts(storage, 10, 101, 999), {});
  });

  it("clears scoped activity drafts, assignment drafts, and all drafts on sign-out without touching unrelated keys", () => {
    const storage = createMemoryStorage();
    storage.setItem("edutrack_pref", "keep-me");
    saveScopedDrafts(storage, 10, 101, 501, { 1: "7.0" });
    saveScopedDrafts(storage, 10, 101, 502, { 1: "8.0" });
    saveScopedDrafts(storage, 10, 102, 501, { 2: "6.5" });

    clearScopedDrafts(storage, 10, 101, 501);
    assert.deepEqual(loadScopedDrafts(storage, 10, 101, 501), {});
    assert.deepEqual(loadScopedDrafts(storage, 10, 101, 502), { 1: "8.0" });

    clearAssignmentDrafts(storage, 10, 101);
    assert.deepEqual(loadScopedDrafts(storage, 10, 101, 502), {});
    assert.deepEqual(loadScopedDrafts(storage, 10, 102, 501), { 2: "6.5" });

    clearAllGradeDrafts(storage);
    assert.deepEqual(loadScopedDrafts(storage, 10, 102, 501), {});
    assert.equal(storage.getItem("edutrack_pref"), "keep-me");
  });

  it("distinguishes blank (null) from explicit zero (0) and enforces maxScore bounds", () => {
    assert.deepEqual(parseGridScore("", 10), { valid: true, value: null, error: "" });
    assert.deepEqual(parseGridScore("   ", 10), { valid: true, value: null, error: "" });
    assert.deepEqual(parseGridScore("0", 10), { valid: true, value: 0, error: "" });
    assert.deepEqual(parseGridScore("0,00", 10), { valid: true, value: 0, error: "" });
    assert.deepEqual(parseGridScore("7,25", 10), { valid: true, value: 7.25, error: "" });

    assert.equal(parseGridScore("-1", 10).valid, false);
    assert.equal(parseGridScore("10.5", 10).valid, false);
    assert.equal(parseGridScore("abc", 10).valid, false);
  });

  it("computes provisional mean excluding missing grades while keeping explicit zeros", () => {
    const summary = computeClassGridSummary(
      [
        { inputValue: "8.0", syncState: "SYNCED", serverGrade: { status: "PUBLISHED" } },
        { inputValue: "0", syncState: "PENDING_DRAFT", serverGrade: { status: "DRAFT" } },
        { inputValue: "", syncState: "SYNCED", serverGrade: null },
        { inputValue: "7.0", syncState: "CONFLICT", serverGrade: { status: "DRAFT" } },
      ],
      6
    );
    assert.equal(summary.totalStudents, 4);
    assert.equal(summary.gradedCount, 3);
    assert.equal(summary.missingCount, 1);
    assert.equal(summary.zeroCount, 1);
    assert.equal(summary.publishedCount, 1);
    assert.equal(summary.draftCount, 2);
    assert.equal(summary.pendingSyncCount, 1);
    assert.equal(summary.conflictCount, 1);
    assert.equal(summary.provisionalMean, 5);
    assert.equal(summary.provisionalPassingCount, 2);
  });

  it("upserts confirmed server grades into Teacher Workspace state in place", () => {
    let state = createInitialWorkspaceState(101, "grades");
    state = teacherWorkspaceReducer(state, {
      type: "LOAD_SUCCESS",
      requestToken: 0,
      assignmentId: 101,
      payload: {
        roster: [{ id: 1, studentId: 501 }],
        activities: [{ id: 701, title: "Midterm" }],
        grades: [{ id: 801, studentId: 501, activityId: 701, score: 6, status: "DRAFT", version: 0 }],
        analytics: null,
      },
    });

    state = teacherWorkspaceReducer(state, {
      type: "UPSERT_GRADE",
      assignmentId: 101,
      grade: { id: 801, studentId: 501, activityId: 701, score: 8.5, status: "PUBLISHED", version: 1 },
    });
    assert.equal(state.grades.length, 1);
    assert.equal(state.grades[0].score, 8.5);
    assert.equal(state.grades[0].status, "PUBLISHED");

    // Ignores stale assignment grade
    state = teacherWorkspaceReducer(state, {
      type: "UPSERT_GRADE",
      assignmentId: 999,
      grade: { id: 802, studentId: 502, activityId: 701, score: 9, status: "DRAFT", version: 0 },
    });
    assert.equal(state.grades.length, 1);
  });

  it("reconciles batch paste by registration, defaults to filling empty cells only, and flags duplicates/invalid values", () => {
    const rows = [
      { sid: "1", registration: "2026-001", studentName: "Ana", inputValue: "" },
      { sid: "2", registration: "2026-002", studentName: "Bruno", inputValue: "8,0" },
      { sid: "3", registration: "2026-003", studentName: "Carla", inputValue: "" },
    ];
    const raw = [
      "2026-001;7,5",
      "2026-001;9,0",
      "2026-002;6,5",
      "2026-003;11,0",
      "2026-999;8,0",
    ].join("\n");

    const preview = parseBatchPaste(raw, rows, { overwriteExisting: false, maxScore: 10 });
    assert.equal(preview.matched.length, 1);
    assert.equal(preview.matched[0].sid, "1");
    assert.equal(preview.matched[0].numericValue, 7.5);
    assert.equal(preview.duplicates.length, 1);
    assert.equal(preview.skippedExisting.length, 1);
    assert.equal(preview.invalid.length, 1);
    assert.equal(preview.unmatched.length, 1);
  });
});
