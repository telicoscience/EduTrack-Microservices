/**
 * Pure domain model for the 4-term / multi-term annual spreadsheet gradebook (#182).
 *
 * Guarantees:
 * - Adapts column headers to the configured school year structure (4 bimesters, 3 trimesters, 2 semesters, etc.).
 * - Never grants access to periods/assignments outside the teacher's authorized assignment list.
 * - Distinctly represents explicit zero (0,0), missing/pending (—), excused (Disp.), pending recovery, and N/A.
 * - Never silently averages partial/open terms into an annual result; displays an explicit pending state
 *   unless an authoritative annual result object is provided by the backend (#115 / #107).
 */

export function formatPtScore(value, decimals = 1) {
  if (value === null || value === undefined || value === "") return "—";
  const num = Number(value);
  if (Number.isNaN(num)) return "—";
  return num.toFixed(decimals).replace(".", ",");
}

export function shortTermLabel(period, index) {
  if (!period) return `${index + 1}º bim.`;
  const code = String(period.code || "").toUpperCase();
  const name = String(period.name || "").trim();
  const bimMatch = code.match(/B([1-4])$/) || name.match(/^([1-4])[º°]?\s*bim/i);
  if (bimMatch) return `${bimMatch[1]}º bim.`;
  const triMatch = code.match(/T([1-3])$/) || name.match(/^([1-3])[º°]?\s*tri/i);
  if (triMatch) return `${triMatch[1]}º tri.`;
  const semMatch = code.match(/S([1-2])$/) || name.match(/^([1-2])[º°]?\s*sem/i);
  if (semMatch) return `${semMatch[1]}º sem.`;
  return name || code || `Período ${index + 1}`;
}

/**
 * Resolves the ordered list of term columns for the active classroom/year.
 * Only periods belonging to the same schoolYear (and compatible schoolCode) are included.
 */
export function resolveYearPeriods(activeAssignment, periodsLookup = {}) {
  const allPeriods = Object.values(periodsLookup || {}).filter(Boolean);
  const activePeriod = activeAssignment ? periodsLookup?.[activeAssignment.academicPeriodId] : null;
  const targetYear = activePeriod?.schoolYear ?? activeAssignment?.schoolYear ?? null;
  const targetSchool = activePeriod?.schoolCode ?? activeAssignment?.schoolCode ?? null;

  let matching = allPeriods.filter((p) => {
    if (targetYear != null && p.schoolYear != null && Number(p.schoolYear) !== Number(targetYear)) {
      return false;
    }
    if (targetSchool && p.schoolCode && p.schoolCode !== targetSchool) {
      return false;
    }
    return true;
  });

  if (matching.length === 0 && activePeriod) {
    matching = [activePeriod];
  }

  matching.sort((a, b) => {
    const da = String(a.startDate || "");
    const db = String(b.startDate || "");
    if (da && db && da !== db) return da.localeCompare(db);
    const ca = String(a.code || "");
    const cb = String(b.code || "");
    if (ca !== cb) return ca.localeCompare(cb);
    return Number(a.id) - Number(b.id);
  });

  return matching.map((period, idx) => ({
    periodId: period.id,
    code: period.code || `P${period.id}`,
    name: period.name || `Período #${period.id}`,
    shortLabel: shortTermLabel(period, idx),
    status: period.status || "ACTIVE",
    closed: period.status === "CLOSED",
    schoolYear: period.schoolYear ?? targetYear,
  }));
}

/**
 * Finds sibling authorized assignments for the same classroom + subject within the teacher's own assignments.
 * Preserves teaching-assignment permissions: never returns an assignment not present in `authorizedAssignments`.
 */
export function mapAuthorizedTermAssignments(activeAssignment, authorizedAssignments = [], yearPeriods = []) {
  const byPeriodId = new Map();
  if (!activeAssignment) return byPeriodId;

  const allowedPeriodIds = new Set(yearPeriods.map((p) => Number(p.periodId)));
  for (const a of authorizedAssignments || []) {
    if (
      Number(a.classroomId) === Number(activeAssignment.classroomId) &&
      Number(a.subjectId) === Number(activeAssignment.subjectId) &&
      allowedPeriodIds.has(Number(a.academicPeriodId))
    ) {
      byPeriodId.set(Number(a.academicPeriodId), a);
    }
  }
  if (!byPeriodId.has(Number(activeAssignment.academicPeriodId))) {
    byPeriodId.set(Number(activeAssignment.academicPeriodId), activeAssignment);
  }
  return byPeriodId;
}

/**
 * Computes a student's term summary from authoritative grades for one term.
 * Distinguishes:
 * - explicit zero (`0,0`)
 * - missing/pending (`—`)
 * - all excused (`Disp.`)
 * - recovery score (separate from regular average)
 */
export function computeTermCellFromGrades(studentGrades = [], { closed = false, authorized = true } = {}) {
  if (!authorized) {
    return {
      kind: "LOCKED_NO_ASSIGNMENT",
      display: "N/A",
      value: null,
      recoveryValue: null,
      editable: false,
      explanation: "Sem atribuição docente neste período.",
    };
  }

  const list = studentGrades || [];
  const regular = list.filter((g) => String(g.activityType || "").toUpperCase() !== "RECOVERY");
  const recovery = list.filter((g) => String(g.activityType || "").toUpperCase() === "RECOVERY");

  const excusedCount = regular.filter((g) => Boolean(g.excused)).length;
  const scoredRegular = regular.filter((g) => !g.excused && g.score !== null && g.score !== undefined);
  const scoredRecovery = recovery.filter((g) => !g.excused && g.score !== null && g.score !== undefined);
  const recoveryValue =
    scoredRecovery.length > 0
      ? Math.max(...scoredRecovery.map((g) => Number(g.score)))
      : null;

  if (scoredRegular.length === 0) {
    if (excusedCount > 0 && regular.length === excusedCount) {
      return {
        kind: "EXCUSED",
        display: "Disp.",
        value: null,
        recoveryValue,
        editable: !closed,
        explanation: closed
          ? "Período encerrado (somente leitura) · Avaliações dispensadas."
          : "Ausência justificada (dispensado). Clique para abrir avaliações do bimestre.",
      };
    }
    return {
      kind: "MISSING",
      display: "—",
      value: null,
      recoveryValue,
      editable: !closed,
      explanation: closed
        ? "Período encerrado (somente leitura) · Sem nota lançada."
        : "Pendente — clique para abrir as avaliações deste período.",
    };
  }

  let weightedSum = 0;
  let weightTotal = 0;
  for (const g of scoredRegular) {
    const w = g.activityWeight != null && Number(g.activityWeight) > 0 ? Number(g.activityWeight) : 1;
    weightedSum += Number(g.score) * w;
    weightTotal += w;
  }
  const avg = weightTotal > 0 ? Math.round((weightedSum / weightTotal) * 100) / 100 : null;
  const hasDraft = list.some((g) => g.status === "DRAFT");

  return {
    kind: avg === 0 ? "ZERO" : "SCORED",
    display: formatPtScore(avg, 1),
    value: avg,
    recoveryValue,
    hasDraft,
    editable: !closed,
    explanation: closed
      ? `Período encerrado (somente leitura) · Média calculada: ${formatPtScore(avg, 1)}.`
      : `Média do período (${hasDraft ? "inclui rascunho" : "publicada"}): ${formatPtScore(avg, 1)}. Clique para editar avaliações.`,
  };
}

/**
 * Builds the annual spreadsheet rows for all students in the roster.
 *
 * Annual result rules (#182):
 * - If `annualResultsByStudent[studentId]` is supplied by an authoritative annual endpoint/fixture,
 *   uses its exact `annualAverage`, `recoveryScore`, `finalAverage`, and `status`.
 * - Otherwise, NEVER silently averages partial/open terms. Shows an explicit named pending state
 *   explaining that annual consolidation awaits all terms and backend annual aggregate support (#115 / #107).
 */
export function buildAnnualSpreadsheetRows({
  roster = [],
  studentsLookup = {},
  yearPeriods = [],
  authorizedByPeriodId = new Map(),
  gradesByPeriodId = {},
  annualResultsByStudent = {},
  passingScore = 6,
}) {
  const duplicateNames = new Map();
  for (const enr of roster) {
    const name = studentsLookup[enr.studentId]?.name || `Estudante #${enr.studentId}`;
    duplicateNames.set(name, (duplicateNames.get(name) || 0) + 1);
  }

  return (roster || []).map((enr) => {
    const sid = String(enr.studentId);
    const student = studentsLookup[enr.studentId];
    const studentName = student?.name || `Estudante #${enr.studentId}`;
    const registration = student?.registration || `ID #${enr.studentId}`;
    const isDuplicateName = (duplicateNames.get(studentName) || 0) > 1;

    const termCells = yearPeriods.map((term) => {
      const authorized = authorizedByPeriodId.has(Number(term.periodId));
      const periodGrades = (gradesByPeriodId[term.periodId] || []).filter(
        (g) => String(g.studentId) === sid
      );
      return {
        periodId: term.periodId,
        shortLabel: term.shortLabel,
        closed: term.closed,
        assignmentId: authorizedByPeriodId.get(Number(term.periodId))?.id ?? null,
        ...computeTermCellFromGrades(periodGrades, { closed: term.closed, authorized }),
      };
    });

    const authoritativeAnnual = annualResultsByStudent?.[enr.studentId] || annualResultsByStudent?.[sid] || null;
    const allTermsScored =
      yearPeriods.length > 0 &&
      termCells.every((c) => c.kind === "SCORED" || c.kind === "ZERO");

    let annualCell;
    let recoveryCell;
    let finalCell;

    if (authoritativeAnnual) {
      const annVal = authoritativeAnnual.annualAverage ?? null;
      const recVal = authoritativeAnnual.recoveryScore ?? null;
      const finVal = authoritativeAnnual.finalAverage ?? annVal;
      const needsRecovery =
        authoritativeAnnual.recoveryRequired ??
        (annVal != null && Number(annVal) < Number(passingScore) && recVal == null);

      annualCell = {
        display: annVal != null ? formatPtScore(annVal, 1) : "Pendente",
        value: annVal,
        kind: annVal === 0 ? "ZERO" : annVal != null ? "SCORED" : "PENDING_CONTRACT",
        explanation: "Média anual calculada pelo servidor conforme política escolar (somente leitura).",
      };
      recoveryCell = {
        display:
          recVal != null
            ? formatPtScore(recVal, 1)
            : needsRecovery
              ? "Rec. pendente"
              : "N/A",
        value: recVal,
        kind:
          recVal != null
            ? Number(recVal) === 0
              ? "ZERO"
              : "SCORED"
            : needsRecovery
              ? "PENDING_RECOVERY"
              : "NOT_APPLICABLE",
        explanation:
          recVal != null
            ? `Recuperação lançada: ${formatPtScore(recVal, 1)}.`
            : needsRecovery
              ? "Estudante abaixo da média mínima; recuperação anual pendente."
              : "Recuperação não aplicável (média anual atingiu o mínimo).",
      };
      finalCell = {
        display: finVal != null ? formatPtScore(finVal, 1) : "Pendente",
        value: finVal,
        kind: finVal === 0 ? "ZERO" : finVal != null ? "SCORED" : "PENDING_CONTRACT",
        explanation: "Média final consolidada conforme política de recuperação da escola (somente leitura).",
      };
    } else {
      // Never silently average partial terms (#182)
      const pendingReason = allTermsScored
        ? "Aguardando contrato de consolidação anual no servidor (#115)."
        : "Em andamento — não calculamos média anual parcial enquanto faltam bimestres.";

      const termRecoveries = termCells
        .map((c) => c.recoveryValue)
        .filter((v) => v !== null && v !== undefined);
      const latestRecovery = termRecoveries.length > 0 ? termRecoveries[termRecoveries.length - 1] : null;

      annualCell = {
        display: "Pendente",
        value: null,
        kind: "PENDING_CONTRACT",
        explanation: pendingReason,
      };
      recoveryCell = {
        display: latestRecovery != null ? formatPtScore(latestRecovery, 1) : "—",
        value: latestRecovery,
        kind: latestRecovery != null ? (latestRecovery === 0 ? "ZERO" : "SCORED") : "MISSING",
        explanation:
          latestRecovery != null
            ? `Nota de recuperação registrada em período: ${formatPtScore(latestRecovery, 1)}.`
            : "Recuperação anual pendente ou não aplicável até fechamento dos bimestres.",
      };
      finalCell = {
        display: "Pendente",
        value: null,
        kind: "PENDING_CONTRACT",
        explanation: pendingReason,
      };
    }

    return {
      studentId: enr.studentId,
      sid,
      studentName,
      registration,
      isDuplicateName,
      termCells,
      annualCell,
      recoveryCell,
      finalCell,
    };
  });
}
