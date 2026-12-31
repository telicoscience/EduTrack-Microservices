import test from "node:test";
import assert from "node:assert/strict";
import { createTeacher, getTeachers, getActiveTeachers, enroll, getRoster, withdraw } from "../src/api/AcademicApi.js";
import { createStudent, deleteStudent, getStudentById, searchStudentsByName } from "../src/api/StudentsApi.js";
import { updateClassroom, deleteClassroom } from "../src/api/ClassroomsApi.js";
import { getActivities, updateActivity, updateActivityStatus, cancelActivity } from "../src/api/ActivitiesApi.js";
import { getStudentReportCard, recordGrade, recordGradesBatch } from "../src/api/GradesApi.js";
import { login, logout, refreshSession } from "../src/api/AuthApi.js";
import { applyBatchMakeUp, cancelCalendarEvent, listCalendarEvents, previewBatchMakeUp } from "../src/api/CalendarApi.js";
import { bulkMarkDayAttendance, getStudentAttendanceSummary, getTermAttendanceGrid, saveDailyAttendance } from "../src/api/AttendanceApi.js";
import { applyCopyLessonJournal, cancelLessonJournal, createLessonJournal, listLessonJournals, previewCopyLessonJournal, updateLessonJournal } from "../src/api/LessonJournalApi.js";
import { applyTeachingPlan, archiveTeachingPlan, createTeachingPlan, listTeachingPlans, previewApplyTeachingPlan, searchBnccSkills } from "../src/api/TeachingPlanApi.js";
import { finalizeDiaryClosure, getDiaryClosureStatus, listMyDiaryReminders, reopenDiaryClosure, submitDiaryClosure } from "../src/api/DiaryClosureApi.js";
import { downloadDiaryReport, getDiaryReportPreview, getSupervisionOverview } from "../src/api/ReportsApi.js";
import { clearAuthSession, getAuthToken, getRefreshToken, isSharedDeviceMode, resolveServiceUrls } from "../src/api/client.js";

test("search encodes accents and query delimiters", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json([]));
  assert.deepEqual(await searchStudentsByName("João & Ana+"), []);
  assert.equal(fetch.mock.calls[0].arguments[0], "http://localhost:8081/students/search?name=Jo%C3%A3o%20%26%20Ana%2B");
});

test("classroom updates send numeric fields as JSON to port 8082", async t => {
  const data = { name: "B", capacity: 28, schoolYear: 2026 };
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json(data));
  assert.deepEqual(await updateClassroom(4, data), data);
  const [url, options] = fetch.mock.calls[0].arguments;
  assert.equal(url, "http://localhost:8082/classrooms/4");
  assert.equal(options.method, "PUT");
  assert.equal(options.headers["Content-Type"], "application/json");
  assert.deepEqual(JSON.parse(options.body), data);
});

test("both empty 200 and 204 delete responses succeed", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async url =>
    new Response(null, { status: url.includes("/students") ? 200 : 204 }));
  await deleteStudent(1);
  await deleteClassroom(2);
  assert.deepEqual(fetch.mock.calls.map(call => call.arguments[1].method), ["DELETE", "DELETE"]);
});

test("validation messages identify the field", async t => {
  t.mock.method(globalThis, "fetch", async () =>
    Response.json({ fields: { name: "must not be blank" } }, { status: 400 }));
  await assert.rejects(createStudent({ name: " " }), /name must not be blank/);
});

test("a missing student is distinct from an unavailable server", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () =>
    Response.json({ message: "Student not found with id: 3" }, { status: 404 }));
  await assert.rejects(getStudentById(3), /Student not found/);
  fetch.mock.mockImplementation(async () => new Response("Bad Gateway", { status: 502 }));
  await assert.rejects(getStudentById(3), /HTTP 502/);
  fetch.mock.mockImplementation(async () => { throw new TypeError("Network error"); });
  await assert.rejects(getStudentById(3), /Não foi possível alcançar/);
});

test("grade recording preserves zero distinctly from null and handles 409/503", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({ id: 1, score: 0 }));
  await recordGrade({ studentId: 1, activityId: 2, score: 0, status: "DRAFT" });
  const [url, options] = fetch.mock.calls[0].arguments;
  assert.equal(url, "http://localhost:8084/grades");
  assert.equal(JSON.parse(options.body).score, 0);

  fetch.mock.mockImplementation(async () => Response.json({ message: "Stale grade version" }, { status: 409 }));
  await assert.rejects(recordGrade({ studentId: 1, activityId: 2, score: null }), /Stale grade version/);

  fetch.mock.mockImplementation(async () => Response.json({ message: "activity-service down" }, { status: 503 }));
  await assert.rejects(getActivities(), /activity-service down/);
});

test("report card request encodes optional period and publishedOnly filters", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({ studentId: 5, subjects: [] }));
  await getStudentReportCard(5, { academicPeriodId: 2026, publishedOnly: true });
  assert.equal(
    fetch.mock.calls[0].arguments[0],
    "http://localhost:8084/report-cards/student/5?academicPeriodId=2026&publishedOnly=true"
  );
});

test("login attaches Bearer token on subsequent API calls and handles 401/403", async t => {
  clearAuthSession();
  const fetch = t.mock.method(globalThis, "fetch", async url => {
    if (url.endsWith("/auth/login")) {
      return Response.json({
        accessToken: "jwt-demo-token",
        tokenType: "Bearer",
        user: { id: 1, email: "manager@edutrack.local", fullName: "Marina", role: "MANAGER" },
      });
    }
    return Response.json([]);
  });

  await login("manager@edutrack.local", "Manager123!");
  await getActivities();
  assert.equal(fetch.mock.calls[1].arguments[1].headers.Authorization, "Bearer jwt-demo-token");

  fetch.mock.mockImplementation(async () => Response.json({ message: "Authentication required" }, { status: 401 }));
  await assert.rejects(getActivities(), /Authentication required/);

  fetch.mock.mockImplementation(async () => Response.json({ message: "Forbidden for role" }, { status: 403 }));
  await assert.rejects(getActivities(), /Forbidden for role/);

  logout();
  fetch.mock.mockImplementation(async () => Response.json([]));
  await getActivities();
  assert.equal(fetch.mock.calls[4].arguments[1].headers, undefined);
});


test("resolveServiceUrls supports unified API Gateway URL and direct-port fallback", () => {
  const direct = resolveServiceUrls({});
  assert.equal(direct.gatewayUrl, "http://localhost:8080");
  assert.equal(direct.studentUrl, "http://localhost:8081");
  assert.equal(direct.notificationUrl, "http://localhost:8086");

  const viaGateway = resolveServiceUrls({ VITE_API_GATEWAY_URL: "https://edutrack.example/api/" });
  assert.equal(viaGateway.gatewayUrl, "https://edutrack.example");
  assert.equal(viaGateway.identityUrl, "https://edutrack.example/api");
  assert.equal(viaGateway.studentUrl, "https://edutrack.example/api");
  assert.equal(viaGateway.gradeUrl, "https://edutrack.example/api");
  assert.equal(viaGateway.notificationUrl, "https://edutrack.example/api");
});


test("analytics API encodes overview, data-quality and student trends filters", async t => {
  const { getAnalyticsOverview, getAnalyticsDataQuality, getStudentProgressTrends } = await import("../src/api/AnalyticsApi.js");
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({ ok: true }));

  await getAnalyticsOverview({ classroomId: 2, publishedOnly: true });
  await getAnalyticsDataQuality({ academicPeriodId: 1 });
  await getStudentProgressTrends(10, { subjectId: 3, publishedOnly: true });

  assert.equal(fetch.mock.calls[0].arguments[0], "http://localhost:8084/analytics/overview?classroomId=2&publishedOnly=true");
  assert.equal(fetch.mock.calls[1].arguments[0], "http://localhost:8084/analytics/data-quality?academicPeriodId=1");
  assert.equal(fetch.mock.calls[2].arguments[0], "http://localhost:8084/analytics/students/10/trends?subjectId=3&publishedOnly=true");
});

test("roster and enrollment target the selected academic period", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json([]));
  await getRoster(4, "7");
  await enroll(4, "15", "7");
  assert.match(fetch.mock.calls[0].arguments[0], /\/classrooms\/4\/enrollments\?academicPeriodId=7&status=ACTIVE$/);
  const [url, options] = fetch.mock.calls[1].arguments;
  assert.match(url, /\/enrollments$/);
  assert.equal(options.method, "POST");
  assert.deepEqual(JSON.parse(options.body), { classroomId: 4, studentId: 15, academicPeriodId: 7 });
});

test("withdrawal preserves history by cancelling an enrollment", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({}));
  await withdraw(19);
  const [url, options] = fetch.mock.calls[0].arguments;
  assert.match(url, /\/enrollments\/19\/status$/);
  assert.equal(options.method, "PATCH");
  assert.deepEqual(JSON.parse(options.body), { status: "CANCELLED" });
});

test("teacher registration submits only academic fields and reads the directory", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json([]));
  await createTeacher({ name: " Alex ", employeeCode: " T1 ", email: " teacher@example.org ",
    specialization: " ", identityUserId: "ignored", active: false });
  const [url, options] = fetch.mock.calls[0].arguments;
  assert.equal(url, "http://localhost:8082/teachers");
  assert.equal(options.method, "POST");
  assert.deepEqual(JSON.parse(options.body), {
    name: "Alex", employeeCode: "T1", email: "teacher@example.org", specialization: null,
  });
  await getTeachers();
  assert.equal(fetch.mock.calls[1].arguments[0], url);
});

test("teacher choices exclude inactive records and order namesakes by code", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json([
    { name: "Lee", employeeCode: "B", active: true },
    { name: "Lee", employeeCode: "A", active: true },
    { name: "Lee", employeeCode: "C", active: false },
  ]));
  assert.deepEqual((await getActiveTeachers()).map(item => item.employeeCode), ["A", "B"]);
  assert.match(fetch.mock.calls[0].arguments[0], /teachers\?activeOnly=true$/);
});

test("calendar API encodes filters, previews/applies batch make-ups, and soft-cancels events", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({}));
  await listCalendarEvents({ academicPeriodId: 3, classroomId: 11, includeInactive: true });
  assert.equal(
    fetch.mock.calls[0].arguments[0],
    "http://localhost:8082/calendar-events?academicPeriodId=3&classroomId=11&includeInactive=true"
  );

  const payload = { academicPeriodId: 3, eventDate: "2026-04-18", title: "Saturday", teachingPeriods: 4, classroomIds: [11, 12] };
  await previewBatchMakeUp(payload);
  assert.equal(fetch.mock.calls[1].arguments[0], "http://localhost:8082/calendar-events/batch-makeup/preview");
  assert.equal(fetch.mock.calls[1].arguments[1].method, "POST");

  await applyBatchMakeUp(payload);
  assert.equal(fetch.mock.calls[2].arguments[0], "http://localhost:8082/calendar-events/batch-makeup");
  assert.equal(fetch.mock.calls[2].arguments[1].method, "POST");

  await cancelCalendarEvent(42);
  assert.equal(fetch.mock.calls[3].arguments[0], "http://localhost:8082/calendar-events/42");
  assert.equal(fetch.mock.calls[3].arguments[1].method, "DELETE");
});

test("attendance API targets daily roll call, single-day bulk mark, term grid and student summary", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({}));
  await getTermAttendanceGrid(101);
  assert.equal(fetch.mock.calls[0].arguments[0], "http://localhost:8082/attendance/assignments/101/grid");

  await saveDailyAttendance(101, { attendanceDate: "2026-04-10", teachingPeriods: 2, entries: [{ studentId: 501, status: "PRESENT" }] });
  assert.equal(fetch.mock.calls[1].arguments[0], "http://localhost:8082/attendance/assignments/101/daily");
  assert.equal(fetch.mock.calls[1].arguments[1].method, "PUT");

  await bulkMarkDayAttendance(101, { attendanceDate: "2026-04-10", teachingPeriods: 2, defaultStatus: "PRESENT" });
  assert.equal(fetch.mock.calls[2].arguments[0], "http://localhost:8082/attendance/assignments/101/daily/bulk");
  assert.equal(fetch.mock.calls[2].arguments[1].method, "POST");

  await getStudentAttendanceSummary(501, 31);
  assert.equal(fetch.mock.calls[3].arguments[0], "http://localhost:8082/attendance/students/501/summary?academicPeriodId=31");
});

test("lesson journal and assessment lifecycle APIs target CRUD, copy preview/apply and status transitions", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({}));
  await listLessonJournals(101, { includeCancelled: true });
  assert.equal(fetch.mock.calls[0].arguments[0], "http://localhost:8082/lesson-journals/assignments/101?includeCancelled=true");

  await createLessonJournal(101, { lessonDate: "2026-04-10", teachingPeriods: 2, topic: "Equations", contentSummary: "Intro" });
  assert.equal(fetch.mock.calls[1].arguments[0], "http://localhost:8082/lesson-journals/assignments/101");
  assert.equal(fetch.mock.calls[1].arguments[1].method, "POST");

  await updateLessonJournal(50, { lessonDate: "2026-04-10", teachingPeriods: 2, topic: "Equations v2", contentSummary: "Updated" });
  assert.equal(fetch.mock.calls[2].arguments[0], "http://localhost:8082/lesson-journals/50");
  assert.equal(fetch.mock.calls[2].arguments[1].method, "PUT");

  await previewCopyLessonJournal(50, { targets: [{ teachingAssignmentId: 102, lessonDate: "2026-04-13" }] });
  assert.equal(fetch.mock.calls[3].arguments[0], "http://localhost:8082/lesson-journals/50/copy/preview");

  await applyCopyLessonJournal(50, { targets: [{ teachingAssignmentId: 102, lessonDate: "2026-04-13" }] });
  assert.equal(fetch.mock.calls[4].arguments[0], "http://localhost:8082/lesson-journals/50/copy");

  await cancelLessonJournal(50);
  assert.equal(fetch.mock.calls[5].arguments[0], "http://localhost:8082/lesson-journals/50");
  assert.equal(fetch.mock.calls[5].arguments[1].method, "DELETE");

  await updateActivity(701, { title: "Midterm" });
  assert.equal(fetch.mock.calls[6].arguments[0], "http://localhost:8083/activities/701");
  assert.equal(fetch.mock.calls[6].arguments[1].method, "PUT");

  await updateActivityStatus(701, "PUBLISHED");
  assert.equal(fetch.mock.calls[7].arguments[0], "http://localhost:8083/activities/701/status");
  assert.equal(fetch.mock.calls[7].arguments[1].method, "PATCH");

  await cancelActivity(701);
  assert.equal(fetch.mock.calls[8].arguments[0], "http://localhost:8083/activities/701");
  assert.equal(fetch.mock.calls[8].arguments[1].method, "DELETE");
});

test("teaching plan and BNCC APIs support search, CRUD and draft-only plan application", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json([]));
  await searchBnccSkills({ query: "EF08MA07" });
  assert.equal(fetch.mock.calls[0].arguments[0], "http://localhost:8082/bncc-skills?query=EF08MA07");

  await listTeachingPlans({ subjectId: 21 });
  assert.equal(fetch.mock.calls[1].arguments[0], "http://localhost:8082/teaching-plans?subjectId=21");

  await createTeachingPlan({ subjectId: 21, title: "Plan", gradeLevel: "8th Grade", contentOutline: "Outline" });
  assert.equal(fetch.mock.calls[2].arguments[0], "http://localhost:8082/teaching-plans");
  assert.equal(fetch.mock.calls[2].arguments[1].method, "POST");

  await previewApplyTeachingPlan(5, { targets: [{ teachingAssignmentId: 101, lessonDate: "2026-04-15" }] });
  assert.equal(fetch.mock.calls[3].arguments[0], "http://localhost:8082/teaching-plans/5/apply/preview");

  await applyTeachingPlan(5, { targets: [{ teachingAssignmentId: 101, lessonDate: "2026-04-15" }] });
  assert.equal(fetch.mock.calls[4].arguments[0], "http://localhost:8082/teaching-plans/5/apply");

  await archiveTeachingPlan(5);
  assert.equal(fetch.mock.calls[5].arguments[0], "http://localhost:8082/teaching-plans/5");
  assert.equal(fetch.mock.calls[5].arguments[1].method, "DELETE");
});

test("diary closure APIs target readiness status, reminders, submit, close and reopen", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json({}));
  await getDiaryClosureStatus(101);
  assert.equal(fetch.mock.calls[0].arguments[0], "http://localhost:8082/diary-closures/assignments/101");

  await listMyDiaryReminders();
  assert.equal(fetch.mock.calls[1].arguments[0], "http://localhost:8082/diary-closures/reminders/me");

  await submitDiaryClosure(101, "Ready");
  assert.equal(fetch.mock.calls[2].arguments[0], "http://localhost:8082/diary-closures/assignments/101/submit");

  await finalizeDiaryClosure(101, "Approved");
  assert.equal(fetch.mock.calls[3].arguments[0], "http://localhost:8082/diary-closures/assignments/101/close");

  await reopenDiaryClosure(101, "Medical certificate");
  assert.equal(fetch.mock.calls[4].arguments[0], "http://localhost:8082/diary-closures/assignments/101/reopen");
});

test("reports API fetches diary report preview and CSV/HTML exports", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async url =>
    url.includes("/export") ? new Response("Section,Field1\n", { status: 200 }) : Response.json({}));
  await getDiaryReportPreview(101, { includeDraftJournals: true });
  assert.equal(
    fetch.mock.calls[0].arguments[0],
    "http://localhost:8082/reports/assignments/101/diary?includeDraftJournals=true"
  );

  const exported = await downloadDiaryReport(101, "csv");
  assert.equal(
    fetch.mock.calls[1].arguments[0],
    "http://localhost:8082/reports/assignments/101/diary/export?format=csv"
  );
  assert.equal(exported.filename, "edutrack-diary-report-101.csv");

  await getSupervisionOverview({ academicPeriodId: 5, schoolCode: "HORIZONTE" });
  assert.equal(
    fetch.mock.calls[2].arguments[0],
    "http://localhost:8082/reports/supervision/overview?academicPeriodId=5&schoolCode=HORIZONTE"
  );
});

test("recordGrade sends Idempotency-Key header, recordGradesBatch posts to /grades/batch, and sharedDevice keeps session in memory", async t => {
  clearAuthSession();
  const fetch = t.mock.method(globalThis, "fetch", async (url) => {
    if (url.endsWith("/auth/login")) {
      return Response.json({
        accessToken: "shared-jwt",
        tokenType: "Bearer",
        user: { id: 7, email: "teacher@edutrack.local", fullName: "Prof. Ana", role: "TEACHER" },
      });
    }
    return Response.json({ savedCount: 1, failedCount: 0, saved: [], failed: [] });
  });

  await login("teacher@edutrack.local", "Teacher123!", { sharedDevice: true });
  assert.equal(isSharedDeviceMode(), true);

  await recordGrade({ studentId: 1, activityId: 10, score: null, excused: true }, { idempotencyKey: "idem-1-10" });
  assert.equal(fetch.mock.calls[1].arguments[1].headers["Idempotency-Key"], "idem-1-10");
  assert.equal(fetch.mock.calls[1].arguments[1].headers.Authorization, "Bearer shared-jwt");

  await recordGradesBatch([{ studentId: 1, activityId: 10, score: 8.5 }]);
  assert.equal(fetch.mock.calls[2].arguments[0], "http://localhost:8084/grades/batch");
  assert.equal(fetch.mock.calls[2].arguments[1].method, "POST");

  logout();
  assert.equal(isSharedDeviceMode(), false);
});

test("refreshSession rotates tokens and shared-device logout leaves zero tokens or drafts in storage", async t => {
  const store = new Map();
  const fakeStorage = {
    get length() { return store.size; },
    key: (i) => Array.from(store.keys())[i] ?? null,
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => { store.set(k, String(v)); },
    removeItem: (k) => { store.delete(k); },
  };
  const previousStorage = globalThis.localStorage;
  globalThis.localStorage = fakeStorage;
  store.set("edutrack_grade_draft:7:1:1", '{"score":"9.0"}');

  try {
    clearAuthSession();
    const fetchMock = t.mock.method(globalThis, "fetch", async (url) => {
      if (url.endsWith("/auth/login")) {
        return Response.json({
          accessToken: "access-1",
          refreshToken: "refresh-1",
          tokenType: "Bearer",
          user: { id: 7, email: "teacher@edutrack.local", fullName: "Prof. Ana", role: "TEACHER" },
        });
      }
      if (url.endsWith("/auth/refresh")) {
        return Response.json({
          accessToken: "access-2",
          refreshToken: "refresh-2",
          tokenType: "Bearer",
          user: { id: 7, email: "teacher@edutrack.local", fullName: "Prof. Ana", role: "TEACHER" },
        });
      }
      return new Response(null, { status: 204 });
    });

    await login("teacher@edutrack.local", "Teacher123!", { sharedDevice: true });
    assert.equal(store.size, 0);
    assert.equal(getAuthToken(), "access-1");
    assert.equal(getRefreshToken(), "refresh-1");

    await refreshSession();
    assert.equal(getAuthToken(), "access-2");
    assert.equal(getRefreshToken(), "refresh-2");
    assert.equal(store.size, 0);

    logout();
    assert.equal(getAuthToken(), null);
    assert.equal(getRefreshToken(), null);
    assert.equal(store.size, 0);
    assert.equal(fetchMock.mock.calls.at(-1).arguments[0], "http://localhost:8085/auth/logout");
  } finally {
    globalThis.localStorage = previousStorage;
  }
});
