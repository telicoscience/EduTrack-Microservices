import { useEffect, useMemo, useRef, useState } from "react";
import {
  finalizeDiaryClosure,
  getDiaryClosureStatus,
  reopenDiaryClosure,
  submitDiaryClosure,
} from "../api/DiaryClosureApi.js";

function closureBadgeClass(status) {
  if (status === "CLOSED") return "badge badge-good";
  if (status === "SUBMITTED") return "badge badge-warn";
  return "badge";
}

function severityBadgeClass(severity) {
  if (severity === "BLOCKER") return "badge badge-danger";
  if (severity === "WARNING") return "badge badge-warn";
  return "badge";
}

export default function ClassDiaryClosurePanel({
  assignment,
  activeContext,
  grades,
  isManager,
  onNavigateModule,
}) {
  const [statusData, setStatusData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  const [actionNotes, setActionNotes] = useState("");
  const [reopenReason, setReopenReason] = useState("");
  const [confirmAction, setConfirmAction] = useState(null); // "submit" | "close" | "reopen"
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState({ message: "", error: "" });

  const confirmBtnRef = useRef(null);

  useEffect(() => {
    const controller = new AbortController();
    Promise.resolve()
      .then(() => {
        if (!controller.signal.aborted) {
          setLoading(true);
          setError("");
        }
        return getDiaryClosureStatus(assignment.id, controller.signal);
      })
      .then((data) => {
        if (!controller.signal.aborted) setStatusData(data);
      })
      .catch((err) => {
        if (!controller.signal.aborted) setError(err.message || "Could not load diary closure checklist.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [assignment.id, reloadKey]);

  useEffect(() => {
    if (!confirmAction) return;
    confirmBtnRef.current?.focus();
    const onKeyDown = (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        setConfirmAction(null);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [confirmAction]);

  const draftGradesCount = useMemo(
    () => (grades || []).filter((g) => g.status === "DRAFT").length,
    [grades]
  );

  const combinedReminders = useMemo(() => {
    const list = [...(statusData?.reminders || [])];
    if (draftGradesCount > 0) {
      list.push({
        teachingAssignmentId: assignment.id,
        code: "UNPUBLISHED_DRAFT_GRADES",
        severity: "WARNING",
        title: `${draftGradesCount} grade(s) are still in DRAFT`,
        detail: "Review and publish finalized grades in the Grades tab before term report cards are released.",
        targetModule: "grades",
        actionLabel: "Review Grades",
      });
    }
    return list;
  }, [statusData, draftGradesCount, assignment.id]);

  async function executeConfirmedAction() {
    setBusy(true);
    setFeedback({ message: "", error: "" });
    try {
      let updated = null;
      if (confirmAction === "submit") {
        updated = await submitDiaryClosure(assignment.id, actionNotes);
        setFeedback({ message: "Class diary submitted for school manager closure.", error: "" });
      } else if (confirmAction === "close") {
        updated = await finalizeDiaryClosure(assignment.id, actionNotes);
        setFeedback({ message: "Class diary finalized and CLOSED. Attendance and lesson journal writes are now locked.", error: "" });
      } else if (confirmAction === "reopen") {
        if (!reopenReason.trim()) {
          setFeedback({ message: "", error: "Provide an audit reason before reopening the diary." });
          setBusy(false);
          return;
        }
        updated = await reopenDiaryClosure(assignment.id, reopenReason);
        setReopenReason("");
        setFeedback({ message: "Class diary reopened to OPEN with recorded audit reason.", error: "" });
      }
      if (updated) setStatusData(updated);
      setConfirmAction(null);
      setActionNotes("");
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not complete diary closure action." });
      setConfirmAction(null);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-label="Class diary closure and actionable reminders">
      <div className="page-header" style={{ marginBottom: 14 }}>
        <div>
          <h2>Class Diary Closure &amp; Reminders — {activeContext.subjectLabel}</h2>
          <p className="hint" style={{ margin: 0 }}>
            Resolve every blocker before submitting. Closing locks attendance and lesson journal edits until a school manager reopens with an audit reason.
          </p>
        </div>
        {statusData && (
          <span className={closureBadgeClass(statusData.status)} style={{ fontSize: "0.95rem", padding: "6px 12px" }}>
            Diary Status: {statusData.status}
          </span>
        )}
      </div>

      {loading && <p role="status">Evaluating class diary readiness…</p>}
      {error && (
        <div className="error load-error" role="alert">
          <span>{error}</span>
          <button type="button" className="button secondary" onClick={() => setReloadKey((k) => k + 1)}>
            Retry
          </button>
        </div>
      )}

      {feedback.message && <p className="success" role="status">{feedback.message}</p>}
      {feedback.error && <p className="error" role="alert">{feedback.error}</p>}

      {!loading && !error && statusData && (
        <>
          <div className="analytics-kpi-grid" style={{ marginBottom: 18 }}>
            <article className="card">
              <h3>Attendance Recorded</h3>
              <p className="metric">{statusData.attendanceSessionsCount} day(s)</p>
              <p>{statusData.attendancePeriodsRecorded} teaching period(s) · {statusData.enrolledStudentsCount} enrolled</p>
            </article>
            <article className="card">
              <h3>Lesson Journal</h3>
              <p className="metric">{statusData.recordedJournalCount} taught</p>
              <p>{statusData.draftJournalCount} pending DRAFT entry(ies)</p>
            </article>
            <article className="card">
              <h3>Closure Readiness</h3>
              <p className="metric">{statusData.readyToSubmit ? "Ready" : `${statusData.blockerCount} blocker(s)`}</p>
              <p>{statusData.warningCount} warning(s) · {draftGradesCount} draft grade(s)</p>
            </article>
          </div>

          <section className="card" style={{ marginBottom: 18 }} aria-label="Actionable reminders">
            <h3>Actionable Reminders ({combinedReminders.length})</h3>
            {combinedReminders.length === 0 ? (
              <p className="success" style={{ marginBottom: 0 }}>
                All closure checks passed. No pending blockers or warnings for this class.
              </p>
            ) : (
              <ul style={{ listStyle: "none", padding: 0, margin: 0, display: "grid", gap: 10 }}>
                {combinedReminders.map((rem) => (
                  <li
                    key={`${rem.code}-${rem.title}`}
                    style={{
                      display: "flex",
                      justifyContent: "space-between",
                      alignItems: "center",
                      flexWrap: "wrap",
                      gap: 10,
                      padding: "10px 12px",
                      border: "1px solid var(--line)",
                      borderRadius: 8,
                    }}
                  >
                    <div>
                      <span className={severityBadgeClass(rem.severity)} style={{ marginRight: 8 }}>
                        {rem.severity}
                      </span>
                      <strong>{rem.title}</strong>
                      <div className="hint">{rem.detail}</div>
                    </div>
                    {rem.targetModule && (
                      <button
                        type="button"
                        className="button secondary"
                        onClick={() => onNavigateModule?.(rem.targetModule)}
                      >
                        {rem.actionLabel || `Open ${rem.targetModule}`}
                      </button>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="card" aria-label="Diary closure actions">
            <h3>Closure Workflow</h3>
            {statusData.submittedAt && (
              <p className="hint">
                Submitted by <strong>{statusData.submittedByEmail}</strong> at {statusData.submittedAt}.
              </p>
            )}
            {statusData.closedAt && (
              <p className="hint">
                Closed by <strong>{statusData.closedByEmail}</strong> at {statusData.closedAt}.
              </p>
            )}
            {statusData.reopenedAt && (
              <p className="hint">
                Last reopened by <strong>{statusData.reopenedByEmail}</strong> — Reason: &ldquo;{statusData.reopenReason}&rdquo;.
              </p>
            )}

            {statusData.status === "OPEN" && (
              <>
                <label style={{ display: "block", marginBottom: 12 }}>
                  Submission / Closure Note (optional)
                  <input
                    name="closureNotes"
                    value={actionNotes}
                    onChange={(e) => setActionNotes(e.target.value)}
                    placeholder="e.g. All attendance, lessons, and recovery reviews completed"
                  />
                </label>
                <div className="actions">
                  <button
                    type="button"
                    className="button"
                    disabled={busy || !statusData.readyToSubmit}
                    onClick={() => setConfirmAction("submit")}
                  >
                    Submit Diary for Closure
                  </button>
                  {isManager && (
                    <button
                      type="button"
                      className="button secondary"
                      disabled={busy || !statusData.readyToSubmit}
                      onClick={() => setConfirmAction("close")}
                    >
                      Finalize &amp; Close Diary
                    </button>
                  )}
                </div>
              </>
            )}

            {statusData.status === "SUBMITTED" && (
              <>
                <p>
                  This diary is <strong>SUBMITTED</strong> and awaiting final school manager approval. Teacher edits to attendance and lesson journals are locked.
                </p>
                {isManager && (
                  <div className="actions">
                    <button type="button" className="button" disabled={busy} onClick={() => setConfirmAction("close")}>
                      Finalize &amp; Close Diary
                    </button>
                    <button type="button" className="button secondary" disabled={busy} onClick={() => setConfirmAction("reopen")}>
                      Reopen Diary
                    </button>
                  </div>
                )}
              </>
            )}

            {statusData.status === "CLOSED" && (
              <>
                <p>
                  This class diary is <strong>CLOSED</strong>. Attendance and lesson journal writes are locked to preserve the official term record.
                </p>
                {isManager && (
                  <button type="button" className="button secondary" disabled={busy} onClick={() => setConfirmAction("reopen")}>
                    Reopen Closed Diary
                  </button>
                )}
              </>
            )}
          </section>

          {confirmAction && (
            <div className="workspace-dialog-backdrop" role="dialog" aria-modal="true" aria-labelledby="closure-dialog-title">
              <div className="card workspace-dialog">
                <h2 id="closure-dialog-title">
                  {confirmAction === "submit" && "Submit class diary for closure?"}
                  {confirmAction === "close" && "Finalize and lock class diary?"}
                  {confirmAction === "reopen" && "Reopen class diary?"}
                </h2>
                {confirmAction === "submit" && (
                  <p>
                    Submitting locks teacher edits to attendance and lesson journals in <strong>{activeContext.optionLabel}</strong> while awaiting manager closure.
                  </p>
                )}
                {confirmAction === "close" && (
                  <p>
                    Closing marks <strong>{activeContext.optionLabel}</strong> as officially <strong>CLOSED</strong> and locks all attendance and lesson journal modifications until reopened with an audit reason.
                  </p>
                )}
                {confirmAction === "reopen" && (
                  <>
                    <p>Reopening unlocks attendance and lesson journal edits. A mandatory audit reason is recorded.</p>
                    <label style={{ display: "block", marginBottom: 12 }}>
                      Audit Reason *
                      <input
                        name="reopenReason"
                        value={reopenReason}
                        onChange={(e) => setReopenReason(e.target.value)}
                        placeholder="e.g. Late medical certificate verified by administration"
                      />
                    </label>
                  </>
                )}
                <div className="actions">
                  <button
                    ref={confirmBtnRef}
                    type="button"
                    className="button"
                    disabled={busy}
                    onClick={executeConfirmedAction}
                  >
                    {busy ? "Processing…" : "Confirm"}
                  </button>
                  <button
                    type="button"
                    className="button secondary"
                    disabled={busy}
                    onClick={() => setConfirmAction(null)}
                  >
                    Cancel
                  </button>
                </div>
              </div>
            </div>
          )}
        </>
      )}
    </section>
  );
}
