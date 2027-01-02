import test from "node:test";
import assert from "node:assert/strict";
import {
  buildCalendarEventA11yLabel,
  partitionFamilyNotifications,
  sortCalendarAgenda,
} from "../src/domain/familyFeedHelpers.js";
import {
  getCalendarEvents,
  getNotifications,
  markNotificationRead,
  setAuthSession,
} from "../src/api/boletimApi.js";

test("partitions announcements vs absence/grade alerts and blocks STAFF_ONLY items", () => {
  const result = partitionFamilyNotifications([
    { id: 1, eventType: "announcement.published", audience: "SCHOOL_ALL", title: "Reunião", read: false },
    { id: 2, eventType: "attendance.absent", audience: "STUDENT_AND_GUARDIAN", title: "Falta", read: false },
    { id: 3, eventType: "grade.published", audience: "STUDENT_AND_GUARDIAN", title: "Nota", read: true },
    { id: 4, eventType: "grade.created", audience: "STAFF_ONLY", title: "Rascunho interno", read: false },
  ]);

  assert.equal(result.announcements.length, 1);
  assert.equal(result.alerts.length, 2);
  assert.equal(result.unreadCount, 2);
});

test("sorts active school calendar events chronologically with screen-reader labels", () => {
  const sorted = sortCalendarAgenda([
    { id: 2, eventDate: "2026-05-01", title: "Dia do Trabalho", eventType: "HOLIDAY", active: true },
    { id: 1, eventDate: "2026-04-21", title: "Tiradentes", eventType: "HOLIDAY", active: true },
    { id: 3, eventDate: "2026-04-10", title: "Cancelado", eventType: "MAKE_UP_SATURDAY", active: false },
  ]);

  assert.equal(sorted.length, 2);
  assert.equal(sorted[0].eventDate, "2026-04-21");
  assert.match(buildCalendarEventA11yLabel(sorted[0]), /2026-04-21 — Tiradentes \(HOLIDAY\)/);
});

test("boletimApi calls notification and calendar endpoints with bearer auth", async () => {
  const calls = [];
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async (url, options) => {
    calls.push({ url, method: options.method, auth: options.headers.Authorization });
    return {
      ok: true,
      status: 200,
      json: async () => [],
    };
  };
  try {
    setAuthSession({ accessToken: "jwt-guardian-1", user: { role: "GUARDIAN" } });
    await getNotifications({ studentId: 10 });
    await markNotificationRead(7);
    await getCalendarEvents({ schoolCode: "EM-01" });

    assert.equal(calls.length, 3);
    assert.match(calls[0].url, /\/notifications\?studentId=10$/);
    assert.equal(calls[1].method, "PATCH");
    assert.match(calls[1].url, /\/notifications\/7\/read$/);
    assert.match(calls[2].url, /\/calendar-events\?schoolCode=EM-01$/);
    assert.equal(calls[0].auth, "Bearer jwt-guardian-1");
  } finally {
    globalThis.fetch = originalFetch;
  }
});
