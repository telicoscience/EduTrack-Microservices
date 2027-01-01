import OrbitHeader from "../components/OrbitHeader";
import { useCallback, useEffect, useMemo, useReducer, useRef, useState } from "react";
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
import { getActivitiesFiltered } from "../api/ActivitiesApi";
import { getGradesFiltered } from "../api/GradesApi";
import { getAnalyticsOverview } from "../api/AnalyticsApi";
import ClassGradeGrid from "../components/ClassGradeGrid";
import ClassAttendancePanel from "../components/ClassAttendancePanel";
import ClassLessonJournalPanel from "../components/ClassLessonJournalPanel";
import ClassTeachingPlansPanel from "../components/ClassTeachingPlansPanel";
import ClassAssessmentScheduler from "../components/ClassAssessmentScheduler";
import ClassDiaryClosurePanel from "../components/ClassDiaryClosurePanel";
import ClassReportsPanel from "../components/ClassReportsPanel";
import { clearAssignmentDrafts } from "../domain/gradeDraftStore";
import {
  WORKSPACE_MODULES,
  classifyHttpError,
  createInitialWorkspaceState,
  formatAssignmentContext,
  getBlockingModuleErrors,
  teacherWorkspaceReducer,
} from "../domain/teacherWorkspaceState";

function formatScore(value) {
  return value === null || value === undefined ? "—" : Number(value).toFixed(2);
}

export default function TeacherWorkspacePage() {
  const { user, sharedDevice } = useAuth();
  const { assignmentId: routeAssignmentId } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const location = useLocation();

  const isStaff = user?.role === "TEACHER" || user?.role === "MANAGER";

  const [assignments, setAssignments] = useState([]);
  const [lookups, setLookups] = useState({ classrooms: {}, subjects: {}, periods: {}, students: {} });
  const [loadingAssignments, setLoadingAssignments] = useState(false);
  const [assignmentsError, setAssignmentsError] = useState(null);
  const [directoryReloadKey, setDirectoryReloadKey] = useState(0);

  const initialModule = searchParams.get("module") || "grades";
  const [state, dispatch] = useReducer(
    teacherWorkspaceReducer,
    createInitialWorkspaceState(routeAssignmentId, initialModule)
  );

  const switcherRef = useRef(null);
  const stayButtonRef = useRef(null);

  const handleGridDirtyChange = useCallback((dirty) => {
    dispatch({ type: "SET_DIRTY", dirty });
  }, []);

  const handleSelectLessonDate = useCallback((lessonDate) => {
    dispatch({ type: "SET_LESSON_DATE", lessonDate });
  }, []);

  const handleGradeSynced = useCallback((savedGrade) => {
    dispatch({
      type: "UPSERT_GRADE",
      assignmentId: state.activeAssignmentId,
      grade: savedGrade,
    });
  }, [state.activeAssignmentId]);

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
          setAssignmentsError(null);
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
        setAssignmentsError(classifyHttpError(err, "Atribuições docentes (classroom-service)"));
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

  // Load active class data with AbortController + requestToken guard + per-resource isolation (Issue #44)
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

    Promise.allSettled([
      getRoster(scope.classroomId, scope.academicPeriodId, controller.signal),
      getActivitiesFiltered(scope, controller.signal),
      getGradesFiltered(scope, controller.signal),
      getAnalyticsOverview(scope, controller.signal),
    ]).then(([rosterRes, activitiesRes, gradesRes, analyticsRes]) => {
      if (controller.signal.aborted) return;
      const resourceErrors = {
        roster: rosterRes.status === "rejected"
          ? classifyHttpError(rosterRes.reason, "Estudantes matriculados (classroom-service)")
          : null,
        activities: activitiesRes.status === "rejected"
          ? classifyHttpError(activitiesRes.reason, "Avaliações (activity-service)")
          : null,
        grades: gradesRes.status === "rejected"
          ? classifyHttpError(gradesRes.reason, "Notas (grade-service)")
          : null,
        analytics: analyticsRes.status === "rejected"
          ? classifyHttpError(analyticsRes.reason, "Indicadores (grade-service)")
          : null,
      };
      dispatch({
        type: "LOAD_SUCCESS",
        requestToken: token,
        assignmentId,
        payload: {
          roster: rosterRes.status === "fulfilled" ? rosterRes.value : [],
          activities: activitiesRes.status === "fulfilled" ? activitiesRes.value : [],
          grades: gradesRes.status === "fulfilled" ? gradesRes.value : [],
          analytics: analyticsRes.status === "fulfilled" ? analyticsRes.value : null,
          resourceErrors,
        },
      });
    });

    return () => controller.abort();
  }, [activeAssignment, isStaff, state.requestToken]);

  if (!user) {
    return (
      <section>
        <h1>Diário do Professor</h1>
        <p className="error" role="alert">Faça login para acessar suas turmas atribuídas.</p>
        <p style={{ marginTop: 16 }}>
          <Link className="button" to="/login" state={{ from: location.pathname }}>Entrar</Link>
        </p>
      </section>
    );
  }

  if (!isStaff) {
    return (
      <section>
        <h1>Acesso Restrito</h1>
        <p className="error" role="alert">
          O Diário do Professor é restrito a docentes e direção escolar. Seu perfil atual é {user.role}.
        </p>
        <p style={{ marginTop: 16 }}>
          <Link className="button secondary" to="/">Voltar ao Início</Link>
        </p>
      </section>
    );
  }

  function handleSelectClass(nextIdValue) {
    const nextId = Number(nextIdValue);
    if (!nextId || nextId === state.activeAssignmentId) return;
    if (!state.isDirty) {
      navigate(`/workspace/${nextId}?module=${state.activeModule}`, { replace: true });
    }
    dispatch({ type: "REQUEST_SWITCH_CLASS", assignmentId: nextId });
  }

  function handleConfirmDiscardAndSwitch() {
    const nextId = state.pendingSwitchAssignmentId;
    try {
      clearAssignmentDrafts(window.localStorage, user?.id, state.activeAssignmentId);
    } catch {
      // ignore storage errors
    }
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

  const gradebookDrilldownUrl = activeAssignment
    ? `/gradebook?classroomId=${activeAssignment.classroomId}&subjectId=${activeAssignment.subjectId}&academicPeriodId=${activeAssignment.academicPeriodId}&assignmentId=${activeAssignment.id}`
    : "/gradebook";

  return (
    <section>
      {user.role === "TEACHER" ? (
        <>
          <OrbitHeader role="Professor" title={activeAssignment ? activeAssignment.subjectName || activeContext.subjectLabel : "Minhas Turmas"}
            subtitle={activeAssignment ? [activeContext.classLabel, activeContext.periodLabel].join(" · ") : "Diário escolar"} />
          <Link to="/">← Minhas Turmas</Link>
        </>
      ) : (
      <div className="page-header">
        <div>
          <h1>Diário do Professor</h1>
          <p>
            Troque de turma ou escola mantendo o módulo ativo. Todo salvamento valida escola, turma, disciplina e período.
          </p>
        </div>
        <Link className="button secondary" to="/">Voltar ao Painel</Link>
      </div>
      )}

      {loadingAssignments && <p role="status">Carregando turmas atribuídas…</p>}
      {assignmentsError && (
        <div role="alert" className="error load-error">
          <div>
            <strong>
              {assignmentsError.kind === "auth"
                ? "Sessão expirada ou autenticação rejeitada (HTTP 401)"
                : assignmentsError.kind === "forbidden"
                  ? "Sem permissão para acessar turmas atribuídas (HTTP 403)"
                  : "Não foi possível carregar suas turmas"}
            </strong>
            <div>{assignmentsError.message}</div>
          </div>
          <div className="actions">
            {assignmentsError.kind === "auth" && (
              <Link className="button" to="/login" state={{ from: location.pathname + location.search }}>
                Entrar novamente
              </Link>
            )}
            <button type="button" className="button secondary" onClick={() => setDirectoryReloadKey((k) => k + 1)}>
              Tentar novamente
            </button>
          </div>
        </div>
      )}

      {!loadingAssignments && !assignmentsError && assignments.length === 0 && (
        <section className="card">
          <h2>Nenhuma atribuição docente ativa</h2>
          <p>Solicite à direção escolar o vínculo do seu perfil a uma turma, disciplina e período letivo.</p>
        </section>
      )}

      {activeAssignment && (
        <>
          {/* Barra persistente de contexto + troca de turma em 1 passo (Flow F05) */}
          <section className="card workspace-context-bar" aria-label="Contexto ativo de ensino">
            <div className="workspace-switcher-row">
              <label htmlFor="workspace-class-switcher" className="workspace-switcher-label">
                Turma e Disciplina Ativas
                <select
                  ref={switcherRef}
                  id="workspace-class-switcher"
                  aria-label="Trocar turma ativa"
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
                {state.loading ? "Atualizando…" : "Atualizar turma"}
              </button>
            </div>

            <dl className="workspace-context-meta">
              <div><dt>Escola</dt><dd>{activeContext.schoolLabel}</dd></div>
              <div><dt>Turma e Turno</dt><dd>{activeContext.classLabel}</dd></div>
              <div><dt>Disciplina</dt><dd>{activeContext.subjectLabel}</dd></div>
              <div><dt>Período</dt><dd>{activeContext.periodLabel}</dd></div>
              <div><dt>Atribuição</dt><dd>#{activeContext.assignmentId}</dd></div>
            </dl>
            {state.isDirty && (
              <p className="workspace-dirty-banner" role="status">
                Alterações não salvas em andamento — salve ou descarte antes de trocar de turma.
              </p>
            )}
          </section>

          {/* Diálogo acessível de alterações não salvas */}
          {state.pendingSwitchAssignmentId != null && (
            <div
              className="workspace-dialog-backdrop"
              role="dialog"
              aria-modal="true"
              aria-labelledby="unsaved-dialog-title"
            >
              <div className="card workspace-dialog">
                <h2 id="unsaved-dialog-title">Alterações não salvas em {activeContext.subjectLabel}</h2>
                <p>
                  Há alterações pendentes em <strong>{activeContext.optionLabel}</strong>.
                  Trocar para <strong>{pendingTargetContext.optionLabel}</strong> irá descartá-las.
                </p>
                <div className="actions">
                  <button
                    ref={stayButtonRef}
                    type="button"
                    className="button"
                    onClick={handleCancelSwitch}
                  >
                    Permanecer e continuar editando
                  </button>
                  <button
                    type="button"
                    className="button secondary"
                    onClick={handleConfirmDiscardAndSwitch}
                  >
                    Descartar e trocar de turma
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
                Tentar novamente
              </button>
            </div>
          )}

          {!state.loading && !state.error && (() => {
            const blockingErrors = getBlockingModuleErrors(state.activeModule, state.resourceErrors);
            if (blockingErrors.length > 0) {
              const hasAuthFailure = blockingErrors.some((e) => e.kind === "auth");
              const hasForbiddenFailure = blockingErrors.some((e) => e.kind === "forbidden");
              return (
                <div
                  id={`workspace-panel-${state.activeModule}`}
                  role="tabpanel"
                  aria-labelledby={`workspace-tab-${state.activeModule}`}
                  className="workspace-panel"
                >
                  <div role="alert" className="error load-error" style={{ flexDirection: "column", alignItems: "flex-start", gap: 10 }}>
                    <strong>
                      {hasAuthFailure
                        ? "Autenticação rejeitada ou sessão expirada (HTTP 401)"
                        : hasForbiddenFailure
                          ? "Acesso negado para este módulo (HTTP 403)"
                          : "Não foi possível carregar os dados necessários deste módulo"}
                    </strong>
                    <ul style={{ margin: 0, paddingLeft: 20 }}>
                      {blockingErrors.map((errItem) => (
                        <li key={errItem.resource}>
                          <strong>{errItem.resource}</strong> ({errItem.status ? `HTTP ${errItem.status}` : "indisponível"}): {errItem.message}
                        </li>
                      ))}
                    </ul>
                    <div className="actions">
                      {hasAuthFailure && (
                        <Link className="button" to="/login" state={{ from: location.pathname + location.search }}>
                          Entrar novamente
                        </Link>
                      )}
                      <button type="button" className="button secondary" onClick={() => dispatch({ type: "START_REFRESH" })}>
                        Tentar novamente
                      </button>
                    </div>
                  </div>
                </div>
              );
            }
            return (
            <div
              id={`workspace-panel-${state.activeModule}`}
              role="tabpanel"
              aria-labelledby={`workspace-tab-${state.activeModule}`}
              className="workspace-panel"
            >
              {state.activeModule === "grades" && (
                <>
                  <div className="page-header" style={{ marginBottom: 16 }}>
                    <h2>Notas da Turma ({state.grades?.length ?? 0})</h2>
                    <Link className="button secondary" to={gradebookDrilldownUrl}>
                      Abrir no Boletim completo →
                    </Link>
                  </div>

                  <ClassGradeGrid
                    userId={user.id}
                    assignmentId={activeAssignment.id}
                    activeAssignment={activeAssignment}
                    assignments={assignments}
                    periodsLookup={lookups.periods}
                    activeContext={activeContext}
                    roster={state.roster}
                    activities={state.activities}
                    grades={state.grades}
                    studentsLookup={lookups.students}
                    passingScore={state.analytics?.passingThreshold ?? 6}
                    sharedDevice={sharedDevice}
                    onDirtyChange={handleGridDirtyChange}
                    onGradeSynced={handleGradeSynced}
                    onSelectAssignment={handleSelectClass}
                  />
                </>
              )}

              {state.activeModule === "attendance" && (
                <ClassAttendancePanel
                  key={activeAssignment.id}
                  assignment={activeAssignment}
                  activeContext={activeContext}
                  roster={state.roster}
                  studentsLookup={lookups.students}
                  sharedLessonDate={state.selectedLessonDate}
                  onSelectLessonDate={handleSelectLessonDate}
                  onDirtyChange={handleGridDirtyChange}
                />
              )}

              {state.activeModule === "journal" && (
                <ClassLessonJournalPanel
                  key={activeAssignment.id}
                  assignment={activeAssignment}
                  assignments={assignments}
                  lookups={lookups}
                  activeContext={activeContext}
                  sharedLessonDate={state.selectedLessonDate}
                  onSelectLessonDate={handleSelectLessonDate}
                  onDirtyChange={handleGridDirtyChange}
                />
              )}

              {state.activeModule === "plans" && (
                <ClassTeachingPlansPanel
                  key={activeAssignment.id}
                  assignment={activeAssignment}
                  assignments={assignments}
                  lookups={lookups}
                  activeContext={activeContext}
                  onDirtyChange={handleGridDirtyChange}
                />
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
                <ClassAssessmentScheduler
                  key={activeAssignment.id}
                  assignment={activeAssignment}
                  activeContext={activeContext}
                  activities={state.activities}
                  onDirtyChange={handleGridDirtyChange}
                  onChanged={() => dispatch({ type: "START_REFRESH" })}
                />
              )}

              {state.activeModule === "closure" && (
                <ClassDiaryClosurePanel
                  key={activeAssignment.id}
                  assignment={activeAssignment}
                  activeContext={activeContext}
                  grades={state.grades}
                  isManager={user.role === "MANAGER"}
                  onNavigateModule={handleSelectModule}
                />
              )}

              {state.activeModule === "reports" && (
                <ClassReportsPanel
                  key={activeAssignment.id}
                  assignment={activeAssignment}
                  activeContext={activeContext}
                  studentsLookup={lookups.students}
                />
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
            );
          })()}
        </>
      )}
    </section>
  );
}
