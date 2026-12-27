import { useEffect, useMemo, useRef, useState } from "react";
import {
  bulkMarkDayAttendance,
  getTermAttendanceGrid,
  saveDailyAttendance,
} from "../api/AttendanceApi.js";
import { listCalendarEvents } from "../api/CalendarApi.js";

const STATUS_OPTIONS = [
  { value: "PRESENT", short: "P", label: "Present" },
  { value: "ABSENT", short: "A", label: "Absent" },
  { value: "EXCUSED", short: "E", label: "Excused" },
  { value: "LATE", short: "L", label: "Late" },
];

const SHORT_BY_STATUS = {
  PRESENT: "P",
  ABSENT: "A",
  EXCUSED: "E",
  LATE: "L",
};

function statusBadgeClass(status) {
  if (status === "PRESENT") return "badge badge-good";
  if (status === "ABSENT") return "badge badge-danger";
  if (status === "LATE") return "badge badge-warn";
  if (status === "EXCUSED") return "badge";
  return "badge badge-muted";
}

function defaultDateWithinPeriod(periodStart, periodEnd) {
  const today = new Date().toISOString().slice(0, 10);
  if (periodStart && today < periodStart) return periodStart;
  if (periodEnd && today > periodEnd) return periodEnd;
  return today;
}

export default function ClassAttendancePanel({
  assignment,
  activeContext,
  roster,
  studentsLookup,
  onDirtyChange,
}) {
  const [subMode, setSubMode] = useState("daily"); // "daily" | "grid"
  const [grid, setGrid] = useState(null);
  const [calendarEvents, setCalendarEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Daily roll call form state
  const [selectedDate, setSelectedDate] = useState("");
  const [teachingPeriods, setTeachingPeriods] = useState("2");
  const [notes, setNotes] = useState("");
  const [draftEntries, setDraftEntries] = useState({}); // { [studentId]: { status, justification } }
  const [isDirty, setIsDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [feedback, setFeedback] = useState({ message: "", error: "" });

  const rowSelectRefs = useRef({});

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
          getTermAttendanceGrid(assignment.id, controller.signal),
          listCalendarEvents(
            { academicPeriodId: assignment.academicPeriodId, classroomId: assignment.classroomId },
            controller.signal
          ).catch(() => []),
        ]);
      })
      .then(([gridData, calEvents]) => {
        if (controller.signal.aborted) return;
        setGrid(gridData);
        setCalendarEvents(calEvents || []);
        setSelectedDate((prev) => {
          if (prev) return prev;
          const lastRecorded = gridData?.dates?.[gridData.dates.length - 1]?.attendanceDate;
          return lastRecorded || defaultDateWithinPeriod(gridData?.periodStartDate, gridData?.periodEndDate);
        });
      })
      .catch((err) => {
        if (!controller.signal.aborted) {
          setError(err.message || "Could not load attendance grid.");
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [assignment.id, assignment.academicPeriodId, assignment.classroomId, reloadKey]);

  const calendarEventForDate = useMemo(
    () => calendarEvents.find((e) => e.active && e.eventDate === selectedDate) || null,
    [calendarEvents, selectedDate]
  );

  const serverSessionForDate = useMemo(
    () => (grid?.dates || []).find((d) => d.attendanceDate === selectedDate) || null,
    [grid, selectedDate]
  );

  const orderedRoster = useMemo(() => {
    return (roster || []).map((enr) => {
      const st = studentsLookup[enr.studentId];
      return {
        studentId: enr.studentId,
        name: st ? st.name : `Student #${enr.studentId}`,
        registration: st?.registration || "—",
      };
    });
  }, [roster, studentsLookup]);

  // Effective entries for the selected date: local unsaved draft overrides server record, defaulting to PRESENT
  const dailyRows = useMemo(() => {
    const gridStudentsById = Object.fromEntries((grid?.students || []).map((s) => [s.studentId, s]));
    return orderedRoster.map((student) => {
      const sid = String(student.studentId);
      const serverRow = gridStudentsById[student.studentId];
      const serverCell = serverRow?.recordsByDate?.[selectedDate] || null;
      const draft = draftEntries[sid];
      return {
        ...student,
        sid,
        status: draft?.status || serverCell?.status || "PRESENT",
        justification: draft !== undefined ? draft.justification : (serverCell?.justification || ""),
        hasServerRecord: Boolean(serverCell),
        serverSummary: serverRow || null,
      };
    });
  }, [orderedRoster, grid, selectedDate, draftEntries]);

  function handleDateChange(nextDate) {
    setSelectedDate(nextDate);
    setDraftEntries({});
    setIsDirty(false);
    setFeedback({ message: "", error: "" });
    const existingCol = (grid?.dates || []).find((d) => d.attendanceDate === nextDate);
    if (existingCol) {
      setTeachingPeriods(String(existingCol.teachingPeriods));
      setNotes(existingCol.notes || "");
    } else {
      const calEv = calendarEvents.find((e) => e.active && e.eventDate === nextDate && e.teachingPeriods > 0);
      setTeachingPeriods(calEv ? String(calEv.teachingPeriods) : "2");
      setNotes("");
    }
  }

  function updateRowEntry(studentId, patch) {
    const sid = String(studentId);
    const current = dailyRows.find((r) => r.sid === sid);
    setDraftEntries((prev) => ({
      ...prev,
      [sid]: {
        status: patch.status ?? prev[sid]?.status ?? current?.status ?? "PRESENT",
        justification: patch.justification !== undefined
          ? patch.justification
          : (prev[sid]?.justification ?? current?.justification ?? ""),
      },
    }));
    setIsDirty(true);
    setFeedback({ message: "", error: "" });
  }

  function handleSetAllInForm(status) {
    const next = {};
    orderedRoster.forEach((s) => {
      next[String(s.studentId)] = { status, justification: "" };
    });
    setDraftEntries(next);
    setIsDirty(true);
    setFeedback({ message: "", error: "" });
  }

  async function handleSaveDaily(event) {
    event?.preventDefault();
    if (!selectedDate) {
      setFeedback({ message: "", error: "Select an attendance date within the academic period." });
      return;
    }
    setSaving(true);
    setFeedback({ message: "", error: "" });
    try {
      const saved = await saveDailyAttendance(assignment.id, {
        attendanceDate: selectedDate,
        teachingPeriods: Number(teachingPeriods || 1),
        notes: notes.trim() || null,
        entries: dailyRows.map((row) => ({
          studentId: row.studentId,
          status: row.status,
          justification: row.justification?.trim() || null,
        })),
      });
      setDraftEntries({});
      setIsDirty(false);
      setFeedback({
        message: `Attendance saved for ${saved.attendanceDate} (${saved.presentCount} present, ${saved.absentCount} absent, ${saved.excusedCount} excused, ${saved.lateCount} late).`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not save daily attendance. Your selections were preserved." });
    } finally {
      setSaving(false);
    }
  }

  async function handleBulkMarkDayServer(dateToMark, defaultStatus) {
    setSaving(true);
    setFeedback({ message: "", error: "" });
    try {
      const existingCol = (grid?.dates || []).find((d) => d.attendanceDate === dateToMark);
      const saved = await bulkMarkDayAttendance(assignment.id, {
        attendanceDate: dateToMark,
        teachingPeriods: existingCol ? existingCol.teachingPeriods : Number(teachingPeriods || 2),
        defaultStatus,
        notes: existingCol?.notes || notes.trim() || null,
      });
      setDraftEntries({});
      setIsDirty(false);
      setFeedback({
        message: `Bulk-marked ${saved.attendanceDate} as ${defaultStatus} (${saved.entries.length} students). Other dates unchanged.`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not bulk-mark attendance day." });
    } finally {
      setSaving(false);
    }
  }

  async function handleGridCellToggle(studentId, dateCol, nextStatus) {
    const dateStr = dateCol.attendanceDate;
    setSaving(true);
    setFeedback({ message: "", error: "" });
    try {
      const updatedEntries = (grid?.students || []).map((row) => {
        const existingCell = row.recordsByDate?.[dateStr];
        if (row.studentId === studentId) {
          return {
            studentId: row.studentId,
            status: nextStatus,
            justification: existingCell?.justification || null,
          };
        }
        return {
          studentId: row.studentId,
          status: existingCell?.status || "PRESENT",
          justification: existingCell?.justification || null,
        };
      });
      await saveDailyAttendance(assignment.id, {
        attendanceDate: dateStr,
        teachingPeriods: dateCol.teachingPeriods,
        notes: dateCol.notes || null,
        entries: updatedEntries,
      });
      setFeedback({
        message: `Updated ${studentsLookup[studentId]?.name || `Student #${studentId}`} on ${dateStr} to ${nextStatus}. Other dates unchanged.`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Could not update attendance cell." });
    } finally {
      setSaving(false);
    }
  }

  function handleDailyRowKeyDown(event, index, studentId) {
    const key = event.key.toLowerCase();
    if (key === "p") {
      event.preventDefault();
      updateRowEntry(studentId, { status: "PRESENT" });
    } else if (key === "a") {
      event.preventDefault();
      updateRowEntry(studentId, { status: "ABSENT" });
    } else if (key === "e") {
      event.preventDefault();
      updateRowEntry(studentId, { status: "EXCUSED" });
    } else if (key === "l") {
      event.preventDefault();
      updateRowEntry(studentId, { status: "LATE" });
    } else if (event.key === "ArrowDown" && orderedRoster[index + 1]) {
      event.preventDefault();
      rowSelectRefs.current[orderedRoster[index + 1].studentId]?.focus();
    } else if (event.key === "ArrowUp" && orderedRoster[index - 1]) {
      event.preventDefault();
      rowSelectRefs.current[orderedRoster[index - 1].studentId]?.focus();
    }
  }

  return (
    <section aria-label="Class attendance management">
      <div className="page-header" style={{ marginBottom: 14 }}>
        <div>
          <h2>Attendance — {activeContext.subjectLabel}</h2>
          <p className="hint" style={{ margin: 0 }}>
            Rule: minimum <strong>{grid?.minimumAttendancePercentage ?? 75}%</strong> attendance · Denominator:{" "}
            <strong>{grid?.denominatorUnit === "TEACHING_PERIODS" ? "Recorded teaching periods" : "Teaching periods"}</strong>.
            {grid?.formulaDescription ? ` ${grid.formulaDescription}` : ""}
          </p>
        </div>
        <div className="actions">
          <button
            type="button"
            className={subMode === "daily" ? "button" : "button secondary"}
            aria-pressed={subMode === "daily"}
            onClick={() => setSubMode("daily")}
          >
            Daily Roll Call
          </button>
          <button
            type="button"
            className={subMode === "grid" ? "button" : "button secondary"}
            aria-pressed={subMode === "grid"}
            onClick={() => setSubMode("grid")}
          >
            Term Attendance Grid ({grid?.totalRecordedSessions ?? 0} days)
          </button>
        </div>
      </div>

      {loading && <p role="status">Loading attendance records…</p>}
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

      {!loading && !error && subMode === "daily" && (
        <form onSubmit={handleSaveDaily}>
          <div className="card" style={{ marginBottom: 16 }}>
            <div className="form-grid" style={{ marginBottom: 12 }}>
              <label>
                Attendance Date * ({grid?.periodStartDate} to {grid?.periodEndDate})
                <input
                  name="attendanceDate"
                  type="date"
                  min={grid?.periodStartDate || undefined}
                  max={grid?.periodEndDate || undefined}
                  value={selectedDate}
                  onChange={(e) => handleDateChange(e.target.value)}
                />
              </label>
              <label>
                Teaching Periods (1–12)
                <input
                  name="attendancePeriods"
                  type="number"
                  min="1"
                  max="12"
                  value={teachingPeriods}
                  onChange={(e) => { setTeachingPeriods(e.target.value); setIsDirty(true); }}
                />
              </label>
              <label>
                Session Note (optional)
                <input
                  name="attendanceNotes"
                  value={notes}
                  onChange={(e) => { setNotes(e.target.value); setIsDirty(true); }}
                  placeholder="e.g. Regular morning class"
                />
              </label>
            </div>

            {calendarEventForDate && (
              <p
                className={calendarEventForDate.eventType === "HOLIDAY" || calendarEventForDate.eventType === "RECESS" ? "error" : "workspace-dirty-banner"}
                role="status"
                style={{ marginTop: 0, marginBottom: 12 }}
              >
                School calendar on {selectedDate}: <strong>{calendarEventForDate.eventType}</strong> — {calendarEventForDate.title}
                {calendarEventForDate.teachingPeriods > 0 ? ` (${calendarEventForDate.teachingPeriods} scheduled teaching periods)` : " (non-instructional day)"}.
              </p>
            )}

            <div className="actions">
              <button type="button" className="button secondary" onClick={() => handleSetAllInForm("PRESENT")}>
                Set all Present
              </button>
              <button type="button" className="button secondary" onClick={() => handleSetAllInForm("ABSENT")}>
                Set all Absent
              </button>
              <button
                type="button"
                className="button secondary"
                disabled={saving || !selectedDate}
                onClick={() => handleBulkMarkDayServer(selectedDate, "PRESENT")}
              >
                Quick Save: All Present ({selectedDate})
              </button>
              <button type="submit" className="button" disabled={saving || orderedRoster.length === 0}>
                {saving ? "Saving…" : serverSessionForDate ? "Update Daily Attendance" : "Save Daily Attendance"}
              </button>
            </div>
            <p className="hint" style={{ marginTop: 10, marginBottom: 0 }}>
              Keyboard shortcuts on status selector: <strong>P</strong>=Present, <strong>A</strong>=Absent, <strong>E</strong>=Excused, <strong>L</strong>=Late, <strong>↑/↓</strong>=next student.
            </p>
          </div>

          {orderedRoster.length === 0 ? (
            <p>No active students enrolled in this class and period.</p>
          ) : (
            <div className="table-container">
              <table className="students-table">
                <thead>
                  <tr>
                    <th>Student</th>
                    <th>Status</th>
                    <th>Justification / Note</th>
                    <th>Term Rate</th>
                  </tr>
                </thead>
                <tbody>
                  {dailyRows.map((row, idx) => (
                    <tr key={row.sid}>
                      <td>
                        <strong>{row.name}</strong>
                        <div className="hint">{row.registration}</div>
                      </td>
                      <td>
                        <select
                          ref={(el) => { rowSelectRefs.current[row.studentId] = el; }}
                          aria-label={`Attendance status for ${row.name} on ${selectedDate}`}
                          value={row.status}
                          onChange={(e) => updateRowEntry(row.studentId, { status: e.target.value })}
                          onKeyDown={(e) => handleDailyRowKeyDown(e, idx, row.studentId)}
                        >
                          {STATUS_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>{opt.label} ({opt.short})</option>
                          ))}
                        </select>
                      </td>
                      <td>
                        <input
                          type="text"
                          aria-label={`Justification for ${row.name} on ${selectedDate}`}
                          value={row.justification}
                          onChange={(e) => updateRowEntry(row.studentId, { justification: e.target.value })}
                          placeholder="Optional note or medical excuse"
                        />
                      </td>
                      <td>
                        {row.serverSummary?.attendancePercentage != null ? (
                          <div>
                            <span className={`badge ${row.serverSummary.belowThreshold ? "badge-danger" : "badge-good"}`}>
                              {Number(row.serverSummary.attendancePercentage).toFixed(1)}%
                            </span>
                            {row.serverSummary.belowThreshold && (
                              <div className="field-error" style={{ marginTop: 4 }}>
                                Below {grid?.minimumAttendancePercentage}%
                              </div>
                            )}
                          </div>
                        ) : (
                          <span className="badge badge-muted">No sessions</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </form>
      )}

      {!loading && !error && subMode === "grid" && (
        <section aria-label="Term attendance grid">
          {(grid?.dates || []).length === 0 ? (
            <div className="card">
              <h3>No attendance days recorded yet</h3>
              <p>Switch to <strong>Daily Roll Call</strong> to record the first class session for this assignment.</p>
            </div>
          ) : (
            <>
              <p className="hint" style={{ marginTop: 0 }}>
                Total recorded: <strong>{grid.totalRecordedSessions} session(s)</strong> ·{" "}
                <strong>{grid.totalRecordedPeriods} teaching period(s)</strong>. Click or change any cell to update only that student and date without affecting other days.
              </p>
              <div className="attendance-grid-wrap">
                <table className="students-table attendance-term-table">
                  <thead>
                    <tr>
                      <th className="attendance-sticky-col">Student</th>
                      {grid.dates.map((col) => (
                        <th key={col.attendanceDate}>
                          <div><strong>{col.attendanceDate}</strong></div>
                          <div className="hint">{col.teachingPeriods}p</div>
                          <button
                            type="button"
                            className="button secondary attendance-col-btn"
                            aria-label={`Mark all present on ${col.attendanceDate}`}
                            disabled={saving}
                            onClick={() => handleBulkMarkDayServer(col.attendanceDate, "PRESENT")}
                          >
                            All P
                          </button>
                        </th>
                      ))}
                      <th>Rate &amp; Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {grid.students.map((row) => {
                      const st = studentsLookup[row.studentId];
                      const studentName = st ? st.name : `Student #${row.studentId}`;
                      return (
                        <tr key={row.studentId}>
                          <td className="attendance-sticky-col">
                            <strong>{studentName}</strong>
                            <div className="hint">
                              P:{row.presentPeriods} A:{row.absentPeriods} E:{row.excusedPeriods} L:{row.latePeriods}
                            </div>
                          </td>
                          {grid.dates.map((col) => {
                            const cell = row.recordsByDate?.[col.attendanceDate];
                            const currentStatus = cell?.status || "";
                            return (
                              <td key={`${row.studentId}-${col.attendanceDate}`}>
                                <select
                                  className="attendance-cell-select"
                                  aria-label={`Grid attendance for ${studentName} on ${col.attendanceDate}`}
                                  disabled={saving}
                                  value={currentStatus}
                                  onChange={(e) => handleGridCellToggle(row.studentId, col, e.target.value)}
                                >
                                  {!currentStatus && <option value="">—</option>}
                                  {STATUS_OPTIONS.map((opt) => (
                                    <option key={opt.value} value={opt.value}>{opt.short}</option>
                                  ))}
                                </select>
                                {currentStatus && (
                                  <span className={statusBadgeClass(currentStatus)} style={{ marginLeft: 4 }}>
                                    {SHORT_BY_STATUS[currentStatus]}
                                  </span>
                                )}
                              </td>
                            );
                          })}
                          <td>
                            {row.attendancePercentage != null ? (
                              <div>
                                <span className={`badge ${row.belowThreshold ? "badge-danger" : "badge-good"}`}>
                                  {Number(row.attendancePercentage).toFixed(1)}%
                                </span>
                                {row.belowThreshold && (
                                  <div className="field-error" style={{ marginTop: 4 }}>
                                    {row.thresholdReason}
                                  </div>
                                )}
                              </div>
                            ) : (
                              <span className="badge badge-muted">—</span>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </section>
      )}
    </section>
  );
}
