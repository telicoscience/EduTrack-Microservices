// Persistent scoped offline grade draft queue (ADR 0009 — Sprint 32 #112).
// Guarantees:
// - Strictly scoped by (userId, assignmentId, activityId)
// - Preserves null (pending) vs 0.00 (explicit zero) vs excused
// - Offline mutations are ALWAYS queued as DRAFT (never auto-published offline)
// - Reconciles HTTP 207 Multi-Status partial batch results without losing pending items or silently overwriting 409 conflicts

import { parseGradeInput } from "../domain/academicHelpers.js";
import { buildUserKey, getDefaultOfflineStorage, readJson, writeJson } from "./storageAdapter.js";

export const GRADE_QUEUE_BUCKET = "grade_draft_queue_v1";

export function buildGradeIdempotencyKey(userId, assignmentId, activityId, studentId, score, excused = false) {
  const valueToken = excused ? "EXC" : score === null || score === undefined ? "NULL" : Number(score).toFixed(2);
  return `grd:${String(userId).trim()}:${Number(assignmentId)}:${Number(activityId)}:${Number(studentId)}:${valueToken}`;
}

export function loadGradeDraftQueue(storage = getDefaultOfflineStorage(), userId) {
  if (!userId) return [];
  const key = buildUserKey(userId, GRADE_QUEUE_BUCKET);
  const list = readJson(storage, key, []);
  return Array.isArray(list) ? list : [];
}

function saveGradeDraftQueue(storage, userId, items) {
  const key = buildUserKey(userId, GRADE_QUEUE_BUCKET);
  writeJson(storage, key, items);
  return items;
}

export function loadScopedGradeDrafts(storage = getDefaultOfflineStorage(), userId, assignmentId, activityId) {
  return loadGradeDraftQueue(storage, userId).filter(
    (item) =>
      Number(item.assignmentId) === Number(assignmentId) &&
      Number(item.activityId) === Number(activityId)
  );
}

/**
 * Validates and persists a single grade draft locally.
 * Offline drafts always stay DRAFT — publishing requires explicit online confirmation.
 */
export function upsertGradeDraft(
  storage = getDefaultOfflineStorage(),
  userId,
  {
    assignmentId,
    activityId,
    studentId,
    rawScore,
    excused = false,
    maxScore = 10,
    existingGradeId = null,
    expectedVersion = null,
    reason = "Drafted offline via Boletim+ Mobile",
    now = Date.now(),
  }
) {
  let normalizedScore = null;
  if (!excused) {
    const parsed = parseGradeInput(rawScore, maxScore);
    if (!parsed.valid) {
      throw new Error(parsed.error || "Invalid grade value");
    }
    normalizedScore = parsed.score;
  }

  const scopeId = `grd:${Number(assignmentId)}:${Number(activityId)}:${Number(studentId)}`;
  const idempotencyKey = buildGradeIdempotencyKey(
    userId,
    assignmentId,
    activityId,
    studentId,
    normalizedScore,
    Boolean(excused)
  );

  const item = {
    id: scopeId,
    kind: "GRADE_DRAFT",
    assignmentId: Number(assignmentId),
    activityId: Number(activityId),
    studentId: Number(studentId),
    score: normalizedScore, // null => pending, 0 => explicit zero
    excused: Boolean(excused),
    status: "DRAFT", // Never silently PUBLISHED offline
    existingGradeId: existingGradeId !== null && existingGradeId !== undefined ? Number(existingGradeId) : null,
    expectedVersion: expectedVersion !== null && expectedVersion !== undefined ? Number(expectedVersion) : null,
    reason,
    idempotencyKey,
    state: "PENDING",
    attempts: 0,
    nextRetryAtMs: 0,
    lastError: null,
    conflictServerData: null,
    queuedAt: new Date(now).toISOString(),
  };

  const queue = loadGradeDraftQueue(storage, userId);
  const next = queue.filter((existing) => existing.id !== scopeId);
  next.push(item);
  saveGradeDraftQueue(storage, userId, next);
  return item;
}

export function updateGradeDraftItem(storage = getDefaultOfflineStorage(), userId, itemId, updater) {
  const queue = loadGradeDraftQueue(storage, userId);
  const next = queue.map((item) => (item.id === itemId ? { ...item, ...updater(item) } : item));
  saveGradeDraftQueue(storage, userId, next);
  return next;
}

export function removeGradeDraftItem(storage = getDefaultOfflineStorage(), userId, itemId) {
  const queue = loadGradeDraftQueue(storage, userId);
  const next = queue.filter((item) => item.id !== itemId);
  saveGradeDraftQueue(storage, userId, next);
  return next;
}

/**
 * Enforces explicit online confirmation before transitioning grades to PUBLISHED (#112).
 */
export function assertOnlinePublishAllowed({ online, confirmed }) {
  if (!online) {
    throw new Error("Publishing official grades requires an active internet connection. Grades remain safely saved as drafts.");
  }
  if (!confirmed) {
    throw new Error("Explicit teacher confirmation is required before publishing grades to students and guardians.");
  }
  return true;
}

/**
 * Reconciles a POST /grades/batch (HTTP 207 Multi-Status) response against queued drafts.
 * Confirmed items are removed; 409 conflicts and 403 revoked items are flagged without overwriting.
 */
export function reconcileBatchGradeResults(storage = getDefaultOfflineStorage(), userId, submittedItems = [], results = []) {
  const byIndex = new Map(results.map((r, idx) => [r.index ?? idx, r]));
  let synced = 0;
  let conflicts = 0;
  let revoked = 0;
  let failed = 0;

  for (let i = 0; i < submittedItems.length; i += 1) {
    const item = submittedItems[i];
    const outcome = byIndex.get(i);
    if (!outcome) {
      failed += 1;
      continue;
    }
    const status = Number(outcome.status ?? (outcome.ok ? 200 : 500));
    if (status >= 200 && status < 300) {
      removeGradeDraftItem(storage, userId, item.id);
      synced += 1;
    } else if (status === 409) {
      updateGradeDraftItem(storage, userId, item.id, () => ({
        state: "CONFLICT",
        lastError: outcome.error || "Version conflict detected on server",
        conflictServerData: outcome.serverGrade || outcome.grade || null,
      }));
      conflicts += 1;
    } else if (status === 403) {
      updateGradeDraftItem(storage, userId, item.id, () => ({
        state: "REVOKED_ACCESS",
        lastError: outcome.error || "Teacher assignment revoked or period closed",
      }));
      revoked += 1;
    } else {
      updateGradeDraftItem(storage, userId, item.id, (curr) => ({
        state: "RETRY_WAIT",
        attempts: (curr.attempts || 0) + 1,
        lastError: outcome.error || `Batch item failed (HTTP ${status})`,
      }));
      failed += 1;
    }
  }

  return { synced, conflicts, revoked, failed };
}
