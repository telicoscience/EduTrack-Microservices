import { shortTermLabel } from "./gradeSpreadsheet.js";

export const REPORT_PRINT_DISCLAIMER =
  "Documento para consulta e impressão simples. Não substitui o boletim ou histórico escolar oficial assinado pela secretaria.";

export const REPORT_UNITS_LABEL =
  "Unidades: notas na escala numérica da escola (ex.: 0,0 a 10,0) e frequência em percentual (%).";

export const REPORT_LEGEND_ITEMS = [
  { symbol: "✓", code: "APPROVED", label: "Aprovado" },
  { symbol: "▲", code: "RECOVERY", label: "Em recuperação / atenção" },
  { symbol: "✕", code: "FAILED", label: "Reprovado" },
  { symbol: "○", code: "IN_PROGRESS", label: "Em andamento (bimestres abertos)" },
  { symbol: "—", code: "PENDING", label: "Pendente / sem avaliação ou não aplicável" },
  { symbol: "0,0", code: "ZERO", label: "Nota zero (diferente de pendente)" },
  { symbol: "Disp.", code: "EXCUSED", label: "Ausência justificada (não entra no denominador)" },
];

export function formatPtScore(value, fallback = "—") {
  if (value === null || value === undefined || value === "") return fallback;
  const numeric = Number(value);
  if (Number.isNaN(numeric)) return fallback;
  return numeric.toLocaleString("pt-BR", {
    minimumFractionDigits: 1,
    maximumFractionDigits: 2,
  });
}

export function formatPtPercent(value, fallback = "—") {
  if (value === null || value === undefined || value === "") return fallback;
  const numeric = Number(value);
  if (Number.isNaN(numeric)) return fallback;
  return `${numeric.toLocaleString("pt-BR", {
    minimumFractionDigits: 0,
    maximumFractionDigits: 1,
  })}%`;
}

export function formatPtDateTime(value) {
  if (!value) return null;
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return String(value);
  return parsed.toLocaleDateString("pt-BR", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  });
}

export function classifyAcademicSituation(resultCode, { hasAnyPublished = false, hasPendingTerms = false } = {}) {
  switch (resultCode) {
    case "APPROVED":
    case "APPROVED_AFTER_RECOVERY":
      return {
        code: "APPROVED",
        symbol: "✓",
        label: resultCode === "APPROVED_AFTER_RECOVERY" ? "Aprovado (após rec.)" : "Aprovado",
        tone: "good",
      };
    case "RECOVERY":
    case "IN_RECOVERY":
    case "BELOW_PASSING":
      return {
        code: "RECOVERY",
        symbol: "▲",
        label: "Em recuperação",
        tone: "warn",
      };
    case "FAILED":
    case "REPROVED":
      return {
        code: "FAILED",
        symbol: "✕",
        label: "Reprovado",
        tone: "danger",
      };
    case "PENDING":
    case "IN_PROGRESS":
      return {
        code: "IN_PROGRESS",
        symbol: "○",
        label: hasAnyPublished ? "Em andamento" : "Pendente",
        tone: "muted",
      };
    default:
      if (!hasAnyPublished) {
        return {
          code: "PENDING",
          symbol: "—",
          label: "Não publicado",
          tone: "muted",
        };
      }
      if (hasPendingTerms) {
        return {
          code: "IN_PROGRESS",
          symbol: "○",
          label: "Em andamento",
          tone: "muted",
        };
      }
      return {
        code: "PENDING",
        symbol: "—",
        label: "Pendente",
        tone: "muted",
      };
  }
}

function resolvePublicationDate(subjects) {
  let latestMs = null;
  for (const entry of subjects) {
    for (const grade of entry.grades || []) {
      const candidate = grade.publishedAt || grade.updatedAt || grade.recordedAt;
      if (!candidate) continue;
      const ms = new Date(candidate).getTime();
      if (!Number.isNaN(ms) && (latestMs === null || ms > latestMs)) {
        latestMs = ms;
      }
    }
  }
  return latestMs !== null ? formatPtDateTime(new Date(latestMs).toISOString()) : null;
}

function resolveAttendanceBySubject(attendanceSummary) {
  const map = new Map();
  if (!attendanceSummary) return map;
  const list = Array.isArray(attendanceSummary.subjects)
    ? attendanceSummary.subjects
    : Array.isArray(attendanceSummary)
      ? attendanceSummary
      : [];
  for (const item of list) {
    if (item?.subjectId == null) continue;
    const pct =
      item.attendancePercentage ??
      item.percentage ??
      item.presencePercentage ??
      null;
    if (pct !== null && pct !== undefined) {
      map.set(String(item.subjectId), Number(pct));
    }
  }
  return map;
}

/**
 * Shared canonical data mapper for EduTrack School Report Cards (#184).
 * Consumed by Portal (Student/Guardian), GradebookPage (Manager/Teacher),
 * A4 print preview/printout, and future accessible PDF export (#117).
 */
export function buildReportCardDocument({
  studentId,
  studentProfile = null,
  reportCard = null,
  subjectsCatalog = [],
  periodsCatalog = [],
  classroomsCatalog = [],
  attendanceSummary = null,
  publishedOnly = true,
  fallbackStudentName = "",
  fallbackRegistration = "",
} = {}) {
  const targetStudentId = studentId != null ? String(studentId) : null;

  if (!reportCard) {
    return {
      valid: false,
      error: "Boletim indisponível.",
      header: null,
      termColumns: [],
      rows: [],
      notes: [],
      legend: REPORT_LEGEND_ITEMS,
      unitsLabel: REPORT_UNITS_LABEL,
      printDisclaimer: REPORT_PRINT_DISCLAIMER,
    };
  }

  if (targetStudentId && reportCard.studentId != null && String(reportCard.studentId) !== targetStudentId) {
    return {
      valid: false,
      error: "Boletim incompatível com o estudante selecionado.",
      header: null,
      termColumns: [],
      rows: [],
      notes: [],
      legend: REPORT_LEGEND_ITEMS,
      unitsLabel: REPORT_UNITS_LABEL,
      printDisclaimer: REPORT_PRINT_DISCLAIMER,
    };
  }

  if (publishedOnly && reportCard.publishedOnly === false) {
    return {
      valid: false,
      error: "Este boletim contém rascunhos não autorizados para visualização publicada.",
      header: null,
      termColumns: [],
      rows: [],
      notes: [],
      legend: REPORT_LEGEND_ITEMS,
      unitsLabel: REPORT_UNITS_LABEL,
      printDisclaimer: REPORT_PRINT_DISCLAIMER,
    };
  }

  const rawEntries = Array.isArray(reportCard.subjects) ? reportCard.subjects : [];
  const filteredEntries = rawEntries
    .map((entry) => {
      const grades = (entry.grades || []).filter((g) => {
        if (targetStudentId && g.studentId != null && String(g.studentId) !== targetStudentId) {
          return false;
        }
        if (publishedOnly && g.status && g.status !== "PUBLISHED") {
          return false;
        }
        return true;
      });
      if (publishedOnly && entry.publicationStatus === "DRAFT" && grades.length === 0) {
        return null;
      }
      return { ...entry, grades };
    })
    .filter(Boolean);

  // Determine relevant academic year & configured periods
  const entryPeriodIds = new Set(filteredEntries.map((e) => String(e.academicPeriodId)));
  const matchedPeriods = (periodsCatalog || []).filter((p) => entryPeriodIds.has(String(p.id)));
  const inferredYear =
    reportCard.schoolYear ||
    matchedPeriods[0]?.schoolYear ||
    periodsCatalog?.[0]?.schoolYear ||
    null;
  const inferredSchoolCode =
    reportCard.schoolCode ||
    matchedPeriods[0]?.schoolCode ||
    classroomsCatalog?.find((c) => String(c.id) === String(filteredEntries[0]?.classroomId))?.schoolCode ||
    null;

  const yearPeriods = (periodsCatalog || []).filter((p) => {
    if (inferredYear && p.schoolYear && String(p.schoolYear) !== String(inferredYear)) return false;
    if (inferredSchoolCode && p.schoolCode && p.schoolCode !== inferredSchoolCode) return false;
    return true;
  });

  const rawPeriodList =
    yearPeriods.length > 0
      ? yearPeriods
      : matchedPeriods.length > 0
        ? matchedPeriods
        : Array.from(entryPeriodIds).map((pid, idx) => ({
            id: Number(pid) || pid,
            name: `Período #${pid}`,
            sequence: idx + 1,
          }));

  const sortedPeriods = [...rawPeriodList].sort((a, b) => {
    if (a.sequence != null && b.sequence != null && Number(a.sequence) !== Number(b.sequence)) {
      return Number(a.sequence) - Number(b.sequence);
    }
    const da = String(a.startDate || "");
    const db = String(b.startDate || "");
    if (da && db && da !== db) return da.localeCompare(db);
    const ca = String(a.code || "");
    const cb = String(b.code || "");
    if (ca && cb && ca !== cb) return ca.localeCompare(cb);
    return Number(a.id) - Number(b.id);
  });

  const resolvedPeriods = sortedPeriods.map((period, idx) => ({
    id: period.id,
    key: String(period.id),
    shortLabel: shortTermLabel(period, idx),
    name: period.name || `Período #${period.id}`,
    status: period.status || "ACTIVE",
    isPlaceholder: false,
  }));

  // If the school has 4 bimesters configured, show all 4; if only 1-3 bimesters exist with "bim" naming,
  // pad up to 4 bimesters so students/guardians always see the canonical 4-term layout.
  const looksBimester =
    resolvedPeriods.length > 0 &&
    resolvedPeriods.length <= 4 &&
    resolvedPeriods.every((p) => /bim/i.test(`${p.shortLabel} ${p.name || ""}`));

  const termColumns = looksBimester
    ? [1, 2, 3, 4].map((num, idx) => {
        const existing = resolvedPeriods[idx];
        return (
          existing || {
            id: `placeholder-b${num}`,
            key: `placeholder-b${num}`,
            shortLabel: `${num}º bim.`,
            name: `${num}º Bimestre`,
            status: "PLANNED",
            isPlaceholder: true,
          }
        );
      })
    : resolvedPeriods.length > 0
      ? resolvedPeriods
      : [1, 2, 3, 4].map((num) => ({
          id: `placeholder-b${num}`,
          key: `placeholder-b${num}`,
          shortLabel: `${num}º bim.`,
          name: `${num}º Bimestre`,
          status: "PLANNED",
          isPlaceholder: true,
        }));

  // Index authoritative annual results if provided by backend (#115) or fixture
  const annualBySubject = new Map();
  if (Array.isArray(reportCard.annualResults)) {
    for (const item of reportCard.annualResults) {
      if (item?.subjectId != null) {
        annualBySubject.set(String(item.subjectId), item);
      }
    }
  }

  // Group entries by subjectId
  const entriesBySubject = new Map();
  for (const entry of filteredEntries) {
    const sid = String(entry.subjectId);
    if (!entriesBySubject.has(sid)) entriesBySubject.set(sid, []);
    entriesBySubject.get(sid).push(entry);
  }
  // Ensure subjects present only in annualResults also appear
  for (const [sid] of annualBySubject.entries()) {
    if (!entriesBySubject.has(sid)) entriesBySubject.set(sid, []);
  }

  const attendanceBySubject = resolveAttendanceBySubject(attendanceSummary);
  const overallAttendance =
    attendanceSummary?.overallAttendancePercentage ??
    attendanceSummary?.attendancePercentage ??
    null;

  const subjectRows = Array.from(entriesBySubject.entries()).map(([sid, entries]) => {
    const catalogSubject = (subjectsCatalog || []).find((s) => String(s.id) === sid);
    const annual = annualBySubject.get(sid) || null;
    const subjectName =
      annual?.subjectName ||
      entries[0]?.subjectName ||
      catalogSubject?.name ||
      `Disciplina #${sid}`;

    const entryByPeriod = new Map();
    for (const e of entries) {
      entryByPeriod.set(String(e.academicPeriodId), e);
    }

    let hasAnyPublished = false;
    let hasExcusedOnly = false;
    let hasMissing = false;
    let hasUnpublished = false;
    let latestPeriodRecovery = null;

    const termCells = termColumns.map((col) => {
      const entry = col.isPlaceholder ? null : entryByPeriod.get(String(col.id)) || null;
      if (!entry) {
        hasMissing = true;
        return {
          periodId: col.id,
          shortLabel: col.shortLabel,
          periodName: col.name,
          score: null,
          formatted: "—",
          kind: "MISSING",
          explanation: col.isPlaceholder
            ? "Período ainda não iniciado ou sem notas lançadas."
            : "Sem notas publicadas neste período.",
          entryKey: null,
          entry: null,
        };
      }

      const entryKey = [entry.classroomId, entry.subjectId, entry.academicPeriodId].join("-");
      const grades = entry.grades || [];
      const hasZero = grades.some((g) => !g.excused && g.score != null && Number(g.score) === 0);
      const allExcused = grades.length > 0 && grades.every((g) => g.excused);
      const isDraftOnly = !publishedOnly && entry.publicationStatus === "DRAFT";

      if (entry.recoveryScore != null) {
        latestPeriodRecovery = Number(entry.recoveryScore);
      }

      if (entry.finalAverage != null) {
        hasAnyPublished = true;
        return {
          periodId: col.id,
          shortLabel: col.shortLabel,
          periodName: col.name,
          score: Number(entry.finalAverage),
          formatted: formatPtScore(entry.finalAverage),
          kind: isDraftOnly ? "DRAFT" : Number(entry.finalAverage) === 0 ? "ZERO" : "GRADED",
          hasZero,
          explanation: isDraftOnly
            ? "Prévia em rascunho (não publicada para estudante/responsável)."
            : entry.recoveryScore != null
              ? `Média regular ${formatPtScore(entry.regularAverage)} · Recuperação ${formatPtScore(entry.recoveryScore)}`
              : `Média do ${col.shortLabel}: ${formatPtScore(entry.finalAverage)}`,
          entryKey,
          entry,
        };
      }

      if (allExcused) {
        hasExcusedOnly = true;
        hasAnyPublished = true;
        return {
          periodId: col.id,
          shortLabel: col.shortLabel,
          periodName: col.name,
          score: null,
          formatted: "Disp.",
          kind: "EXCUSED",
          explanation: "Todas as avaliações do período possuem ausência justificada (dispensado).",
          entryKey,
          entry,
        };
      }

      hasUnpublished = true;
      return {
        periodId: col.id,
        shortLabel: col.shortLabel,
        periodName: col.name,
        score: null,
        formatted: "Pendente",
        kind: "UNPUBLISHED",
        explanation: "Avaliações ainda pendentes de lançamento ou publicação.",
        entryKey,
        entry,
      };
    });

    const missingTermCount = termCells.filter((c) => c.score === null && c.kind !== "EXCUSED").length;
    const hasPendingTerms = missingTermCount > 0;

    // Never silently average partial terms (#184 / #115): only populate annualAverage & finalAverage
    // from authoritative annualResults, never guessing across incomplete bimesters.
    const annualAverage = annual?.annualAverage ?? null;
    const recoveryScore =
      annual?.recoveryScore !== undefined ? annual.recoveryScore : latestPeriodRecovery;
    const finalAverage = annual?.finalAverage ?? null;

    const authoritativeResultCode =
      annual?.academicResult ||
      (!hasPendingTerms && entries.length === termColumns.length
        ? entries[entries.length - 1]?.academicResult
        : null);

    const situation = classifyAcademicSituation(authoritativeResultCode, {
      hasAnyPublished: hasAnyPublished || annualAverage != null || finalAverage != null,
      hasPendingTerms: annual ? false : hasPendingTerms,
    });

    const subjectAttendance =
      annual?.attendancePercentage ??
      attendanceBySubject.get(sid) ??
      null;

    // Primary entry for "Como minha média foi calculada?" drilldown in Portal
    const primaryEntryCell =
      [...termCells].reverse().find((c) => c.entry && c.score != null) ||
      termCells.find((c) => c.entry) ||
      null;

    return {
      subjectId: sid,
      subjectName,
      termCells,
      annualAverage,
      annualAverageText: annualAverage != null ? formatPtScore(annualAverage) : "Pendente",
      recoveryScore,
      recoveryText: recoveryScore != null ? formatPtScore(recoveryScore) : "—",
      finalAverage,
      finalAverageText: finalAverage != null ? formatPtScore(finalAverage) : "Pendente",
      attendancePercentage: subjectAttendance,
      attendanceText: subjectAttendance != null ? formatPtPercent(subjectAttendance) : "—",
      situation,
      primaryEntryKey: primaryEntryCell?.entryKey || null,
      entries,
      flags: { hasExcusedOnly, hasMissing, hasUnpublished },
    };
  });

  subjectRows.sort((a, b) => a.subjectName.localeCompare(b.subjectName, "pt-BR"));

  // Resolve classroom/school/shift metadata from catalog or reportCard
  const firstClassroomId = filteredEntries[0]?.classroomId;
  const classroom = (classroomsCatalog || []).find(
    (c) => String(c.id) === String(firstClassroomId)
  );
  const schoolLabel =
    reportCard.schoolName ||
    classroom?.schoolName ||
    inferredSchoolCode ||
    studentProfile?.schoolName ||
    "Rede EduTrack";
  const classroomLabel =
    reportCard.classroomName ||
    (classroom ? [classroom.grade, classroom.name].filter(Boolean).join(" ") : null) ||
    (firstClassroomId ? `Turma #${firstClassroomId}` : "Não informada");
  const shiftLabel = reportCard.classroomShift || classroom?.shift || "Não informado";
  const studentName =
    reportCard.studentName || studentProfile?.name || fallbackStudentName || `Estudante #${targetStudentId ?? ""}`;
  const studentRegistration =
    reportCard.studentRegistration || studentProfile?.registration || fallbackRegistration || "Não informada";
  const publicationDate =
    formatPtDateTime(reportCard.publishedAt) || resolvePublicationDate(filteredEntries) || "Não informada";

  const notes = [];
  if (subjectRows.some((r) => r.annualAverage === null)) {
    notes.push(
      "Média anual e média final exibem “Pendente” enquanto o fechamento anual oficial dos bimestres (#115) não estiver concluído — nenhuma média parcial é inventada."
    );
  }
  if (subjectRows.some((r) => r.flags.hasExcusedOnly || r.entries.some((e) => (e.grades || []).some((g) => g.excused)))) {
    notes.push(
      "Avaliações marcadas como “Disp.” (ausência justificada) não entram no denominador da média e não penalizam o estudante."
    );
  }
  if (publishedOnly) {
    notes.push("Apenas notas oficialmente publicadas pelo docente aparecem neste boletim. Rascunhos em lançamento permanecem ocultos.");
  }

  return {
    valid: true,
    error: null,
    header: {
      school: schoolLabel,
      studentId: reportCard.studentId ?? targetStudentId,
      studentName,
      studentRegistration,
      classroom: classroomLabel,
      shift: shiftLabel,
      academicYear: inferredYear ? String(inferredYear) : "Não informado",
      publicationDate,
      overallAttendanceText: overallAttendance != null ? formatPtPercent(overallAttendance) : null,
      publishedOnly: Boolean(publishedOnly),
      scopeLabel: publishedOnly
        ? "Boletim Escolar — Resultados Publicados"
        : "Boletim Escolar — Prévia Operacional (inclui rascunhos)",
    },
    termColumns,
    rows: subjectRows,
    notes,
    legend: REPORT_LEGEND_ITEMS,
    unitsLabel: REPORT_UNITS_LABEL,
    printDisclaimer: REPORT_PRINT_DISCLAIMER,
  };
}
