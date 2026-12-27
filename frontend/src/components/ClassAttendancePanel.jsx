import { useEffect, useMemo, useRef, useState } from "react";
import {
  bulkMarkDayAttendance,
  getTermAttendanceGrid,
  saveDailyAttendance,
} from "../api/AttendanceApi.js";
import { listCalendarEvents } from "../api/CalendarApi.js";

const UNRECORDED = "UNRECORDED";

const STATUS_OPTIONS = [
  { value: UNRECORDED, short: "—", label: "Sem registro" },
  { value: "PRESENT", short: "P", label: "Presente" },
  { value: "ABSENT", short: "F", label: "Falta" },
  { value: "EXCUSED", short: "J", label: "Falta justificada" },
  { value: "LATE", short: "A", label: "Atraso" },
];

const SHORT_BY_STATUS = {
  PRESENT: "P",
  ABSENT: "F",
  EXCUSED: "J",
  LATE: "A",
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
  sharedLessonDate = "",
  onSelectLessonDate,
  onDirtyChange,
}) {
  const [subMode, setSubMode] = useState("daily"); // "daily" | "grid"
  const [grid, setGrid] = useState(null);
  const [calendarEvents, setCalendarEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Daily roll call form state
  const [selectedDate, setSelectedDate] = useState(sharedLessonDate || "");
  const [teachingPeriods, setTeachingPeriods] = useState("2");
  const [notes, setNotes] = useState("");
  const [draftEntries, setDraftEntries] = useState({}); // { [studentId]: { status, justification } }
  const [bulkPreviewOpen, setBulkPreviewOpen] = useState(false);
  const [undoSnapshot, setUndoSnapshot] = useState(null);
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
          const resolved = sharedLessonDate || lastRecorded || defaultDateWithinPeriod(gridData?.periodStartDate, gridData?.periodEndDate);
          onSelectLessonDate?.(resolved);
          return resolved;
        });
      })
      .catch((err) => {
        if (!controller.signal.aborted) {
          setError(err.message || "Não foi possível carregar a grade de frequência.");
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
    // eslint-disable-next-line react-hooks/exhaustive-deps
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
        name: st ? st.name : `Estudante #${enr.studentId}`,
        registration: st?.registration || "—",
      };
    });
  }, [roster, studentsLookup]);

  // P0 IHC: Estudantes sem chamada gravada começam em UNRECORDED ("Sem registro"), jamais deduzidos como PRESENT.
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
        status: draft?.status || serverCell?.status || UNRECORDED,
        justification: draft !== undefined ? draft.justification : (serverCell?.justification || ""),
        hasServerRecord: Boolean(serverCell),
        serverSummary: serverRow || null,
      };
    });
  }, [orderedRoster, grid, selectedDate, draftEntries]);

  const rollCounts = useMemo(() => {
    let unrecorded = 0;
    let present = 0;
    let absent = 0;
    let excused = 0;
    let late = 0;
    for (const row of dailyRows) {
      if (row.status === UNRECORDED) unrecorded++;
      else if (row.status === "PRESENT") present++;
      else if (row.status === "ABSENT") absent++;
      else if (row.status === "EXCUSED") excused++;
      else if (row.status === "LATE") late++;
    }
    return { unrecorded, present, absent, excused, late, marked: dailyRows.length - unrecorded };
  }, [dailyRows]);

  function handleDateChange(nextDate) {
    setSelectedDate(nextDate);
    onSelectLessonDate?.(nextDate);
    setDraftEntries({});
    setBulkPreviewOpen(false);
    setUndoSnapshot(null);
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
        status: patch.status ?? prev[sid]?.status ?? current?.status ?? UNRECORDED,
        justification: patch.justification !== undefined
          ? patch.justification
          : (prev[sid]?.justification ?? current?.justification ?? ""),
      },
    }));
    setUndoSnapshot(null);
    setIsDirty(true);
    setFeedback({ message: "", error: "" });
  }

  function handleApplyBulkPresentRemaining() {
    const previousDrafts = { ...draftEntries };
    const next = { ...draftEntries };
    let filledCount = 0;
    dailyRows.forEach((row) => {
      if (row.status === UNRECORDED) {
        next[row.sid] = { status: "PRESENT", justification: row.justification || "" };
        filledCount++;
      }
    });
    setUndoSnapshot({ previousDrafts, wasDirty: isDirty });
    setDraftEntries(next);
    setBulkPreviewOpen(false);
    setIsDirty(true);
    setFeedback({
      message: `${filledCount} estudante(s) sem registro marcados como Presente. As ${rollCounts.marked} marcação(ões) já registradas foram preservadas.`,
      error: "",
    });
  }

  function handleUndoBulkPresent() {
    if (!undoSnapshot) return;
    setDraftEntries(undoSnapshot.previousDrafts);
    setIsDirty(undoSnapshot.wasDirty);
    setUndoSnapshot(null);
    setFeedback({ message: "Ação coletiva desfeita. Marcações anteriores restauradas.", error: "" });
  }

  async function handleSaveDaily(event) {
    event?.preventDefault();
    if (!selectedDate) {
      setFeedback({ message: "", error: "Selecione uma data de aula dentro do período letivo." });
      return;
    }
    const pendingRows = dailyRows.filter((row) => row.status === UNRECORDED);
    if (pendingRows.length > 0) {
      setFeedback({
        message: "",
        error: `Ainda há ${pendingRows.length} estudante(s) em "Sem registro". Marque cada estudante ou use "Marcar sem registro como Presente" antes de salvar.`,
      });
      rowSelectRefs.current[pendingRows[0].studentId]?.focus();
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
      setUndoSnapshot(null);
      setIsDirty(false);
      setFeedback({
        message: `Chamada salva para ${saved.attendanceDate} (${saved.presentCount} presentes, ${saved.absentCount} faltas, ${saved.excusedCount} justificadas, ${saved.lateCount} atrasos).`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({
        message: "",
        error: err.message || "Não foi possível salvar a chamada. Suas marcações locais foram preservadas.",
      });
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
      setUndoSnapshot(null);
      setIsDirty(false);
      setFeedback({
        message: `Chamada de ${saved.attendanceDate} registrada em lote (${saved.entries.length} estudantes). Outras datas não foram alteradas.`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Não foi possível aplicar a chamada em lote." });
    } finally {
      setSaving(false);
    }
  }

  async function handleGridCellToggle(studentId, dateCol, nextStatus) {
    if (!nextStatus || nextStatus === UNRECORDED) return;
    const dateStr = dateCol.attendanceDate;
    setSaving(true);
    setFeedback({ message: "", error: "" });
    try {
      const updatedEntries = (grid?.students || [])
        .map((row) => {
          const existingCell = row.recordsByDate?.[dateStr];
          if (row.studentId === studentId) {
            return {
              studentId: row.studentId,
              status: nextStatus,
              justification: existingCell?.justification || null,
            };
          }
          if (!existingCell?.status) return null;
          return {
            studentId: row.studentId,
            status: existingCell.status,
            justification: existingCell.justification || null,
          };
        })
        .filter(Boolean);
      await saveDailyAttendance(assignment.id, {
        attendanceDate: dateStr,
        teachingPeriods: dateCol.teachingPeriods,
        notes: dateCol.notes || null,
        entries: updatedEntries,
      });
      setFeedback({
        message: `Frequência de ${studentsLookup[studentId]?.name || `Estudante #${studentId}`} atualizada em ${dateStr}. Demais datas preservadas.`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setFeedback({ message: "", error: err.message || "Não foi possível atualizar o registro na grade." });
    } finally {
      setSaving(false);
    }
  }

  function handleDailyRowKeyDown(event, index, studentId) {
    const key = event.key.toLowerCase();
    if (key === "p") {
      event.preventDefault();
      updateRowEntry(studentId, { status: "PRESENT" });
    } else if (key === "f" || key === "a") {
      event.preventDefault();
      updateRowEntry(studentId, { status: "ABSENT" });
    } else if (key === "j" || key === "e") {
      event.preventDefault();
      updateRowEntry(studentId, { status: "EXCUSED" });
    } else if (key === "t" || key === "l") {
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
    <section aria-label="Gestão de frequência da turma">
      <div className="page-header" style={{ marginBottom: 14 }}>
        <div>
          <h2>Frequência — {activeContext.subjectLabel}</h2>
          <p className="hint" style={{ margin: 0 }}>
            Mínimo exigido: <strong>{grid?.minimumAttendancePercentage ?? 75}%</strong> · Base de cálculo:{" "}
            <strong>Aulas registradas (tempos)</strong>. Nunca deduzimos presença pela ausência de marcação.
          </p>
        </div>
        <div className="actions">
          <button
            type="button"
            className={subMode === "daily" ? "button" : "button secondary"}
            aria-pressed={subMode === "daily"}
            onClick={() => setSubMode("daily")}
          >
            Chamada do Dia
          </button>
          <button
            type="button"
            className={subMode === "grid" ? "button" : "button secondary"}
            aria-pressed={subMode === "grid"}
            onClick={() => setSubMode("grid")}
          >
            Grade do Período ({grid?.totalRecordedSessions ?? 0} aulas)
          </button>
        </div>
      </div>

      {loading && <p role="status">Carregando registros de frequência…</p>}
      {error && (
        <div className="error load-error" role="alert">
          <span>{error}</span>
          <button type="button" className="button secondary" onClick={() => setReloadKey((k) => k + 1)}>
            Tentar novamente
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
                Data da Aula * ({grid?.periodStartDate} a {grid?.periodEndDate})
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
                Tempos de Aula (1–12)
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
                Observação da aula (opcional)
                <input
                  name="attendanceNotes"
                  value={notes}
                  onChange={(e) => { setNotes(e.target.value); setIsDirty(true); }}
                  placeholder="Ex.: Aula regular da manhã"
                />
              </label>
            </div>

            {calendarEventForDate && (
              <p
                className={calendarEventForDate.eventType === "HOLIDAY" || calendarEventForDate.eventType === "RECESS" ? "error" : "workspace-dirty-banner"}
                role="status"
                style={{ marginTop: 0, marginBottom: 12 }}
              >
                Calendário em {selectedDate}: <strong>{calendarEventForDate.eventType}</strong> — {calendarEventForDate.title}
                {calendarEventForDate.replacesDate ? ` (repõe ${calendarEventForDate.replacesDate})` : ""}
                {calendarEventForDate.teachingPeriods > 0 ? ` · ${calendarEventForDate.teachingPeriods} tempo(s) previsto(s)` : " · dia não letivo"}.
              </p>
            )}

            <p className="hint" style={{ marginTop: 0, marginBottom: 12 }}>
              Resumo da chamada: <strong>{rollCounts.present}</strong> presente(s) · <strong>{rollCounts.absent}</strong> falta(s) ·{" "}
              <strong>{rollCounts.excused}</strong> justificada(s) · <strong>{rollCounts.late}</strong> atraso(s) ·{" "}
              <strong>{rollCounts.unrecorded}</strong> sem registro.
            </p>

            <div className="actions">
              <button
                type="button"
                className="button secondary"
                disabled={rollCounts.unrecorded === 0}
                onClick={() => setBulkPreviewOpen((prev) => !prev)}
              >
                Marcar sem registro como Presente ({rollCounts.unrecorded})
              </button>
              {undoSnapshot && (
                <button type="button" className="button secondary" onClick={handleUndoBulkPresent}>
                  Desfazer ação coletiva
                </button>
              )}
              <button type="submit" className="button" disabled={saving || orderedRoster.length === 0}>
                {saving ? "Salvando…" : serverSessionForDate ? "Atualizar Chamada" : "Salvar Chamada"}
              </button>
            </div>

            {bulkPreviewOpen && (
              <div className="conflict-box" role="region" aria-label="Prévia da ação coletiva de presença" style={{ marginTop: 12 }}>
                <p style={{ margin: "0 0 8px" }}>
                  <strong>Prévia antes de aplicar:</strong> <strong>{rollCounts.unrecorded}</strong> estudante(s) em{" "}
                  <em>Sem registro</em> serão marcados como <strong>Presente</strong>.{" "}
                  <strong>{rollCounts.marked}</strong> marcação(ões) já registradas (incluindo faltas) permanecerão intactas.
                </p>
                <div className="actions">
                  <button type="button" className="button" onClick={handleApplyBulkPresentRemaining}>
                    Confirmar presença coletiva ({rollCounts.unrecorded})
                  </button>
                  <button type="button" className="button secondary" onClick={() => setBulkPreviewOpen(false)}>
                    Cancelar prévia
                  </button>
                </div>
              </div>
            )}

            <p className="hint" style={{ marginTop: 10, marginBottom: 0 }}>
              Atalhos no seletor de situação: <strong>P</strong>=Presente, <strong>F</strong>=Falta, <strong>J</strong>=Justificada, <strong>T</strong>=Atraso, <strong>↑/↓</strong>=próximo estudante.
            </p>
          </div>

          {orderedRoster.length === 0 ? (
            <p>Nenhum estudante ativo matriculado nesta turma e período.</p>
          ) : (
            <div className="table-container">
              <table className="students-table">
                <thead>
                  <tr>
                    <th>Estudante</th>
                    <th>Situação</th>
                    <th>Justificativa / Observação</th>
                    <th>Frequência no Período</th>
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
                          aria-label={`Frequência de ${row.name} em ${selectedDate}`}
                          value={row.status}
                          onChange={(e) => updateRowEntry(row.studentId, { status: e.target.value })}
                          onKeyDown={(e) => handleDailyRowKeyDown(e, idx, row.studentId)}
                        >
                          {STATUS_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                              {opt.label}{opt.value !== UNRECORDED ? ` (${opt.short})` : ""}
                            </option>
                          ))}
                        </select>
                      </td>
                      <td>
                        <input
                          type="text"
                          aria-label={`Justificativa de ${row.name} em ${selectedDate}`}
                          value={row.justification}
                          onChange={(e) => updateRowEntry(row.studentId, { justification: e.target.value })}
                          placeholder="Atestado ou observação opcional"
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
                                Abaixo de {grid?.minimumAttendancePercentage}%
                              </div>
                            )}
                          </div>
                        ) : (
                          <span className="badge badge-muted">Sem chamadas</span>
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
        <section aria-label="Grade de frequência do período">
          {(grid?.dates || []).length === 0 ? (
            <div className="card">
              <h3>Nenhuma aula com chamada registrada ainda</h3>
              <p>Use <strong>Chamada do Dia</strong> para registrar a primeira aula desta turma.</p>
            </div>
          ) : (
            <>
              <p className="hint" style={{ marginTop: 0 }}>
                Total registrado: <strong>{grid.totalRecordedSessions} aula(s)</strong> ·{" "}
                <strong>{grid.totalRecordedPeriods} tempo(s)</strong>. Alterar uma célula atualiza apenas aquele estudante e aquela data.
              </p>
              <div className="attendance-grid-wrap">
                <table className="students-table attendance-term-table">
                  <thead>
                    <tr>
                      <th className="attendance-sticky-col">Estudante</th>
                      {grid.dates.map((col) => (
                        <th key={col.attendanceDate}>
                          <div><strong>{col.attendanceDate}</strong></div>
                          <div className="hint">{col.teachingPeriods}t</div>
                          <button
                            type="button"
                            className="button secondary attendance-col-btn"
                            aria-label={`Marcar todos como presentes em ${col.attendanceDate}`}
                            disabled={saving}
                            onClick={() => handleBulkMarkDayServer(col.attendanceDate, "PRESENT")}
                          >
                            Todos P
                          </button>
                        </th>
                      ))}
                      <th>Taxa &amp; Situação</th>
                    </tr>
                  </thead>
                  <tbody>
                    {grid.students.map((row) => {
                      const st = studentsLookup[row.studentId];
                      const studentName = st ? st.name : `Estudante #${row.studentId}`;
                      return (
                        <tr key={row.studentId}>
                          <td className="attendance-sticky-col">
                            <strong>{studentName}</strong>
                            <div className="hint">
                              P:{row.presentPeriods} F:{row.absentPeriods} J:{row.excusedPeriods} A:{row.latePeriods}
                            </div>
                          </td>
                          {grid.dates.map((col) => {
                            const cell = row.recordsByDate?.[col.attendanceDate];
                            const currentStatus = cell?.status || "";
                            return (
                              <td key={`${row.studentId}-${col.attendanceDate}`}>
                                <select
                                  className="attendance-cell-select"
                                  aria-label={`Frequência na grade de ${studentName} em ${col.attendanceDate}`}
                                  disabled={saving}
                                  value={currentStatus}
                                  onChange={(e) => handleGridCellToggle(row.studentId, col, e.target.value)}
                                >
                                  {!currentStatus && <option value="">—</option>}
                                  {STATUS_OPTIONS.filter((o) => o.value !== UNRECORDED).map((opt) => (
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
