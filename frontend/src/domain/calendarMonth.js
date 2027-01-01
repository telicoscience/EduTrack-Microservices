/**
 * Pure UTC-safe local-calendar utilities for the School Calendar Month Table (#183).
 *
 * Uses explicit integer (year, monthIndex 0..11, day 1..31) arithmetic instead of
 * `new Date("YYYY-MM-DD")` so timezones west/east of UTC never shift a calendar date.
 */

export const WEEKDAY_HEADERS = [
  { short: "Dom", full: "Domingo" },
  { short: "Seg", full: "Segunda-feira" },
  { short: "Ter", full: "Terça-feira" },
  { short: "Qua", full: "Quarta-feira" },
  { short: "Qui", full: "Quinta-feira" },
  { short: "Sex", full: "Sexta-feira" },
  { short: "Sáb", full: "Sábado" },
];

export const MONTH_NAMES_PT = [
  "Janeiro",
  "Fevereiro",
  "Março",
  "Abril",
  "Maio",
  "Junho",
  "Julho",
  "Agosto",
  "Setembro",
  "Outubro",
  "Novembro",
  "Dezembro",
];

export const WEEKDAY_LOWER_PT = {
  MONDAY: "segunda-feira",
  TUESDAY: "terça-feira",
  WEDNESDAY: "quarta-feira",
  THURSDAY: "quinta-feira",
  FRIDAY: "sexta-feira",
  SATURDAY: "sábado",
};

export function pad2(n) {
  return String(n).padStart(2, "0");
}

export function formatIsoDate(year, monthIndex, day) {
  return `${year}-${pad2(monthIndex + 1)}-${pad2(day)}`;
}

export function parseIsoDate(iso) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(iso || "").trim());
  if (!match) return null;
  const year = Number(match[1]);
  const monthIndex = Number(match[2]) - 1;
  const day = Number(match[3]);
  if (monthIndex < 0 || monthIndex > 11 || day < 1 || day > 31) return null;
  return { year, monthIndex, day };
}

export function formatPtDate(iso) {
  const p = parseIsoDate(iso);
  if (!p) return String(iso || "—");
  return `${pad2(p.day)}/${pad2(p.monthIndex + 1)}/${p.year}`;
}

export function getTodayLocalIso(now = new Date()) {
  return formatIsoDate(now.getFullYear(), now.getMonth(), now.getDate());
}

export function isLeapYear(year) {
  return (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
}

export function daysInMonth(year, monthIndex) {
  return [31, isLeapYear(year) ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][monthIndex];
}

/**
 * Computes day-of-week (0 = Sunday .. 6 = Saturday) purely via local noon Date (immune to UTC/DST shifts).
 */
export function dayOfWeekLocal(year, monthIndex, day) {
  return new Date(year, monthIndex, day, 12, 0, 0).getDay();
}

export function shiftMonth(year, monthIndex, deltaMonths) {
  const total = year * 12 + monthIndex + deltaMonths;
  const nextYear = Math.floor(total / 12);
  const nextMonthIndex = ((total % 12) + 12) % 12;
  return { year: nextYear, monthIndex: nextMonthIndex };
}

export function buildMonthGrid(year, monthIndex) {
  const firstDow = dayOfWeekLocal(year, monthIndex, 1);
  const totalDays = daysInMonth(year, monthIndex);
  const prev = shiftMonth(year, monthIndex, -1);
  const prevDays = daysInMonth(prev.year, prev.monthIndex);
  const next = shiftMonth(year, monthIndex, 1);

  const totalCells = Math.ceil((firstDow + totalDays) / 7) * 7;
  const weeks = [];
  let currentWeek = [];

  for (let i = 0; i < totalCells; i++) {
    let cell;
    if (i < firstDow) {
      const day = prevDays - firstDow + i + 1;
      cell = {
        iso: formatIsoDate(prev.year, prev.monthIndex, day),
        year: prev.year,
        monthIndex: prev.monthIndex,
        day,
        inCurrentMonth: false,
      };
    } else if (i < firstDow + totalDays) {
      const day = i - firstDow + 1;
      cell = {
        iso: formatIsoDate(year, monthIndex, day),
        year,
        monthIndex,
        day,
        inCurrentMonth: true,
      };
    } else {
      const day = i - (firstDow + totalDays) + 1;
      cell = {
        iso: formatIsoDate(next.year, next.monthIndex, day),
        year: next.year,
        monthIndex: next.monthIndex,
        day,
        inCurrentMonth: false,
      };
    }
    currentWeek.push(cell);
    if (currentWeek.length === 7) {
      weeks.push(currentWeek);
      currentWeek = [];
    }
  }

  return {
    year,
    monthIndex,
    caption: `${MONTH_NAMES_PT[monthIndex]} de ${year}`,
    weeks,
  };
}

export function groupEventsByDate(events = []) {
  const map = new Map();
  for (const ev of events || []) {
    if (!ev?.eventDate) continue;
    const key = String(ev.eventDate).slice(0, 10);
    if (!map.has(key)) map.set(key, []);
    map.get(key).push(ev);
  }
  return map;
}

export function formatMakeUpSummary(ev) {
  if (!ev) return "";
  const isSaturday = ev.eventType === "MAKE_UP_SATURDAY";
  const baseLabel = isSaturday ? "Sábado letivo" : ev.title || "Dia letivo de reposição";
  const weekday = ev.referenceWeekday ? WEEKDAY_LOWER_PT[ev.referenceWeekday] || ev.referenceWeekday : null;
  if (weekday) {
    return `${baseLabel} · horário de ${weekday}`;
  }
  return baseLabel;
}

/**
 * Classifies a day cell using words + symbols so status never relies on color alone (#183).
 * Clearly separates confirmed non-school days (Feriado/Recesso) from dates with no data.
 */
export function classifyCalendarDay(isoDate, dayEvents = []) {
  const list = dayEvents || [];
  if (list.length === 0) {
    return {
      kind: "NO_DATA",
      symbol: "",
      shortTag: "",
      label: "Sem eventos cadastrados",
      activeCount: 0,
      cancelledCount: 0,
    };
  }

  const active = list.filter((e) => e.active !== false);
  const cancelled = list.filter((e) => e.active === false);

  if (active.length === 0 && cancelled.length > 0) {
    return {
      kind: "CANCELLED",
      symbol: "✕",
      shortTag: "Cancelado",
      label: "Evento cancelado",
      activeCount: 0,
      cancelledCount: cancelled.length,
    };
  }

  const hasMakeUp = active.some(
    (e) => e.eventType === "MAKE_UP_SATURDAY" || (e.eventType === "INSTRUCTIONAL_DAY" && (e.referenceWeekday || e.replacesDate))
  );
  if (hasMakeUp) {
    const first = active.find(
      (e) => e.eventType === "MAKE_UP_SATURDAY" || (e.eventType === "INSTRUCTIONAL_DAY" && (e.referenceWeekday || e.replacesDate))
    );
    return {
      kind: "MAKE_UP",
      symbol: "↻",
      shortTag: first?.eventType === "MAKE_UP_SATURDAY" ? "Sáb. letivo" : "Reposição",
      label: formatMakeUpSummary(first),
      activeCount: active.length,
      cancelledCount: cancelled.length,
    };
  }

  if (active.some((e) => e.eventType === "HOLIDAY")) {
    return {
      kind: "HOLIDAY",
      symbol: "★",
      shortTag: "Feriado",
      label: "Feriado (dia não letivo confirmado)",
      activeCount: active.length,
      cancelledCount: cancelled.length,
    };
  }

  if (active.some((e) => e.eventType === "RECESS")) {
    return {
      kind: "RECESS",
      symbol: "◇",
      shortTag: "Recesso",
      label: "Recesso escolar (dia não letivo confirmado)",
      activeCount: active.length,
      cancelledCount: cancelled.length,
    };
  }

  return {
    kind: "SCHOOL_DAY",
    symbol: "●",
    shortTag: active[0]?.eventType === "EXAM_WINDOW" ? "Provas" : active[0]?.eventType === "PEDAGOGICAL_MEETING" ? "Reunião" : "Letivo",
    label: active[0]?.title || "Dia letivo",
    activeCount: active.length,
    cancelledCount: cancelled.length,
  };
}
