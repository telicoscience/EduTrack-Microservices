import { useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { getStudents } from "../api/StudentsApi";
import { getActivities } from "../api/ActivitiesApi";
import { listSubjects, listPeriods } from "../api/AcademicApi";
import { getClassrooms } from "../api/ClassroomsApi";
import { getStudentAttendanceSummary } from "../api/AttendanceApi";
import {
  getStudentGradeHistory,
  getStudentReportCard,
  recordGrade,
  updateGrade,
} from "../api/GradesApi";
import SchoolReportCard from "../components/SchoolReportCard";
import { buildReportCardDocument } from "../domain/reportCardDocument";
import useResource from "../hooks/useResource";

function formatScore(value) {
  return value == null ? "—" : Number(value).toFixed(2);
}

export default function GradebookPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const contextClassroomId = searchParams.get("classroomId");
  const contextSubjectId = searchParams.get("subjectId");
  const contextPeriodId = searchParams.get("academicPeriodId");
  const contextAssignmentId = searchParams.get("assignmentId");
  const hasWorkspaceContext = Boolean(contextClassroomId || contextSubjectId || contextPeriodId);

  const { data: students, loading: loadingStudents, error: studentsError } = useResource(getStudents);
  const { data: activities, loading: loadingActivities, error: activitiesError } = useResource(getActivities);
  const { data: subjectsCatalog } = useResource(listSubjects);
  const { data: periodsCatalog } = useResource(listPeriods);
  const { data: classroomsCatalog } = useResource(getClassrooms);

  const [selectedStudentId, setSelectedStudentId] = useState("");
  const [publishedOnly, setPublishedOnly] = useState(true);
  const [refreshTick, setRefreshTick] = useState(0);

  const [reportCard, setReportCard] = useState(null);
  const [attendanceSummary, setAttendanceSummary] = useState(null);
  const [history, setHistory] = useState([]);
  const [reportLoading, setReportLoading] = useState(false);
  const [reportError, setReportError] = useState("");
  const [selectedFormulaRow, setSelectedFormulaRow] = useState(null);

  const [activityId, setActivityId] = useState("");
  const [scoreInput, setScoreInput] = useState("");
  const [excused, setExcused] = useState(false);
  const [status, setStatus] = useState("DRAFT");
  const [reason, setReason] = useState("");
  const [saving, setSaving] = useState(false);
  const [saveMessage, setSaveMessage] = useState("");
  const [saveError, setSaveError] = useState("");

  const activeStudentId = selectedStudentId || (students?.[0]?.id ? String(students[0].id) : "");

  useEffect(() => {
    if (!activeStudentId) return;
    const controller = new AbortController();
    let active = true;

    async function loadReport() {
      setReportLoading(true);
      setReportError("");
      setSelectedFormulaRow(null);
      try {
        const [card, hist, attendance] = await Promise.all([
          getStudentReportCard(activeStudentId, { publishedOnly }, controller.signal),
          getStudentGradeHistory(activeStudentId, controller.signal),
          getStudentAttendanceSummary(activeStudentId, undefined, controller.signal).catch(() => null),
        ]);
        if (active) {
          setReportCard(card);
          setHistory(hist);
          setAttendanceSummary(attendance);
        }
      } catch (err) {
        if (!controller.signal.aborted && active) {
          setReportError(err.message);
          setReportCard(null);
          setHistory([]);
          setAttendanceSummary(null);
        }
      } finally {
        if (active) setReportLoading(false);
      }
    }

    loadReport();
    return () => {
      active = false;
      controller.abort();
    };
  }, [activeStudentId, publishedOnly, refreshTick]);

  const activeStudent = useMemo(
    () => (students || []).find((s) => String(s.id) === String(activeStudentId)) || null,
    [students, activeStudentId]
  );

  const reportDoc = useMemo(() => {
    if (!reportCard) return null;
    return buildReportCardDocument({
      studentId: activeStudentId,
      studentProfile: activeStudent,
      reportCard,
      subjectsCatalog: subjectsCatalog || [],
      periodsCatalog: periodsCatalog || [],
      classroomsCatalog: classroomsCatalog || [],
      attendanceSummary,
      publishedOnly,
    });
  }, [activeStudentId, activeStudent, reportCard, subjectsCatalog, periodsCatalog, classroomsCatalog, attendanceSummary, publishedOnly]);

  async function handleRecordGrade(event) {
    event.preventDefault();
    if (!activeStudentId || !activityId) {
      setSaveError("Selecione o estudante e a avaliação.");
      return;
    }

    const trimmedScore = excused ? "" : scoreInput.trim().replace(",", ".");
    const numericScore = trimmedScore === "" ? null : Number(trimmedScore);
    if (trimmedScore !== "" && Number.isNaN(numericScore)) {
      setSaveError("Informe uma nota numérica válida ou deixe em branco para pendente.");
      return;
    }

    setSaving(true);
    setSaveError("");
    setSaveMessage("");
    try {
      const existingGrade = reportCard?.subjects
        ?.flatMap(subject => subject.grades)
        .find(g => String(g.activityId) === String(activityId));

      if (existingGrade) {
        await updateGrade(existingGrade.id, {
          score: numericScore,
          excused,
          status,
          reason: reason.trim() || "Atualizada pelo Boletim Web",
          expectedVersion: existingGrade.version,
        });
        setSaveMessage("Nota atualizada e histórico de auditoria registrado.");
      } else {
        await recordGrade({
          studentId: Number(activeStudentId),
          activityId: Number(activityId),
          score: numericScore,
          excused,
          status,
          reason: reason.trim() || "Registrada pelo Boletim Web",
        });
        setSaveMessage("Nota registrada e histórico de auditoria criado.");
      }
      setScoreInput("");
      setExcused(false);
      setReason("");
      setRefreshTick(v => v + 1);
    } catch (err) {
      setSaveError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section>
      <div className="page-header no-print">
        <div>
          <h1>Boletim e Notas</h1>
          <p className="hint">
            Dados sintéticos de desenvolvimento. Em branco = pendente (—); 0 = nota zero; ausência justificada = dispensado do cálculo.
          </p>
        </div>
        <button
          type="button"
          className="button secondary"
          disabled={!activeStudentId || reportLoading}
          onClick={() => setRefreshTick(v => v + 1)}
        >
          Atualizar
        </button>
      </div>

      {(studentsError || activitiesError) && (
        <p className="error no-print" role="alert">{studentsError || activitiesError}</p>
      )}

      {hasWorkspaceContext && (
        <div className="card no-print" style={{ marginBottom: 18 }}>
          <div className="page-header" style={{ marginBottom: 0 }}>
            <p style={{ margin: 0 }}>
              Scoped from Teacher Workspace:{" "}
              {contextClassroomId && <>Classroom <strong>#{contextClassroomId}</strong> · </>}
              {contextSubjectId && <>Subject <strong>#{contextSubjectId}</strong> · </>}
              {contextPeriodId && <>Period <strong>#{contextPeriodId}</strong></>}
            </p>
            <div className="actions">
              {contextAssignmentId && (
                <Link className="button secondary" to={`/workspace/${contextAssignmentId}?module=grades`}>
                  ← Back to Workspace
                </Link>
              )}
              <button type="button" className="button secondary" onClick={() => setSearchParams({})}>
                Show all activities
              </button>
            </div>
          </div>
        </div>
      )}

      <div className="card no-print">
        <div className="form-grid">
          <label>
            Estudante
            <select
              aria-label="Select student"
              disabled={loadingStudents || !students?.length}
              value={activeStudentId}
              onChange={e => {
                setSelectedStudentId(e.target.value);
                setSaveMessage("");
                setSaveError("");
              }}
            >
              {!students?.length && <option value="">Nenhum estudante disponível</option>}
              {students?.map(student => (
                <option key={student.id} value={student.id}>
                  #{student.id} — {student.name}
                </option>
              ))}
            </select>
          </label>
          <label>
            Visibilidade do boletim
            <select
              aria-label="Filter visibility"
              value={publishedOnly ? "published" : "all"}
              onChange={e => setPublishedOnly(e.target.value === "published")}
            >
              <option value="published">Somente notas PUBLICADAS (padrão do boletim)</option>
              <option value="all">Incluir rascunhos (DRAFT) e PUBLICADAS</option>
            </select>
          </label>
        </div>
      </div>

      <h2 className="no-print">Boletim Escolar</h2>
      {reportLoading && <p className="no-print" role="status">Carregando boletim escolar…</p>}
      {reportError && <p className="error no-print" role="alert">{reportError}</p>}
      {reportDoc && !reportLoading && (
        <>
          <SchoolReportCard
            documentData={reportDoc}
            onSelectSubject={(row) => setSelectedFormulaRow(row)}
            emptyMessage="Nenhuma nota lançada para este estudante ainda."
          />

          {selectedFormulaRow && (
            <section className="card no-print" style={{ marginTop: 14 }} aria-label="Detalhamento de cálculo da disciplina">
              <div className="page-header" style={{ marginBottom: 8 }}>
                <h3 style={{ margin: 0 }}>Como a média foi calculada — {selectedFormulaRow.subjectName}</h3>
                <button type="button" className="button secondary" onClick={() => setSelectedFormulaRow(null)}>
                  Fechar detalhamento
                </button>
              </div>
              {selectedFormulaRow.entries.map((entry) => (
                <div key={`${entry.academicPeriodId}-${entry.subjectId}`} style={{ marginBottom: 10 }}>
                  <p style={{ margin: "0 0 4px" }}>
                    <strong>Período #{entry.academicPeriodId}</strong> · Política:{" "}
                    <strong>{entry.policy?.code || "Padrão"}</strong> v{entry.policy?.policyVersion ?? 1} (mín.{" "}
                    {entry.policy?.passingScore ?? "—"}, {entry.policy?.averageStrategy || "—"})
                  </p>
                  {entry.grades?.length > 0 && (
                    <p className="hint" style={{ margin: 0 }}>
                      Avaliações:{" "}
                      {entry.grades
                        .map((g) => `${g.activityTitle}: ${g.excused ? "Dispensado" : formatScore(g.score)} (peso ${g.activityWeight})`)
                        .join(" · ")}
                    </p>
                  )}
                </div>
              ))}
            </section>
          )}
        </>
      )}

      <div className="no-print" style={{ marginTop: 28 }}>
        <h2>Record or Update Grade</h2>
        <form className="card" onSubmit={handleRecordGrade} autoComplete="off">
          <fieldset className="form-grid" disabled={saving || loadingActivities}>
            <label>
              Activity *
              <select
                aria-label="Activity"
                value={activityId}
                onChange={e => setActivityId(e.target.value)}
                required
              >
                <option value="">Select an activity…</option>
                {activities
                  ?.filter(a => a.status !== "CANCELLED")
                  .filter(a => !contextClassroomId || String(a.classroomId) === String(contextClassroomId))
                  .filter(a => !contextSubjectId || String(a.subjectId) === String(contextSubjectId))
                  .filter(a => !contextPeriodId || String(a.academicPeriodId) === String(contextPeriodId))
                  .map(act => (
                  <option key={act.id} value={act.id}>
                    #{act.id} — {act.title} ({act.type}, max {act.maxScore}, w={act.weight})
                  </option>
                ))}
              </select>
            </label>
            <label>
              Nota (em branco = pendente, 0 = zero)
              <input
                name="score"
                type="text"
                inputMode="decimal"
                disabled={excused}
                placeholder={excused ? "Dispensado (justificado)" : "Ex.: 7,5 ou em branco"}
                value={excused ? "" : scoreInput}
                onChange={e => setScoreInput(e.target.value)}
              />
            </label>
            <label style={{ display: "flex", alignItems: "center", gap: 8, paddingTop: 22 }}>
              <input
                type="checkbox"
                checked={excused}
                onChange={e => {
                  setExcused(e.target.checked);
                  if (e.target.checked) setScoreInput("");
                }}
                style={{ width: "auto" }}
              />
              <span>Ausência justificada (dispensado)</span>
            </label>
            <label>
              Status
              <select
                aria-label="Grade status"
                value={status}
                onChange={e => setStatus(e.target.value)}
              >
                <option value="DRAFT">DRAFT (Provisional)</option>
                <option value="PUBLISHED">PUBLISHED</option>
              </select>
            </label>
            <label>
              Audit reason
              <input
                name="reason"
                type="text"
                placeholder="Optional change reason"
                value={reason}
                onChange={e => setReason(e.target.value)}
              />
            </label>
          </fieldset>
          {saveError && <p className="error" role="alert">{saveError}</p>}
          {saveMessage && <p className="success" role="status">{saveMessage}</p>}
          <div className="actions">
            <button className="button" disabled={saving || !activeStudentId}>
              {saving ? "Saving…" : "Save Grade"}
            </button>
          </div>
        </form>

        <h2>Grade Audit History</h2>
        {history.length === 0 ? (
          <p>No audit history recorded yet.</p>
        ) : (
          <div className="table-container" tabIndex={0} role="region" aria-label="Grade audit history table">
            <table className="students-table">
              <thead>
                <tr>
                  <th>Activity</th>
                  <th>Score Change</th>
                  <th>Status Change</th>
                  <th>Reason</th>
                  <th>Changed At</th>
                </tr>
              </thead>
              <tbody>
                {history.map(item => (
                  <tr key={item.id}>
                    <td>#{item.activityId}</td>
                    <td>{formatScore(item.previousScore)} → {formatScore(item.newScore)}</td>
                    <td>{item.previousStatus ?? "—"} → {item.newStatus}</td>
                    <td>{item.changeReason ?? "—"}</td>
                    <td>{new Date(item.changedAt).toLocaleString()}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </section>
  );
}
