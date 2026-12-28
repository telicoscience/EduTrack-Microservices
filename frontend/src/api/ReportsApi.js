import { classroomUrl, getAuthToken, request } from "./client.js";

export function getSupervisionOverview({ academicPeriodId, schoolCode } = {}, signal) {
  const params = new URLSearchParams();
  if (academicPeriodId != null && academicPeriodId !== "") {
    params.set("academicPeriodId", String(academicPeriodId));
  }
  if (schoolCode != null && schoolCode !== "") {
    params.set("schoolCode", String(schoolCode));
  }
  const qs = params.toString() ? `?${params.toString()}` : "";
  return request(`${classroomUrl}/reports/supervision/overview${qs}`, { signal });
}

export function getDiaryReportPreview(assignmentId, { includeDraftJournals = false } = {}, signal) {
  const qs = includeDraftJournals ? "?includeDraftJournals=true" : "";
  return request(`${classroomUrl}/reports/assignments/${assignmentId}/diary${qs}`, { signal });
}

export async function downloadDiaryReport(assignmentId, format = "csv", { includeDraftJournals = false } = {}) {
  const params = new URLSearchParams({ format });
  if (includeDraftJournals) params.set("includeDraftJournals", "true");
  const token = getAuthToken();
  const response = await fetch(
    `${classroomUrl}/reports/assignments/${assignmentId}/diary/export?${params.toString()}`,
    {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    }
  );
  if (!response.ok) {
    throw new Error(`Export failed (HTTP ${response.status}).`);
  }
  const blob = await response.blob();
  const filename = `edutrack-diary-report-${assignmentId}.${format}`;
  return { blob, filename };
}
