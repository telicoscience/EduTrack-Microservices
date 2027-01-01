import assert from "node:assert/strict";
import test from "node:test";
import {
  REPORT_PRINT_DISCLAIMER,
  buildReportCardDocument,
} from "../src/domain/reportCardDocument.js";

const FOUR_PERIODS = [
  { id: 1, code: "2026-B1", name: "1º Bimestre", schoolYear: 2026, sequence: 1, status: "CLOSED" },
  { id: 2, code: "2026-B2", name: "2º Bimestre", schoolYear: 2026, sequence: 2, status: "CLOSED" },
  { id: 3, code: "2026-B3", name: "3º Bimestre", schoolYear: 2026, sequence: 3, status: "CLOSED" },
  { id: 4, code: "2026-B4", name: "4º Bimestre", schoolYear: 2026, sequence: 4, status: "CLOSED" },
];

const SUBJECTS = [
  { id: 10, name: "Matemática" },
  { id: 11, name: "Ciências" },
  { id: 12, name: "Língua Portuguesa" },
];

const CLASSROOMS = [
  { id: 5, name: "B", grade: "8º Ano", shift: "Manhã", schoolYear: 2026, schoolCode: "HORIZONTE", schoolName: "E.M. Horizonte Azul" },
];

test("buildReportCardDocument maps 4-term annual report with and without recovery in alphabetical subject order", () => {
  const reportCard = {
    studentId: 101,
    studentName: "Helena Ribeiro",
    studentRegistration: "2026-0101",
    publishedOnly: true,
    publishedAt: "2026-12-10T15:00:00Z",
    subjects: [
      {
        classroomId: 5,
        subjectId: 10,
        academicPeriodId: 1,
        finalAverage: 5.5,
        regularAverage: 5.5,
        publicationStatus: "PUBLISHED",
        grades: [{ id: 1, studentId: 101, score: 5.5, status: "PUBLISHED" }],
      },
      {
        classroomId: 5,
        subjectId: 10,
        academicPeriodId: 2,
        finalAverage: 5.0,
        regularAverage: 5.0,
        publicationStatus: "PUBLISHED",
        grades: [{ id: 2, studentId: 101, score: 5.0, status: "PUBLISHED" }],
      },
      {
        classroomId: 5,
        subjectId: 10,
        academicPeriodId: 3,
        finalAverage: 6.0,
        regularAverage: 6.0,
        publicationStatus: "PUBLISHED",
        grades: [{ id: 3, studentId: 101, score: 6.0, status: "PUBLISHED" }],
      },
      {
        classroomId: 5,
        subjectId: 10,
        academicPeriodId: 4,
        finalAverage: 5.5,
        regularAverage: 5.5,
        publicationStatus: "PUBLISHED",
        grades: [{ id: 4, studentId: 101, score: 5.5, status: "PUBLISHED" }],
      },
      {
        classroomId: 5,
        subjectId: 11,
        academicPeriodId: 1,
        finalAverage: 8.5,
        regularAverage: 8.5,
        publicationStatus: "PUBLISHED",
        grades: [{ id: 5, studentId: 101, score: 8.5, status: "PUBLISHED" }],
      },
    ],
    annualResults: [
      {
        subjectId: 10,
        annualAverage: 5.5,
        recoveryScore: 7.5,
        finalAverage: 6.5,
        academicResult: "APPROVED_AFTER_RECOVERY",
        attendancePercentage: 92.5,
      },
    ],
  };

  const doc = buildReportCardDocument({
    studentId: 101,
    reportCard,
    subjectsCatalog: SUBJECTS,
    periodsCatalog: FOUR_PERIODS,
    classroomsCatalog: CLASSROOMS,
    attendanceSummary: {
      overallAttendancePercentage: 94.0,
      subjects: [{ subjectId: 11, attendancePercentage: 96.0 }],
    },
    publishedOnly: true,
  });

  assert.equal(doc.valid, true);
  assert.equal(doc.header.school, "E.M. Horizonte Azul");
  assert.equal(doc.header.studentName, "Helena Ribeiro");
  assert.equal(doc.header.studentRegistration, "2026-0101");
  assert.equal(doc.header.classroom, "8º Ano B");
  assert.equal(doc.header.shift, "Manhã");
  assert.equal(doc.header.academicYear, "2026");
  assert.equal(doc.printDisclaimer, REPORT_PRINT_DISCLAIMER);

  assert.deepEqual(
    doc.termColumns.map((c) => c.shortLabel),
    ["1º bim.", "2º bim.", "3º bim.", "4º bim."]
  );
  // Alphabetical order: Ciências before Matemática
  assert.deepEqual(
    doc.rows.map((r) => r.subjectName),
    ["Ciências", "Matemática"]
  );

  // Ciências has only 1st term -> NEVER silently averaged into annualAverage
  const sci = doc.rows[0];
  assert.equal(sci.termCells[0].formatted, "8,5");
  assert.equal(sci.termCells[1].formatted, "—");
  assert.equal(sci.annualAverageText, "Pendente");
  assert.equal(sci.finalAverageText, "Pendente");
  assert.equal(sci.attendanceText, "96%");
  assert.equal(sci.situation.label, "Em andamento");

  // Matemática has authoritative annual result with recovery
  const math = doc.rows[1];
  assert.equal(math.annualAverageText, "5,5");
  assert.equal(math.recoveryText, "7,5");
  assert.equal(math.finalAverageText, "6,5");
  assert.equal(math.attendanceText, "92,5%");
  assert.equal(math.situation.symbol, "✓");
  assert.equal(math.situation.label, "Aprovado (após rec.)");
});

test("buildReportCardDocument blocks cross-student leakage and strips DRAFT grades when publishedOnly is true", () => {
  const wrongStudent = buildReportCardDocument({
    studentId: 101,
    reportCard: { studentId: 999, publishedOnly: true, subjects: [] },
    publishedOnly: true,
  });
  assert.equal(wrongStudent.valid, false);
  assert.match(wrongStudent.error, /incompatível/i);

  const unpublishedFlag = buildReportCardDocument({
    studentId: 101,
    reportCard: { studentId: 101, publishedOnly: false, subjects: [] },
    publishedOnly: true,
  });
  assert.equal(unpublishedFlag.valid, false);

  const mixed = buildReportCardDocument({
    studentId: 101,
    reportCard: {
      studentId: 101,
      publishedOnly: true,
      subjects: [
        {
          classroomId: 5,
          subjectId: 10,
          academicPeriodId: 1,
          finalAverage: 0,
          publicationStatus: "PUBLISHED",
          grades: [
            { id: 1, studentId: 101, score: 0, status: "PUBLISHED" },
            { id: 2, studentId: 101, score: 9.5, status: "DRAFT" },
            { id: 3, studentId: 102, score: 10.0, status: "PUBLISHED" },
          ],
        },
        {
          classroomId: 5,
          subjectId: 12,
          academicPeriodId: 1,
          finalAverage: 9.0,
          publicationStatus: "DRAFT",
          grades: [{ id: 4, studentId: 101, score: 9.0, status: "DRAFT" }],
        },
      ],
    },
    subjectsCatalog: SUBJECTS,
    periodsCatalog: FOUR_PERIODS,
    publishedOnly: true,
  });

  assert.equal(mixed.valid, true);
  // Draft-only subject 12 must not appear at all
  assert.equal(mixed.rows.length, 1);
  assert.equal(mixed.rows[0].subjectName, "Matemática");
  // Zero score preserved distinctly from pending
  assert.equal(mixed.rows[0].termCells[0].formatted, "0,0");
  assert.equal(mixed.rows[0].termCells[0].kind, "ZERO");
  // Only student 101's PUBLISHED grade remains
  assert.equal(mixed.rows[0].entries[0].grades.length, 1);
});

test("buildReportCardDocument adapts headers to semester calendars and marks excused-only periods clearly", () => {
  const semesters = [
    { id: 21, code: "2026-S1", name: "1º Semestre", schoolYear: 2026, sequence: 1, status: "CLOSED" },
    { id: 22, code: "2026-S2", name: "2º Semestre", schoolYear: 2026, sequence: 2, status: "ACTIVE" },
  ];

  const doc = buildReportCardDocument({
    studentId: 102,
    reportCard: {
      studentId: 102,
      studentName: "Lucas Ribeiro",
      publishedOnly: true,
      subjects: [
        {
          classroomId: 5,
          subjectId: 11,
          academicPeriodId: 21,
          finalAverage: null,
          publicationStatus: "PUBLISHED",
          grades: [{ id: 10, studentId: 102, score: null, excused: true, status: "PUBLISHED" }],
        },
      ],
    },
    subjectsCatalog: SUBJECTS,
    periodsCatalog: semesters,
    publishedOnly: true,
  });

  assert.equal(doc.valid, true);
  assert.deepEqual(
    doc.termColumns.map((c) => c.shortLabel),
    ["1º sem.", "2º sem."]
  );
  assert.equal(doc.rows[0].termCells[0].formatted, "Disp.");
  assert.equal(doc.rows[0].termCells[0].kind, "EXCUSED");
});
