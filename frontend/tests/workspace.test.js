import test from "node:test";
import assert from "node:assert/strict";
import {
  classifyHttpError,
  createInitialWorkspaceState,
  formatAssignmentContext,
  getBlockingModuleErrors,
  teacherWorkspaceReducer,
} from "../src/domain/teacherWorkspaceState.js";

test("formatAssignmentContext disambiguates two schools with identical 8o A and two subjects in the same class", () => {
  const lookups = {
    classrooms: {
      1: { id: 1, schoolCode: "NORTH", grade: "8th Grade", name: "A", shift: "Morning", schoolYear: 2026 },
      2: { id: 2, schoolCode: "SOUTH", grade: "8th Grade", name: "A", shift: "Afternoon", schoolYear: 2026 },
    },
    subjects: {
      10: { id: 10, code: "MAT-101", name: "Mathematics" },
      11: { id: 11, code: "SCI-101", name: "Science" },
    },
    periods: {
      100: { id: 100, code: "2026-S1", name: "1st Semester", schoolYear: 2026 },
    },
  };

  const northMath = formatAssignmentContext(
    { id: 1, classroomId: 1, subjectId: 10, academicPeriodId: 100 },
    lookups
  );
  const northScience = formatAssignmentContext(
    { id: 2, classroomId: 1, subjectId: 11, academicPeriodId: 100 },
    lookups
  );
  const southMath = formatAssignmentContext(
    { id: 3, classroomId: 2, subjectId: 10, academicPeriodId: 100 },
    lookups
  );

  assert.notEqual(northMath.optionLabel, southMath.optionLabel);
  assert.notEqual(northMath.optionLabel, northScience.optionLabel);
  assert.match(northMath.optionLabel, /Escola NORTH/);
  assert.match(southMath.optionLabel, /Escola SOUTH/);
  assert.match(northScience.optionLabel, /Science \(SCI-101\)/);
});

test("switching classes clears stale data synchronously, keeps activeModule open, and ignores late responses", () => {
  let state = createInitialWorkspaceState(null, "roster");
  state = teacherWorkspaceReducer(state, { type: "REQUEST_SWITCH_CLASS", assignmentId: 10 });
  const tokenClassA = state.requestToken;
  assert.equal(state.activeAssignmentId, 10);
  assert.equal(state.activeModule, "roster");
  assert.equal(state.loading, true);

  // Load class A data
  state = teacherWorkspaceReducer(state, {
    type: "LOAD_SUCCESS",
    requestToken: tokenClassA,
    assignmentId: 10,
    payload: {
      roster: [{ id: 1, studentId: 101 }],
      activities: [{ id: 50, title: "Math Quiz" }],
      grades: [{ id: 90, score: 8 }],
      analytics: { meanScore: 8 },
    },
  });
  assert.equal(state.loading, false);
  assert.equal(state.roster.length, 1);

  // Switch to class B: activeModule MUST remain 'roster', stale rows MUST be cleared immediately
  state = teacherWorkspaceReducer(state, { type: "REQUEST_SWITCH_CLASS", assignmentId: 20 });
  const tokenClassB = state.requestToken;
  assert.equal(state.activeAssignmentId, 20);
  assert.equal(state.activeModule, "roster");
  assert.equal(state.roster, null);
  assert.equal(state.activities, null);
  assert.equal(state.grades, null);
  assert.equal(state.analytics, null);
  assert.ok(tokenClassB > tokenClassA);

  // Late response from class A arrives AFTER switching to class B -> MUST be ignored!
  state = teacherWorkspaceReducer(state, {
    type: "LOAD_SUCCESS",
    requestToken: tokenClassA,
    assignmentId: 10,
    payload: { roster: [{ id: 999, studentId: 101 }], activities: [], grades: [], analytics: null },
  });
  assert.equal(state.roster, null);
  assert.equal(state.loading, true);

  // Fresh response for class B arrives -> applied cleanly
  state = teacherWorkspaceReducer(state, {
    type: "LOAD_SUCCESS",
    requestToken: tokenClassB,
    assignmentId: 20,
    payload: { roster: [{ id: 2, studentId: 202 }], activities: [], grades: [], analytics: null },
  });
  assert.equal(state.loading, false);
  assert.deepEqual(state.roster, [{ id: 2, studentId: 202 }]);
});

test("unsaved edits guard holds pending switch until Stay or Discard is chosen", () => {
  let state = createInitialWorkspaceState(10, "grades");
  state = teacherWorkspaceReducer(state, { type: "SET_DIRTY", dirty: true });

  // Attempt to switch while dirty -> opens pendingSwitch dialog without switching yet
  state = teacherWorkspaceReducer(state, { type: "REQUEST_SWITCH_CLASS", assignmentId: 20 });
  assert.equal(state.activeAssignmentId, 10);
  assert.equal(state.pendingSwitchAssignmentId, 20);
  assert.equal(state.isDirty, true);

  // Stay -> cancels switch and preserves dirty draft
  state = teacherWorkspaceReducer(state, { type: "CANCEL_SWITCH" });
  assert.equal(state.activeAssignmentId, 10);
  assert.equal(state.pendingSwitchAssignmentId, null);
  assert.equal(state.isDirty, true);

  // Try again and Discard -> switches cleanly and clears dirty flag
  state = teacherWorkspaceReducer(state, { type: "REQUEST_SWITCH_CLASS", assignmentId: 20 });
  state = teacherWorkspaceReducer(state, { type: "CONFIRM_DISCARD_AND_SWITCH" });
  assert.equal(state.activeAssignmentId, 20);
  assert.equal(state.pendingSwitchAssignmentId, null);
  assert.equal(state.isDirty, false);
  assert.equal(state.loading, true);
});

test("selectedLessonDate stays synced across Attendance and Journal tabs and resets on class switch", () => {
  let state = createInitialWorkspaceState(10, "attendance");
  state = teacherWorkspaceReducer(state, { type: "SET_LESSON_DATE", lessonDate: "2026-11-03" });
  assert.equal(state.selectedLessonDate, "2026-11-03");

  state = teacherWorkspaceReducer(state, { type: "SET_MODULE", module: "journal" });
  assert.equal(state.activeModule, "journal");
  assert.equal(state.selectedLessonDate, "2026-11-03");

  state = teacherWorkspaceReducer(state, { type: "REQUEST_SWITCH_CLASS", assignmentId: 20 });
  assert.equal(state.activeAssignmentId, 20);
  assert.equal(state.selectedLessonDate, "");
});

test("Issue #44: isolates per-resource 401/403 failures so Attendance stays accessible when Activities or Grades fail", () => {
  const err401 = Object.assign(new Error("Authentication required"), { status: 401 });
  const err403 = Object.assign(new Error("Forbidden"), { status: 403 });
  const err503 = Object.assign(new Error("Service unavailable"), { status: 503 });

  const classified401 = classifyHttpError(err401, "Avaliações (activity-service)");
  const classified403 = classifyHttpError(err403, "Notas (grade-service)");
  const classified503 = classifyHttpError(err503, "Indicadores (grade-service)");

  assert.equal(classified401.kind, "auth");
  assert.equal(classified401.status, 401);
  assert.equal(classified403.kind, "forbidden");
  assert.equal(classified403.status, 403);
  assert.equal(classified503.kind, "unavailable");

  const resourceErrors = {
    roster: null,
    activities: classified401,
    grades: classified403,
    analytics: classified503,
  };

  // Attendance, Journal, Plans, Roster, Reports and Closure are NOT blocked by activity/grade errors
  assert.deepEqual(getBlockingModuleErrors("attendance", resourceErrors), []);
  assert.deepEqual(getBlockingModuleErrors("journal", resourceErrors), []);
  assert.deepEqual(getBlockingModuleErrors("plans", resourceErrors), []);
  assert.deepEqual(getBlockingModuleErrors("roster", resourceErrors), []);
  assert.deepEqual(getBlockingModuleErrors("reports", resourceErrors), []);
  assert.deepEqual(getBlockingModuleErrors("closure", resourceErrors), []);

  // Activities module surfaces 401 specifically; Grades module surfaces 401 and 403 distinctly
  assert.equal(getBlockingModuleErrors("activities", resourceErrors).length, 1);
  assert.equal(getBlockingModuleErrors("activities", resourceErrors)[0].kind, "auth");
  assert.equal(getBlockingModuleErrors("grades", resourceErrors).length, 2);
  assert.deepEqual(
    getBlockingModuleErrors("grades", resourceErrors).map((e) => e.status),
    [401, 403]
  );
});
