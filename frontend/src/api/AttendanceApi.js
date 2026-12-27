import { classroomUrl, request } from "./client.js";

export function getTermAttendanceGrid(assignmentId, signal) {
  return request(`${classroomUrl}/attendance/assignments/${assignmentId}/grid`, { signal });
}

export function getDailyAttendance(assignmentId, date, signal) {
  return request(
    `${classroomUrl}/attendance/assignments/${assignmentId}/daily?date=${encodeURIComponent(date)}`,
    { signal }
  );
}

export function saveDailyAttendance(assignmentId, payload) {
  return request(`${classroomUrl}/attendance/assignments/${assignmentId}/daily`, {
    method: "PUT",
    data: payload,
  });
}

export function bulkMarkDayAttendance(assignmentId, payload) {
  return request(`${classroomUrl}/attendance/assignments/${assignmentId}/daily/bulk`, {
    method: "POST",
    data: payload,
  });
}

export function getStudentAttendanceSummary(studentId, academicPeriodId, signal) {
  const qs = academicPeriodId ? `?academicPeriodId=${encodeURIComponent(academicPeriodId)}` : "";
  return request(`${classroomUrl}/attendance/students/${studentId}/summary${qs}`, { signal });
}
