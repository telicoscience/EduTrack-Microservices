import { classroomUrl, request } from "./client.js";

function buildQuery(params = {}) {
  const query = new URLSearchParams();
  if (params.academicPeriodId) query.set("academicPeriodId", String(params.academicPeriodId));
  if (params.classroomId) query.set("classroomId", String(params.classroomId));
  if (params.schoolCode) query.set("schoolCode", String(params.schoolCode));
  if (params.fromDate) query.set("fromDate", String(params.fromDate));
  if (params.toDate) query.set("toDate", String(params.toDate));
  if (params.includeInactive) query.set("includeInactive", "true");
  const qs = query.toString();
  return qs ? `?${qs}` : "";
}

export function listCalendarEvents(filters = {}, signal) {
  return request(`${classroomUrl}/calendar-events${buildQuery(filters)}`, { signal });
}

export function createCalendarEvent(payload) {
  return request(`${classroomUrl}/calendar-events`, {
    method: "POST",
    data: payload,
  });
}

export function previewBatchMakeUp(payload) {
  return request(`${classroomUrl}/calendar-events/batch-makeup/preview`, {
    method: "POST",
    data: payload,
  });
}

export function applyBatchMakeUp(payload) {
  return request(`${classroomUrl}/calendar-events/batch-makeup`, {
    method: "POST",
    data: payload,
  });
}

export function cancelCalendarEvent(id) {
  return request(`${classroomUrl}/calendar-events/${id}`, {
    method: "DELETE",
  });
}
