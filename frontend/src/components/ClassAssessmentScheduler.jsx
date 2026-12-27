import { useEffect, useMemo, useRef, useState } from "react";
import {
  cancelActivity,
  createActivity,
  updateActivity,
  updateActivityStatus,
} from "../api/ActivitiesApi.js";
import { listCalendarEvents } from "../api/CalendarApi.js";

function formatScore(value) {
  return value === null || value === undefined ? "—" : Number(value).toFixed(2);
}

function activityStatusBadge(status) {
  if (status === "PUBLISHED") return "badge badge-good";
  if (status === "DRAFT") return "badge badge-warn";
  if (status === "CLOSED") return "badge";
  return "badge badge-muted";
}

export default function ClassAssessmentScheduler({
  assignment,
  activeContext,
  activities,
  onDirtyChange,
  onChanged,
}) {
  const [calendarEvents, setCalendarEvents] = useState([]);
  const [editingId, setEditingId] = useState(null);
  const [title, setTitle] = useState("");
  const [type, setType] = useState("EXAM");
  const [status, setStatus] = useState("DRAFT");
  const [maxScore, setMaxScore] = useState("10");
  const [weight, setWeight] = useState("1");
  const [dueDate, setDueDate] = useState("");
  const [description, setDescription] = useState("");
  const [isDirty, setIsDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [feedback, setFeedback] = useState({ message: "", error: "" });
  const [confirmCancelTarget, setConfirmCancelTarget] = useState(null);

  const keepButtonRef = useRef(null);

  useEffect(() => {
    onDirtyChange?.(isDirty);
  }, [isDirty, onDirtyChange]);

  useEffect(() => {
    const controller = new AbortController();
    listCalendarEvents(
      { academicPeriodId: assignment.academicPeriodId, classroomId: assignment.classroomId },
      controller.signal
    )
      .then((list) => {
        if (!controller.signal.aborted) setCalendarEvents(list || []);
      })
      .catch(() => {
        if (!controller.signal.aborted) setCalendarEvents([]);
      });
    return () => controller.abort();
  }, [assignment.academicPeriodId, assignment.classroomId]);

  useEffect(() => {
    if (!confirmCancelTarget) return;
    keepButtonRef.current?.focus();
    const onKeyDown = (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        setConfirmCancelTarget(null);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [confirmCancelTarget]);

  const calendarForDueDate = useMemo(
    () => calendarEvents.find((e) => e.active && e.eventDate === dueDate) || null,
    [calendarEvents, dueDate]
  );

  function resetForm() {
    setEditingId(null);
    setTitle("");
    setType("EXAM");
    setStatus("DRAFT");
    setMaxScore("10");
    setWeight("1");
    setDueDate("");
    setDescription("");
    setIsDirty(false);
  }

  function startEdit(act) {
    setEditingId(act.id);
    setTitle(act.title || "");
    setType(act.type || "EXAM");
    setStatus(act.status || "DRAFT");
    setMaxScore(String(act.maxScore ?? 10));
    setWeight(String(act.weight ?? 1));
    setDueDate(act.dueDate || "");
    setDescription(act.description || "");
    setIsDirty(true);
    setFeedback({ message: "", error: "" });
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (!title.trim() || !dueDate) {
      setFeedback({ message: "", error: "Enter an assessment title and due date." });
      return;
    }
    setSaving(true);
    setFeedback({ message: "", error: "" });
    const payload = {
      title: title.trim(),
      description: description.trim() || null,
      type,
      status,
      classroomId: assignment.classroomId,
      subjectId: assignment.subjectId,
      academicPeriodId: assignment.academicPeriodId,
      teachingAssignmentId: assignment.id,
      maxScore: Number(maxScore || 10),
      weight: Number(weight || 1),
      dueDate,
    };
    try {
      if (editingId) {
        await updateActivity(editingId, payload);
        setFeedback({ message: `Updated assessment "${payload.title}".`, error: "" });
      } else {
        await createActivity(payload);
        setFeedback({ message: `Scheduled "${payload.title}" (${status}) for ${dueDate}.`, error: "" });
      }
      resetForm();
      onChanged?.();
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not save assessment." });
    } finally {
      setSaving(false);
    }
  }

  async function handleTransitionStatus(act, nextStatus) {
    setSaving(true);
    setFeedback({ message: "", error: "" });
    try {
      await updateActivityStatus(act.id, nextStatus);
      setFeedback({ message: `Assessment "${act.title}" transitioned to ${nextStatus}.`, error: "" });
      onChanged?.();
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not update assessment status." });
    } finally {
      setSaving(false);
    }
  }

  async function handleConfirmCancel() {
    if (!confirmCancelTarget) return;
    setSaving(true);
    setFeedback({ message: "", error: "" });
    try {
      await cancelActivity(confirmCancelTarget.id);
      const cancelledTitle = confirmCancelTarget.title;
      setConfirmCancelTarget(null);
      setFeedback({ message: `Cancelled "${cancelledTitle}" (historical record preserved).`, error: "" });
      onChanged?.();
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not cancel assessment." });
    } finally {
      setSaving(false);
    }
  }

  return (
    <section aria-label="Assessment scheduling">
      <h2>Assessment Scheduling — {activeContext.subjectLabel} ({activities?.length ?? 0})</h2>

      <form className="card" style={{ marginBottom: 20 }} onSubmit={handleSubmit}>
        <h3>{editingId ? `Edit Assessment (#${editingId})` : `Schedule Assessment in ${activeContext.subjectLabel}`}</h3>
        <div className="form-grid">
          <label>
            Title *
            <input
              name="activityTitle"
              value={title}
              onChange={(e) => { setTitle(e.target.value); setIsDirty(true); }}
              placeholder="e.g. Unit 2 Exam"
            />
          </label>
          <label>
            Type
            <select
              aria-label="Assessment type"
              value={type}
              onChange={(e) => { setType(e.target.value); setIsDirty(true); }}
            >
              <option value="EXAM">EXAM</option>
              <option value="ASSIGNMENT">ASSIGNMENT</option>
              <option value="PROJECT">PROJECT</option>
              <option value="QUIZ">QUIZ</option>
              <option value="PARTICIPATION">PARTICIPATION</option>
              <option value="RECOVERY">RECOVERY</option>
            </select>
          </label>
          <label>
            Initial Status
            <select
              aria-label="Assessment status"
              value={status}
              onChange={(e) => { setStatus(e.target.value); setIsDirty(true); }}
            >
              <option value="DRAFT">DRAFT (teacher-only planning)</option>
              <option value="PUBLISHED">PUBLISHED (visible to students)</option>
            </select>
          </label>
          <label>
            Max Score
            <input
              name="activityMaxScore"
              type="number"
              step="0.01"
              min="0.01"
              value={maxScore}
              onChange={(e) => { setMaxScore(e.target.value); setIsDirty(true); }}
            />
          </label>
          <label>
            Weight
            <input
              name="activityWeight"
              type="number"
              step="0.1"
              min="0.1"
              value={weight}
              onChange={(e) => { setWeight(e.target.value); setIsDirty(true); }}
            />
          </label>
          <label>
            Due Date *
            <input
              name="activityDueDate"
              type="date"
              value={dueDate}
              onChange={(e) => { setDueDate(e.target.value); setIsDirty(true); }}
            />
          </label>
        </div>

        <label style={{ display: "block", marginBottom: 12 }}>
          Instructions / Notes (optional)
          <input
            name="activityDescription"
            value={description}
            onChange={(e) => { setDescription(e.target.value); setIsDirty(true); }}
            placeholder="e.g. Chapters 3 and 4; calculator not allowed"
          />
        </label>

        {calendarForDueDate && (
          <p
            className={calendarForDueDate.eventType === "HOLIDAY" || calendarForDueDate.eventType === "RECESS" ? "error" : "workspace-dirty-banner"}
            role="status"
            style={{ marginTop: 0, marginBottom: 12 }}
          >
            School calendar on {dueDate}: <strong>{calendarForDueDate.eventType}</strong> — {calendarForDueDate.title}.
          </p>
        )}

        {feedback.error && <p className="error" role="alert">{feedback.error}</p>}
        {feedback.message && <p className="success" role="status">{feedback.message}</p>}

        <div className="actions">
          <button type="submit" className="button" disabled={saving}>
            {saving ? "Saving…" : editingId ? "Save Assessment Changes" : "Schedule Assessment"}
          </button>
          {(editingId || isDirty) && (
            <button type="button" className="button secondary" onClick={resetForm}>
              Cancel edit
            </button>
          )}
        </div>
      </form>

      {confirmCancelTarget && (
        <div className="workspace-dialog-backdrop" role="dialog" aria-modal="true" aria-labelledby="cancel-activity-title">
          <div className="card workspace-dialog">
            <h2 id="cancel-activity-title">Cancel assessment &ldquo;{confirmCancelTarget.title}&rdquo;?</h2>
            <p>
              Cancelling marks this assessment as <strong>CANCELLED</strong> while preserving historical records. Students will no longer see it as active work.
            </p>
            <div className="actions">
              <button
                ref={keepButtonRef}
                type="button"
                className="button secondary"
                disabled={saving}
                onClick={() => setConfirmCancelTarget(null)}
              >
                Keep assessment
              </button>
              <button
                type="button"
                className="button"
                disabled={saving}
                onClick={handleConfirmCancel}
              >
                {saving ? "Cancelling…" : "Confirm cancel"}
              </button>
            </div>
          </div>
        </div>
      )}

      {(activities || []).length === 0 ? (
        <p>No assessments scheduled yet for this class assignment.</p>
      ) : (
        <div className="table-container">
          <table className="students-table">
            <thead>
              <tr>
                <th>Title</th>
                <th>Type</th>
                <th>Max / Weight</th>
                <th>Due Date</th>
                <th>Status</th>
                <th className="actions-column">Actions</th>
              </tr>
            </thead>
            <tbody>
              {(activities || []).map((act) => (
                <tr key={act.id}>
                  <td>
                    <strong>{act.title}</strong>
                    {act.description && <div className="hint">{act.description}</div>}
                  </td>
                  <td>{act.type}</td>
                  <td>{formatScore(act.maxScore)} · w={act.weight ?? 1}</td>
                  <td>{act.dueDate}</td>
                  <td><span className={activityStatusBadge(act.status)}>{act.status}</span></td>
                  <td className="actions-column">
                    {act.status !== "CANCELLED" ? (
                      <div className="actions" style={{ justifyContent: "flex-end" }}>
                        {act.status === "DRAFT" && (
                          <button
                            type="button"
                            className="button secondary"
                            disabled={saving}
                            onClick={() => handleTransitionStatus(act, "PUBLISHED")}
                          >
                            Publish
                          </button>
                        )}
                        {act.status === "PUBLISHED" && (
                          <button
                            type="button"
                            className="button secondary"
                            disabled={saving}
                            onClick={() => handleTransitionStatus(act, "CLOSED")}
                          >
                            Close
                          </button>
                        )}
                        {act.status !== "CLOSED" && (
                          <button type="button" className="button secondary" onClick={() => startEdit(act)}>
                            Edit
                          </button>
                        )}
                        <button
                          type="button"
                          className="button secondary"
                          disabled={saving}
                          onClick={() => setConfirmCancelTarget(act)}
                        >
                          Cancel
                        </button>
                      </div>
                    ) : (
                      <span className="hint">Cancelled</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
