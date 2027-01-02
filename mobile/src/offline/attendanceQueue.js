// Offline daily attendance outbox queue (ADR 0009 — Sprint 32 #111).
// Strictly preserves UNRECORDED initial state and deterministic idempotency keys.

import { buildUserKey, getDefaultOfflineStorage, readJson, writeJson } from "./storageAdapter.js";

export const ATTENDANCE_QUEUE_BUCKET = "attendance_queue_v1";
export const ATTENDANCE_STATUSES = ["UNRECORDED", "PRESENT", "ABSENT", "JUSTIFIED"];

export function createInitialRollCall(roster = []) {
  const map = {};
  for (const student of roster) {
    const id = student.studentId ?? student.id;
    if (id !== null && id !== undefined) {
      map[String(id)] = {
        studentId: Number(id),
        status: "UNRECORDED",
        justification: "",
      };
    }
  }
  return map;
}

export function buildAttendanceIdempotencyKey(userId, assignmentId, attendanceDate, entries = []) {
  const normalized = [...entries]
    .map((e) => `${Number(e.studentId)}:${String(e.status || "UNRECORDED").toUpperCase()}`)
    .sort()
    .join("|");
  return `att:${String(userId).trim()}:${Number(assignmentId)}:${String(attendanceDate)}:${normalized}`;
}

export function loadAttendanceQueue(storage = getDefaultOfflineStorage(), userId) {
  if (!userId) return [];
  const key = buildUserKey(userId, ATTENDANCE_QUEUE_BUCKET);
  const list = readJson(storage, key, []);
  return Array.isArray(list) ? list : [];
}

function saveAttendanceQueue(storage, userId, items) {
  const key = buildUserKey(userId, ATTENDANCE_QUEUE_BUCKET);
  writeJson(storage, key, items);
  return items;
}

export function enqueueAttendanceMutation(
  storage = getDefaultOfflineStorage(),
  userId,
  { assignmentId, attendanceDate, teachingPeriods = 1, entries = [], notes = "", baseUpdatedAt = null, now = Date.now() }
) {
  const sanitizedEntries = (entries || [])
    .filter((e) => e && e.studentId != null && e.status && e.status !== "UNRECORDED")
    .map((e) => ({
      studentId: Number(e.studentId),
      status: String(e.status).toUpperCase(),
      justification: e.justification ? String(e.justification).trim() : null,
    }));

  if (sanitizedEntries.length === 0) {
    throw new Error("Mark at least one student before saving daily attendance.");
  }

  const scopeId = `att:${Number(assignmentId)}:${String(attendanceDate)}`;
  const idempotencyKey = buildAttendanceIdempotencyKey(userId, assignmentId, attendanceDate, sanitizedEntries);
  const queue = loadAttendanceQueue(storage, userId);

  const item = {
    id: scopeId,
    kind: "ATTENDANCE_DAILY",
    assignmentId: Number(assignmentId),
    attendanceDate: String(attendanceDate),
    teachingPeriods: Number(teachingPeriods) || 1,
    notes: notes ? String(notes).trim() : null,
    entries: sanitizedEntries,
    baseUpdatedAt,
    idempotencyKey,
    state: "PENDING",
    attempts: 0,
    nextRetryAtMs: 0,
    lastError: null,
    conflictServerData: null,
    queuedAt: new Date(now).toISOString(),
  };

  const next = queue.filter((existing) => existing.id !== scopeId);
  next.push(item);
  saveAttendanceQueue(storage, userId, next);
  return item;
}

export function updateAttendanceQueueItem(storage = getDefaultOfflineStorage(), userId, itemId, updater) {
  const queue = loadAttendanceQueue(storage, userId);
  const next = queue.map((item) => (item.id === itemId ? { ...item, ...updater(item) } : item));
  saveAttendanceQueue(storage, userId, next);
  return next;
}

export function removeAttendanceQueueItem(storage = getDefaultOfflineStorage(), userId, itemId) {
  const queue = loadAttendanceQueue(storage, userId);
  const next = queue.filter((item) => item.id !== itemId);
  saveAttendanceQueue(storage, userId, next);
  return next;
}
