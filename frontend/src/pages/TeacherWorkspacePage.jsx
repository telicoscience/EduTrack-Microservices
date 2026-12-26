import { useEffect, useMemo, useReducer, useRef, useState } from "react";
import { Link, useLocation, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import {
  getAllActiveAssignments,
  getMyTeachingAssignments,
  getRoster,
  listPeriods,
  listSubjects,
} from "../api/AcademicApi";
import { getClassrooms } from "../api/ClassroomsApi";
import { getStudents } from "../api/StudentsApi";
import { createActivity, getActivitiesFiltered } from "../api/ActivitiesApi";
import { getGradesFiltered, recordGrade, updateGrade } from "../api/GradesApi";
import { getAnalyticsOverview } from "../api/AnalyticsApi";
import {
  WORKSPACE_MODULES,
  createInitialWorkspaceState,
  formatAssignmentContext,
  teacherWorkspaceReducer,
} from "../domain/teacherWorkspaceState";

function formatScore(value) {
  return value === null || value === undefined ? "—" : Number(value).toFixed(2);
}

export default function TeacherWorkspacePage() {
  const { user } = useAuth();
  const { assignmentId: routeAssignmentId } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const location = useLocation();

  const isStaff = user?.role === "TEACHER" || user?.role === "MANAGER";

  const [assignments, setAssignments] = useState([]);
  const [lookups, setLookups] = useState({ classrooms: {}, subjects: {}, periods: {}, students: {} });
  const [loadingAssignments, setLoadingAssignments] = useState(false);
  const [assignmentsError, setAssignmentsError] = useState("");
  const [directoryReloadKey, setDirectoryReloadKey] = useState(0);

  const initialModule = searchParams.get("module") || "grades";
  const [state, dispatch] = useReducer(
    teacherWorkspaceReducer,
    createInitialWorkspaceState(routeAssignmentId, initialModule)
  );

  // Local form drafts (guarded by state.isDirty before class switches)
  const [quickStudentId, setQuickStudentId] = useState("");
  const [quickActivityId, setQuickActivityId] = useState("");
  const [quickScore, setQuickScore] = useState("");
  const [quickStatus, setQuickStatus] = useState("DRAFT");
  const [quickReason, setQuickReason] = useState("");
  const [quickSaving, setQuickSaving] = useState(false);
  const [quickFeedback, setQuickFeedback] = useState({ message: "", error: "" });

  const [activityTitle, setActivityTitle] = useState("");
  const [activityType, setActivityType] = useState("EXAM");
  const [activityMaxScore, setActivityMaxScore] = useState("10");
  const [activityDueDate, setActivityDueDate] = useState("");
  const [activitySaving, setActivitySaving] = useState(false);
  const [activityFeedback, setActivityFeedback] = useState({ message: "", error: "" });

  const switcherRef = useRef(null);
  const stayButtonRef = useRef(null);

  const resetLocalDrafts = () => {
    setQuickStudentId("");
    setQuickActivityId("");
    setQuickScore("");
    setQuickStatus("DRAFT");
    setQuickReason("");
    setQuickFeedback({ message: "", error: "" });
    setActivityTitle("");
    setActivityType("EXAM");
    setActivityMaxScore("10");
    setActivityDueDate("");
    setActivityFeedback({ message: "", error: "" });
  };

  // Track browser beforeunload when unsaved edits exist
  useEffect(() => {
    if (!state.isDirty) return;
    const onBeforeUnload = (event) => {
      event.preventDefault();
      event.returnValue = "";
    };
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [state.isDirty]);

  // Focus Stay button when confirmation dialog opens and handle Escape
  useEffect(() => {
    if (state.pendingSwitchAssignmentId == null) return;
    stayButtonRef.current?.focus();
    const onKeyDown = (event) => {
      if (event.key === "Escape") {
        event.preventDefault();
        dispatch({ type: "CANCEL_SWITCH" });
        switcherRef.current?.focus();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [state.pendingSwitchAssignmentId]);

  // Load teacher's active assignments and human-readable lookups
  useEffect(() => {
    if (!isStaff) return;
    const controller = new AbortController();
    Promise.resolve()
      .then(() => {
        if (!controller.signal.aborted) {
          setLoadingAssignments(true);
          setAssignmentsError("");
        }
        const fetchAssignments = user.role === "TEACHER"
          ? getMyTeachingAssignments(controller.signal)
          : getAllActiveAssignments(controller.signal);
        return Promise.all([
          fetchAssignments,
          getClassrooms(controller.signal).catch(() => []),
          listSubjects(controller.signal).catch(() => []),
          listPeriods(controller.signal).catch(() => []),
          getStudents(controller.signal).catch(() => []),
        ]);
      })
      .then(([mine, classrooms, subjects, periods, students]) => {
        if (controller.signal.aborted) return;
        const activeList = (mine || []).filter((a) => a.status === "ACTIVE");
        setAssignments(activeList);
        setLookups({
          classrooms: Object.fromEntries((classrooms || []).map((c) => [c.id, c])),
          subjects: Object.fromEntries((subjects || []).map((s) => [s.id, s])),
          periods: Object.fromEntries((periods || []).map((p) => [p.id, p])),
          students: Object.fromEntries((students || []).map((s) => [s.id, s])),
        });

        const preferredId = routeAssignmentId ? Number(routeAssignmentId) : activeList[0]?.id ?? null;
        const matched = activeList.find((a) => a.id === preferredId) || activeList[0] || null;
        if (matched && matched.id !== state.activeAssignmentId) {
          dispatch({ type: "REQUEST_SWITCH_CLASS", assignmentId: matched.id });
        }
      })
      .catch((err) => {
        if (controller.signal.aborted) return;
        setAssignmentsError(err.message || "Could not load active teaching assignments.");
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoadingAssignments(false);
      });

    return () => controller.abort();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isStaff, user?.role, directoryReloadKey]);

  const activeAssignment = useMemo(
    () => assignments.find((a) => a.id === state.activeAssignmentId) || null,
    [assignments, state.activeAssignmentId]
  );

  const activeContext = useMemo(
    () => formatAssignmentContext(activeAssignment, lookups),
    [activeAssignment, lookups]
  );

  const pendingTargetContext = useMemo(() => {
    const target = assignments.find((a) => a.id === state.pendingSwitchAssignmentId);
    return formatAssignmentContext(target, lookups);
  }, [assignments, state.pendingSwitchAssignmentId, lookups]);

  // Load active class data with AbortController + requestToken guard
  useEffect(() => {
    if (!activeAssignment || !isStaff) return;
    const controller = new AbortController();
    const token = state.requestToken;
    const assignmentId = activeAssignment.id;
    const scope = {
      classroomId: activeAssignment.classroomId,
      subjectId: activeAssignment.subjectId,
      academicPeriodId: activeAssignment.academicPeriodId,
    };

    Promise.all([
      getRoster(scope.classroomId, scope.academicPeriodId, controller.signal),
      getActivitiesFiltered(scope, controller.signal),
      getGradesFiltered(scope, controller.signal),
      getAnalyticsOverview(scope, controller.signal).catch(() => null),
    ])
      .then(([roster, activities, grades, analytics]) => {
        if (controller.signal.aborted) return;
        dispatch({
          type: "LOAD_SUCCESS",
          requestToken: token,
          assignmentId,
          payload: { roster, activities, grades, analytics },
        });
      })
      .catch((err) => {
        if (controller.signal.aborted) return;
        dispatch({
          type: "LOAD_ERROR",
          requestToken: token,
          assignmentId,
          error: err.message || "Could not load class workspace data.",
        });
      });

    return () => controller.abort();
  }, [activeAssignment, isStaff, state.requestToken]);

  if (!user) {
    return (
      <section>
        <h1>Teacher Workspace</h1>
        <p className="error" role="alert">Sign in to open your assigned classes workspace.</p>
        <p style={{ marginTop: 16 }}>
          <Link className="button" to="/login" state={{ from: location.pathname }}>Sign in</Link>
        </p>
      </section>
    );
  }

  if (!isStaff) {
    return (
      <section>
        <h1>Access Restricted</h1>
        <p className="error" role="alert">
          Teacher Workspace is restricted to teachers and school managers. Your current role is {user.role}.
        </p>
        <p style={{ marginTop: 16 }}>
          <Link className="button secondary" to="/">Back to Home</Link>
        </p>
      </section>
    );
  }

  function handleSelectClass(nextIdValue) {
    const nextId = Number(nextIdValue);
    if (!nextId || nextId === state.activeAssignmentId) return;
    if (!state.isDirty) {
      resetLocalDrafts();
      navigate(`/workspace/${nextId}?module=${state.activeModule}`, { replace: true });
    }
    dispatch({ type: "REQUEST_SWITCH_CLASS", assignmentId: nextId });
  }

  function handleConfirmDiscardAndSwitch() {
    const nextId = state.pendingSwitchAssignmentId;
    resetLocalDrafts();
    dispatch({ type: "CONFIRM_DISCARD_AND_SWITCH" });
    if (nextId) {
      navigate(`/workspace/${nextId}?module=${state.activeModule}`, { replace: true });
    }
  }

  function handleCancelSwitch() {
    dispatch({ type: "CANCEL_SWITCH" });
    switcherRef.current?.focus();
  }

  function handleSelectModule(moduleId) {
    dispatch({ type: "SET_MODULE", module: moduleId });
    setSearchParams({ module: moduleId }, { replace: true });
  }

  function handleTabKeyDown(event, index) {
    if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
    event.preventDefault();
    const delta = event.key === "ArrowRight" ? 1 : -1;
    const nextIndex = (index + delta + WORKSPACE_MODULES.length) % WORKSPACE_MODULES.length;
    const nextModule = WORKSPACE_MODULES[nextIndex].id;
    handleSelectModule(nextModule);
    document.getElementById(`workspace-tab-${nextModule}`)?.focus();
  }

  async function handleQuickGradeSubmit(event) {
    event.preventDefault();
    if (!activeAssignment || !quickStudentId || !quickActivityId) {
      setQuickFeedback({ message: "", error: "Select both an enrolled student and an activity." });
      return;
    }
    const trimmed = quickScore.trim();
    const numericScore = trimmed === "" ? null : Number(trimmed);
    if (trimmed !== "" && Number.isNaN(numericScore)) {
      setQuickFeedback({ message: "", error: "Enter a valid number or leave blank for pending." });
      return;
    }

    setQuickSaving(true);
    setQuickFeedback({ message: "", error: "" });
    try {
      const existing = (state.grades || []).find(
        (g) => String(g.studentId) === String(quickStudentId) && String(g.activityId) === String(quickActivityId)
      );
      if (existing) {
        await updateGrade(existing.id, {
          score: numericScore,
          status: quickStatus,
          reason: quickReason.trim() || "Updated via Teacher Workspace",
          expectedVersion: existing.version,
        });
      } else {
        await recordGrade({
          studentId: Number(quickStudentId),
          activityId: Number(quickActivityId),
          score: numericScore,
          status: quickStatus,
          reason: quickReason.trim() || "Recorded via Teacher Workspace",
        });
      }
      resetLocalDrafts();
      dispatch({ type: "SET_DIRTY", dirty: false });
      dispatch({ type: "START_REFRESH" });
      setQuickFeedback({ message: "Grade saved to server.", error: "" });
    } catch (err) {
      setQuickFeedback({ message: "", error: err.message || "Could not save grade." });
    } finally {
      setQuickSaving(false);
    }
  }

  async function handleCreateActivity(event) {
    event.preventDefault();
    if (!activeAssignment || !activityTitle.trim() || !activityDueDate) {
      setActivityFeedback({ message: "", error: "Enter an activity title and due date." });
      return;
    }
    setActivitySaving(true);
    setActivityFeedback({ message: "", error: "" });
    try {
      await createActivity({
        title: activityTitle.trim(),
        type: activityType,
        status: "PUBLISHED",
        classroomId: activeAssignment.classroomId,
        subjectId: activeAssignment.subjectId,
        academicPeriodId: activeAssignment.academicPeriodId,
        teachingAssignmentId: activeAssignment.id,
        maxScore: Number(activityMaxScore || 10),
        weight: 1,
        dueDate: activityDueDate,
      });
      resetLocalDrafts();
      dispatch({ type: "SET_DIRTY", dirty: false });
      dispatch({ type: "START_REFRESH" });
      setActivityFeedback({ message: "Activity scheduled for this class.", error: "" });
    } catch (err) {
      setActivityFeedback({ message: "", error: err.message || "Could not create activity." });
    } finally {
      setActivitySaving(false);
    }
  }

  const gradebookDrilldownUrl = activeAssignment
    ? `/gradebook?classroomId=${activeAssignment.classroomId}&subjectId=${activeAssignment.subjectId}&academicPeriodId=${activeAssignment.academicPeriodId}&assignmentId=${activeAssignment.id}`
    : "/gradebook";

  return (
    <section>
      <div className="page-header">
        <div>
          <h1>Teacher Workspace</h1>
          <p>
            Switch between assigned classes without losing your active module. Context is verified by assignment ID on every save.
          </p>
        </div>
        <Link className="button secondary" to="/">Back to My Classes</Link>
      </div>

      {loadingAssignments && <p role="status">Loading active teaching assignments…</p>}
      {assignmentsError && (
        <div role="alert" className="error load-error">
          <span>{assignmentsError}</span>
          <button type="button" className="button secondary" onClick={() => setDirectoryReloadKey((k) => k + 1)}>
            Retry
          </button>
        </div>
      )}

      {!loadingAssignments && !assignmentsError && assignments.length === 0 && (
        <section className="card">
          <h2>No active teaching assignments</h2>
          <p>Ask a school manager to assign your teacher profile to a classroom, subject and academic period.</p>
        </section>
      )}

      {activeAssignment && (
        <>
          {/* Persistent Context Bar + Single-Step Class Switcher (Flow F05) */}
          <section className="card workspace-context-bar" aria-label="Active teaching context">
            <div className="workspace-switcher-row">
              <label htmlFor="workspace-class-switcher" className="workspace-switcher-label">
                Active Class Assignment
                <select
                  ref={switcherRef}
                  id="workspace-class-switcher"
                  aria-label="Switch active class"
                  value={String(state.activeAssignmentId ?? "")}
                  onChange={(e) => handleSelectClass(e.target.value)}
                >
                  {assignments.map((a) => {
                    const ctx = formatAssignmentContext(a, lookups);
                    return (
                      <option key={a.id} value={String(a.id)}>
                        {ctx.optionLabel}
                      </option>
                    );
                  })}
                </select>
              </label>
              <button
                type="button"
                className="button secondary"
                disabled={state.loading}
                onClick={() => dispatch({ type: "START_REFRESH" })}
              >
                {state.loading ? "Refreshing…" : "Refresh class"}
              </button>
            </div>

            <dl className="workspace-context-meta">
              <div><dt>School</dt><dd>{activeContext.schoolLabel}</dd></div>
              <div><dt>Class &amp; Shift</dt><dd>{activeContext.classLabel}</dd></div>
              <div><dt>Subject</dt><dd>{activeContext.subjectLabel}</dd></div>
              <div><dt>Period</dt><dd>{activeContext.periodLabel}</dd></div>
              <div><dt>Assignment</dt><dd>#{activeContext.assignmentId}</dd></div>
            </dl>
            {state.isDirty && (
              <p className="workspace-dirty-banner" role="status">
                Unsaved edits in progress — save or discard before switching classes.
              </p>
            )}
          </section>

          {/* Accessible Unsaved-Changes Confirmation Dialog */}
          {state.pendingSwitchAssignmentId != null && (
            <div
              className="workspace-dialog-backdrop"
              role="dialog"
              aria-modal="true"
              aria-labelledby="unsaved-dialog-title"
            >
              <div className="card workspace-dialog">
                <h2 id="unsaved-dialog-title">Unsaved edits in {activeContext.subjectLabel}</h2>
                <p>
                  You have unsaved changes in <strong>{activeContext.optionLabel}</strong>.
                  Switching to <strong>{pendingTargetContext.optionLabel}</strong> will discard them.
                </p>
                <div className="actions">
                  <button
                    ref={stayButtonRef}
                    type="button"
                    className="button"
                    onClick={handleCancelSwitch}
                  >
                    Stay and keep editing
                  </button>
                  <button
                    type="button"
                    className="button secondary"
                    onClick={handleConfirmDiscardAndSwitch}
                  >
                    Discard edits and switch class
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* Module Tabs — stay open when switching classes */}
          <div className="workspace-tabs" role="tablist" aria-label="Class workspace modules">
            {WORKSPACE_MODULES.map((mod, idx) => (
              <button
                key={mod.id}
                id={`workspace-tab-${mod.id}`}
                type="button"
                role="tab"
                aria-selected={state.activeModule === mod.id}
                aria-controls={`workspace-panel-${mod.id}`}
                className={`workspace-tab${state.activeModule === mod.id ? " active" : ""}`}
                onClick={() => handleSelectModule(mod.id)}
                onKeyDown={(e) => handleTabKeyDown(e, idx)}
              >
                {mod.label}
              </button>
            ))}
          </div>

          {state.loading && (
            <p role="status" style={{ marginBlock: 16 }}>
              Loading {activeContext.subjectLabel} ({activeContext.classLabel})…
            </p>
          )}
          {state.error && (
            <div role="alert" className="error load-error">
              <span>{state.error}</span>
              <button type="button" className="button secondary" onClick={() => dispatch({ type: "START_REFRESH" })}>
                Retry
              </button>
            </div>
          )}

          {!state.loading && !state.error && (
            <div
              id={`workspace-panel-${state.activeModule}`}
              role="tabpanel"
              aria-labelledby={`workspace-tab-${state.activeModule}`}
              className="workspace-panel"
            >
              {state.activeModule === "grades" && (
                <>
                  <div className="page-header" style={{ marginBottom: 16 }}>
                    <h2>Class Grades ({state.grades?.length ?? 0})</h2>
                    <Link className="button secondary" to={gradebookDrilldownUrl}>
                      Open in full Gradebook →
                    </Link>
                  </div>

                  <form className="card" style={{ marginBottom: 20 }} onSubmit={handleQuickGradeSubmit}>
                    <h3>Quick Grade Entry ({activeContext.subjectLabel})</h3>
                    <div className="form-grid">
                      <label>
                        Enrolled student
                        <select
                          aria-label="Workspace student"
                          value={quickStudentId}
                          onChange={(e) => {
                            setQuickStudentId(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
                        >
                          <option value="">Select student…</option>
                          {(state.roster || []).map((enr) => {
                            const st = lookups.students[enr.studentId];
                            return (
                              <option key={enr.studentId} value={String(enr.studentId)}>
                                {st ? `${st.name} (${st.registration || "#" + st.id})` : `Student #${enr.studentId}`}
                              </option>
                            );
                          })}
                        </select>
                      </label>
                      <label>
                        Activity
                        <select
                          aria-label="Workspace activity"
                          value={quickActivityId}
                          onChange={(e) => {
                            setQuickActivityId(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
                        >
                          <option value="">Select activity…</option>
                          {(state.activities || []).map((act) => (
                            <option key={act.id} value={String(act.id)}>
                              {act.title} (max {act.maxScore})
                            </option>
                          ))}
                        </select>
                      </label>
                      <label>
                        Score (blank = pending, 0 = explicit zero)
                        <input
                          name="quickScore"
                          type="number"
                          step="0.01"
                          min="0"
                          value={quickScore}
                          onChange={(e) => {
                            setQuickScore(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
                        />
                      </label>
                      <label>
                        Publication status
                        <select
                          value={quickStatus}
                          onChange={(e) => {
                            setQuickStatus(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
                        >
                          <option value="DRAFT">DRAFT (private)</option>
                          <option value="PUBLISHED">PUBLISHED (visible to student &amp; guardian)</option>
                        </select>
                      </label>
                    </div>
                    {quickFeedback.error && <p className="error" role="alert">{quickFeedback.error}</p>}
                    {quickFeedback.message && <p className="success" role="status">{quickFeedback.message}</p>}
                    <div className="actions">
                      <button type="submit" className="button" disabled={quickSaving}>
                        {quickSaving ? "Saving…" : "Save Grade"}
                      </button>
                      {state.isDirty && (
                        <button
                          type="button"
                          className="button secondary"
                          onClick={() => {
                            resetLocalDrafts();
                            dispatch({ type: "SET_DIRTY", dirty: false });
                          }}
                        >
                          Clear draft
                        </button>
                      )}
                    </div>
                  </form>

                  {(state.grades || []).length === 0 ? (
                    <p>No grades recorded yet for this class assignment.</p>
                  ) : (
                    <div className="table-container">
                      <table className="students-table">
                        <thead>
                          <tr>
                            <th>Student</th>
                            <th>Activity</th>
                            <th>Score</th>
                            <th>Status</th>
                          </tr>
                        </thead>
                        <tbody>
                          {(state.grades || []).map((g) => {
                            const st = lookups.students[g.studentId];
                            return (
                              <tr key={g.id}>
                                <td>{st ? st.name : `Student #${g.studentId}`}</td>
                                <td>{g.activityTitle}</td>
                                <td>{formatScore(g.score)} / {formatScore(g.activityMaxScore)}</td>
                                <td><span className="badge">{g.status}</span></td>
                              </tr>
                            );
                          })}
                        </tbody>
                      </table>
                    </div>
                  )}
                </>
              )}

              {state.activeModule === "roster" && (
                <>
                  <h2>Active Roster ({state.roster?.length ?? 0})</h2>
                  {(state.roster || []).length === 0 ? (
                    <p>No active students enrolled in this class and period.</p>
                  ) : (
                    <div className="table-container">
                      <table className="students-table">
                        <thead>
                          <tr>
                            <th>Student ID</th>
                            <th>Name</th>
                            <th>Registration</th>
                            <th>Enrollment Status</th>
                          </tr>
                        </thead>
                        <tbody>
                          {(state.roster || []).map((enr) => {
                            const st = lookups.students[enr.studentId];
                            return (
                              <tr key={enr.id}>
                                <td>#{enr.studentId}</td>
                                <td>{st ? st.name : `Student #${enr.studentId}`}</td>
                                <td>{st?.registration ?? "—"}</td>
                                <td><span className="badge">{enr.status}</span></td>
                              </tr>
                            );
                          })}
                        </tbody>
                      </table>
                    </div>
                  )}
                </>
              )}

              {state.activeModule === "activities" && (
                <>
                  <h2>Class Activities ({state.activities?.length ?? 0})</h2>
                  <form className="card" style={{ marginBottom: 20 }} onSubmit={handleCreateActivity}>
                    <h3>Schedule Activity in {activeContext.subjectLabel}</h3>
                    <div className="form-grid">
                      <label>
                        Title *
                        <input
                          name="activityTitle"
                          value={activityTitle}
                          onChange={(e) => {
                            setActivityTitle(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
                          placeholder="e.g. Midterm Exam"
                        />
                      </label>
                      <label>
                        Type
                        <select
                          value={activityType}
                          onChange={(e) => {
                            setActivityType(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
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
                        Max score
                        <input
                          type="number"
                          step="0.01"
                          min="0.01"
                          value={activityMaxScore}
                          onChange={(e) => {
                            setActivityMaxScore(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
                        />
                      </label>
                      <label>
                        Due date *
                        <input
                          type="date"
                          value={activityDueDate}
                          onChange={(e) => {
                            setActivityDueDate(e.target.value);
                            dispatch({ type: "SET_DIRTY", dirty: true });
                          }}
                        />
                      </label>
                    </div>
                    {activityFeedback.error && <p className="error" role="alert">{activityFeedback.error}</p>}
                    {activityFeedback.message && <p className="success" role="status">{activityFeedback.message}</p>}
                    <button type="submit" className="button" disabled={activitySaving}>
                      {activitySaving ? "Scheduling…" : "Schedule Activity"}
                    </button>
                  </form>

                  {(state.activities || []).length === 0 ? (
                    <p>No activities scheduled yet for this class assignment.</p>
                  ) : (
                    <div className="table-container">
                      <table className="students-table">
                        <thead>
                          <tr>
                            <th>Title</th>
                            <th>Type</th>
                            <th>Max Score</th>
                            <th>Due Date</th>
                            <th>Status</th>
                          </tr>
                        </thead>
                        <tbody>
                          {(state.activities || []).map((act) => (
                            <tr key={act.id}>
                              <td>{act.title}</td>
                              <td>{act.type}</td>
                              <td>{formatScore(act.maxScore)}</td>
                              <td>{act.dueDate}</td>
                              <td><span className="badge">{act.status}</span></td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </>
              )}

              {state.activeModule === "analytics" && (
                <>
                  <h2>Class Snapshot ({activeContext.subjectLabel})</h2>
                  {!state.analytics ? (
                    <p>Class analytics snapshot is unavailable for this assignment.</p>
                  ) : (
                    <div className="analytics-kpi-grid">
                      <article className="card">
                        <h3>Mean Score</h3>
                        <p className="metric">{formatScore(state.analytics.meanScore)}</p>
                        <p>Median: {formatScore(state.analytics.medianScore)}</p>
                      </article>
                      <article className="card">
                        <h3>Passing Rate</h3>
                        <p className="metric">
                          {state.analytics.distribution?.passingRatePercent != null
                            ? `${Number(state.analytics.distribution.passingRatePercent).toFixed(1)}%`
                            : "—"}
                        </p>
                        <p>Threshold: ≥ {formatScore(state.analytics.passingThreshold)}</p>
                      </article>
                      <article className="card">
                        <h3>Data Quality</h3>
                        <p className="metric">{state.analytics.dataQuality?.qualityStatus ?? "—"}</p>
                        <p>
                          Graded: {state.analytics.gradedCount} · Missing: {state.analytics.missingCount} · Zeros: {state.analytics.zeroCount}
                        </p>
                      </article>
                    </div>
                  )}
                </>
              )}
            </div>
          )}
        </>
      )}
    </section>
  );
}
