// Unified offline synchronization coordinator for Boletim+ Mobile (ADR 0009 — Sprint 32 #113).
// Non-negotiable invariants:
// 1. NEVER silently overwrites HTTP 409 conflicts (requires explicit user resolution).
// 2. HTTP 401 pauses sync preserving 100% of queued items for same-user re-authentication.
// 3. HTTP 403 (revoked assignment / closed diary) halts item cleanly without infinite retry loops.
// 4. Bounded exponential backoff + partial-failure isolation prevent poison items from blocking the queue.

import {
  loadAttendanceQueue,
  removeAttendanceQueueItem,
  updateAttendanceQueueItem,
} from "./attendanceQueue.js";
import {
  loadGradeDraftQueue,
  reconcileBatchGradeResults,
  removeGradeDraftItem,
  updateGradeDraftItem,
} from "./gradeDraftQueue.js";
import { getDefaultOfflineStorage } from "./storageAdapter.js";

export const DEFAULT_MAX_ATTEMPTS = 5;
export const DEFAULT_BASE_BACKOFF_MS = 1000;
export const DEFAULT_MAX_BACKOFF_MS = 30_000;

export function computeBackoffMs(attempts, { baseMs = DEFAULT_BASE_BACKOFF_MS, maxMs = DEFAULT_MAX_BACKOFF_MS } = {}) {
  const n = Math.max(1, Number(attempts) || 1);
  return Math.min(maxMs, baseMs * Math.pow(2, n - 1));
}

export function getSyncQueueSummary(storage = getDefaultOfflineStorage(), userId) {
  const attendance = loadAttendanceQueue(storage, userId);
  const grades = loadGradeDraftQueue(storage, userId);
  const all = [...attendance, ...grades];
  return {
    total: all.length,
    pending: all.filter((i) => i.state === "PENDING" || i.state === "RETRY_WAIT").length,
    conflicts: all.filter((i) => i.state === "CONFLICT").length,
    revoked: all.filter((i) => i.state === "REVOKED_ACCESS").length,
    exhausted: all.filter((i) => i.state === "FAILED_PERMANENT").length,
    attendance,
    grades,
  };
}

/**
 * Runs one bounded synchronization pass across queued attendance sessions and grade drafts.
 * Dependencies (`api`) are injected for deterministic testing and decoupled UI wiring.
 */
export async function runOfflineSyncPass({
  storage = getDefaultOfflineStorage(),
  userId,
  api,
  now = Date.now(),
  maxAttempts = DEFAULT_MAX_ATTEMPTS,
} = {}) {
  const summary = {
    synced: 0,
    conflicts: 0,
    revoked: 0,
    retryScheduled: 0,
    exhausted: 0,
    pausedAuthRequired: false,
  };

  if (!userId || !api) return summary;

  // 1. Sync daily attendance sessions (idempotent PUT with Idempotency-Key)
  const attendanceItems = loadAttendanceQueue(storage, userId);
  for (const item of attendanceItems) {
    if (item.state !== "PENDING" && item.state !== "RETRY_WAIT") continue;
    if (item.nextRetryAtMs && item.nextRetryAtMs > now) continue;

    try {
      await api.saveDailyAttendance(
        item.assignmentId,
        {
          attendanceDate: item.attendanceDate,
          teachingPeriods: item.teachingPeriods,
          notes: item.notes,
          entries: item.entries,
        },
        { idempotencyKey: item.idempotencyKey }
      );
      removeAttendanceQueueItem(storage, userId, item.id);
      summary.synced += 1;
    } catch (err) {
      const status = Number(err?.status ?? 0);
      if (status === 401) {
        summary.pausedAuthRequired = true;
        return summary; // Pause entire sync pass without dropping or burning attempts
      }
      if (status === 409) {
        updateAttendanceQueueItem(storage, userId, item.id, () => ({
          state: "CONFLICT",
          lastError: err.message || "Attendance session conflict on server",
          conflictServerData: err.serverData || null,
        }));
        summary.conflicts += 1;
      } else if (status === 403) {
        updateAttendanceQueueItem(storage, userId, item.id, () => ({
          state: "REVOKED_ACCESS",
          lastError: err.message || "Teaching assignment revoked or period closed",
        }));
        summary.revoked += 1;
      } else {
        const nextAttempts = (item.attempts || 0) + 1;
        if (nextAttempts >= maxAttempts) {
          updateAttendanceQueueItem(storage, userId, item.id, () => ({
            state: "FAILED_PERMANENT",
            attempts: nextAttempts,
            lastError: err.message || "Maximum sync retries exceeded",
          }));
          summary.exhausted += 1;
        } else {
          updateAttendanceQueueItem(storage, userId, item.id, () => ({
            state: "RETRY_WAIT",
            attempts: nextAttempts,
            nextRetryAtMs: now + computeBackoffMs(nextAttempts),
            lastError: err.message || "Temporary network error",
          }));
          summary.retryScheduled += 1;
        }
      }
    }
  }

  // 2. Sync grade drafts (supports POST /grades/batch 207 partial recovery when api.recordGradesBatch is provided,
  // or per-item recordGrade/updateGrade with Idempotency-Key & expectedVersion)
  const gradeItems = loadGradeDraftQueue(storage, userId).filter(
    (item) => (item.state === "PENDING" || item.state === "RETRY_WAIT") && (!item.nextRetryAtMs || item.nextRetryAtMs <= now)
  );

  if (gradeItems.length === 0) {
    return summary;
  }

  if (typeof api.recordGradesBatch === "function") {
    try {
      const batchPayload = gradeItems.map((item) => ({
        studentId: item.studentId,
        activityId: item.activityId,
        score: item.score,
        excused: item.excused,
        status: "DRAFT",
        reason: item.reason,
        expectedVersion: item.expectedVersion,
        idempotencyKey: item.idempotencyKey,
      }));
      const batchResponse = await api.recordGradesBatch(batchPayload);
      const results = Array.isArray(batchResponse) ? batchResponse : (batchResponse?.results || []);
      const reconciled = reconcileBatchGradeResults(storage, userId, gradeItems, results);
      summary.synced += reconciled.synced;
      summary.conflicts += reconciled.conflicts;
      summary.revoked += reconciled.revoked;
      summary.retryScheduled += reconciled.failed;
      return summary;
    } catch (err) {
      const status = Number(err?.status ?? 0);
      if (status === 401) {
        summary.pausedAuthRequired = true;
        return summary;
      }
      // Fall through to schedule bounded retry on transient network/5xx error
      for (const item of gradeItems) {
        const nextAttempts = (item.attempts || 0) + 1;
        if (nextAttempts >= maxAttempts) {
          updateGradeDraftItem(storage, userId, item.id, () => ({
            state: "FAILED_PERMANENT",
            attempts: nextAttempts,
            lastError: err.message || "Maximum sync retries exceeded",
          }));
          summary.exhausted += 1;
        } else {
          updateGradeDraftItem(storage, userId, item.id, () => ({
            state: "RETRY_WAIT",
            attempts: nextAttempts,
            nextRetryAtMs: now + computeBackoffMs(nextAttempts),
            lastError: err.message || "Temporary network error",
          }));
          summary.retryScheduled += 1;
        }
      }
      return summary;
    }
  }

  for (const item of gradeItems) {
    try {
      if (item.existingGradeId) {
        await api.updateGrade(item.existingGradeId, {
          score: item.score,
          excused: item.excused,
          status: "DRAFT",
          reason: item.reason,
          expectedVersion: item.expectedVersion,
        });
      } else {
        await api.recordGrade(
          {
            studentId: item.studentId,
            activityId: item.activityId,
            score: item.score,
            excused: item.excused,
            status: "DRAFT",
            reason: item.reason,
          },
          { idempotencyKey: item.idempotencyKey }
        );
      }
      removeGradeDraftItem(storage, userId, item.id);
      summary.synced += 1;
    } catch (err) {
      const status = Number(err?.status ?? 0);
      if (status === 401) {
        summary.pausedAuthRequired = true;
        return summary;
      }
      if (status === 409) {
        updateGradeDraftItem(storage, userId, item.id, () => ({
          state: "CONFLICT",
          lastError: err.message || "Version conflict detected on server",
          conflictServerData: err.serverData || null,
        }));
        summary.conflicts += 1;
      } else if (status === 403) {
        updateGradeDraftItem(storage, userId, item.id, () => ({
          state: "REVOKED_ACCESS",
          lastError: err.message || "Teaching assignment revoked or period closed",
        }));
        summary.revoked += 1;
      } else {
        const nextAttempts = (item.attempts || 0) + 1;
        if (nextAttempts >= maxAttempts) {
          updateGradeDraftItem(storage, userId, item.id, () => ({
            state: "FAILED_PERMANENT",
            attempts: nextAttempts,
            lastError: err.message || "Maximum sync retries exceeded",
          }));
          summary.exhausted += 1;
        } else {
          updateGradeDraftItem(storage, userId, item.id, () => ({
            state: "RETRY_WAIT",
            attempts: nextAttempts,
            nextRetryAtMs: now + computeBackoffMs(nextAttempts),
            lastError: err.message || "Temporary network error",
          }));
          summary.retryScheduled += 1;
        }
      }
    }
  }

  return summary;
}

/**
 * Explicit user-assisted conflict resolution (KEEP_SERVER or APPLY_MINE).
 * Never runs automatically — must be triggered by teacher action.
 */
export function resolveConflictItem({
  storage = getDefaultOfflineStorage(),
  userId,
  kind,
  itemId,
  decision,
  serverVersion = null,
}) {
  if (decision !== "KEEP_SERVER" && decision !== "APPLY_MINE") {
    throw new Error("Conflict resolution decision must be KEEP_SERVER or APPLY_MINE");
  }
  if (kind === "ATTENDANCE_DAILY") {
    if (decision === "KEEP_SERVER") {
      removeAttendanceQueueItem(storage, userId, itemId);
      return { action: "DISCARDED_LOCAL", itemId };
    }
    updateAttendanceQueueItem(storage, userId, itemId, () => ({
      state: "PENDING",
      attempts: 0,
      nextRetryAtMs: 0,
      lastError: null,
      conflictServerData: null,
    }));
    return { action: "REQUEUED_LOCAL", itemId };
  }

  if (decision === "KEEP_SERVER") {
    removeGradeDraftItem(storage, userId, itemId);
    return { action: "DISCARDED_LOCAL", itemId };
  }

  updateGradeDraftItem(storage, userId, itemId, (curr) => ({
    state: "PENDING",
    attempts: 0,
    nextRetryAtMs: 0,
    lastError: null,
    conflictServerData: null,
    expectedVersion: serverVersion !== null && serverVersion !== undefined ? Number(serverVersion) : curr.expectedVersion,
  }));
  return { action: "REQUEUED_LOCAL", itemId };
}
