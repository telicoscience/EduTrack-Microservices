// Minimized offline classroom & roster cache (ADR 0009 — Sprint 32 #110).
// LGPD Data Minimization invariant: stores ONLY { studentId, name, registration } — NEVER CPF, address, phone, or guardian PII.

import { buildUserKey, getDefaultOfflineStorage, readJson, writeJson } from "./storageAdapter.js";

export const CACHE_BUCKET = "classroom_snapshot_v1";
export const DEFAULT_SOFT_TTL_MS = 24 * 60 * 60 * 1000; // 24h stale indicator
export const DEFAULT_HARD_TTL_MS = 72 * 60 * 60 * 1000; // 72h hard expiration

export function sanitizeStudentForOfflineCache(student) {
  if (!student) return null;
  const studentId = student.studentId ?? student.id;
  if (studentId === null || studentId === undefined) return null;
  return {
    studentId: Number(studentId),
    name: String(student.name || `Student #${studentId}`),
    registration: student.registration ? String(student.registration) : null,
  };
}

export function sanitizeAssignmentForOfflineCache(assignment) {
  if (!assignment || assignment.id === undefined || assignment.id === null) return null;
  return {
    id: Number(assignment.id),
    classroomId: assignment.classroomId !== undefined ? Number(assignment.classroomId) : null,
    classroomName: assignment.classroomName || null,
    subjectId: assignment.subjectId !== undefined ? Number(assignment.subjectId) : null,
    subjectName: assignment.subjectName || null,
    subjectCode: assignment.subjectCode || null,
    academicPeriodId: assignment.academicPeriodId !== undefined ? Number(assignment.academicPeriodId) : null,
    academicPeriodCode: assignment.academicPeriodCode || null,
    academicPeriodName: assignment.academicPeriodName || null,
    schoolCode: assignment.schoolCode || null,
    weeklyHours: assignment.weeklyHours ?? null,
    status: assignment.status || "ACTIVE",
  };
}

export function sanitizeActivityForOfflineCache(activity) {
  if (!activity || activity.id === undefined || activity.id === null) return null;
  return {
    id: Number(activity.id),
    title: String(activity.title || `Activity #${activity.id}`),
    type: activity.type || "EXAM",
    maxScore: activity.maxScore !== undefined && activity.maxScore !== null ? Number(activity.maxScore) : 10,
    weight: activity.weight !== undefined && activity.weight !== null ? Number(activity.weight) : 1,
    status: activity.status || "OPEN",
    classroomId: activity.classroomId !== undefined ? Number(activity.classroomId) : null,
    subjectId: activity.subjectId !== undefined ? Number(activity.subjectId) : null,
    academicPeriodId: activity.academicPeriodId !== undefined ? Number(activity.academicPeriodId) : null,
  };
}

export function saveClassroomCache(
  storage = getDefaultOfflineStorage(),
  userId,
  { assignments = [], rostersByAssignment = {}, activitiesByAssignment = {}, now = Date.now() } = {}
) {
  const key = buildUserKey(userId, CACHE_BUCKET);
  const existing = readJson(storage, key, null);

  const sanitizedAssignments = (assignments || [])
    .map(sanitizeAssignmentForOfflineCache)
    .filter(Boolean);

  const nextRosters = { ...(existing?.rostersByAssignment || {}) };
  for (const [assignmentId, list] of Object.entries(rostersByAssignment || {})) {
    nextRosters[String(assignmentId)] = (list || [])
      .map(sanitizeStudentForOfflineCache)
      .filter(Boolean);
  }

  const nextActivities = { ...(existing?.activitiesByAssignment || {}) };
  for (const [assignmentId, list] of Object.entries(activitiesByAssignment || {})) {
    nextActivities[String(assignmentId)] = (list || [])
      .map(sanitizeActivityForOfflineCache)
      .filter(Boolean);
  }

  const payload = {
    schemaVersion: 1,
    syncedAt: new Date(now).toISOString(),
    syncedAtMs: now,
    assignments: sanitizedAssignments.length > 0 ? sanitizedAssignments : (existing?.assignments || []),
    rostersByAssignment: nextRosters,
    activitiesByAssignment: nextActivities,
  };

  writeJson(storage, key, payload);
  return payload;
}

export function loadClassroomCache(
  storage = getDefaultOfflineStorage(),
  userId,
  { softTtlMs = DEFAULT_SOFT_TTL_MS, hardTtlMs = DEFAULT_HARD_TTL_MS, now = Date.now() } = {}
) {
  if (!userId) return null;
  const key = buildUserKey(userId, CACHE_BUCKET);
  const cached = readJson(storage, key, null);
  if (!cached || !cached.syncedAtMs) return null;

  const ageMs = Math.max(0, now - cached.syncedAtMs);
  if (ageMs > hardTtlMs) {
    return {
      ...cached,
      assignments: [],
      rostersByAssignment: {},
      activitiesByAssignment: {},
      stale: true,
      expired: true,
    };
  }

  return {
    ...cached,
    stale: ageMs > softTtlMs,
    expired: false,
  };
}
