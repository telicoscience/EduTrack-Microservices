import { classroomUrl, request } from "./client.js";

export function getDiaryClosureStatus(assignmentId, signal) {
  return request(`${classroomUrl}/diary-closures/assignments/${assignmentId}`, { signal });
}

export function listMyDiaryReminders(signal) {
  return request(`${classroomUrl}/diary-closures/reminders/me`, { signal });
}

export function submitDiaryClosure(assignmentId, notes = "") {
  return request(`${classroomUrl}/diary-closures/assignments/${assignmentId}/submit`, {
    method: "POST",
    data: { notes: notes || null },
  });
}

export function finalizeDiaryClosure(assignmentId, notes = "") {
  return request(`${classroomUrl}/diary-closures/assignments/${assignmentId}/close`, {
    method: "POST",
    data: { notes: notes || null },
  });
}

export function reopenDiaryClosure(assignmentId, reason) {
  return request(`${classroomUrl}/diary-closures/assignments/${assignmentId}/reopen`, {
    method: "POST",
    data: { notes: reason },
  });
}
