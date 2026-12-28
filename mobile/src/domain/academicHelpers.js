// Pure academic presentation, score parsing, and guardian state-hygiene helpers.
// Explicitly distinguishes null (pending/missing) from 0.00 (explicit zero).

export function formatScore(value, decimals = 1) {
  if (value === null || value === undefined || value === "") {
    return "—";
  }
  const num = Number(value);
  if (Number.isNaN(num)) {
    return "—";
  }
  return num.toFixed(decimals);
}

/**
 * Parses a teacher-entered grade string.
 * - Blank / whitespace => { valid: true, score: null } (pending, NEVER coerced to 0)
 * - Numeric (supports comma or dot, e.g. "0", "0,0", "7.5", "7,5") => validates [0, maxScore]
 */
export function parseGradeInput(raw, maxScore = 10) {
  if (raw === null || raw === undefined) {
    return { valid: true, score: null, error: null };
  }
  const trimmed = String(raw).trim();
  if (trimmed === "") {
    return { valid: true, score: null, error: null };
  }
  const normalized = trimmed.replace(",", ".");
  if (!/^-?\d+(\.\d{1,2})?$/.test(normalized)) {
    return {
      valid: false,
      score: null,
      error: "Enter a number with up to two decimal places, such as 7.5 or 0.",
    };
  }
  const numeric = Number(normalized);
  if (numeric < 0) {
    return { valid: false, score: null, error: "Grades cannot be negative." };
  }
  const limit = Number(maxScore ?? 10);
  if (numeric > limit) {
    return {
      valid: false,
      score: null,
      error: `The maximum grade is (${formatScore(limit)}).`,
    };
  }
  return { valid: true, score: Number(numeric.toFixed(2)), error: null };
}

export function translateAcademicResult(result) {
  switch (result) {
    case "APPROVED":
      return { label: "Passed", tone: "success" };
    case "RECOVERY_REQUIRED":
      return { label: "Recovery required", tone: "warning" };
    case "FAILED":
      return { label: "Failed", tone: "danger" };
    case "IN_PROGRESS":
    default:
      return { label: "In progress", tone: "info" };
  }
}

export function translatePublicationStatus(status) {
  return status === "FINAL"
    ? { label: "Final result", shortLabel: "Final", tone: "success" }
    : { label: "Provisional result", shortLabel: "Provisional", tone: "info" };
}

export function translateRole(role) {
  switch (role) {
    case "TEACHER":
      return "TEACHER";
    case "STUDENT":
      return "STUDENT";
    case "GUARDIAN":
      return "GUARDIAN";
    case "MANAGER":
      return "MANAGER";
    default:
      return role || "";
  }
}

export function buildSubjectNameMap(subjects = []) {
  const map = new Map();
  for (const subject of subjects) {
    map.set(subject.id, subject.name || subject.code || `Subject #${subject.id}`);
  }
  return map;
}

export function buildPeriodNameMap(periods = []) {
  const map = new Map();
  for (const period of periods) {
    map.set(period.id, period.name || period.code || `Period #${period.id}`);
  }
  return map;
}

/**
 * Pure reducer for Guardian dependent switching.
 * Guarantees docs/guardian-access-policy.md §4.5:
 * selecting another dependent IMMEDIATELY clears the previous reportCard and error
 * so one dependent's grades can never be displayed under another dependent's name.
 */
export const initialGuardianReportState = {
  selectedDependent: null,
  reportCard: null,
  loading: false,
  error: null,
  requestToken: 0,
};

export function guardianReportReducer(state, action) {
  switch (action.type) {
    case "SELECT_DEPENDENT":
      return {
        selectedDependent: action.dependent,
        reportCard: null,
        loading: Boolean(action.dependent),
        error: null,
        requestToken: state.requestToken + 1,
      };
    case "LOAD_SUCCESS":
      if (action.requestToken !== state.requestToken) {
        return state; // Ignore stale response from previous dependent!
      }
      return {
        ...state,
        reportCard: action.reportCard,
        loading: false,
        error: null,
      };
    case "LOAD_ERROR":
      if (action.requestToken !== state.requestToken) {
        return state;
      }
      return {
        ...state,
        reportCard: null,
        loading: false,
        error: action.error,
      };
    case "RESET":
      return { ...initialGuardianReportState, requestToken: state.requestToken + 1 };
    default:
      return state;
  }
}

/**
 * Computes class performance summary from enrolled students and grades.
 * Explicitly separates zero scores (0.00) from missing/pending grades (null).
 */
export function summarizeClassPerformance(enrollments = [], studentsById = new Map(), grades = [], expectedActivityCount = 0) {
  const gradesByStudent = new Map();
  for (const grade of grades) {
    if (!gradesByStudent.has(grade.studentId)) {
      gradesByStudent.set(grade.studentId, []);
    }
    gradesByStudent.get(grade.studentId).push(grade);
  }

  const rows = enrollments.map((enr) => {
    const student = studentsById.get(enr.studentId);
    const studentGrades = gradesByStudent.get(enr.studentId) || [];
    const excusedCount = studentGrades.filter((g) => Boolean(g.excused)).length;
    const nonExcusedGrades = studentGrades.filter((g) => !g.excused);
    const scored = nonExcusedGrades.filter((g) => g.score !== null && g.score !== undefined);
    const zeroCount = scored.filter((g) => Number(g.score) === 0).length;
    const effectiveExpected = Math.max(expectedActivityCount - excusedCount, 0);
    const missingFromExpected = Math.max(effectiveExpected - scored.length, 0);
    const explicitPending = nonExcusedGrades.filter((g) => g.score === null || g.score === undefined).length;
    const missingCount = Math.max(missingFromExpected, explicitPending);

    const average =
      scored.length > 0
        ? Number((scored.reduce((acc, g) => acc + Number(g.score), 0) / scored.length).toFixed(2))
        : null;

    return {
      studentId: enr.studentId,
      studentName: student?.name || `Student #${enr.studentId}`,
      registration: student?.registration || null,
      average,
      gradedCount: scored.length,
      excusedCount,
      zeroCount,
      missingCount,
      hasPendingGrades: missingCount > 0 || (scored.length === 0 && excusedCount === 0),
    };
  });

  const validAverages = rows.filter((r) => r.average !== null).map((r) => r.average);
  const classAverage =
    validAverages.length > 0
      ? Number((validAverages.reduce((a, b) => a + b, 0) / validAverages.length).toFixed(2))
      : null;

  const isProvisional = rows.some((r) => r.hasPendingGrades) || expectedActivityCount === 0;

  return {
    classAverage,
    totalStudents: rows.length,
    studentsWithPendingGrades: rows.filter((r) => r.hasPendingGrades).length,
    isProvisional,
    rows,
  };
}
