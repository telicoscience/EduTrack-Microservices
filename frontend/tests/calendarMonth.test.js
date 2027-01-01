import test from "node:test";
import assert from "node:assert/strict";
import {
  buildMonthGrid,
  classifyCalendarDay,
  formatMakeUpSummary,
  formatPtDate,
  groupEventsByDate,
  isLeapYear,
  shiftMonth,
} from "../src/domain/calendarMonth.js";

test("buildMonthGrid renders a 6-row month (Aug 2026), leap February (Feb 2028), and Dec->Jan rollover without UTC shifts", () => {
  // August 2026 starts on Saturday (col 6) and has 31 days -> 6 weeks!
  const aug2026 = buildMonthGrid(2026, 7);
  assert.equal(aug2026.caption, "Agosto de 2026");
  assert.equal(aug2026.weeks.length, 6);
  assert.equal(aug2026.weeks[0][6].iso, "2026-08-01");
  assert.equal(aug2026.weeks[0][6].inCurrentMonth, true);
  assert.equal(aug2026.weeks[5][1].iso, "2026-08-31");

  // Leap February 2028 has 29 days
  assert.equal(isLeapYear(2028), true);
  assert.equal(isLeapYear(2026), false);
  const feb2028 = buildMonthGrid(2028, 1);
  const febDays = feb2028.weeks.flat().filter((d) => d.inCurrentMonth);
  assert.equal(febDays.length, 29);
  assert.equal(febDays[28].iso, "2028-02-29");

  // Dec 2026 -> Jan 2027 rollover and Jan 2027 -> Dec 2026 back
  assert.deepEqual(shiftMonth(2026, 11, 1), { year: 2027, monthIndex: 0 });
  assert.deepEqual(shiftMonth(2027, 0, -1), { year: 2026, monthIndex: 11 });
  assert.equal(formatPtDate("2026-11-03"), "03/11/2026");
});

test("classifyCalendarDay distinguishes no-data, holidays, recess, make-up Saturdays, and cancelled events", () => {
  assert.equal(classifyCalendarDay("2026-08-10", []).kind, "NO_DATA");

  const holiday = classifyCalendarDay("2026-09-07", [
    { id: 1, eventDate: "2026-09-07", eventType: "HOLIDAY", title: "Independência", active: true },
  ]);
  assert.equal(holiday.kind, "HOLIDAY");
  assert.equal(holiday.symbol, "★");

  const recess = classifyCalendarDay("2026-07-15", [
    { id: 2, eventDate: "2026-07-15", eventType: "RECESS", title: "Recesso", active: true },
  ]);
  assert.equal(recess.kind, "RECESS");
  assert.equal(recess.symbol, "◇");

  const makeup = {
    id: 3,
    eventDate: "2026-08-15",
    eventType: "MAKE_UP_SATURDAY",
    title: "Sábado Letivo",
    referenceWeekday: "MONDAY",
    replacesDate: "2026-08-10",
    teachingPeriods: 4,
    active: true,
  };
  assert.equal(formatMakeUpSummary(makeup), "Sábado letivo · horário de segunda-feira");
  const makeupDay = classifyCalendarDay("2026-08-15", [makeup]);
  assert.equal(makeupDay.kind, "MAKE_UP");
  assert.equal(makeupDay.symbol, "↻");

  const cancelled = classifyCalendarDay("2026-08-22", [{ ...makeup, id: 4, active: false }]);
  assert.equal(cancelled.kind, "CANCELLED");
  assert.equal(cancelled.symbol, "✕");

  const grouped = groupEventsByDate([makeup, { ...makeup, id: 5 }]);
  assert.equal(grouped.get("2026-08-15").length, 2);
});
