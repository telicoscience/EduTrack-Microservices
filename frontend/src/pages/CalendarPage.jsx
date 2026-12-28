import { useEffect, useMemo, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { listPeriods } from "../api/AcademicApi";
import { getClassrooms } from "../api/ClassroomsApi";
import {
  applyBatchMakeUp,
  cancelCalendarEvent,
  createCalendarEvent,
  listCalendarEvents,
  previewBatchMakeUp,
} from "../api/CalendarApi";

const EVENT_TYPE_LABELS = {
  MAKE_UP_SATURDAY: "Sábado Letivo (Reposição)",
  INSTRUCTIONAL_DAY: "Dia Letivo / Reposição",
  HOLIDAY: "Feriado",
  RECESS: "Recesso",
  PEDAGOGICAL_MEETING: "Reunião Pedagógica",
  EXAM_WINDOW: "Período de Provas",
};

const WEEKDAY_LABELS = {
  MONDAY: "Segunda-feira",
  TUESDAY: "Terça-feira",
  WEDNESDAY: "Quarta-feira",
  THURSDAY: "Quinta-feira",
  FRIDAY: "Sexta-feira",
  SATURDAY: "Sábado",
};

function formatClassroom(c) {
  const school = c.schoolCode ? `${c.schoolCode} · ` : "";
  return `${school}${c.grade} ${c.name} (${c.shift}, ${c.schoolYear})`;
}

export default function CalendarPage() {
  const { user } = useAuth();
  const location = useLocation();
  const isManager = user?.role === "MANAGER";

  const [periods, setPeriods] = useState([]);
  const [classrooms, setClassrooms] = useState([]);
  const [events, setEvents] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Filters
  const [filterPeriodId, setFilterPeriodId] = useState("");
  const [filterClassroomId, setFilterClassroomId] = useState("");
  const [includeInactive, setIncludeInactive] = useState(false);

  // Manager composer mode: "batch" (Flow F07) or "single"
  const [composerMode, setComposerMode] = useState("batch");

  // Batch Make-Up state
  const [batchPeriodId, setBatchPeriodId] = useState("");
  const [batchDate, setBatchDate] = useState("");
  const [batchType, setBatchType] = useState("MAKE_UP_SATURDAY");
  const [batchTitle, setBatchTitle] = useState("Sábado Letivo de Reposição");
  const [batchDescription, setBatchDescription] = useState("");
  const [batchPeriodsCount, setBatchPeriodsCount] = useState("4");
  const [batchReferenceWeekday, setBatchReferenceWeekday] = useState("");
  const [batchReplacesDate, setBatchReplacesDate] = useState("");
  const [selectedClassroomIds, setSelectedClassroomIds] = useState([]);
  const [skipConflicts, setSkipConflicts] = useState(false);
  const [preview, setPreview] = useState(null);
  const [batchBusy, setBatchBusy] = useState(false);
  const [batchFeedback, setBatchFeedback] = useState({ message: "", error: "" });

  // Single event state
  const [singlePeriodId, setSinglePeriodId] = useState("");
  const [singleClassroomId, setSingleClassroomId] = useState("");
  const [singleSchoolCode, setSingleSchoolCode] = useState("");
  const [singleDate, setSingleDate] = useState("");
  const [singleType, setSingleType] = useState("HOLIDAY");
  const [singleTitle, setSingleTitle] = useState("");
  const [singleTeachingPeriods, setSingleTeachingPeriods] = useState("0");
  const [singleReferenceWeekday, setSingleReferenceWeekday] = useState("");
  const [singleReplacesDate, setSingleReplacesDate] = useState("");
  const [singleBusy, setSingleBusy] = useState(false);
  const [singleFeedback, setSingleFeedback] = useState({ message: "", error: "" });

  // Load periods & classrooms once
  useEffect(() => {
    if (!user) return;
    const controller = new AbortController();
    Promise.all([
      listPeriods(controller.signal).catch(() => []),
      getClassrooms(controller.signal).catch(() => []),
    ]).then(([periodList, classroomList]) => {
      if (controller.signal.aborted) return;
      const safePeriods = periodList || [];
      setPeriods(safePeriods);
      setClassrooms(classroomList || []);
      const activePeriod = safePeriods.find((p) => p.status === "ACTIVE") || safePeriods[0];
      if (activePeriod) {
        const pid = String(activePeriod.id);
        setBatchPeriodId((prev) => prev || pid);
        setSinglePeriodId((prev) => prev || pid);
      }
    });
    return () => controller.abort();
  }, [user]);

  // Load calendar events whenever filters or reloadKey change
  useEffect(() => {
    if (!user) return;
    const controller = new AbortController();
    Promise.resolve()
      .then(() => {
        if (!controller.signal.aborted) {
          setLoading(true);
          setError("");
        }
        return listCalendarEvents(
          {
            academicPeriodId: filterPeriodId || undefined,
            classroomId: filterClassroomId || undefined,
            includeInactive,
          },
          controller.signal
        );
      })
      .then((data) => {
        if (!controller.signal.aborted) setEvents(data || []);
      })
      .catch((err) => {
        if (!controller.signal.aborted) {
          setError(err.message || "Could not load school calendar events.");
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [user, filterPeriodId, filterClassroomId, includeInactive, reloadKey]);

  const editablePeriods = useMemo(
    () => periods.filter((p) => p.status !== "CLOSED"),
    [periods]
  );

  const selectedBatchPeriod = useMemo(
    () => periods.find((p) => String(p.id) === String(batchPeriodId)) || null,
    [periods, batchPeriodId]
  );

  const batchEligibleClassrooms = useMemo(() => {
    if (!selectedBatchPeriod) return classrooms;
    return classrooms.filter((c) => {
      if (selectedBatchPeriod.schoolYear && c.schoolYear && c.schoolYear !== selectedBatchPeriod.schoolYear) {
        return false;
      }
      if (selectedBatchPeriod.schoolCode && c.schoolCode && c.schoolCode !== selectedBatchPeriod.schoolCode) {
        return false;
      }
      return true;
    });
  }, [classrooms, selectedBatchPeriod]);

  if (!user) {
    return (
      <section>
        <h1>School Calendar</h1>
        <p className="error" role="alert">Sign in to view the school calendar.</p>
        <p style={{ marginTop: 16 }}>
          <Link className="button" to="/login" state={{ from: location.pathname }}>Sign in</Link>
        </p>
      </section>
    );
  }

  function toggleClassroom(id) {
    setPreview(null);
    setBatchFeedback({ message: "", error: "" });
    setSelectedClassroomIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  }

  function buildBatchPayload(overrideSkip = skipConflicts) {
    return {
      academicPeriodId: Number(batchPeriodId),
      eventDate: batchDate,
      eventType: batchType,
      title: batchTitle.trim(),
      description: batchDescription.trim() || null,
      teachingPeriods: Number(batchPeriodsCount),
      referenceWeekday: batchReferenceWeekday || null,
      replacesDate: batchReplacesDate || null,
      classroomIds: selectedClassroomIds,
      skipConflicts: overrideSkip,
    };
  }

  async function handlePreviewBatch(event) {
    event.preventDefault();
    if (!batchPeriodId || !batchDate || !batchTitle.trim() || selectedClassroomIds.length === 0) {
      setBatchFeedback({ message: "", error: "Select a period, date, title, and at least one classroom." });
      return;
    }
    setBatchBusy(true);
    setBatchFeedback({ message: "", error: "" });
    try {
      const result = await previewBatchMakeUp(buildBatchPayload());
      setPreview(result);
    } catch (err) {
      setPreview(null);
      setBatchFeedback({ message: "", error: err.message || "Could not preview batch make-up classes." });
    } finally {
      setBatchBusy(false);
    }
  }

  async function handleConfirmBatch() {
    setBatchBusy(true);
    setBatchFeedback({ message: "", error: "" });
    try {
      const result = await applyBatchMakeUp(buildBatchPayload());
      setPreview(null);
      setSelectedClassroomIds([]);
      setBatchFeedback({
        message: `Created ${result.createdCount} calendar event(s)${result.skippedCount > 0 ? ` (${result.skippedCount} skipped)` : ""}. No attendance or lesson journals were auto-created.`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setBatchFeedback({ message: "", error: err.message || "Could not apply batch make-up classes." });
    } finally {
      setBatchBusy(false);
    }
  }

  async function handleSingleSubmit(event) {
    event.preventDefault();
    if (!singlePeriodId || !singleDate || !singleTitle.trim()) {
      setSingleFeedback({ message: "", error: "Select a period, date, and event title." });
      return;
    }
    setSingleBusy(true);
    setSingleFeedback({ message: "", error: "" });
    try {
      await createCalendarEvent({
        academicPeriodId: Number(singlePeriodId),
        classroomId: singleClassroomId ? Number(singleClassroomId) : null,
        schoolCode: singleClassroomId ? null : (singleSchoolCode.trim() || null),
        eventDate: singleDate,
        eventType: singleType,
        title: singleTitle.trim(),
        teachingPeriods: Number(singleTeachingPeriods || 0),
        referenceWeekday: singleReferenceWeekday || null,
        replacesDate: singleReplacesDate || null,
      });
      setSingleTitle("");
      setSingleReferenceWeekday("");
      setSingleReplacesDate("");
      setSingleFeedback({ message: "Evento criado no calendário escolar.", error: "" });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setSingleFeedback({ message: "", error: err.message || "Could not create calendar event." });
    } finally {
      setSingleBusy(false);
    }
  }

  async function handleCancelEvent(ev) {
    try {
      await cancelCalendarEvent(ev.id);
      setReloadKey((k) => k + 1);
    } catch (err) {
      setError(err.message || "Could not cancel calendar event.");
    }
  }

  return (
    <section>
      <div className="page-header">
        <div>
          <h1>School Calendar &amp; Make-Up Classes</h1>
          <p>
            Manage academic dates, school holidays, and batch instructional Saturdays. Calendar events do not imply recorded attendance or lesson journals.
          </p>
        </div>
        <Link className="button secondary" to="/">Back to Home</Link>
      </div>

      {!isManager && (
        <p className="hint" role="status" style={{ marginBottom: 18 }}>
          Read-only school calendar view ({user.role}). Only school managers can create or cancel calendar events.
        </p>
      )}

      {isManager && (
        <section className="card" style={{ marginBottom: 24 }} aria-label="Calendar scheduling tools">
          <div className="workspace-tabs" role="tablist" aria-label="Calendar composer mode">
            <button
              type="button"
              role="tab"
              aria-selected={composerMode === "batch"}
              className={`workspace-tab${composerMode === "batch" ? " active" : ""}`}
              onClick={() => setComposerMode("batch")}
            >
              Batch Make-Up Classes (Instructional Saturday)
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={composerMode === "single"}
              className={`workspace-tab${composerMode === "single" ? " active" : ""}`}
              onClick={() => setComposerMode("single")}
            >
              Single School / Class Event
            </button>
          </div>

          {composerMode === "batch" && (
            <div>
              <form onSubmit={handlePreviewBatch}>
                <div className="form-grid">
                  <label>
                    Academic Period *
                    <select
                      aria-label="Batch academic period"
                      value={batchPeriodId}
                      onChange={(e) => {
                        setBatchPeriodId(e.target.value);
                        setSelectedClassroomIds([]);
                        setPreview(null);
                      }}
                    >
                      <option value="">Select period…</option>
                      {editablePeriods.map((p) => (
                        <option key={p.id} value={String(p.id)}>
                          {p.name} ({p.code} · {p.startDate} to {p.endDate})
                        </option>
                      ))}
                    </select>
                  </label>
                  <label>
                    Date * (Saturday for Make-Up Saturday)
                    <input
                      name="batchDate"
                      type="date"
                      value={batchDate}
                      onChange={(e) => { setBatchDate(e.target.value); setPreview(null); }}
                    />
                  </label>
                  <label>
                    Event Type
                    <select
                      aria-label="Batch event type"
                      value={batchType}
                      onChange={(e) => { setBatchType(e.target.value); setPreview(null); }}
                    >
                      <option value="MAKE_UP_SATURDAY">Make-Up Saturday (Sábado Letivo)</option>
                      <option value="INSTRUCTIONAL_DAY">Instructional Make-Up Day (Weekday)</option>
                    </select>
                  </label>
                  <label>
                    Teaching Periods *
                    <input
                      name="batchTeachingPeriods"
                      type="number"
                      min="1"
                      max="12"
                      value={batchPeriodsCount}
                      onChange={(e) => { setBatchPeriodsCount(e.target.value); setPreview(null); }}
                    />
                  </label>
                  <label>
                    Event Title *
                    <input
                      name="batchTitle"
                      value={batchTitle}
                      onChange={(e) => { setBatchTitle(e.target.value); setPreview(null); }}
                      placeholder="e.g. Make-Up Saturday — Rainy Day Recovery"
                    />
                  </label>
                  <label>
                    Observações (opcional)
                    <input
                      name="batchDescription"
                      value={batchDescription}
                      onChange={(e) => { setBatchDescription(e.target.value); setPreview(null); }}
                      placeholder="Ex.: Segue grade de segunda-feira"
                    />
                  </label>
                  <label>
                    Grade de referência (opcional)
                    <select
                      aria-label="Dia da semana de referência no lote"
                      value={batchReferenceWeekday}
                      onChange={(e) => { setBatchReferenceWeekday(e.target.value); setPreview(null); }}
                    >
                      <option value="">Grade do próprio dia</option>
                      {Object.entries(WEEKDAY_LABELS).map(([k, lbl]) => (
                        <option key={k} value={k}>Horário de {lbl}</option>
                      ))}
                    </select>
                  </label>
                  <label>
                    Data reposta (opcional)
                    <input
                      name="batchReplacesDate"
                      type="date"
                      value={batchReplacesDate}
                      onChange={(e) => { setBatchReplacesDate(e.target.value); setPreview(null); }}
                    />
                  </label>
                </div>

                <fieldset style={{ border: "1px solid var(--line)", borderRadius: 8, padding: 14, marginBottom: 14 }}>
                  <legend style={{ fontWeight: 700, padding: "0 6px" }}>
                    Target Classrooms ({selectedClassroomIds.length} selected)
                  </legend>
                  <div className="actions" style={{ marginBottom: 10 }}>
                    <button
                      type="button"
                      className="button secondary"
                      onClick={() => {
                        setSelectedClassroomIds(batchEligibleClassrooms.map((c) => c.id));
                        setPreview(null);
                      }}
                    >
                      Select all ({batchEligibleClassrooms.length})
                    </button>
                    <button
                      type="button"
                      className="button secondary"
                      onClick={() => { setSelectedClassroomIds([]); setPreview(null); }}
                    >
                      Clear selection
                    </button>
                  </div>
                  <div className="calendar-checkbox-grid">
                    {batchEligibleClassrooms.map((c) => {
                      const checked = selectedClassroomIds.includes(c.id);
                      return (
                        <label key={c.id} className="calendar-checkbox-item">
                          <input
                            type="checkbox"
                            checked={checked}
                            onChange={() => toggleClassroom(c.id)}
                          />
                          <span>{formatClassroom(c)}</span>
                        </label>
                      );
                    })}
                  </div>
                </fieldset>

                {batchFeedback.error && <p className="error" role="alert">{batchFeedback.error}</p>}
                {batchFeedback.message && <p className="success" role="status">{batchFeedback.message}</p>}

                <div className="actions">
                  <button type="submit" className="button" disabled={batchBusy}>
                    {batchBusy ? "Validating…" : "Preview affected classes"}
                  </button>
                </div>
              </form>

              {preview && (
                <section className="card" style={{ marginTop: 18, background: "#f8fafc" }} aria-label="Batch make-up preview">
                  <h3>Batch Preview — {preview.title} ({preview.eventDate})</h3>
                  <p className="hint">
                    Period: <strong>{preview.academicPeriodLabel}</strong> · Type:{" "}
                    <strong>{EVENT_TYPE_LABELS[preview.eventType] || preview.eventType}</strong> · Teaching periods:{" "}
                    <strong>{preview.teachingPeriods}</strong> · Creates attendance or lesson journals: <strong>No</strong>.
                  </p>

                  <p>
                    <strong>Eligible classrooms ({preview.eligibleTargets.length}):</strong>
                  </p>
                  {preview.eligibleTargets.length === 0 ? (
                    <p className="hint">No eligible classrooms.</p>
                  ) : (
                    <ul style={{ paddingLeft: 20, marginBottom: 12 }}>
                      {preview.eligibleTargets.map((t) => (
                        <li key={t.classroomId}>{t.classroomLabel} — +{preview.teachingPeriods} teaching period(s)</li>
                      ))}
                    </ul>
                  )}

                  {preview.conflicts.length > 0 && (
                    <div className="conflict-box" role="alert" style={{ marginBottom: 12 }}>
                      <p style={{ margin: "0 0 6px", fontWeight: 700 }}>
                        Conflicts detected ({preview.conflicts.length}):
                      </p>
                      <ul style={{ paddingLeft: 20, margin: 0 }}>
                        {preview.conflicts.map((c) => (
                          <li key={`${c.classroomId}-${c.reason}`}>
                            <strong>{c.classroomLabel}</strong>: {c.reason}
                          </li>
                        ))}
                      </ul>
                      <label style={{ display: "flex", alignItems: "center", gap: 8, marginTop: 10 }}>
                        <input
                          type="checkbox"
                          checked={skipConflicts}
                          onChange={async (e) => {
                            const nextSkip = e.target.checked;
                            setSkipConflicts(nextSkip);
                            try {
                              const refreshed = await previewBatchMakeUp(buildBatchPayload(nextSkip));
                              setPreview(refreshed);
                            } catch {
                              // keep current preview
                            }
                          }}
                        />
                        <span>Skip conflicting classrooms and create only eligible targets</span>
                      </label>
                    </div>
                  )}

                  <div className="actions">
                    <button
                      type="button"
                      className="button"
                      disabled={batchBusy || !preview.canApply}
                      onClick={handleConfirmBatch}
                    >
                      {batchBusy ? "Applying…" : `Confirm & Create (${preview.eligibleTargets.length} events)`}
                    </button>
                    <button
                      type="button"
                      className="button secondary"
                      disabled={batchBusy}
                      onClick={() => setPreview(null)}
                    >
                      Cancel preview
                    </button>
                  </div>
                </section>
              )}
            </div>
          )}

          {composerMode === "single" && (
            <form onSubmit={handleSingleSubmit}>
              <div className="form-grid">
                <label>
                  Academic Period *
                  <select
                    aria-label="Single event period"
                    value={singlePeriodId}
                    onChange={(e) => setSinglePeriodId(e.target.value)}
                  >
                    <option value="">Select period…</option>
                    {editablePeriods.map((p) => (
                      <option key={p.id} value={String(p.id)}>
                        {p.name} ({p.code})
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Scope (Classroom or School-wide)
                  <select
                    aria-label="Single event classroom"
                    value={singleClassroomId}
                    onChange={(e) => setSingleClassroomId(e.target.value)}
                  >
                    <option value="">School-wide event</option>
                    {classrooms.map((c) => (
                      <option key={c.id} value={String(c.id)}>{formatClassroom(c)}</option>
                    ))}
                  </select>
                </label>
                {!singleClassroomId && (
                  <label>
                    School Code (blank = all schools)
                    <input
                      value={singleSchoolCode}
                      onChange={(e) => setSingleSchoolCode(e.target.value)}
                      placeholder="e.g. NORTH"
                    />
                  </label>
                )}
                <label>
                  Date *
                  <input type="date" value={singleDate} onChange={(e) => setSingleDate(e.target.value)} />
                </label>
                <label>
                  Event Type
                  <select
                    aria-label="Single event type"
                    value={singleType}
                    onChange={(e) => {
                      const next = e.target.value;
                      setSingleType(next);
                      if (next === "HOLIDAY" || next === "RECESS") setSingleTeachingPeriods("0");
                      else if (singleTeachingPeriods === "0") setSingleTeachingPeriods("4");
                    }}
                  >
                    {Object.entries(EVENT_TYPE_LABELS).map(([key, label]) => (
                      <option key={key} value={key}>{label}</option>
                    ))}
                  </select>
                </label>
                <label>
                  Teaching Periods
                  <input
                    type="number"
                    min="0"
                    max="12"
                    value={singleTeachingPeriods}
                    onChange={(e) => setSingleTeachingPeriods(e.target.value)}
                  />
                </label>
                <label>
                  Título *
                  <input
                    value={singleTitle}
                    onChange={(e) => setSingleTitle(e.target.value)}
                    placeholder="Ex.: Terça com horário de segunda"
                  />
                </label>
                {(singleType === "INSTRUCTIONAL_DAY" || singleType === "MAKE_UP_SATURDAY") && (
                  <>
                    <label>
                      Grade de referência (opcional)
                      <select
                        aria-label="Dia da semana de referência"
                        value={singleReferenceWeekday}
                        onChange={(e) => setSingleReferenceWeekday(e.target.value)}
                      >
                        <option value="">Grade do próprio dia</option>
                        {Object.entries(WEEKDAY_LABELS).map(([k, lbl]) => (
                          <option key={k} value={k}>Horário de {lbl}</option>
                        ))}
                      </select>
                    </label>
                    <label>
                      Data reposta (opcional)
                      <input
                        type="date"
                        value={singleReplacesDate}
                        onChange={(e) => setSingleReplacesDate(e.target.value)}
                      />
                    </label>
                  </>
                )}
              </div>
              {singleFeedback.error && <p className="error" role="alert">{singleFeedback.error}</p>}
              {singleFeedback.message && <p className="success" role="status">{singleFeedback.message}</p>}
              <button type="submit" className="button" disabled={singleBusy}>
                {singleBusy ? "Creating…" : "Create Calendar Event"}
              </button>
            </form>
          )}
        </section>
      )}

      {/* Filter Bar */}
      <section className="card" style={{ marginBottom: 18 }} aria-label="Calendar filters">
        <div className="form-grid" style={{ marginBottom: 0 }}>
          <label>
            Filter by Academic Period
            <select
              aria-label="Filter by academic period"
              value={filterPeriodId}
              onChange={(e) => setFilterPeriodId(e.target.value)}
            >
              <option value="">All periods</option>
              {periods.map((p) => (
                <option key={p.id} value={String(p.id)}>{p.name} ({p.code})</option>
              ))}
            </select>
          </label>
          <label>
            Filter by Classroom (includes school-wide events)
            <select
              aria-label="Filter by classroom"
              value={filterClassroomId}
              onChange={(e) => setFilterClassroomId(e.target.value)}
            >
              <option value="">All classrooms &amp; schools</option>
              {classrooms.map((c) => (
                <option key={c.id} value={String(c.id)}>{formatClassroom(c)}</option>
              ))}
            </select>
          </label>
          <label style={{ display: "flex", alignItems: "center", gap: 8, paddingTop: 22 }}>
            <input
              type="checkbox"
              checked={includeInactive}
              onChange={(e) => setIncludeInactive(e.target.checked)}
            />
            <span>Show cancelled events</span>
          </label>
        </div>
      </section>

      {loading && <p role="status">Loading school calendar…</p>}
      {error && (
        <div className="error load-error" role="alert">
          <span>{error}</span>
          <button type="button" className="button secondary" onClick={() => setReloadKey((k) => k + 1)}>Retry</button>
        </div>
      )}

      {!loading && !error && events.length === 0 && (
        <section className="card">
          <h2>No calendar events found</h2>
          <p>No active events match the selected period or classroom filters.</p>
        </section>
      )}

      {!loading && !error && events.length > 0 && (
        <div className="table-container">
          <table className="students-table">
            <thead>
              <tr>
                <th>Date</th>
                <th>Event</th>
                <th>Type</th>
                <th>Scope</th>
                <th>Periods</th>
                <th>Status</th>
                {isManager && <th className="actions-column">Action</th>}
              </tr>
            </thead>
            <tbody>
              {events.map((ev) => (
                <tr key={ev.id}>
                  <td><strong>{ev.eventDate}</strong></td>
                  <td>
                    <div><strong>{ev.title}</strong></div>
                    {ev.description && <div className="hint">{ev.description}</div>}
                    {(ev.referenceWeekday || ev.replacesDate) && (
                      <div className="hint">
                        {ev.referenceWeekday ? `Grade de ${WEEKDAY_LABELS[ev.referenceWeekday] || ev.referenceWeekday}` : ""}
                        {ev.referenceWeekday && ev.replacesDate ? " · " : ""}
                        {ev.replacesDate ? `Repõe ${ev.replacesDate}` : ""}
                      </div>
                    )}
                  </td>
                  <td><span className="badge">{EVENT_TYPE_LABELS[ev.eventType] || ev.eventType}</span></td>
                  <td>
                    {ev.classroomLabel}
                    {ev.schoolCode ? ` · ${ev.schoolCode}` : ""}
                  </td>
                  <td>{ev.teachingPeriods}</td>
                  <td>
                    <span className={`badge ${ev.active ? "badge-good" : "badge-muted"}`}>
                      {ev.active ? "Active" : "Cancelled"}
                    </span>
                  </td>
                  {isManager && (
                    <td className="actions-column">
                      {ev.active ? (
                        <button
                          type="button"
                          className="button secondary"
                          onClick={() => handleCancelEvent(ev)}
                        >
                          Cancel
                        </button>
                      ) : (
                        <span className="hint">—</span>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
