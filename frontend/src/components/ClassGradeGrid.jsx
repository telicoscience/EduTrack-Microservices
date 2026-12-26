import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { getGradeById, recordGrade, updateGrade } from "../api/GradesApi.js";
import {
  clearScopedDrafts,
  computeClassGridSummary,
  loadScopedDrafts,
  parseGridScore,
  saveScopedDrafts,
} from "../domain/gradeDraftStore.js";

function formatScore(value) {
  return value === null || value === undefined ? "—" : Number(value).toFixed(2);
}

function getLocalStorageSafe() {
  try {
    return typeof window !== "undefined" ? window.localStorage : null;
  } catch {
    return null;
  }
}

function SyncBadge({ state, serverStatus }) {
  if (state === "SAVING") return <span className="badge">Saving…</span>;
  if (state === "PENDING_DRAFT") return <span className="badge badge-warn">Pending draft</span>;
  if (state === "FAILED") return <span className="badge badge-danger">Failed — Retry</span>;
  if (state === "CONFLICT") return <span className="badge badge-danger">Version conflict</span>;
  if (serverStatus === "PUBLISHED") return <span className="badge badge-good">Synced · PUBLISHED</span>;
  if (serverStatus === "DRAFT") return <span className="badge">Synced · DRAFT</span>;
  return <span className="badge badge-muted">Not graded</span>;
}

function ClassGradeGridBody({
  userId,
  assignmentId,
  activeContext,
  activeActivities,
  effectiveActivityId,
  activeActivity,
  onSelectActivity,
  roster,
  grades,
  studentsLookup,
  passingScore,
  onDirtyChange,
  onGradeSynced,
}) {
  const initialDrafts = useMemo(
    () => loadScopedDrafts(getLocalStorageSafe(), userId, assignmentId, effectiveActivityId),
    [userId, assignmentId, effectiveActivityId]
  );

  const [draftEntries, setDraftEntries] = useState(() => initialDrafts);
  const [rowStates, setRowStates] = useState(() => {
    const next = {};
    Object.keys(initialDrafts).forEach((studentId) => {
      next[studentId] = { syncState: "PENDING_DRAFT", error: "", conflictServerGrade: null };
    });
    return next;
  });
  const [recoveredCount, setRecoveredCount] = useState(() => Object.keys(initialDrafts).length);
  const [batchMessage, setBatchMessage] = useState("");
  const [batchError, setBatchError] = useState("");
  const [savingBatch, setSavingBatch] = useState(false);
  const [publishDialogOpen, setPublishDialogOpen] = useState(false);
  const [publishing, setPublishing] = useState(false);

  const inputRefs = useRef({});
  const confirmPublishRef = useRef(null);

  const serverGradeByStudent = useMemo(() => {
    const map = {};
    (grades || []).forEach((g) => {
      if (String(g.activityId) === effectiveActivityId) {
        map[String(g.studentId)] = g;
      }
    });
    return map;
  }, [grades, effectiveActivityId]);

  const rows = useMemo(() => {
    return (roster || []).map((enr) => {
      const sid = String(enr.studentId);
      const student = studentsLookup[enr.studentId];
      const serverGrade = serverGradeByStudent[sid] || null;
      const hasDraft = Object.prototype.hasOwnProperty.call(draftEntries, sid);
      const inputValue = hasDraft
        ? draftEntries[sid]
        : serverGrade && serverGrade.score !== null && serverGrade.score !== undefined
          ? String(serverGrade.score)
          : "";
      const rowMeta = rowStates[sid] || {
        syncState: hasDraft ? "PENDING_DRAFT" : "SYNCED",
        error: "",
        conflictServerGrade: null,
      };
      return {
        studentId: enr.studentId,
        sid,
        studentName: student ? student.name : `Student #${enr.studentId}`,
        registration: student?.registration || "—",
        serverGrade,
        inputValue,
        hasDraft,
        syncState: rowMeta.syncState,
        error: rowMeta.error,
        conflictServerGrade: rowMeta.conflictServerGrade,
      };
    });
  }, [roster, studentsLookup, serverGradeByStudent, draftEntries, rowStates]);

  const summary = useMemo(() => computeClassGridSummary(rows, passingScore), [rows, passingScore]);

  const hasUnsavedWork = summary.pendingSyncCount > 0 || summary.failedCount > 0 || summary.conflictCount > 0;
  useEffect(() => {
    onDirtyChange?.(hasUnsavedWork);
  }, [hasUnsavedWork, onDirtyChange]);

  useEffect(() => {
    if (!publishDialogOpen) return;
    confirmPublishRef.current?.focus();
    const onKeyDown = (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        setPublishDialogOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [publishDialogOpen]);

  function updateDraft(sid, nextValue) {
    const nextDrafts = { ...draftEntries, [sid]: nextValue };
    setDraftEntries(nextDrafts);
    saveScopedDrafts(getLocalStorageSafe(), userId, assignmentId, effectiveActivityId, nextDrafts);
    setRowStates((prev) => ({
      ...prev,
      [sid]: {
        syncState: "PENDING_DRAFT",
        error: "",
        conflictServerGrade: prev[sid]?.conflictServerGrade || null,
      },
    }));
    setBatchMessage("");
    setBatchError("");
  }

  function removeDraft(sid) {
    setDraftEntries((prev) => {
      const next = { ...prev };
      delete next[sid];
      saveScopedDrafts(getLocalStorageSafe(), userId, assignmentId, effectiveActivityId, next);
      return next;
    });
  }

  function handleDiscardAllLocalDrafts() {
    clearScopedDrafts(getLocalStorageSafe(), userId, assignmentId, effectiveActivityId);
    setDraftEntries({});
    setRowStates({});
    setRecoveredCount(0);
    setBatchMessage("Local drafts cleared. Displaying server-confirmed values.");
    setBatchError("");
  }

  async function saveSingleRow(row, { forceVersion = null, targetStatus = null } = {}) {
    if (!activeActivity) return false;
    const parsed = parseGridScore(row.inputValue, activeActivity.maxScore);
    if (!parsed.valid) {
      setRowStates((prev) => ({
        ...prev,
        [row.sid]: { syncState: "FAILED", error: parsed.error, conflictServerGrade: null },
      }));
      return false;
    }

    setRowStates((prev) => ({
      ...prev,
      [row.sid]: { syncState: "SAVING", error: "", conflictServerGrade: prev[row.sid]?.conflictServerGrade || null },
    }));

    try {
      const existing = row.serverGrade;
      const effectiveStatus = targetStatus || existing?.status || "DRAFT";
      let savedGrade = null;

      if (existing) {
        savedGrade = await updateGrade(existing.id, {
          score: parsed.value,
          status: effectiveStatus,
          reason: targetStatus === "PUBLISHED"
            ? "Published via Teacher Workspace keyboard grid"
            : "Updated via Teacher Workspace keyboard grid",
          expectedVersion: forceVersion ?? existing.version,
        });
      } else {
        savedGrade = await recordGrade({
          studentId: row.studentId,
          activityId: activeActivity.id,
          score: parsed.value,
          status: effectiveStatus,
          reason: "Recorded via Teacher Workspace keyboard grid",
        });
      }

      removeDraft(row.sid);
      setRowStates((prev) => ({
        ...prev,
        [row.sid]: { syncState: "SYNCED", error: "", conflictServerGrade: null },
      }));
      if (savedGrade) {
        onGradeSynced?.(savedGrade);
      }
      return true;
    } catch (err) {
      if (err.status === 409 && row.serverGrade?.id) {
        let latestServer = null;
        try {
          latestServer = await getGradeById(row.serverGrade.id);
        } catch {
          latestServer = null;
        }
        setRowStates((prev) => ({
          ...prev,
          [row.sid]: {
            syncState: "CONFLICT",
            error: "This grade was modified on another client (for example, Boletim+ Mobile). Reconcile below.",
            conflictServerGrade: latestServer,
          },
        }));
      } else {
        setRowStates((prev) => ({
          ...prev,
          [row.sid]: {
            syncState: "FAILED",
            error: err.message || "Could not save grade. Your draft is preserved locally.",
            conflictServerGrade: null,
          },
        }));
      }
      return false;
    }
  }

  async function handleSaveAllPending() {
    const targets = rows.filter((r) => r.syncState === "PENDING_DRAFT" || r.syncState === "FAILED");
    if (targets.length === 0) return;

    setSavingBatch(true);
    setBatchMessage("");
    setBatchError("");
    let saved = 0;
    let failed = 0;

    for (const row of targets) {
      const ok = await saveSingleRow(row);
      if (ok) saved++;
      else failed++;
    }

    setSavingBatch(false);
    setRecoveredCount(0);
    if (failed === 0) {
      setBatchMessage(`Saved ${saved} grade(s) as confirmed entries on the server.`);
    } else {
      setBatchError(`${saved} saved, ${failed} need attention (unsaved drafts preserved locally).`);
    }
  }

  function handleKeepServerValue(row) {
    removeDraft(row.sid);
    if (row.conflictServerGrade) {
      onGradeSynced?.(row.conflictServerGrade);
    }
    setRowStates((prev) => ({
      ...prev,
      [row.sid]: { syncState: "SYNCED", error: "", conflictServerGrade: null },
    }));
    setBatchMessage(`Kept server value for ${row.studentName}.`);
  }

  async function handleOverwriteWithMyValue(row) {
    const latestVersion = row.conflictServerGrade?.version;
    const ok = await saveSingleRow(row, { forceVersion: latestVersion });
    if (ok) {
      setBatchMessage(`Reconciled and saved your value for ${row.studentName}.`);
    }
  }

  const publishableDraftRows = useMemo(
    () => rows.filter((r) => r.serverGrade && r.serverGrade.status === "DRAFT" && r.syncState === "SYNCED"),
    [rows]
  );

  async function handleConfirmPublish() {
    setPublishing(true);
    setBatchMessage("");
    setBatchError("");
    let published = 0;
    let failed = 0;

    for (const row of publishableDraftRows) {
      const ok = await saveSingleRow(row, { targetStatus: "PUBLISHED" });
      if (ok) published++;
      else failed++;
    }

    setPublishing(false);
    setPublishDialogOpen(false);
    if (failed === 0) {
      setBatchMessage(`Published ${published} grade(s). Students and active guardians can now view them.`);
    } else {
      setBatchError(`Published ${published}, failed ${failed}. Review rows marked with conflict or error.`);
    }
  }

  function handleCellKeyDown(event, index) {
    if (event.key === "ArrowDown" || event.key === "Enter") {
      event.preventDefault();
      const nextRow = rows[index + 1];
      if (nextRow) {
        inputRefs.current[nextRow.sid]?.focus();
        inputRefs.current[nextRow.sid]?.select?.();
      }
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      const prevRow = rows[index - 1];
      if (prevRow) {
        inputRefs.current[prevRow.sid]?.focus();
        inputRefs.current[prevRow.sid]?.select?.();
      }
    }
  }

  return (
    <section aria-label="Class keyboard grading grid">
      <div className="card" style={{ marginBottom: 18 }}>
        <div className="workspace-switcher-row" style={{ marginBottom: 12 }}>
          <label htmlFor="grid-activity-select" className="workspace-switcher-label">
            Active Assessment ({activeContext.subjectLabel})
            <select
              id="grid-activity-select"
              aria-label="Active assessment"
              value={effectiveActivityId}
              onChange={(e) => onSelectActivity(e.target.value)}
            >
              {activeActivities.map((act) => (
                <option key={act.id} value={String(act.id)}>
                  {act.title} ({act.type} · max {formatScore(act.maxScore)} · due {act.dueDate})
                </option>
              ))}
            </select>
          </label>
          <div className="actions">
            <button
              type="button"
              className="button"
              disabled={savingBatch || (summary.pendingSyncCount === 0 && summary.failedCount === 0)}
              onClick={handleSaveAllPending}
            >
              {savingBatch
                ? "Saving drafts…"
                : `Save pending drafts (${summary.pendingSyncCount + summary.failedCount})`}
            </button>
            <button
              type="button"
              className="button secondary"
              disabled={publishing || publishableDraftRows.length === 0 || hasUnsavedWork}
              onClick={() => setPublishDialogOpen(true)}
            >
              Publish draft grades ({publishableDraftRows.length})
            </button>
          </div>
        </div>

        <p className="hint" style={{ margin: 0 }}>
          Keyboard: press <strong>Enter</strong> or <strong>ArrowDown</strong> / <strong>ArrowUp</strong> to move across students.
          Blank = pending (—); <code>0</code> = explicit zero. Provisional mean:{" "}
          <strong>{formatScore(summary.provisionalMean)}</strong> (Graded: {summary.gradedCount}, Missing: {summary.missingCount}, Zeros: {summary.zeroCount}, Drafts: {summary.draftCount}, Published: {summary.publishedCount}).
        </p>

        {recoveredCount > 0 && (
          <div className="workspace-dirty-banner" role="status" style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 10 }}>
            <span>
              Recovered {recoveredCount} unsaved draft(s) from this browser for {activeActivity?.title}. Review and save to sync with server.
            </span>
            <button type="button" className="button secondary" onClick={handleDiscardAllLocalDrafts}>
              Discard local drafts
            </button>
          </div>
        )}

        {batchMessage && <p className="success" role="status" style={{ marginTop: 12, marginBottom: 0 }}>{batchMessage}</p>}
        {batchError && <p className="error" role="alert" style={{ marginTop: 12, marginBottom: 0 }}>{batchError}</p>}
      </div>

      {publishDialogOpen && (
        <div className="workspace-dialog-backdrop" role="dialog" aria-modal="true" aria-labelledby="publish-dialog-title">
          <div className="card workspace-dialog">
            <h2 id="publish-dialog-title">Publish grades for {activeActivity?.title}?</h2>
            <p>
              You are about to publish <strong>{publishableDraftRows.length}</strong> saved DRAFT grade(s) in{" "}
              <strong>{activeContext.optionLabel}</strong>.
            </p>
            <p className="hint">
              Published grades become visible to each student and their active legal guardians (and emit <code>grade.published</code> notifications).
              Blank/missing entries ({summary.missingCount}) remain pending.
            </p>
            <div className="actions">
              <button
                ref={confirmPublishRef}
                type="button"
                className="button"
                disabled={publishing}
                onClick={handleConfirmPublish}
              >
                {publishing ? "Publishing…" : `Confirm publish (${publishableDraftRows.length})`}
              </button>
              <button
                type="button"
                className="button secondary"
                disabled={publishing}
                onClick={() => setPublishDialogOpen(false)}
              >
                Cancel
              </button>
            </div>
          </div>
        </div>
      )}

      {rows.length === 0 ? (
        <p>No active students enrolled in this class and period.</p>
      ) : (
        <div className="table-container">
          <table className="students-table grade-grid-table">
            <thead>
              <tr>
                <th>Student</th>
                <th>Registration</th>
                <th>Score (0–{formatScore(activeActivity?.maxScore)})</th>
                <th>Sync &amp; Publication</th>
                <th className="actions-column">Action</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row, index) => (
                <tr key={row.sid}>
                  <td><strong>{row.studentName}</strong></td>
                  <td>{row.registration}</td>
                  <td>
                    <input
                      ref={(el) => { inputRefs.current[row.sid] = el; }}
                      type="text"
                      inputMode="decimal"
                      className="grade-grid-input"
                      aria-label={`Score for ${row.studentName} in ${activeActivity?.title || "assessment"}`}
                      aria-invalid={row.syncState === "FAILED" || row.syncState === "CONFLICT"}
                      placeholder="—"
                      value={row.inputValue}
                      onChange={(e) => updateDraft(row.sid, e.target.value)}
                      onKeyDown={(e) => handleCellKeyDown(e, index)}
                    />
                    {row.error && (
                      <p className="field-error" role="alert" style={{ margin: "6px 0 0" }}>
                        {row.error}
                      </p>
                    )}
                    {row.syncState === "CONFLICT" && (
                      <div className="conflict-box" role="region" aria-label={`Reconcile version conflict for ${row.studentName}`}>
                        <p style={{ margin: "0 0 8px", fontSize: "0.86rem" }}>
                          Server value:{" "}
                          <strong>
                            {formatScore(row.conflictServerGrade?.score)} ({row.conflictServerGrade?.status || "unknown"}, v{row.conflictServerGrade?.version ?? "?"})
                          </strong>{" "}
                          · Your input: <strong>{row.inputValue === "" ? "—" : row.inputValue}</strong>
                        </p>
                        <div className="actions">
                          <button type="button" className="button secondary" onClick={() => handleKeepServerValue(row)}>
                            Keep server value
                          </button>
                          <button type="button" className="button" onClick={() => handleOverwriteWithMyValue(row)}>
                            Save my value (v{row.conflictServerGrade?.version ?? "?"})
                          </button>
                        </div>
                      </div>
                    )}
                  </td>
                  <td>
                    <SyncBadge state={row.syncState} serverStatus={row.serverGrade?.status} />
                  </td>
                  <td className="actions-column">
                    <button
                      type="button"
                      className="button secondary"
                      disabled={row.syncState === "SAVING" || row.syncState === "CONFLICT" || (row.syncState === "SYNCED" && !row.hasDraft)}
                      onClick={async () => {
                        const ok = await saveSingleRow(row);
                        if (ok) {
                          setBatchMessage(`Saved grade for ${row.studentName}.`);
                        }
                      }}
                    >
                      {row.syncState === "FAILED" ? "Retry" : "Save"}
                    </button>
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

export default function ClassGradeGrid({
  userId,
  assignmentId,
  activeContext,
  roster,
  activities,
  grades,
  studentsLookup,
  passingScore = 6,
  onDirtyChange,
  onGradeSynced,
}) {
  const activeActivities = useMemo(
    () => (activities || []).filter((a) => a.status !== "CANCELLED"),
    [activities]
  );

  const [selectedActivityId, setSelectedActivityId] = useState("");
  const effectiveActivityId =
    selectedActivityId && activeActivities.some((a) => String(a.id) === String(selectedActivityId))
      ? String(selectedActivityId)
      : activeActivities[0]
        ? String(activeActivities[0].id)
        : "";

  const activeActivity = useMemo(
    () => activeActivities.find((a) => String(a.id) === effectiveActivityId) || null,
    [activeActivities, effectiveActivityId]
  );

  const handleSelectActivity = useCallback((nextId) => {
    setSelectedActivityId(nextId);
  }, []);

  if (activeActivities.length === 0) {
    return (
      <section className="card">
        <h3>No assessments scheduled yet</h3>
        <p>Switch to the <strong>Activities</strong> tab to schedule an assessment before entering grades.</p>
      </section>
    );
  }

  return (
    <ClassGradeGridBody
      key={`${userId}:${assignmentId}:${effectiveActivityId}`}
      userId={userId}
      assignmentId={assignmentId}
      activeContext={activeContext}
      activeActivities={activeActivities}
      effectiveActivityId={effectiveActivityId}
      activeActivity={activeActivity}
      onSelectActivity={handleSelectActivity}
      roster={roster}
      grades={grades}
      studentsLookup={studentsLookup}
      passingScore={passingScore}
      onDirtyChange={onDirtyChange}
      onGradeSynced={onGradeSynced}
    />
  );
}
