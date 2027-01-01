import http from "k6/http";
import { check, sleep } from "k6";
import { Trend, Rate } from "k6/metrics";

/**
 * EduTrack Controlled Performance & Load Baseline (#95)
 *
 * SAFETY GUARD:
 * Executes ONLY against localhost / 127.0.0.1 unless EDUTRACK_LOAD_AUTHORIZED=yes
 * is explicitly passed for an approved staging environment. Never target production
 * or shared public hosts without explicit written authorization.
 */

const BASE_URL = (__ENV.EDUTRACK_BASE_URL || "http://127.0.0.1:8080/api").replace(/\/+$/, "");
const AUTHORIZED = __ENV.EDUTRACK_LOAD_AUTHORIZED === "yes";

const isLocalHost =
  BASE_URL.startsWith("http://localhost") ||
  BASE_URL.startsWith("http://127.0.0.1");

if (!isLocalHost && !AUTHORIZED) {
  throw new Error(
    `Refusing to run load test against non-local host (${BASE_URL}) without EDUTRACK_LOAD_AUTHORIZED=yes`
  );
}

const authTrend = new Trend("edutrack_auth_ms", true);
const gradeEntryTrend = new Trend("edutrack_grade_entry_ms", true);
const endOfTermBurstTrend = new Trend("edutrack_end_of_term_burst_ms", true);
const attendanceTrend = new Trend("edutrack_attendance_ms", true);
const reportCardTrend = new Trend("edutrack_report_card_ms", true);
const academicReportTrend = new Trend("edutrack_academic_report_ms", true);
const businessErrorRate = new Rate("edutrack_business_errors");

export const options = {
  summaryTrendStats: ["avg", "min", "med", "p(90)", "p(95)", "p(99)", "max"],
  scenarios: {
    concurrent_teacher_auth: {
      executor: "constant-vus",
      exec: "teacherAuthScenario",
      vus: Number(__ENV.AUTH_VUS || 4),
      duration: __ENV.SCENARIO_DURATION || "20s",
    },
    grade_entry: {
      executor: "constant-vus",
      exec: "gradeEntryScenario",
      vus: Number(__ENV.GRADE_VUS || 4),
      duration: __ENV.SCENARIO_DURATION || "20s",
    },
    attendance_registration: {
      executor: "constant-vus",
      exec: "attendanceScenario",
      vus: Number(__ENV.ATTENDANCE_VUS || 3),
      duration: __ENV.SCENARIO_DURATION || "20s",
    },
    report_card_consultation: {
      executor: "constant-vus",
      exec: "reportCardScenario",
      vus: Number(__ENV.REPORT_CARD_VUS || 5),
      duration: __ENV.SCENARIO_DURATION || "20s",
    },
    academic_report_generation: {
      executor: "constant-vus",
      exec: "academicReportScenario",
      vus: Number(__ENV.ACADEMIC_REPORT_VUS || 2),
      duration: __ENV.SCENARIO_DURATION || "20s",
    },
    end_of_term_burst: {
      executor: "ramping-vus",
      exec: "endOfTermBurstScenario",
      startTime: __ENV.BURST_START || "22s",
      startVUs: 2,
      stages: [
        { duration: "5s", target: Number(__ENV.BURST_PEAK_VUS || 12) },
        { duration: "10s", target: Number(__ENV.BURST_PEAK_VUS || 12) },
        { duration: "5s", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.02"],
    edutrack_business_errors: ["rate<0.02"],
    edutrack_report_card_ms: ["p(95)<1500"],
    edutrack_attendance_ms: ["p(95)<1500"],
    edutrack_grade_entry_ms: ["p(95)<2000"],
  },
};

function login(email, password) {
  const res = http.post(
    `${BASE_URL}/auth/login`,
    JSON.stringify({ email, password }),
    { headers: { "Content-Type": "application/json" } }
  );
  if (res.status !== 200) {
    throw new Error(`Login failed for ${email}: HTTP ${res.status} ${res.body}`);
  }
  return res.json();
}

export function setup() {
  const teacherEmail = __ENV.TEACHER_EMAIL || "teacher@edutrack.local";
  const teacherPass = __ENV.TEACHER_PASSWORD || "Teacher123!";
  const studentEmail = __ENV.STUDENT_EMAIL || "student@edutrack.local";
  const studentPass = __ENV.STUDENT_PASSWORD || "Student123!";

  const teacherLogin = login(teacherEmail, teacherPass);
  const teacherToken = teacherLogin.accessToken;
  const teacherHeaders = {
    Authorization: `Bearer ${teacherToken}`,
    "Content-Type": "application/json",
  };

  const assignmentsRes = http.get(`${BASE_URL}/teachers/me/assignments`, { headers: teacherHeaders });
  const assignments = assignmentsRes.json() || [];
  if (assignments.length === 0) {
    throw new Error("No active teaching assignments found. Run python3 scripts/seed-demo-data.py first.");
  }
  const assignment = assignments[0];

  const rosterRes = http.get(
    `${BASE_URL}/classrooms/${assignment.classroomId}/enrollments?academicPeriodId=${assignment.academicPeriodId}&status=ACTIVE`,
    { headers: teacherHeaders }
  );
  const roster = rosterRes.json() || [];

  const actsRes = http.get(
    `${BASE_URL}/activities?classroomId=${assignment.classroomId}&subjectId=${assignment.subjectId}&academicPeriodId=${assignment.academicPeriodId}`,
    { headers: teacherHeaders }
  );
  const activities = actsRes.json() || [];

  const gradesRes = http.get(
    `${BASE_URL}/grades?classroomId=${assignment.classroomId}&subjectId=${assignment.subjectId}&academicPeriodId=${assignment.academicPeriodId}`,
    { headers: teacherHeaders }
  );
  const grades = gradesRes.json() || [];

  const studentLogin = login(studentEmail, studentPass);
  const studentToken = studentLogin.accessToken;
  const meRes = http.get(`${BASE_URL}/students/me`, {
    headers: { Authorization: `Bearer ${studentToken}` },
  });
  const studentProfile = meRes.json();

  return {
    teacherEmail,
    teacherPass,
    teacherToken,
    studentToken,
    studentId: studentProfile.id,
    assignment,
    studentIds: roster.map((e) => e.studentId),
    activityId: activities[0]?.id || null,
    sampleGradeId: grades[0]?.id || null,
  };
}

export function teacherAuthScenario(data) {
  const res = http.post(
    `${BASE_URL}/auth/login`,
    JSON.stringify({ email: data.teacherEmail, password: data.teacherPass }),
    { headers: { "Content-Type": "application/json" }, tags: { scenario_name: "auth" } }
  );
  authTrend.add(res.timings.duration);
  const ok = check(res, { "auth login 200": (r) => r.status === 200 && Boolean(r.json("accessToken")) });
  businessErrorRate.add(!ok);
  sleep(0.3);
}

export function gradeEntryScenario(data) {
  const headers = {
    Authorization: `Bearer ${data.teacherToken}`,
    "Content-Type": "application/json",
  };
  const scope = `classroomId=${data.assignment.classroomId}&subjectId=${data.assignment.subjectId}&academicPeriodId=${data.assignment.academicPeriodId}`;
  const listRes = http.get(`${BASE_URL}/grades?${scope}`, { headers, tags: { scenario_name: "grade_entry_read" } });
  gradeEntryTrend.add(listRes.timings.duration);
  const okRead = check(listRes, { "grades list 200": (r) => r.status === 200 });

  // Idempotent batch read/write exercise against synthetic student/activity
  let okWrite = true;
  if (data.activityId && data.studentIds.length > 0) {
    const existingList = listRes.status === 200 ? listRes.json() : [];
    const targetStudent = data.studentIds[__VU % data.studentIds.length];
    const existing = existingList.find((g) => g.studentId === targetStudent && g.activityId === data.activityId);
    const batchRes = http.post(
      `${BASE_URL}/grades/batch`,
      JSON.stringify({
        items: [
          {
            gradeId: existing ? existing.id : null,
            studentId: targetStudent,
            activityId: data.activityId,
            score: 8.5,
            excused: false,
            status: existing ? existing.status : "DRAFT",
            reason: "k6 isolated synthetic baseline",
            expectedVersion: existing ? existing.version : null,
            idempotencyKey: `k6-baseline-${data.activityId}-${targetStudent}`,
          },
        ],
      }),
      { headers, tags: { scenario_name: "grade_entry_batch" } }
    );
    gradeEntryTrend.add(batchRes.timings.duration);
    okWrite = check(batchRes, { "grades batch 200/207": (r) => r.status === 200 || r.status === 207 });
  }
  businessErrorRate.add(!(okRead && okWrite));
  sleep(0.25);
}

export function attendanceScenario(data) {
  const headers = {
    Authorization: `Bearer ${data.teacherToken}`,
    "Content-Type": "application/json",
  };
  const gridRes = http.get(`${BASE_URL}/attendance/assignments/${data.assignment.id}/grid`, {
    headers,
    tags: { scenario_name: "attendance_grid" },
  });
  attendanceTrend.add(gridRes.timings.duration);

  const dailyDate = "2026-03-10";
  const putRes = http.put(
    `${BASE_URL}/attendance/assignments/${data.assignment.id}/daily`,
    JSON.stringify({
      attendanceDate: dailyDate,
      teachingPeriods: 2,
      entries: (data.studentIds || []).map((sid) => ({
        studentId: sid,
        status: "PRESENT",
      })),
    }),
    { headers, tags: { scenario_name: "attendance_save" } }
  );
  attendanceTrend.add(putRes.timings.duration);

  const dailyRes = http.get(
    `${BASE_URL}/attendance/assignments/${data.assignment.id}/daily?date=${dailyDate}`,
    { headers, tags: { scenario_name: "attendance_daily" } }
  );
  attendanceTrend.add(dailyRes.timings.duration);

  const ok =
    check(gridRes, { "attendance grid 200": (r) => r.status === 200 }) &&
    check(putRes, { "attendance save 200/201": (r) => r.status === 200 || r.status === 201 }) &&
    check(dailyRes, { "attendance daily 200": (r) => r.status === 200 });
  businessErrorRate.add(!ok);
  sleep(0.25);
}

export function reportCardScenario(data) {
  const headers = { Authorization: `Bearer ${data.studentToken}` };
  const res = http.get(
    `${BASE_URL}/report-cards/student/${data.studentId}?publishedOnly=true`,
    { headers, tags: { scenario_name: "report_card" } }
  );
  reportCardTrend.add(res.timings.duration);
  const ok = check(res, { "report card 200": (r) => r.status === 200 && r.json("publishedOnly") === true });
  businessErrorRate.add(!ok);
  sleep(0.2);
}

export function academicReportScenario(data) {
  const headers = { Authorization: `Bearer ${data.teacherToken}` };
  const res = http.get(
    `${BASE_URL}/reports/assignments/${data.assignment.id}/diary`,
    { headers, tags: { scenario_name: "academic_report" } }
  );
  academicReportTrend.add(res.timings.duration);
  const ok = check(res, { "diary report 200": (r) => r.status === 200 });
  businessErrorRate.add(!ok);
  sleep(0.35);
}

export function endOfTermBurstScenario(data) {
  const headers = {
    Authorization: `Bearer ${data.teacherToken}`,
    "Content-Type": "application/json",
  };
  const scope = `classroomId=${data.assignment.classroomId}&subjectId=${data.assignment.subjectId}&academicPeriodId=${data.assignment.academicPeriodId}`;
  const resGrades = http.get(`${BASE_URL}/grades?${scope}`, {
    headers,
    tags: { scenario_name: "burst_grades" },
  });
  const resAnalytics = http.get(`${BASE_URL}/analytics/overview?${scope}`, {
    headers,
    tags: { scenario_name: "burst_analytics" },
  });
  endOfTermBurstTrend.add(resGrades.timings.duration + resAnalytics.timings.duration);
  const ok =
    check(resGrades, { "burst grades 200": (r) => r.status === 200 }) &&
    check(resAnalytics, { "burst analytics 200": (r) => r.status === 200 });
  businessErrorRate.add(!ok);
  sleep(0.15);
}
