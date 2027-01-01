import { useEffect, useMemo, useRef, useState } from "react";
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
import {
  WEEKDAY_HEADERS,
  buildMonthGrid,
  classifyCalendarDay,
  formatMakeUpSummary,
  formatPtDate,
  getTodayLocalIso,
  groupEventsByDate,
  parseIsoDate,
  shiftMonth,
} from "../domain/calendarMonth";
import "./CalendarPage.css";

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

  const todayIso = useMemo(() => getTodayLocalIso(), []);
  const todayParsed = useMemo(() => parseIsoDate(todayIso) || { year: 2026, monthIndex: 0, day: 1 }, [todayIso]);

  const [periods, setPeriods] = useState([]);
  const [classrooms, setClassrooms] = useState([]);
  const [events, setEvents] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Month table & view mode (#183)
  const [viewMode, setViewMode] = useState("month"); // "month" (default) | "list"
  const [displayYear, setDisplayYear] = useState(todayParsed.year);
  const [displayMonth, setDisplayMonth] = useState(todayParsed.monthIndex);
  const [monthInitializedFromData, setMonthInitializedFromData] = useState(false);
  const [selectedIso, setSelectedIso] = useState(null);
  const dayButtonRefs = useRef({});
  const detailHeadingRef = useRef(null);

  // Filters (preserved across Mês / Lista and event details)
  const [filterSchoolCode, setFilterSchoolCode] = useState("");
  const [filterPeriodId, setFilterPeriodId] = useState("");
  const [filterClassroomId, setFilterClassroomId] = useState("");
  const [includeInactive, setIncludeInactive] = useState(false);

  // Manager forms behind explicit action (#183)
  const [showManagerTools, setShowManagerTools] = useState(false);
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
            schoolCode: filterSchoolCode || undefined,
            academicPeriodId: filterPeriodId || undefined,
            classroomId: filterClassroomId || undefined,
            includeInactive,
          },
          controller.signal
        );
      })
      .then((data) => {
        if (controller.signal.aborted) return;
        const safeEvents = data || [];
        setEvents(safeEvents);
        if (!monthInitializedFromData && safeEvents.length > 0) {
          const hasInCurrent = safeEvents.some((e) => {
            const parsed = parseIsoDate(e.eventDate);
            return parsed && parsed.year === todayParsed.year && parsed.monthIndex === todayParsed.monthIndex;
          });
          if (!hasInCurrent) {
            const firstParsed = parseIsoDate(safeEvents[0].eventDate);
            if (firstParsed) {
              setDisplayYear(firstParsed.year);
              setDisplayMonth(firstParsed.monthIndex);
            }
          }
          setMonthInitializedFromData(true);
        }
      })
      .catch((err) => {
        if (!controller.signal.aborted) {
          setError(err.message || "Não foi possível carregar o calendário escolar.");
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [user, filterSchoolCode, filterPeriodId, filterClassroomId, includeInactive, reloadKey, monthInitializedFromData, todayParsed]);

  // Close day detail panel on Escape and restore focus to the activating date button (#183)
  useEffect(() => {
    if (!selectedIso) return;
    const onKeyDown = (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        const returnIso = selectedIso;
        setSelectedIso(null);
        setTimeout(() => {
          dayButtonRefs.current[returnIso]?.focus();
        }, 0);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [selectedIso]);

  const schoolCodes = useMemo(() => {
    const set = new Set();
    classrooms.forEach((c) => {
      if (c.schoolCode) set.add(c.schoolCode);
    });
    periods.forEach((p) => {
      if (p.schoolCode) set.add(p.schoolCode);
    });
    events.forEach((e) => {
      if (e.schoolCode) set.add(e.schoolCode);
    });
    return Array.from(set).sort();
  }, [classrooms, periods, events]);

  const monthGrid = useMemo(() => buildMonthGrid(displayYear, displayMonth), [displayYear, displayMonth]);
  const eventsByDate = useMemo(() => groupEventsByDate(events), [events]);

  const selectedDayEvents = useMemo(
    () => (selectedIso ? eventsByDate.get(selectedIso) || [] : []),
    [selectedIso, eventsByDate]
  );

  const monthHasEvents = useMemo(
    () =>
      monthGrid.weeks
        .flat()
        .some((cell) => cell.inCurrentMonth && (eventsByDate.get(cell.iso)?.length || 0) > 0),
    [monthGrid, eventsByDate]
  );

  const editablePeriods = useMemo(() => periods.filter((p) => p.status !== "CLOSED"), [periods]);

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
        <h1>Calendário Escolar</h1>
        <p className="error" role="alert">Entre para visualizar o calendário escolar.</p>
        <p style={{ marginTop: 16 }}>
          <Link className="button" to="/login" state={{ from: location.pathname }}>Entrar</Link>
        </p>
      </section>
    );
  }

  function handleShiftMonth(delta) {
    const next = shiftMonth(displayYear, displayMonth, delta);
    setDisplayYear(next.year);
    setDisplayMonth(next.monthIndex);
    setMonthInitializedFromData(true);
    setSelectedIso(null);
  }

  function handleJumpToday() {
    setDisplayYear(todayParsed.year);
    setDisplayMonth(todayParsed.monthIndex);
    setMonthInitializedFromData(true);
    setSelectedIso(todayIso);
  }

  function handleOpenDay(cell) {
    if (!cell.inCurrentMonth) {
      setDisplayYear(cell.year);
      setDisplayMonth(cell.monthIndex);
      setMonthInitializedFromData(true);
    }
    setSelectedIso(cell.iso);
    setTimeout(() => {
      detailHeadingRef.current?.focus();
    }, 0);
  }

  function handleCloseDayDetails() {
    const returnIso = selectedIso;
    setSelectedIso(null);
    setTimeout(() => {
      dayButtonRefs.current[returnIso]?.focus();
    }, 0);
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
      setBatchFeedback({ message: "", error: "Selecione período, data, título e pelo menos uma turma." });
      return;
    }
    setBatchBusy(true);
    setBatchFeedback({ message: "", error: "" });
    try {
      const result = await previewBatchMakeUp(buildBatchPayload());
      setPreview(result);
    } catch (err) {
      setPreview(null);
      setBatchFeedback({ message: "", error: err.message || "Não foi possível gerar a prévia da reposição em lote." });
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
        message: `${result.createdCount} evento(s) criado(s)${result.skippedCount > 0 ? ` (${result.skippedCount} ignorado(s))` : ""}. Nenhuma chamada ou conteúdo de aula foi criado automaticamente.`,
        error: "",
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      setBatchFeedback({ message: "", error: err.message || "Não foi possível confirmar a reposição em lote." });
    } finally {
      setBatchBusy(false);
    }
  }

  async function handleSingleSubmit(event) {
    event.preventDefault();
    if (!singlePeriodId || !singleDate || !singleTitle.trim()) {
      setSingleFeedback({ message: "", error: "Selecione período, data e título do evento." });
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
      setSingleFeedback({ message: "", error: err.message || "Não foi possível criar o evento." });
    } finally {
      setSingleBusy(false);
    }
  }

  async function handleCancelEvent(ev) {
    try {
      await cancelCalendarEvent(ev.id);
      setReloadKey((k) => k + 1);
    } catch (err) {
      setError(err.message || "Não foi possível cancelar o evento.");
    }
  }

  return (
    <section>
      <div className="page-header">
        <div>
          <h1>Calendário Escolar e Reposições</h1>
          <p>
            Visualize meses, semanas, dias letivos, feriados e sábados letivos com grade de reposição. Abrir uma data nunca registra chamada ou conteúdo de aula.
          </p>
        </div>
        <div className="actions">
          {isManager && (
            <button
              type="button"
              className="button"
              aria-expanded={showManagerTools}
              aria-controls="calendar-manager-tools"
              onClick={() => setShowManagerTools((prev) => !prev)}
            >
              {showManagerTools ? "Ocultar formulários de gestão" : "+ Gerenciar / Agendar eventos"}
            </button>
          )}
          <Link className="button secondary" to="/">Voltar ao Início</Link>
        </div>
      </div>

      {!isManager && (
        <p className="hint" role="status" style={{ marginBottom: 16 }}>
          Visualização somente leitura do calendário escolar ({user.role}). Apenas a direção escolar pode criar ou cancelar eventos.
        </p>
      )}

      {/* Filters preserved across Mês / Lista and day details (#183) */}
      <section className="card" style={{ marginBottom: 16 }} aria-label="Filtros do calendário">
        <div className="form-grid" style={{ marginBottom: 0 }}>
          {schoolCodes.length > 0 && (
            <label>
              Escola
              <select
                aria-label="Filtrar por escola"
                value={filterSchoolCode}
                onChange={(e) => setFilterSchoolCode(e.target.value)}
              >
                <option value="">Todas as escolas</option>
                {schoolCodes.map((code) => (
                  <option key={code} value={code}>{code}</option>
                ))}
              </select>
            </label>
          )}
          <label>
            Período letivo
            <select
              aria-label="Filtrar por período letivo"
              value={filterPeriodId}
              onChange={(e) => setFilterPeriodId(e.target.value)}
            >
              <option value="">Todos os períodos</option>
              {periods.map((p) => (
                <option key={p.id} value={String(p.id)}>{p.name} ({p.code})</option>
              ))}
            </select>
          </label>
          <label>
            Turma (inclui eventos da escola)
            <select
              aria-label="Filtrar por turma"
              value={filterClassroomId}
              onChange={(e) => setFilterClassroomId(e.target.value)}
            >
              <option value="">Todas as turmas e escolas</option>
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
              style={{ width: "auto" }}
            />
            <span>Mostrar eventos cancelados</span>
          </label>
        </div>
      </section>

      {/* Month Navigation + Mês / Lista View Toggle (#183) */}
      <div className="calendar-toolbar" role="region" aria-label="Navegação e modo de visualização do calendário">
        <div className="calendar-nav-group">
          <button type="button" className="button secondary" onClick={() => handleShiftMonth(-1)}>
            ← Mês anterior
          </button>
          <button type="button" className="button secondary" onClick={handleJumpToday}>
            Hoje
          </button>
          <button type="button" className="button secondary" onClick={() => handleShiftMonth(1)}>
            Próximo mês →
          </button>
        </div>

        <div className="calendar-view-toggle" role="group" aria-label="Alternar visualização Mês ou Lista">
          <button
            type="button"
            className={`button${viewMode === "month" ? "" : " secondary"}`}
            aria-pressed={viewMode === "month"}
            onClick={() => setViewMode("month")}
          >
            Mês
          </button>
          <button
            type="button"
            className={`button${viewMode === "list" ? "" : " secondary"}`}
            aria-pressed={viewMode === "list"}
            onClick={() => setViewMode("list")}
          >
            Lista ({events.length})
          </button>
        </div>
      </div>

      {/* Words + Symbols Legend (#183) */}
      <div className="calendar-legend" role="note" aria-label="Legenda do calendário escolar">
        <span className="badge">↻ Reposição / Sábado letivo</span>
        <span className="badge badge-danger">★ Feriado (não letivo)</span>
        <span className="badge badge-warn">◇ Recesso (não letivo)</span>
        <span className="badge badge-good">● Dia letivo / Provas</span>
        <span className="badge badge-muted">✕ Cancelado</span>
        <span className="badge badge-muted">Sem símbolo = sem eventos cadastrados</span>
      </div>

      {loading && <p className="orbit-state-loading" role="status">Carregando calendário escolar…</p>}
      {error && (
        <div className="error load-error" role="alert">
          <span>{error}</span>
          <button type="button" className="button secondary" onClick={() => setReloadKey((k) => k + 1)}>
            Tentar novamente
          </button>
        </div>
      )}

      {/* Default View: Semantic Month Table (#183) */}
      {!loading && !error && viewMode === "month" && (
        <>
          <div className="calendar-month-wrap">
            <table className="calendar-month-table">
              <caption>{monthGrid.caption}</caption>
              <thead>
                <tr>
                  {WEEKDAY_HEADERS.map((wd) => (
                    <th key={wd.short} scope="col" abbr={wd.full} title={wd.full}>
                      {wd.short}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {monthGrid.weeks.map((week, wIdx) => (
                  <tr key={`${monthGrid.year}-${monthGrid.monthIndex}-w${wIdx}`}>
                    {week.map((cell) => {
                      const dayEvents = eventsByDate.get(cell.iso) || [];
                      const info = classifyCalendarDay(cell.iso, dayEvents);
                      const isToday = cell.iso === todayIso;
                      const isSelected = cell.iso === selectedIso;
                      const totalCount = dayEvents.length;

                      const kindClass =
                        info.kind === "MAKE_UP"
                          ? " calendar-day-makeup"
                          : info.kind === "HOLIDAY"
                            ? " calendar-day-holiday"
                            : info.kind === "RECESS"
                              ? " calendar-day-recess"
                              : info.kind === "SCHOOL_DAY"
                                ? " calendar-day-school"
                                : info.kind === "CANCELLED"
                                  ? " calendar-day-cancelled"
                                  : "";

                      const srSummary = [
                        formatPtDate(cell.iso),
                        isToday ? "Hoje" : null,
                        info.label,
                        totalCount === 1 ? "1 evento" : null,
                      ]
                        .filter(Boolean)
                        .join(" — ");

                      return (
                        <td key={cell.iso}>
                          <button
                            ref={(el) => { dayButtonRefs.current[cell.iso] = el; }}
                            type="button"
                            className={`calendar-day-btn${cell.inCurrentMonth ? "" : " calendar-day-outside"}${kindClass}${isToday ? " calendar-day-today" : ""}${isSelected ? " calendar-day-selected" : ""}`}
                            aria-pressed={isSelected}
                            onClick={() => handleOpenDay(cell)}
                          >
                            <span className="calendar-day-top">
                              <span className="calendar-day-num">{cell.day}</span>
                              {isToday && <span className="calendar-day-today-pill">Hoje</span>}
                            </span>
                            {info.symbol && (
                              <span className="calendar-day-tag">
                                <span aria-hidden="true">{info.symbol}</span>{" "}
                                <span className="calendar-day-tag-text">{info.shortTag}</span>
                              </span>
                            )}
                            {totalCount > 1 && (
                              <span className="calendar-day-count">{totalCount} eventos</span>
                            )}
                            <span className="sr-only"> — {srSummary}</span>
                          </button>
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>

            {!monthHasEvents && (
              <p className="orbit-state-empty" role="status" style={{ marginTop: 12, marginBottom: 0 }}>
                Nenhum evento cadastrado em <strong>{monthGrid.caption}</strong> para os filtros selecionados. Datas sem símbolo indicam ausência de eventos cadastrados, e não feriado confirmado.
              </p>
            )}
          </div>

          {/* Accessible Day Detail Panel (#183) */}
          {selectedIso && (
            <section
              className="calendar-detail-panel"
              role="region"
              aria-labelledby="calendar-day-detail-heading"
            >
              <div className="calendar-detail-header">
                <div>
                  <h2 id="calendar-day-detail-heading" ref={detailHeadingRef} tabIndex={-1} style={{ margin: 0 }}>
                    Eventos em {formatPtDate(selectedIso)} ({selectedDayEvents.length})
                  </h2>
                  <p className="hint" style={{ margin: "4px 0 0" }}>
                    Consulta somente leitura — abrir esta data não registra chamada nem cria aula. Pressione <strong>Esc</strong> para fechar e voltar ao dia.
                  </p>
                </div>
                <button type="button" className="button secondary" onClick={handleCloseDayDetails}>
                  Fechar detalhes
                </button>
              </div>

              {selectedDayEvents.length === 0 ? (
                <p className="orbit-state-empty" style={{ margin: 0 }}>
                  Nenhum evento cadastrado nesta data ({formatPtDate(selectedIso)}). Sem dados não equivale a feriado ou recesso confirmado.
                </p>
              ) : (
                <ul className="calendar-detail-list">
                  {selectedDayEvents.map((ev) => {
                    const isMakeUp =
                      ev.eventType === "MAKE_UP_SATURDAY" ||
                      (ev.eventType === "INSTRUCTIONAL_DAY" && (ev.referenceWeekday || ev.replacesDate));
                    return (
                      <li key={ev.id} className="calendar-detail-item">
                        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 10, flexWrap: "wrap" }}>
                          <div>
                            <strong>{isMakeUp ? formatMakeUpSummary(ev) : ev.title}</strong>
                            {isMakeUp && ev.title && ev.title !== formatMakeUpSummary(ev) && (
                              <div className="hint" style={{ marginTop: 2 }}>{ev.title}</div>
                            )}
                          </div>
                          <div className="actions">
                            <span className="badge">{EVENT_TYPE_LABELS[ev.eventType] || ev.eventType}</span>
                            <span className={`badge ${ev.active ? "badge-good" : "badge-muted"}`}>
                              {ev.active ? "Ativo" : "Cancelado"}
                            </span>
                          </div>
                        </div>

                        {ev.description && <p style={{ margin: "6px 0 0" }}>{ev.description}</p>}

                        <div className="calendar-detail-meta">
                          {ev.referenceWeekday && (
                            <span>
                              <strong>Grade seguida:</strong> horário de{" "}
                              {WEEKDAY_LABELS[ev.referenceWeekday]?.toLowerCase() || ev.referenceWeekday}
                            </span>
                          )}
                          {ev.replacesDate && (
                            <span><strong>Data reposta:</strong> {formatPtDate(ev.replacesDate)}</span>
                          )}
                          <span>
                            <strong>Turmas / Escopo:</strong> {ev.classroomLabel || "Toda a escola"}
                            {ev.schoolCode ? ` · ${ev.schoolCode}` : ""}
                          </span>
                          <span><strong>Aulas previstas:</strong> {ev.teachingPeriods ?? 0}</span>
                        </div>

                        {isManager && ev.active && (
                          <div className="actions" style={{ marginTop: 10 }}>
                            <button type="button" className="button secondary" onClick={() => handleCancelEvent(ev)}>
                              Cancelar evento
                            </button>
                          </div>
                        )}
                      </li>
                    );
                  })}
                </ul>
              )}
            </section>
          )}
        </>
      )}

      {/* Alternate View: Existing Event List Table (#183) */}
      {!loading && !error && viewMode === "list" && (
        events.length === 0 ? (
          <section className="card">
            <h2>Nenhum evento encontrado</h2>
            <p>Nenhum evento corresponde aos filtros selecionados.</p>
          </section>
        ) : (
          <div className="table-container" tabIndex={0} role="region" aria-label="Lista de eventos do calendário escolar">
            <table className="students-table">
              <thead>
                <tr>
                  <th>Data</th>
                  <th>Evento</th>
                  <th>Tipo</th>
                  <th>Escopo</th>
                  <th>Aulas</th>
                  <th>Situação</th>
                  {isManager && <th className="actions-column">Ação</th>}
                </tr>
              </thead>
              <tbody>
                {events.map((ev) => (
                  <tr key={ev.id}>
                    <td><strong>{formatPtDate(ev.eventDate)}</strong></td>
                    <td>
                      <div><strong>{ev.title}</strong></div>
                      {ev.description && <div className="hint">{ev.description}</div>}
                      {(ev.referenceWeekday || ev.replacesDate) && (
                        <div className="hint">
                          {ev.referenceWeekday ? `Horário de ${WEEKDAY_LABELS[ev.referenceWeekday] || ev.referenceWeekday}` : ""}
                          {ev.referenceWeekday && ev.replacesDate ? " · " : ""}
                          {ev.replacesDate ? `Repõe ${formatPtDate(ev.replacesDate)}` : ""}
                        </div>
                      )}
                    </td>
                    <td><span className="badge">{EVENT_TYPE_LABELS[ev.eventType] || ev.eventType}</span></td>
                    <td>
                      {ev.classroomLabel || "Escola"}
                      {ev.schoolCode ? ` · ${ev.schoolCode}` : ""}
                    </td>
                    <td>{ev.teachingPeriods}</td>
                    <td>
                      <span className={`badge ${ev.active ? "badge-good" : "badge-muted"}`}>
                        {ev.active ? "Ativo" : "Cancelado"}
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
                            Cancelar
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
        )
      )}

      {/* Manager Forms Behind Explicit Action (#183) */}
      {isManager && showManagerTools && (
        <section id="calendar-manager-tools" className="card" style={{ marginTop: 24 }} aria-label="Ferramentas de gestão do calendário">
          <div className="workspace-tabs" role="tablist" aria-label="Modo de agendamento">
            <button
              type="button"
              role="tab"
              aria-selected={composerMode === "batch"}
              className={`workspace-tab${composerMode === "batch" ? " active" : ""}`}
              onClick={() => setComposerMode("batch")}
            >
              Reposição em lote (Sábado letivo)
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={composerMode === "single"}
              className={`workspace-tab${composerMode === "single" ? " active" : ""}`}
              onClick={() => setComposerMode("single")}
            >
              Evento individual (Escola / Turma)
            </button>
          </div>

          {composerMode === "batch" && (
            <div>
              <form onSubmit={handlePreviewBatch}>
                <div className="form-grid">
                  <label>
                    Período letivo *
                    <select
                      aria-label="Período letivo do lote"
                      value={batchPeriodId}
                      onChange={(e) => {
                        setBatchPeriodId(e.target.value);
                        setSelectedClassroomIds([]);
                        setPreview(null);
                      }}
                    >
                      <option value="">Selecione o período…</option>
                      {editablePeriods.map((p) => (
                        <option key={p.id} value={String(p.id)}>
                          {p.name} ({p.code} · {p.startDate} a {p.endDate})
                        </option>
                      ))}
                    </select>
                  </label>
                  <label>
                    Data * (Sábado para Sábado letivo)
                    <input
                      name="batchDate"
                      type="date"
                      value={batchDate}
                      onChange={(e) => { setBatchDate(e.target.value); setPreview(null); }}
                    />
                  </label>
                  <label>
                    Tipo de evento
                    <select
                      aria-label="Tipo de evento do lote"
                      value={batchType}
                      onChange={(e) => { setBatchType(e.target.value); setPreview(null); }}
                    >
                      <option value="MAKE_UP_SATURDAY">Sábado Letivo (Reposição)</option>
                      <option value="INSTRUCTIONAL_DAY">Dia Letivo de Reposição (Semana)</option>
                    </select>
                  </label>
                  <label>
                    Aulas previstas *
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
                    Título do evento *
                    <input
                      name="batchTitle"
                      value={batchTitle}
                      onChange={(e) => { setBatchTitle(e.target.value); setPreview(null); }}
                      placeholder="Ex.: Sábado letivo — Reposição de segunda-feira"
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
                    Turmas afetadas ({selectedClassroomIds.length} selecionadas)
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
                      Selecionar todas ({batchEligibleClassrooms.length})
                    </button>
                    <button
                      type="button"
                      className="button secondary"
                      onClick={() => { setSelectedClassroomIds([]); setPreview(null); }}
                    >
                      Limpar seleção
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
                    {batchBusy ? "Validando…" : "Visualizar turmas afetadas"}
                  </button>
                </div>
              </form>

              {preview && (
                <section className="card" style={{ marginTop: 18, background: "#f8fafc" }} aria-label="Prévia da reposição em lote">
                  <h3>Prévia — {preview.title} ({formatPtDate(preview.eventDate)})</h3>
                  <p className="hint">
                    Período: <strong>{preview.academicPeriodLabel}</strong> · Tipo:{" "}
                    <strong>{EVENT_TYPE_LABELS[preview.eventType] || preview.eventType}</strong> · Aulas:{" "}
                    <strong>{preview.teachingPeriods}</strong> · Cria chamada ou conteúdo automaticamente: <strong>Não</strong>.
                  </p>
                  <p><strong>Turmas elegíveis ({preview.eligibleTargets.length}):</strong></p>
                  {preview.eligibleTargets.length === 0 ? (
                    <p className="hint">Nenhuma turma elegível.</p>
                  ) : (
                    <ul style={{ paddingLeft: 20, marginBottom: 12 }}>
                      {preview.eligibleTargets.map((t) => (
                        <li key={t.classroomId}>{t.classroomLabel} — +{preview.teachingPeriods} aula(s)</li>
                      ))}
                    </ul>
                  )}

                  {preview.conflicts.length > 0 && (
                    <div className="conflict-box" role="alert" style={{ marginBottom: 12 }}>
                      <p style={{ margin: "0 0 6px", fontWeight: 700 }}>
                        Conflitos detectados ({preview.conflicts.length}):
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
                        <span>Ignorar turmas em conflito e criar apenas as elegíveis</span>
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
                      {batchBusy ? "Aplicando…" : `Confirmar e criar (${preview.eligibleTargets.length} eventos)`}
                    </button>
                    <button
                      type="button"
                      className="button secondary"
                      disabled={batchBusy}
                      onClick={() => setPreview(null)}
                    >
                      Cancelar prévia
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
                  Período letivo *
                  <select
                    aria-label="Período do evento individual"
                    value={singlePeriodId}
                    onChange={(e) => setSinglePeriodId(e.target.value)}
                  >
                    <option value="">Selecione o período…</option>
                    {editablePeriods.map((p) => (
                      <option key={p.id} value={String(p.id)}>
                        {p.name} ({p.code})
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Escopo (Turma ou toda a escola)
                  <select
                    aria-label="Turma do evento individual"
                    value={singleClassroomId}
                    onChange={(e) => setSingleClassroomId(e.target.value)}
                  >
                    <option value="">Toda a escola</option>
                    {classrooms.map((c) => (
                      <option key={c.id} value={String(c.id)}>{formatClassroom(c)}</option>
                    ))}
                  </select>
                </label>
                {!singleClassroomId && (
                  <label>
                    Código da escola (em branco = todas)
                    <input
                      value={singleSchoolCode}
                      onChange={(e) => setSingleSchoolCode(e.target.value)}
                      placeholder="Ex.: HORIZONTE"
                    />
                  </label>
                )}
                <label>
                  Data *
                  <input type="date" value={singleDate} onChange={(e) => setSingleDate(e.target.value)} />
                </label>
                <label>
                  Tipo de evento
                  <select
                    aria-label="Tipo de evento individual"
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
                  Aulas previstas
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
                {singleBusy ? "Criando…" : "Criar evento no calendário"}
              </button>
            </form>
          )}
        </section>
      )}
    </section>
  );
}
