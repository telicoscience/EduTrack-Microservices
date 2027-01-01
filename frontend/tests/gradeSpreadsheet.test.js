import test from "node:test";
import assert from "node:assert/strict";
import {
  buildAnnualSpreadsheetRows,
  computeTermCellFromGrades,
  mapAuthorizedTermAssignments,
  resolveYearPeriods,
} from "../src/domain/gradeSpreadsheet.js";

test("resolveYearPeriods orders four bimesters chronologically and adapts to semester schedules", () => {
  const periods = {
    4: { id: 4, code: "2026-B4", name: "4º Bimestre", schoolYear: 2026, startDate: "2026-10-01", status: "PLANNED" },
    2: { id: 2, code: "2026-B2", name: "2º Bimestre", schoolYear: 2026, startDate: "2026-04-15", status: "ACTIVE" },
    1: { id: 1, code: "2026-B1", name: "1º Bimestre", schoolYear: 2026, startDate: "2026-02-01", status: "CLOSED" },
    3: { id: 3, code: "2026-B3", name: "3º Bimestre", schoolYear: 2026, startDate: "2026-08-01", status: "PLANNED" },
    9: { id: 9, code: "2025-B1", name: "1º Bimestre 2025", schoolYear: 2025, startDate: "2025-02-01", status: "CLOSED" },
  };
  const cols = resolveYearPeriods({ id: 10, academicPeriodId: 2, schoolYear: 2026 }, periods);
  assert.deepEqual(cols.map((c) => c.shortLabel), ["1º bim.", "2º bim.", "3º bim.", "4º bim."]);
  assert.equal(cols[0].closed, true);
  assert.equal(cols[1].closed, false);

  const semPeriods = {
    20: { id: 20, code: "2026-S2", name: "2º Semestre", schoolYear: 2026, startDate: "2026-08-01", status: "PLANNED" },
    19: { id: 19, code: "2026-S1", name: "1º Semestre", schoolYear: 2026, startDate: "2026-02-01", status: "ACTIVE" },
  };
  const semCols = resolveYearPeriods({ id: 11, academicPeriodId: 19, schoolYear: 2026 }, semPeriods);
  assert.deepEqual(semCols.map((c) => c.shortLabel), ["1º sem.", "2º sem."]);
});

test("computeTermCellFromGrades distinguishes zero, missing, excused, closed, and unauthorized terms", () => {
  const zeroCell = computeTermCellFromGrades([{ score: 0, excused: false, activityType: "EXAM", status: "PUBLISHED" }]);
  assert.equal(zeroCell.kind, "ZERO");
  assert.equal(zeroCell.display, "0,0");

  const missingCell = computeTermCellFromGrades([{ score: null, excused: false, activityType: "EXAM", status: "DRAFT" }]);
  assert.equal(missingCell.kind, "MISSING");
  assert.equal(missingCell.display, "—");

  const excusedCell = computeTermCellFromGrades([{ score: null, excused: true, activityType: "EXAM", status: "PUBLISHED" }]);
  assert.equal(excusedCell.kind, "EXCUSED");
  assert.equal(excusedCell.display, "Disp.");

  const closedCell = computeTermCellFromGrades(
    [{ score: 8, excused: false, activityType: "EXAM", status: "PUBLISHED" }],
    { closed: true, authorized: true }
  );
  assert.equal(closedCell.editable, false);
  assert.match(closedCell.explanation, /encerrado/i);

  const lockedCell = computeTermCellFromGrades([], { closed: false, authorized: false });
  assert.equal(lockedCell.editable, false);
  assert.equal(lockedCell.display, "N/A");
});

test("buildAnnualSpreadsheetRows never silently averages partial terms and supports authoritative annual fixtures with/without recovery", () => {
  const yearPeriods = [
    { periodId: 1, shortLabel: "1º bim.", closed: true },
    { periodId: 2, shortLabel: "2º bim.", closed: false },
    { periodId: 3, shortLabel: "3º bim.", closed: false },
    { periodId: 4, shortLabel: "4º bim.", closed: false },
  ];
  const authorizedByPeriodId = mapAuthorizedTermAssignments(
    { id: 102, classroomId: 11, subjectId: 21, academicPeriodId: 2 },
    [
      { id: 101, classroomId: 11, subjectId: 21, academicPeriodId: 1 },
      { id: 102, classroomId: 11, subjectId: 21, academicPeriodId: 2 },
      // Notice period 3 & 4 NOT assigned to this teacher -> must stay locked
    ],
    yearPeriods
  );

  // Partial year without authoritative annual endpoint -> MUST remain Pendente (never silently average!)
  const partialRows = buildAnnualSpreadsheetRows({
    roster: [
      { studentId: 1 },
      { studentId: 2 },
    ],
    studentsLookup: {
      1: { id: 1, name: "Ana Silva", registration: "2026-001" },
      2: { id: 2, name: "Ana Silva", registration: "2026-002" },
    },
    yearPeriods,
    authorizedByPeriodId,
    gradesByPeriodId: {
      1: [{ studentId: 1, score: 8.0, activityType: "EXAM", status: "PUBLISHED" }],
      2: [{ studentId: 1, score: 7.0, activityType: "EXAM", status: "PUBLISHED" }],
    },
  });

  assert.equal(partialRows[0].isDuplicateName, true);
  assert.equal(partialRows[0].registration, "2026-001");
  assert.equal(partialRows[1].registration, "2026-002");
  assert.equal(partialRows[0].termCells[0].editable, false); // closed 1º bim.
  assert.equal(partialRows[0].termCells[1].editable, true);  // open 2º bim.
  assert.equal(partialRows[0].termCells[2].editable, false); // unauthorized 3º bim.
  assert.equal(partialRows[0].annualCell.display, "Pendente");
  assert.equal(partialRows[0].finalCell.display, "Pendente");

  // Authoritative closed-year fixture with and without recovery
  const annualRows = buildAnnualSpreadsheetRows({
    roster: [{ studentId: 1 }, { studentId: 2 }],
    studentsLookup: {
      1: { id: 1, name: "Ana Silva", registration: "2026-001" },
      2: { id: 2, name: "Bruno Costa", registration: "2026-002" },
    },
    yearPeriods,
    authorizedByPeriodId,
    annualResultsByStudent: {
      1: { annualAverage: 7.0, recoveryScore: null, finalAverage: 7.0 },
      2: { annualAverage: 5.0, recoveryScore: 7.5, finalAverage: 6.3 },
    },
    passingScore: 6,
  });

  assert.equal(annualRows[0].annualCell.display, "7,0");
  assert.equal(annualRows[0].recoveryCell.display, "N/A");
  assert.equal(annualRows[0].finalCell.display, "7,0");

  assert.equal(annualRows[1].annualCell.display, "5,0");
  assert.equal(annualRows[1].recoveryCell.display, "7,5");
  assert.equal(annualRows[1].finalCell.display, "6,3");
});
