import { gradeUrl, request } from "./client.js";

function buildQuery(params = {}) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== "") {
      query.set(key, String(value));
    }
  });
  const encoded = query.toString();
  return encoded ? `?${encoded}` : "";
}

export const getAnalyticsOverview = (filters = {}, signal) =>
  request(`${gradeUrl}/analytics/overview${buildQuery(filters)}`, { signal });

export const getAnalyticsDataQuality = (filters = {}, signal) =>
  request(`${gradeUrl}/analytics/data-quality${buildQuery(filters)}`, { signal });

export const getStudentProgressTrends = (studentId, filters = {}, signal) =>
  request(`${gradeUrl}/analytics/students/${studentId}/trends${buildQuery(filters)}`, { signal });
