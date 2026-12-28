import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { getStudents } from "../api/StudentsApi";
import { getActivities } from "../api/ActivitiesApi";
import {
  getStudentGradeHistory,
  getStudentReportCard,
  recordGrade,
  updateGrade,
} from "../api/GradesApi";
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

  const [selectedStudentId, setSelectedStudentId] = useState("");
  const [publishedOnly, setPublishedOnly] = useState(false);
  const [refreshTick, setRefreshTick] = useState(0);

  const [reportCard, setReportCard] = useState(null);
  const [history, setHistory] = useState([]);
  const [reportLoading, setReportLoading] = useState(false);
  const [reportError, setReportError] = useState("");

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
      try {
        const [card, hist] = await Promise.all([
          getStudentReportCard(activeStudentId, { publishedOnly }, controller.signal),
          getStudentGradeHistory(activeStudentId, controller.signal),
        ]);
        if (active) {
          setReportCard(card);
          setHistory(hist);
        }
      } catch (err) {
        if (!controller.signal.aborted && active) {
          setReportError(err.message);
          setReportCard(null);
          setHistory([]);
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
      <div className="page-header">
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
        <p className="error" role="alert">{studentsError || activitiesError}</p>
      )}

      {hasWorkspaceContext && (
        <div className="card" style={{ marginBottom: 18 }}>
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

      <div className="card">
        <div className="form-grid">
          <label>
            Student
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
              {!students?.length && <option value="">No students available</option>}
              {students?.map(student => (
                <option key={student.id} value={student.id}>
                  #{student.id} — {student.name}
                </option>
              ))}
            </select>
          </label>
          <label>
            Filter visibility
            <select
              aria-label="Filter visibility"
              value={publishedOnly ? "published" : "all"}
              onChange={e => setPublishedOnly(e.target.value === "published")}
            >
              <option value="all">Include DRAFT and PUBLISHED grades</option>
              <option value="published">PUBLISHED grades only</option>
            </select>
          </label>
        </div>
      </div>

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

      <h2>Report Card</h2>
      {reportLoading && <p role="status">Loading report card…</p>}
      {reportError && <p className="error" role="alert">{reportError}</p>}
      {reportCard && !reportLoading && (
        <>
          <div className="dashboard-grid">
            <section className="card">
              <h3>Overall Average</h3>
              <p className="metric">{formatScore(reportCard.overallAverage)}</p>
              <p className="hint">
                Graded: {reportCard.totalGradedCount} · Missing: {reportCard.totalMissingCount} · Zeroes: {reportCard.totalZeroCount}
              </p>
            </section>
            <section className="card">
              <h3>Student Context</h3>
              <p className="metric">{reportCard.studentName}</p>
              <p className="hint">
                ID #{reportCard.studentId} · Registration: {reportCard.studentRegistration ?? "—"}
              </p>
            </section>
          </div>

          {reportCard.subjects.length === 0 ? (
            <p>No grades recorded for this student yet.</p>
          ) : (
            <div className="table-container">
              <table className="students-table">
                <thead>
                  <tr>
                    <th>Period</th>
                    <th>Subject</th>
                    <th>Regular Avg</th>
                    <th>Recovery</th>
                    <th>Final Avg</th>
                    <th>Publication</th>
                    <th>Result</th>
                    <th>Policy</th>
                  </tr>
                </thead>
                <tbody>
                  {reportCard.subjects.map(entry => (
                    <tr key={`${entry.academicPeriodId}-${entry.subjectId}`}>
                      <td>#{entry.academicPeriodId}</td>
                      <td>#{entry.subjectId}</td>
                      <td>{formatScore(entry.regularAverage)}</td>
                      <td>{formatScore(entry.recoveryScore)}</td>
                      <td><strong>{formatScore(entry.finalAverage)}</strong></td>
                      <td><span className="badge">{entry.publicationStatus}</span></td>
                      <td><span className="badge">{entry.academicResult}</span></td>
                      <td>
                        <details>
                          <summary style={{ cursor: "pointer" }}>
                            {entry.policy.code} v{entry.policy.policyVersion} (mín. {entry.policy.passingScore}) — Como foi calculada?
                          </summary>
                          <div className="hint" style={{ marginTop: 6 }}>
                            Estratégia: <strong>{entry.policy.averageStrategy}</strong> · Recuperação:{" "}
                            <strong>{entry.policy.recoveryStrategy}</strong>.
                            {entry.grades?.length > 0 && (
                              <div>
                                Avaliações: {entry.grades.map((g) => `${g.activityTitle}: ${g.excused ? "Dispensado" : formatScore(g.score)} (peso ${g.activityWeight})`).join(" · ")}
                              </div>
                            )}
                          </div>
                        </details>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          <h2>Grade Audit History</h2>
          {history.length === 0 ? (
            <p>No audit history recorded yet.</p>
          ) : (
            <div className="table-container">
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
        </>
      )}
    </section>
  );
}
