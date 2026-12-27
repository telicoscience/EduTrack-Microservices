import { classroomUrl, request } from "./client.js";

export function listLessonJournals(assignmentId, { includeCancelled = false } = {}, signal) {
  const qs = includeCancelled ? "?includeCancelled=true" : "";
  return request(`${classroomUrl}/lesson-journals/assignments/${assignmentId}${qs}`, { signal });
}

export function createLessonJournal(assignmentId, payload) {
  return request(`${classroomUrl}/lesson-journals/assignments/${assignmentId}`, {
    method: "POST",
    data: payload,
  });
}

export function updateLessonJournal(id, payload) {
  return request(`${classroomUrl}/lesson-journals/${id}`, {
    method: "PUT",
    data: payload,
  });
}

export function cancelLessonJournal(id) {
  return request(`${classroomUrl}/lesson-journals/${id}`, {
    method: "DELETE",
  });
}

export function previewCopyLessonJournal(sourceId, payload) {
  return request(`${classroomUrl}/lesson-journals/${sourceId}/copy/preview`, {
    method: "POST",
    data: payload,
  });
}

export function applyCopyLessonJournal(sourceId, payload) {
  return request(`${classroomUrl}/lesson-journals/${sourceId}/copy`, {
    method: "POST",
    data: payload,
  });
}
