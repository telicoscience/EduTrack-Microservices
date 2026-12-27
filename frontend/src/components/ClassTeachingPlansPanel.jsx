import { useEffect, useState } from "react";
import {
  applyTeachingPlan,
  archiveTeachingPlan,
  createTeachingPlan,
  listTeachingPlans,
  previewApplyTeachingPlan,
  searchBnccSkills,
  updateTeachingPlan,
} from "../api/TeachingPlanApi.js";
import { formatAssignmentContext } from "../domain/teacherWorkspaceState.js";

export default function ClassTeachingPlansPanel({
  assignment,
  assignments,
  lookups,
  activeContext,
  onDirtyChange,
}) {
  const [plans, setPlans] = useState([]);
  const [bnccResults, setBnccResults] = useState([]);
  const [bnccQuery, setBnccQuery] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Plan composer
  const [editingId, setEditingId] = useState(null);
  const [title, setTitle] = useState("");
  const [gradeLevel, setGradeLevel] = useState(
    lookups.classrooms?.[assignment.classroomId]?.grade || "8th Grade"
  );
  const [estimatedPeriods, setEstimatedPeriods] = useState("2");
  const [objectives, setObjectives] = useState("");
  const [contentOutline, setContentOutline] = useState("");
  const [methodology, setMethodology] = useState("");
  const [homework, setHomework] = useState("");
  const [selectedBnccCodes, setSelectedBnccCodes] = useState([]);
  const [sharedWithSchool, setSharedWithSchool] = useState(false);
  const [isDirty, setIsDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [feedback, setFeedback] = useState({ message: "", error: "" });

  // Apply plan wizard (strictly DRAFT lesson journal entries)
  const [applySource, setApplySource] = useState(null);
  const [applyDate, setApplyDate] = useState("");
  const [applyTargetIds, setApplyTargetIds] = useState([assignment.id]);
  const [applySkipConflicts, setApplySkipConflicts] = useState(false);
  const [applyPreview, setApplyPreview] = useState(null);
  const [applyBusy, setApplyBusy] = useState(false);
  const [applyFeedback, setApplyFeedback] = useState({ message: "", error: "" });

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
        return listTeachingPlans({ subjectId: assignment.subjectId }, controller.signal);
      })
      .then((list) => {
        if (!controller.signal.aborted) setPlans(list || []);
      })
      .catch((err) => {
        if (!controller.signal.aborted) setError(err.message || "Could not load teaching plans.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [assignment.subjectId, reloadKey]);

  useEffect(() => {
    const controller = new AbortController();
    searchBnccSkills({ query: bnccQuery || undefined }, controller.signal)
      .then((list) => {
        if (!controller.signal.aborted) setBnccResults(list || []);
      })
      .catch(() => {
        if (!controller.signal.aborted) setBnccResults([]);
      });
    return () => controller.abort();
  }, [bnccQuery]);

  function toggleBnccCode(code) {
    setSelectedBnccCodes((prev) =>
      prev.includes(code) ? prev.filter((c) => c !== code) : [...prev, code]
    );
    setIsDirty(true);
  }

  function resetForm() {
    setEditingId(null);
    setTitle("");
    setEstimatedPeriods("2");
    setObjectives("");
    setContentOutline("");
    setMethodology("");
    setHomework("");
    setSelectedBnccCodes([]);
    setSharedWithSchool(false);
    setIsDirty(false);
  }

  function startEdit(plan) {
    setEditingId(plan.id);
    setTitle(plan.title || "");
    setGradeLevel(plan.gradeLevel || "8th Grade");
    setEstimatedPeriods(String(plan.estimatedPeriods ?? 2));
    setObjectives(plan.objectives || "");
    setContentOutline(plan.contentOutline || "");
    setMethodology(plan.methodology || "");
    setHomework(plan.homework || "");
    setSelectedBnccCodes(plan.bnccCodes || []);
    setSharedWithSchool(Boolean(plan.sharedWithSchool));
    setIsDirty(true);
    setFeedback({ message: "", error: "" });
  }

  async function handleSavePlan(event) {
    event.preventDefault();
    if (!title.trim() || !contentOutline.trim()) {
      setFeedback({ message: "", error: "Plan title and content outline are required." });
      return;
    }
    setSaving(true);
    setFeedback({ message: "", error: "" });
    const payload = {
      subjectId: assignment.subjectId,
      title: title.trim(),
      gradeLevel: gradeLevel.trim() || "8th Grade",
      estimatedPeriods: Number(estimatedPeriods || 2),
      objectives: objectives.trim() || null,
      contentOutline: contentOutline.trim(),
      methodology: methodology.trim() || null,
      homework: homework.trim() || null,
      bnccCodes: selectedBnccCodes,
      sharedWithSchool,
    };
    try {
      if (editingId) {
        await updateTeachingPlan(editingId, payload);
        setFeedback({ message: `Updated reusable plan "${payload.title}".`, error: "" });
      } else {
        await createTeachingPlan(payload);
        setFeedback({ message: `Saved reusable teaching plan "${payload.title}".`, error: "" });
      }
      resetForm();
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not save teaching plan." });
    } finally {
      setSaving(false);
    }
  }

  async function handleArchive(plan) {
    try {
      await archiveTeachingPlan(plan.id);
      setFeedback({ message: `Archived plan "${plan.title}".`, error: "" });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not archive teaching plan." });
    }
  }

  function openApplyWizard(plan) {
    setApplySource(plan);
    setApplyDate("");
    setApplyTargetIds([assignment.id]);
    setApplySkipConflicts(false);
    setApplyPreview(null);
    setApplyFeedback({ message: "", error: "" });
  }

  function buildApplyPayload(overrideSkip = applySkipConflicts) {
    return {
      targets: applyTargetIds.map((id) => ({ teachingAssignmentId: id, lessonDate: applyDate })),
      skipConflicts: overrideSkip,
    };
  }

  async function handlePreviewApply(event) {
    event.preventDefault();
    if (!applySource || !applyDate || applyTargetIds.length === 0) {
      setApplyFeedback({ message: "", error: "Choose a target date and at least one assigned class." });
      return;
    }
    setApplyBusy(true);
    setApplyFeedback({ message: "", error: "" });
    try {
      const result = await previewApplyTeachingPlan(applySource.id, buildApplyPayload());
      setApplyPreview(result);
    } catch (err) {
      setApplyPreview(null);
      setApplyFeedback({ message: "", error: err.message || "Could not preview plan application." });
    } finally {
      setApplyBusy(false);
    }
  }

  async function handleConfirmApply() {
    if (!applySource) return;
    setApplyBusy(true);
    setApplyFeedback({ message: "", error: "" });
    try {
      const result = await applyTeachingPlan(applySource.id, buildApplyPayload());
      setApplyPreview(null);
      setApplySource(null);
      setFeedback({
        message: `Applied "${applySource.title}" to ${result.createdCount} class(es) as DRAFT lesson journal entries (not marked taught).`,
        error: "",
      });
    } catch (err) {
      setApplyFeedback({ message: "", error: err.message || "Could not apply teaching plan." });
    } finally {
      setApplyBusy(false);
    }
  }

  return (
    <section aria-label="Reusable teaching plans and BNCC skills">
      <div className="page-header" style={{ marginBottom: 14 }}>
        <div>
          <h2>Reusable Teaching Plans &amp; BNCC — {activeContext.subjectLabel}</h2>
          <p className="hint" style={{ margin: 0 }}>
            Tag lesson templates with searchable BNCC curriculum skills. Applying a plan creates <strong>DRAFT</strong> lesson journal entries only — never marks an untaught lesson as recorded.
          </p>
        </div>
      </div>

      <form className="card" style={{ marginBottom: 20 }} onSubmit={handleSavePlan}>
        <h3>{editingId ? `Edit Plan (#${editingId})` : `Create Reusable Plan (${activeContext.subjectLabel})`}</h3>
        <div className="form-grid">
          <label>
            Plan Title *
            <input
              name="planTitle"
              value={title}
              onChange={(e) => { setTitle(e.target.value); setIsDirty(true); }}
              placeholder="e.g. Linear Equations & Cartesian Plane"
            />
          </label>
          <label>
            Grade Level *
            <input
              name="planGradeLevel"
              value={gradeLevel}
              onChange={(e) => { setGradeLevel(e.target.value); setIsDirty(true); }}
            />
          </label>
          <label>
            Estimated Periods (1–12)
            <input
              name="planPeriods"
              type="number"
              min="1"
              max="12"
              value={estimatedPeriods}
              onChange={(e) => { setEstimatedPeriods(e.target.value); setIsDirty(true); }}
            />
          </label>
          <label style={{ display: "flex", alignItems: "center", gap: 8, paddingTop: 22 }}>
            <input
              type="checkbox"
              checked={sharedWithSchool}
              onChange={(e) => { setSharedWithSchool(e.target.checked); setIsDirty(true); }}
            />
            <span>Share template with other school teachers</span>
          </label>
        </div>

        <label style={{ display: "block", marginBottom: 10 }}>
          Learning Objectives (optional)
          <input
            name="planObjectives"
            value={objectives}
            onChange={(e) => { setObjectives(e.target.value); setIsDirty(true); }}
            placeholder="e.g. Connect algebraic equations to linear graphs"
          />
        </label>

        <label style={{ display: "block", marginBottom: 10 }}>
          Content Outline *
          <textarea
            name="planOutline"
            rows={3}
            value={contentOutline}
            onChange={(e) => { setContentOutline(e.target.value); setIsDirty(true); }}
            placeholder="Sequence of concepts, worked examples, and class activities..."
          />
        </label>

        <div className="form-grid">
          <label>
            Methodology (optional)
            <input
              name="planMethodology"
              value={methodology}
              onChange={(e) => { setMethodology(e.target.value); setIsDirty(true); }}
            />
          </label>
          <label>
            Suggested Homework (optional)
            <input
              name="planHomework"
              value={homework}
              onChange={(e) => { setHomework(e.target.value); setIsDirty(true); }}
            />
          </label>
        </div>

        {/* Searchable BNCC Skill Picker */}
        <fieldset style={{ border: "1px solid var(--line)", borderRadius: 8, padding: 12, marginBottom: 14 }}>
          <legend style={{ fontWeight: 700, padding: "0 6px" }}>
            BNCC Skills ({selectedBnccCodes.length} selected)
          </legend>
          <label style={{ display: "block", marginBottom: 10 }}>
            Search BNCC catalog by code or keyword
            <input
              name="bnccSearch"
              value={bnccQuery}
              onChange={(e) => setBnccQuery(e.target.value)}
              placeholder="e.g. EF08MA07 or Cartesian or fractions"
            />
          </label>
          {selectedBnccCodes.length > 0 && (
            <div className="actions" style={{ marginBottom: 10 }}>
              {selectedBnccCodes.map((code) => (
                <button
                  key={code}
                  type="button"
                  className="button secondary"
                  onClick={() => toggleBnccCode(code)}
                >
                  {code} ×
                </button>
              ))}
            </div>
          )}
          <div className="calendar-checkbox-grid">
            {bnccResults.slice(0, 6).map((skill) => {
              const checked = selectedBnccCodes.includes(skill.code);
              return (
                <label key={skill.code} className="calendar-checkbox-item" style={{ alignItems: "flex-start" }}>
                  <input
                    type="checkbox"
                    checked={checked}
                    onChange={() => toggleBnccCode(skill.code)}
                  />
                  <span>
                    <strong>{skill.code}</strong> ({skill.gradeLevel}) — {skill.description}
                  </span>
                </label>
              );
            })}
          </div>
        </fieldset>

        {feedback.error && <p className="error" role="alert">{feedback.error}</p>}
        {feedback.message && <p className="success" role="status">{feedback.message}</p>}

        <div className="actions">
          <button type="submit" className="button" disabled={saving}>
            {saving ? "Saving…" : editingId ? "Update Teaching Plan" : "Save Reusable Plan"}
          </button>
          {(editingId || isDirty) && (
            <button type="button" className="button secondary" onClick={resetForm}>
              Cancel edit
            </button>
          )}
        </div>
      </form>

      {applySource && (
        <section className="card" style={{ marginBottom: 20, background: "#f8fafc" }} aria-label="Apply teaching plan as draft">
          <h3>Apply Plan &ldquo;{applySource.title}&rdquo; (Creates DRAFT Lesson Journals Only)</h3>
          <p className="hint">
            Applying this template inserts <strong>DRAFT</strong> entries into each selected class journal. Nothing is marked as taught until you review and record it in the Lesson Journal tab.
          </p>
          <form onSubmit={handlePreviewApply}>
            <div className="form-grid">
              <label>
                Target Lesson Date *
                <input
                  name="applyPlanDate"
                  type="date"
                  value={applyDate}
                  onChange={(e) => { setApplyDate(e.target.value); setApplyPreview(null); }}
                />
              </label>
            </div>
            <fieldset style={{ border: "1px solid var(--line)", borderRadius: 8, padding: 12, marginBottom: 12 }}>
              <legend style={{ fontWeight: 700, padding: "0 6px" }}>
                Destination Assigned Classes ({applyTargetIds.length} selected)
              </legend>
              <div className="calendar-checkbox-grid">
                {(assignments || []).map((a) => {
                  const ctx = formatAssignmentContext(a, lookups);
                  return (
                    <label key={a.id} className="calendar-checkbox-item">
                      <input
                        type="checkbox"
                        checked={applyTargetIds.includes(a.id)}
                        onChange={() => {
                          setApplyPreview(null);
                          setApplyTargetIds((prev) =>
                            prev.includes(a.id) ? prev.filter((x) => x !== a.id) : [...prev, a.id]
                          );
                        }}
                      />
                      <span>{ctx.optionLabel}</span>
                    </label>
                  );
                })}
              </div>
            </fieldset>
            {applyFeedback.error && <p className="error" role="alert">{applyFeedback.error}</p>}
            <div className="actions">
              <button type="submit" className="button" disabled={applyBusy}>
                {applyBusy ? "Checking…" : "Preview plan application"}
              </button>
              <button type="button" className="button secondary" onClick={() => setApplySource(null)}>
                Close
              </button>
            </div>
          </form>

          {applyPreview && (
            <div style={{ marginTop: 14, paddingTop: 12, borderTop: "1px solid var(--line)" }}>
              <p>
                <strong>Eligible destinations ({applyPreview.eligibleTargets.length})</strong> · Status:{" "}
                <span className="badge badge-warn">DRAFT only</span>
              </p>
              <ul style={{ paddingLeft: 20, marginBottom: 10 }}>
                {applyPreview.eligibleTargets.map((t) => (
                  <li key={`${t.teachingAssignmentId}-${t.lessonDate}`}>{t.assignmentLabel} — {t.lessonDate}</li>
                ))}
              </ul>
              {applyPreview.conflicts.length > 0 && (
                <div className="conflict-box" role="alert" style={{ marginBottom: 12 }}>
                  <p style={{ margin: "0 0 6px", fontWeight: 700 }}>Conflicts ({applyPreview.conflicts.length}):</p>
                  <ul style={{ paddingLeft: 20, margin: 0 }}>
                    {applyPreview.conflicts.map((c) => (
                      <li key={`${c.teachingAssignmentId}-${c.reason}`}><strong>{c.assignmentLabel}</strong>: {c.reason}</li>
                    ))}
                  </ul>
                  <label style={{ display: "flex", alignItems: "center", gap: 8, marginTop: 10 }}>
                    <input
                      type="checkbox"
                      checked={applySkipConflicts}
                      onChange={async (e) => {
                        const nextSkip = e.target.checked;
                        setApplySkipConflicts(nextSkip);
                        try {
                          setApplyPreview(await previewApplyTeachingPlan(applySource.id, buildApplyPayload(nextSkip)));
                        } catch {
                          // keep preview
                        }
                      }}
                    />
                    <span>Skip conflicting classes</span>
                  </label>
                </div>
              )}
              <button
                type="button"
                className="button"
                disabled={applyBusy || !applyPreview.canApply}
                onClick={handleConfirmApply}
              >
                {applyBusy ? "Applying…" : `Confirm & Create ${applyPreview.eligibleTargets.length} Draft(s)`}
              </button>
            </div>
          )}
        </section>
      )}

      {loading && <p role="status">Loading teaching plans…</p>}
      {error && <p className="error" role="alert">{error}</p>}

      {!loading && !error && plans.length === 0 && (
        <p>No reusable teaching plans saved for this subject yet.</p>
      )}

      {!loading && !error && plans.length > 0 && (
        <div className="table-container">
          <table className="students-table">
            <thead>
              <tr>
                <th>Plan</th>
                <th>BNCC Skills</th>
                <th>Periods</th>
                <th>Sharing</th>
                <th className="actions-column">Actions</th>
              </tr>
            </thead>
            <tbody>
              {plans.map((plan) => (
                <tr key={plan.id}>
                  <td>
                    <strong>{plan.title}</strong> ({plan.gradeLevel})
                    <div className="hint">{plan.contentOutline}</div>
                  </td>
                  <td>
                    {(plan.bnccCodes || []).length > 0
                      ? plan.bnccCodes.map((code) => (
                        <span key={code} className="badge" style={{ marginRight: 4 }}>{code}</span>
                      ))
                      : <span className="hint">—</span>}
                  </td>
                  <td>{plan.estimatedPeriods}</td>
                  <td>
                    <span className={`badge ${plan.sharedWithSchool ? "badge-good" : "badge-muted"}`}>
                      {plan.sharedWithSchool ? "School-shared" : "Private"}
                    </span>
                  </td>
                  <td className="actions-column">
                    <div className="actions" style={{ justifyContent: "flex-end" }}>
                      <button type="button" className="button secondary" onClick={() => openApplyWizard(plan)}>
                        Apply as Draft
                      </button>
                      <button type="button" className="button secondary" onClick={() => startEdit(plan)}>
                        Edit
                      </button>
                      <button type="button" className="button secondary" onClick={() => handleArchive(plan)}>
                        Archive
                      </button>
                    </div>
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
