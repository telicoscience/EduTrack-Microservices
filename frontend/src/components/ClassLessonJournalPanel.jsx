import { useEffect, useMemo, useState } from "react";
import { listCalendarEvents } from "../api/CalendarApi.js";
import {
  applyCopyLessonJournal,
  cancelLessonJournal,
  createLessonJournal,
  listLessonJournals,
  previewCopyLessonJournal,
  updateLessonJournal,
} from "../api/LessonJournalApi.js";
import { formatAssignmentContext } from "../domain/teacherWorkspaceState.js";

function statusBadge(status) {
  if (status === "RECORDED") return "badge badge-good";
  if (status === "DRAFT") return "badge badge-warn";
  return "badge badge-muted";
}

export default function ClassLessonJournalPanel({
  assignment,
  assignments,
  lookups,
  activeContext,
  sharedLessonDate = "",
  onSelectLessonDate,
  onDirtyChange,
}) {
  const [entries, setEntries] = useState([]);
  const [calendarEvents, setCalendarEvents] = useState([]);
  const [includeCancelled, setIncludeCancelled] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Composer state (create or edit)
  const [editingId, setEditingId] = useState(null);
  const [lessonDate, setLessonDate] = useState(sharedLessonDate || "");
  const [teachingPeriods, setTeachingPeriods] = useState("2");
  const [status, setStatus] = useState("RECORDED");
  const [topic, setTopic] = useState("");
  const [contentSummary, setContentSummary] = useState("");
  const [methodology, setMethodology] = useState("");
  const [homework, setHomework] = useState("");
  const [bnccCodes, setBnccCodes] = useState("");
  const [isDirty, setIsDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [feedback, setFeedback] = useState({ message: "", error: "" });

  // Flow F04 Copy Wizard state
  const [copySource, setCopySource] = useState(null);
  const [copyDate, setCopyDate] = useState("");
  const [copyTargetIds, setCopyTargetIds] = useState([]);
  const [copyTargetStatus, setCopyTargetStatus] = useState("DRAFT");
  const [copySkipConflicts, setCopySkipConflicts] = useState(false);
  const [copyPreview, setCopyPreview] = useState(null);
  const [copyBusy, setCopyBusy] = useState(false);
  const [copyFeedback, setCopyFeedback] = useState({ message: "", error: "" });

  useEffect(() => {
    onDirtyChange?.(isDirty);
  }, [isDirty, onDirtyChange]);

  useEffect(() => {
    const controller = new AbortController();
    Promise.resolve()
      .then(() => {
        if (!controller.signal.aborted) {
          setLoading(true);
          setError("");
        }
        return Promise.all([
          listLessonJournals(assignment.id, { includeCancelled }, controller.signal),
          listCalendarEvents(
            { academicPeriodId: assignment.academicPeriodId, classroomId: assignment.classroomId },
            controller.signal
          ).catch(() => []),
        ]);
      })
      .then(([list, calEvents]) => {
        if (controller.signal.aborted) return;
        setEntries(list || []);
        setCalendarEvents(calEvents || []);
      })
      .catch((err) => {
        if (!controller.signal.aborted) {
          setError(err.message || "Could not load lesson journal entries.");
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [assignment.id, assignment.academicPeriodId, assignment.classroomId, includeCancelled, reloadKey]);

  const calendarForLessonDate = useMemo(
    () => calendarEvents.find((e) => e.active && e.eventDate === lessonDate) || null,
    [calendarEvents, lessonDate]
  );

  function resetForm() {
    setEditingId(null);
    setLessonDate(sharedLessonDate || "");
    setTeachingPeriods("2");
    setStatus("RECORDED");
    setTopic("");
    setContentSummary("");
    setMethodology("");
    setHomework("");
    setBnccCodes("");
    setIsDirty(false);
  }

  function startEdit(entry) {
    setEditingId(entry.id);
    setLessonDate(entry.lessonDate);
    setTeachingPeriods(String(entry.teachingPeriods));
    setStatus(entry.status === "CANCELLED" ? "DRAFT" : entry.status);
    setTopic(entry.topic || "");
    setContentSummary(entry.contentSummary || "");
    setMethodology(entry.methodology || "");
    setHomework(entry.homework || "");
    setBnccCodes(entry.bnccCodes || "");
    setIsDirty(true);
    setFeedback({ message: "", error: "" });
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (!lessonDate || !topic.trim() || !contentSummary.trim()) {
      setFeedback({ message: "", error: "Lesson date, topic, and content summary are required." });
      return;
    }
    setSaving(true);
    setFeedback({ message: "", error: "" });
    const payload = {
      lessonDate,
      teachingPeriods: Number(teachingPeriods || 1),
      topic: topic.trim(),
      contentSummary: contentSummary.trim(),
      methodology: methodology.trim() || null,
      homework: homework.trim() || null,
      bnccCodes: bnccCodes.trim() || null,
      status,
    };
    try {
      if (editingId) {
        await updateLessonJournal(editingId, payload);
        setFeedback({ message: `Updated lesson journal for ${lessonDate}.`, error: "" });
      } else {
        await createLessonJournal(assignment.id, payload);
        setFeedback({ message: `Saved lesson journal (${status}) for ${lessonDate}.`, error: "" });
      }
      resetForm();
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not save lesson journal entry." });
    } finally {
      setSaving(false);
    }
  }

  async function handleMarkRecorded(entry) {
    try {
      await updateLessonJournal(entry.id, {
        lessonDate: entry.lessonDate,
        teachingPeriods: entry.teachingPeriods,
        topic: entry.topic,
        contentSummary: entry.contentSummary,
        methodology: entry.methodology || null,
        homework: entry.homework || null,
        bnccCodes: entry.bnccCodes || null,
        status: "RECORDED",
      });
      setFeedback({ message: `Marked "${entry.topic}" (${entry.lessonDate}) as RECORDED.`, error: "" });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not update lesson status." });
    }
  }

  async function handleCancel(entry) {
    try {
      await cancelLessonJournal(entry.id);
      setFeedback({ message: `Cancelled lesson journal for ${entry.lessonDate} (history preserved).`, error: "" });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not cancel lesson journal entry." });
    }
  }

  function openCopyWizard(entry) {
    setCopySource(entry);
    setCopyDate(entry.lessonDate);
    const otherIds = (assignments || []).filter((a) => a.id !== assignment.id).map((a) => a.id);
    setCopyTargetIds(otherIds.length > 0 ? [otherIds[0]] : [assignment.id]);
    setCopyTargetStatus("DRAFT");
    setCopySkipConflicts(false);
    setCopyPreview(null);
    setCopyFeedback({ message: "", error: "" });
  }

  function toggleCopyTarget(id) {
    setCopyPreview(null);
    setCopyTargetIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  }

  function buildCopyPayload(overrideSkip = copySkipConflicts) {
    return {
      targets: copyTargetIds.map((id) => ({ teachingAssignmentId: id, lessonDate: copyDate })),
      targetStatus: copyTargetStatus,
      skipConflicts: overrideSkip,
    };
  }

  async function handlePreviewCopy(event) {
    event.preventDefault();
    if (!copySource || !copyDate || copyTargetIds.length === 0) {
      setCopyFeedback({ message: "", error: "Choose a destination date and at least one assigned class." });
      return;
    }
    setCopyBusy(true);
    setCopyFeedback({ message: "", error: "" });
    try {
      const result = await previewCopyLessonJournal(copySource.id, buildCopyPayload());
      setCopyPreview(result);
    } catch (err) {
      setCopyPreview(null);
      setCopyFeedback({ message: "", error: err.message || "Could not preview lesson copy." });
    } finally {
      setCopyBusy(false);
    }
  }

  async function handleConfirmCopy() {
    if (!copySource) return;
    setCopyBusy(true);
    setCopyFeedback({ message: "", error: "" });
    try {
      const result = await applyCopyLessonJournal(copySource.id, buildCopyPayload());
      setCopyPreview(null);
      setCopySource(null);
      setFeedback({
        message: `Copied "${copySource.topic}" to ${result.createdCount} destination(s) as ${copyTargetStatus}${result.skippedCount > 0 ? ` (${result.skippedCount} skipped)` : ""}.`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setCopyFeedback({ message: "", error: err.message || "Could not copy lesson entry." });
    } finally {
      setCopyBusy(false);
    }
  }

  return (
    <section aria-label="Registro de conteúdos ministrados">
      <div className="page-header" style={{ marginBottom: 14 }}>
        <div>
          <h2>Conteúdos — {activeContext.subjectLabel}</h2>
          <p className="hint" style={{ margin: 0 }}>
            Registre aulas ministradas ou salve rascunhos. Cópias revisadas entram sempre como <strong>RASCUNHO</strong> e nunca registram aulas não ministradas.
          </p>
        </div>
        <label style={{ display: "flex", alignItems: "center", gap: 8 }}>
          <input
            type="checkbox"
            checked={includeCancelled}
            onChange={(e) => setIncludeCancelled(e.target.checked)}
          />
          <span>Mostrar cancelados</span>
        </label>
      </div>

      {sharedLessonDate && !editingId && (
        <p className="workspace-dirty-banner" role="status" style={{ marginTop: 0, marginBottom: 14 }}>
          Data sincronizada com a aba Frequência: <strong>{sharedLessonDate}</strong>.
        </p>
      )}

      <form className="card" style={{ marginBottom: 20 }} onSubmit={handleSubmit}>
        <h3>{editingId ? `Editar Conteúdo (#${editingId})` : `Registrar Aula em ${activeContext.subjectLabel}`}</h3>
        <div className="form-grid">
          <label>
            Data da Aula *
            <input
              name="lessonDate"
              type="date"
              value={lessonDate}
              onChange={(e) => {
                setLessonDate(e.target.value);
                onSelectLessonDate?.(e.target.value);
                setIsDirty(true);
              }}
            />
          </label>
          <label>
            Tempos de Aula (1–12)
            <input
              name="lessonPeriods"
              type="number"
              min="1"
              max="12"
              value={teachingPeriods}
              onChange={(e) => { setTeachingPeriods(e.target.value); setIsDirty(true); }}
            />
          </label>
          <label>
            Situação
            <select
              aria-label="Situação do registro de conteúdo"
              value={status}
              onChange={(e) => { setStatus(e.target.value); setIsDirty(true); }}
            >
              <option value="RECORDED">REGISTRADO (aula ministrada)</option>
              <option value="DRAFT">RASCUNHO (planejado / não confirmado)</option>
            </select>
          </label>
          <label>
            Códigos BNCC (opcional)
            <input
              name="lessonBncc"
              value={bnccCodes}
              onChange={(e) => { setBnccCodes(e.target.value); setIsDirty(true); }}
              placeholder="Ex.: EF08MA07, EF08MA08"
            />
          </label>
          <label>
            Tema / Título da Aula *
            <input
              name="lessonTopic"
              value={topic}
              onChange={(e) => { setTopic(e.target.value); setIsDirty(true); }}
              placeholder="Ex.: Equações do 1º grau com uma incógnita"
            />
          </label>
          <label>
            Metodologia (opcional)
            <input
              name="lessonMethodology"
              value={methodology}
              onChange={(e) => { setMethodology(e.target.value); setIsDirty(true); }}
              placeholder="Ex.: Resolução orientada em duplas"
            />
          </label>
        </div>

        <label style={{ display: "block", marginBottom: 12 }}>
          Resumo do Conteúdo *
          <textarea
            name="lessonContent"
            rows={3}
            value={contentSummary}
            onChange={(e) => { setContentSummary(e.target.value); setIsDirty(true); }}
            placeholder="Descreva os conceitos trabalhados, exemplos e observações da turma..."
          />
        </label>

        <label style={{ display: "block", marginBottom: 12 }}>
          Tarefa de Casa / Encaminhamento (opcional)
          <input
            name="lessonHomework"
            value={homework}
            onChange={(e) => { setHomework(e.target.value); setIsDirty(true); }}
            placeholder="Ex.: Caderno de atividades págs. 42-43"
          />
        </label>

        {calendarForLessonDate && (
          <p
            className={calendarForLessonDate.eventType === "HOLIDAY" || calendarForLessonDate.eventType === "RECESS" ? "error" : "workspace-dirty-banner"}
            role="status"
            style={{ marginTop: 0, marginBottom: 12 }}
          >
            School calendar on {lessonDate}: <strong>{calendarForLessonDate.eventType}</strong> — {calendarForLessonDate.title}.
          </p>
        )}

        {feedback.error && <p className="error" role="alert">{feedback.error}</p>}
        {feedback.message && <p className="success" role="status">{feedback.message}</p>}

        <div className="actions">
          <button type="submit" className="button" disabled={saving}>
            {saving ? "Saving…" : editingId ? "Save Changes" : "Save Lesson Entry"}
          </button>
          {(editingId || isDirty) && (
            <button type="button" className="button secondary" onClick={resetForm}>
              Cancel edit
            </button>
          )}
        </div>
      </form>

      {/* Flow F04: Reviewed Copy to Other Assigned Classes / Dates */}
      {copySource && (
        <section className="card" style={{ marginBottom: 20, background: "#f8fafc" }} aria-label="Copy reviewed lesson content">
          <h3>Copy Lesson Content (Flow F04): &ldquo;{copySource.topic}&rdquo;</h3>
          <p className="hint">
            Only the classes and date you choose below will receive this reviewed content. Copied entries default to <strong>DRAFT</strong> until reviewed in each class.
          </p>
          <form onSubmit={handlePreviewCopy}>
            <div className="form-grid">
              <label>
                Target Date *
                <input
                  name="copyDate"
                  type="date"
                  value={copyDate}
                  onChange={(e) => { setCopyDate(e.target.value); setCopyPreview(null); }}
                />
              </label>
              <label>
                Target Entry Status
                <select
                  aria-label="Copy target status"
                  value={copyTargetStatus}
                  onChange={(e) => { setCopyTargetStatus(e.target.value); setCopyPreview(null); }}
                >
                  <option value="DRAFT">DRAFT (recommended — review before marking taught)</option>
                  <option value="RECORDED">RECORDED (already taught on target date)</option>
                </select>
              </label>
            </div>

            <fieldset style={{ border: "1px solid var(--line)", borderRadius: 8, padding: 12, marginBottom: 12 }}>
              <legend style={{ fontWeight: 700, padding: "0 6px" }}>
                Destination Assigned Classes ({copyTargetIds.length} selected)
              </legend>
              <div className="calendar-checkbox-grid">
                {(assignments || []).map((a) => {
                  const ctx = formatAssignmentContext(a, lookups);
                  return (
                    <label key={a.id} className="calendar-checkbox-item">
                      <input
                        type="checkbox"
                        checked={copyTargetIds.includes(a.id)}
                        onChange={() => toggleCopyTarget(a.id)}
                      />
                      <span>{ctx.optionLabel}</span>
                    </label>
                  );
                })}
              </div>
            </fieldset>

            {copyFeedback.error && <p className="error" role="alert">{copyFeedback.error}</p>}

            <div className="actions">
              <button type="submit" className="button" disabled={copyBusy}>
                {copyBusy ? "Checking destinations…" : "Preview copy destinations"}
              </button>
              <button type="button" className="button secondary" onClick={() => setCopySource(null)}>
                Close copy panel
              </button>
            </div>
          </form>

          {copyPreview && (
            <div style={{ marginTop: 14, paddingTop: 12, borderTop: "1px solid var(--line)" }}>
              <p>
                <strong>Eligible destinations ({copyPreview.eligibleTargets.length})</strong> as{" "}
                <span className={statusBadge(copyPreview.targetStatus)}>{copyPreview.targetStatus}</span>:
              </p>
              {copyPreview.eligibleTargets.length > 0 && (
                <ul style={{ paddingLeft: 20, marginBottom: 10 }}>
                  {copyPreview.eligibleTargets.map((t) => (
                    <li key={`${t.teachingAssignmentId}-${t.lessonDate}`}>
                      {t.assignmentLabel} — <strong>{t.lessonDate}</strong>
                    </li>
                  ))}
                </ul>
              )}
              {copyPreview.conflicts.length > 0 && (
                <div className="conflict-box" role="alert" style={{ marginBottom: 12 }}>
                  <p style={{ margin: "0 0 6px", fontWeight: 700 }}>
                    Conflicts detected ({copyPreview.conflicts.length}):
                  </p>
                  <ul style={{ paddingLeft: 20, margin: 0 }}>
                    {copyPreview.conflicts.map((c) => (
                      <li key={`${c.teachingAssignmentId}-${c.lessonDate}-${c.reason}`}>
                        <strong>{c.assignmentLabel}</strong> ({c.lessonDate}): {c.reason}
                      </li>
                    ))}
                  </ul>
                  <label style={{ display: "flex", alignItems: "center", gap: 8, marginTop: 10 }}>
                    <input
                      type="checkbox"
                      checked={copySkipConflicts}
                      onChange={async (e) => {
                        const nextSkip = e.target.checked;
                        setCopySkipConflicts(nextSkip);
                        try {
                          const refreshed = await previewCopyLessonJournal(copySource.id, buildCopyPayload(nextSkip));
                          setCopyPreview(refreshed);
                        } catch {
                          // preserve current preview
                        }
                      }}
                    />
                    <span>Skip conflicting destinations and copy only to eligible classes</span>
                  </label>
                </div>
              )}
              <div className="actions">
                <button
                  type="button"
                  className="button"
                  disabled={copyBusy || !copyPreview.canApply}
                  onClick={handleConfirmCopy}
                >
                  {copyBusy ? "Copying…" : `Confirm copy (${copyPreview.eligibleTargets.length} entries)`}
                </button>
              </div>
            </div>
          )}
        </section>
      )}

      {loading && <p role="status">Loading lesson journal…</p>}
      {error && (
        <div className="error load-error" role="alert">
          <span>{error}</span>
          <button type="button" className="button secondary" onClick={() => setReloadKey((k) => k + 1)}>
            Retry
          </button>
        </div>
      )}

      {!loading && !error && entries.length === 0 && (
        <p>No lesson journal entries recorded yet for this class assignment.</p>
      )}

      {!loading && !error && entries.length > 0 && (
        <div className="table-container">
          <table className="students-table">
            <thead>
              <tr>
                <th>Date</th>
                <th>Topic &amp; Summary</th>
                <th>Periods</th>
                <th>Status</th>
                <th className="actions-column">Actions</th>
              </tr>
            </thead>
            <tbody>
              {entries.map((entry) => (
                <tr key={entry.id}>
                  <td><strong>{entry.lessonDate}</strong></td>
                  <td>
                    <div><strong>{entry.topic}</strong></div>
                    <div className="hint">{entry.contentSummary}</div>
                    {entry.bnccCodes && <div className="hint">BNCC: {entry.bnccCodes}</div>}
                    {entry.copiedFromEntryId && (
                      <div className="hint">Copied from entry #{entry.copiedFromEntryId}</div>
                    )}
                  </td>
                  <td>{entry.teachingPeriods}</td>
                  <td><span className={statusBadge(entry.status)}>{entry.status}</span></td>
                  <td className="actions-column">
                    {entry.status !== "CANCELLED" ? (
                      <div className="actions" style={{ justifyContent: "flex-end" }}>
                        {entry.status === "DRAFT" && (
                          <button type="button" className="button secondary" onClick={() => handleMarkRecorded(entry)}>
                            Mark Recorded
                          </button>
                        )}
                        <button type="button" className="button secondary" onClick={() => startEdit(entry)}>
                          Edit
                        </button>
                        <button type="button" className="button secondary" onClick={() => openCopyWizard(entry)}>
                          Copy
                        </button>
                        <button type="button" className="button secondary" onClick={() => handleCancel(entry)}>
                          Cancel
                        </button>
                      </div>
                    ) : (
                      <span className="hint">History preserved</span>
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
