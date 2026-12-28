import test from "node:test";
import assert from "node:assert/strict";
import {
  formatScore,
  guardianReportReducer,
  initialGuardianReportState,
  parseGradeInput,
  summarizeClassPerformance,
} from "../src/domain/academicHelpers.js";

test("parseGradeInput preserves blank as null distinctly from explicit zero", () => {
  assert.deepEqual(parseGradeInput("", 10), { valid: true, score: null, error: null });
  assert.deepEqual(parseGradeInput("   ", 10), { valid: true, score: null, error: null });
  assert.deepEqual(parseGradeInput("0", 10), { valid: true, score: 0, error: null });
  assert.deepEqual(parseGradeInput("0,0", 10), { valid: true, score: 0, error: null });
  assert.deepEqual(parseGradeInput("7,55", 10), { valid: true, score: 7.55, error: null });

  assert.equal(parseGradeInput("-1", 10).valid, false);
  assert.equal(parseGradeInput("10,5", 10).valid, false);
  assert.equal(parseGradeInput("abc", 10).valid, false);
});

test("formatScore formats explicit zero distinctly from pending null", () => {
  assert.equal(formatScore(null, 1), "—");
  assert.equal(formatScore(undefined, 1), "—");
  assert.equal(formatScore(0, 1), "0.0");
  assert.equal(formatScore(7.5, 2), "7.50");
});

test("guardianReportReducer clears cached report on dependent switch and ignores stale responses", () => {
  const pedro = { studentId: 1, studentName: "Pedro Ferreira" };
  const julia = { studentId: 2, studentName: "Júlia Ferreira" };

  let state = guardianReportReducer(initialGuardianReportState, {
    type: "SELECT_DEPENDENT",
    dependent: pedro,
  });
  assert.equal(state.requestToken, 1);
  assert.equal(state.reportCard, null);
  assert.equal(state.loading, true);

  state = guardianReportReducer(state, {
    type: "LOAD_SUCCESS",
    requestToken: 1,
    reportCard: { studentId: 1, studentName: "Pedro Ferreira", subjects: [{ subjectId: 10 }] },
  });
  assert.equal(state.reportCard.studentId, 1);
  assert.equal(state.loading, false);

  // Switch to Júlia -> Pedro's reportCard MUST be cleared synchronously
  state = guardianReportReducer(state, {
    type: "SELECT_DEPENDENT",
    dependent: julia,
  });
  assert.equal(state.requestToken, 2);
  assert.equal(state.selectedDependent.studentId, 2);
  assert.equal(state.reportCard, null);
  assert.equal(state.loading, true);

  // Stale response from Pedro (token 1) MUST be discarded and never displayed under Júlia's name
  state = guardianReportReducer(state, {
    type: "LOAD_SUCCESS",
    requestToken: 1,
    reportCard: { studentId: 1, studentName: "Pedro Ferreira", subjects: [{ subjectId: 10 }] },
  });
  assert.equal(state.reportCard, null);
  assert.equal(state.loading, true);

  // Valid response for Júlia (token 2) updates state cleanly
  state = guardianReportReducer(state, {
    type: "LOAD_SUCCESS",
    requestToken: 2,
    reportCard: { studentId: 2, studentName: "Júlia Ferreira", subjects: [{ subjectId: 20 }] },
  });
  assert.equal(state.reportCard.studentId, 2);
  assert.equal(state.loading, false);
});

test("summarizeClassPerformance separates zero scores from missing grades", () => {
  const enrollments = [{ studentId: 1 }, { studentId: 2 }, { studentId: 3 }];
  const students = new Map([
    [1, { id: 1, name: "Ana Silva" }],
    [2, { id: 2, name: "Bruno Costa" }],
    [3, { id: 3, name: "Carla Souza" }],
  ]);
  const grades = [
    { studentId: 1, score: 8.0 },
    { studentId: 1, score: 6.0 },
    { studentId: 2, score: 0.0 },
    { studentId: 2, score: 4.0 },
    { studentId: 3, score: null }, // pending
  ];

  const summary = summarizeClassPerformance(enrollments, students, grades, 2);
  assert.equal(summary.totalStudents, 3);
  assert.equal(summary.studentsWithPendingGrades, 1);
  assert.equal(summary.isProvisional, true);
  assert.equal(summary.classAverage, 4.5); // (7.0 + 2.0) / 2, pending student excluded

  const bruno = summary.rows.find((r) => r.studentId === 2);
  assert.equal(bruno.average, 2.0);
  assert.equal(bruno.zeroCount, 1);
  assert.equal(bruno.hasPendingGrades, false);

  const carla = summary.rows.find((r) => r.studentId === 3);
  assert.equal(carla.average, null);
  assert.equal(carla.hasPendingGrades, true);
  assert.equal(carla.missingCount, 2);
});

test("summarizeClassPerformance excludes excused assessments from pending counts and denominator", () => {
  const enrollments = [{ studentId: 1 }];
  const students = new Map([[1, { id: 1, name: "Ana Silva" }]]);
  const grades = [
    { studentId: 1, score: 8.0, excused: false },
    { studentId: 1, score: null, excused: true },
  ];

  const summary = summarizeClassPerformance(enrollments, students, grades, 2);
  assert.equal(summary.rows[0].average, 8.0);
  assert.equal(summary.rows[0].excusedCount, 1);
  assert.equal(summary.rows[0].missingCount, 0);
  assert.equal(summary.rows[0].hasPendingGrades, false);
});
