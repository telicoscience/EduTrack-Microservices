import { request, gradeUrl } from "./client.js";

export const getGrades = (signal) => request(`${gradeUrl}/grades`, { signal });

export const getGradeById = (id, signal) => request(`${gradeUrl}/grades/${id}`, { signal });

export const getGradesFiltered = (filters = {}, signal) => {
  const params = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== "") {
      params.set(key, String(value));
    }
  });
  const query = params.toString() ? `?${params.toString()}` : "";
  return request(`${gradeUrl}/grades${query}`, { signal });
};

export const getGradingPolicies = (signal) =>
  request(`${gradeUrl}/grading-policies?activeOnly=true`, { signal });

export const getStudentReportCard = (studentId, { academicPeriodId, publishedOnly = false } = {}, signal) => {
  const params = new URLSearchParams();
  if (academicPeriodId != null && academicPeriodId !== "") {
    params.set("academicPeriodId", String(academicPeriodId));
  }
  if (publishedOnly) {
    params.set("publishedOnly", "true");
  }
  const query = params.toString() ? `?${params.toString()}` : "";
  return request(`${gradeUrl}/report-cards/student/${studentId}${query}`, { signal });
};

export const getStudentGradeHistory = (studentId, signal) =>
  request(`${gradeUrl}/grades/student/${studentId}/history`, { signal });

export const recordGrade = (data, { idempotencyKey } = {}) =>
  request(`${gradeUrl}/grades`, {
    method: "POST",
    data,
    headers: idempotencyKey ? { "Idempotency-Key": idempotencyKey } : undefined,
  });

export const updateGrade = (id, data) =>
  request(`${gradeUrl}/grades/${id}`, { method: "PUT", data });

export const recordGradesBatch = (items) =>
  request(`${gradeUrl}/grades/batch`, { method: "POST", data: { items } });
