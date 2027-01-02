import test from "node:test";
import assert from "node:assert/strict";
import {
  createMemoryStorage,
  purgeAllOfflineData,
  purgeOtherUsersOfflineData,
} from "../src/offline/storageAdapter.js";
import { DEFAULT_HARD_TTL_MS, loadClassroomCache, saveClassroomCache } from "../src/offline/classroomCache.js";
import {
  createInitialRollCall,
  enqueueAttendanceMutation,
  loadAttendanceQueue,
} from "../src/offline/attendanceQueue.js";
import {
  assertOnlinePublishAllowed,
  loadGradeDraftQueue,
  upsertGradeDraft,
} from "../src/offline/gradeDraftQueue.js";
import {
  computeBackoffMs,
  getSyncQueueSummary,
  resolveConflictItem,
  runOfflineSyncPass,
} from "../src/offline/syncEngine.js";

test("Scenario 1 (Airplane mode): queues attendance (UNRECORDED default) and grade drafts (zero vs null vs excused) and syncs on reconnect", async () => {
  const storage = createMemoryStorage();
  const userId = "teacher-1";

  const initial = createInitialRollCall([{ studentId: 10 }, { studentId: 11 }]);
  assert.equal(initial["10"].status, "UNRECORDED");
  assert.equal(initial["11"].status, "UNRECORDED");

  enqueueAttendanceMutation(storage, userId, {
    assignmentId: 5,
    attendanceDate: "2027-01-02",
    entries: [
      { studentId: 10, status: "PRESENT" },
      { studentId: 11, status: "ABSENT" },
    ],
  });

  // Explicit 0.00 vs blank (null) vs excused
  const zeroDraft = upsertGradeDraft(storage, userId, {
    assignmentId: 5,
    activityId: 99,
    studentId: 10,
    rawScore: "0,0",
  });
  const pendingDraft = upsertGradeDraft(storage, userId, {
    assignmentId: 5,
    activityId: 99,
    studentId: 11,
    rawScore: "",
  });
  const excusedDraft = upsertGradeDraft(storage, userId, {
    assignmentId: 5,
    activityId: 99,
    studentId: 12,
    rawScore: "",
    excused: true,
  });

  assert.equal(zeroDraft.score, 0);
  assert.equal(zeroDraft.status, "DRAFT");
  assert.equal(pendingDraft.score, null);
  assert.equal(excusedDraft.excused, true);
  assert.throws(() => assertOnlinePublishAllowed({ online: false, confirmed: true }));
  assert.throws(() => assertOnlinePublishAllowed({ online: true, confirmed: false }));
  assert.equal(assertOnlinePublishAllowed({ online: true, confirmed: true }), true);

  // Sync while in airplane mode (network status 0)
  const offlineApi = {
    saveDailyAttendance: async () => {
      throw Object.assign(new Error("Network offline"), { status: 0 });
    },
    recordGradesBatch: async () => {
      throw Object.assign(new Error("Network offline"), { status: 0 });
    },
  };
  const t0 = 1_000_000;
  const offlinePass = await runOfflineSyncPass({ storage, userId, api: offlineApi, now: t0 });
  assert.equal(offlinePass.synced, 0);
  assert.equal(offlinePass.retryScheduled, 4);
  assert.equal(getSyncQueueSummary(storage, userId).pending, 4);

  // Reconnect after backoff elapses -> all 4 items sync cleanly
  const seenKeys = [];
  const onlineApi = {
    saveDailyAttendance: async (_aid, _payload, opts) => {
      seenKeys.push(opts.idempotencyKey);
      return { id: 1 };
    },
    recordGradesBatch: async (items) =>
      items.map((item, idx) => {
        seenKeys.push(item.idempotencyKey);
        return { index: idx, status: 201 };
      }),
  };
  const onlinePass = await runOfflineSyncPass({
    storage,
    userId,
    api: onlineApi,
    now: t0 + computeBackoffMs(1) + 50,
  });
  assert.equal(onlinePass.synced, 4);
  assert.equal(getSyncQueueSummary(storage, userId).total, 0);
  assert.equal(seenKeys.length, 4);
  assert.ok(seenKeys.every((k) => typeof k === "string" && k.length > 10));
});

test("Scenario 2 (Unstable Wi-Fi): schedules bounded exponential backoff and recovers cleanly", async () => {
  const storage = createMemoryStorage();
  const userId = "teacher-2";
  enqueueAttendanceMutation(storage, userId, {
    assignmentId: 8,
    attendanceDate: "2027-01-02",
    entries: [{ studentId: 1, status: "PRESENT" }],
  });

  let callCount = 0;
  const flakyApi = {
    saveDailyAttendance: async () => {
      callCount += 1;
      if (callCount < 3) {
        throw Object.assign(new Error("503 Gateway timeout"), { status: 503 });
      }
      return { id: 88 };
    },
  };

  let now = 10_000;
  const p1 = await runOfflineSyncPass({ storage, userId, api: flakyApi, now });
  assert.equal(p1.retryScheduled, 1);
  // Before backoff expires -> skipped cleanly
  const tooEarly = await runOfflineSyncPass({ storage, userId, api: flakyApi, now: now + 200 });
  assert.equal(tooEarly.synced, 0);
  assert.equal(callCount, 1);

  now += computeBackoffMs(1) + 10;
  const p2 = await runOfflineSyncPass({ storage, userId, api: flakyApi, now });
  assert.equal(p2.retryScheduled, 1);

  now += computeBackoffMs(2) + 10;
  const p3 = await runOfflineSyncPass({ storage, userId, api: flakyApi, now });
  assert.equal(p3.synced, 1);
  assert.equal(loadAttendanceQueue(storage, userId).length, 0);
});

test("Scenario 3 (Interrupted mid-sync & HTTP 207 partial batch recovery): confirmed items clear while failed items remain idempotent", async () => {
  const storage = createMemoryStorage();
  const userId = "teacher-3";
  const d1 = upsertGradeDraft(storage, userId, { assignmentId: 5, activityId: 10, studentId: 1, rawScore: "8.5" });
  const d2 = upsertGradeDraft(storage, userId, { assignmentId: 5, activityId: 10, studentId: 2, rawScore: "7.0" });

  const partialApi = {
    recordGradesBatch: async () => ({
      results: [
        { index: 0, status: 201 },
        { index: 1, status: 503, error: "Downstream timeout" },
      ],
    }),
  };
  const pass1 = await runOfflineSyncPass({ storage, userId, api: partialApi, now: 1000 });
  assert.equal(pass1.synced, 1);
  assert.equal(pass1.retryScheduled, 1);

  const remaining = loadGradeDraftQueue(storage, userId);
  assert.equal(remaining.length, 1);
  assert.equal(remaining[0].id, d2.id);
  assert.equal(remaining[0].idempotencyKey, d2.idempotencyKey);
  assert.notEqual(remaining[0].id, d1.id);
});

test("Scenarios 4 & 5 (App restart & device reboot): durable storage preserves queued mutations even when roster cache TTL expires", () => {
  const diskSnapshot = new Map();
  const makePersistedStorage = () => ({
    getItem: (k) => (diskSnapshot.has(k) ? diskSnapshot.get(k) : null),
    setItem: (k, v) => diskSnapshot.set(k, String(v)),
    removeItem: (k) => diskSnapshot.delete(k),
    keys: () => [...diskSnapshot.keys()],
  });

  const t0 = Date.UTC(2027, 0, 2, 8, 0, 0);
  const boot1 = makePersistedStorage();
  saveClassroomCache(boot1, "teacher-4", { assignments: [{ id: 1, classroomName: "9A" }], now: t0 });
  upsertGradeDraft(boot1, "teacher-4", { assignmentId: 1, activityId: 20, studentId: 50, rawScore: "9,25", now: t0 });

  // Simulate device reboot 80h later: roster cache expires safely, but pending grade draft is NEVER dropped silently
  const boot2 = makePersistedStorage();
  const cacheAfterReboot = loadClassroomCache(boot2, "teacher-4", { now: t0 + DEFAULT_HARD_TTL_MS + 3_600_000 });
  assert.equal(cacheAfterReboot.expired, true);
  assert.equal(cacheAfterReboot.assignments.length, 0);

  const draftsAfterReboot = loadGradeDraftQueue(boot2, "teacher-4");
  assert.equal(draftsAfterReboot.length, 1);
  assert.equal(draftsAfterReboot[0].score, 9.25);
});

test("Scenario 6 (Concurrent Web + Mobile edit -> HTTP 409 Conflict): never overwrites silently; supports explicit KEEP_SERVER and APPLY_MINE", async () => {
  const storage = createMemoryStorage();
  const userId = "teacher-6";
  const draft = upsertGradeDraft(storage, userId, {
    assignmentId: 5,
    activityId: 10,
    studentId: 1,
    rawScore: "9.0",
    existingGradeId: 501,
    expectedVersion: 1,
  });

  const conflictApi = {
    updateGrade: async () => {
      throw Object.assign(new Error("Stale grade version: expected 1 but current is 2"), {
        status: 409,
        serverData: { id: 501, score: 7.5, version: 2 },
      });
    },
  };

  const pass = await runOfflineSyncPass({ storage, userId, api: conflictApi, now: 1000 });
  assert.equal(pass.conflicts, 1);
  assert.equal(pass.synced, 0);

  const flagged = loadGradeDraftQueue(storage, userId)[0];
  assert.equal(flagged.state, "CONFLICT");
  assert.equal(flagged.conflictServerData.score, 7.5);

  // Explicit user resolution: APPLY_MINE updates expectedVersion to 2 and requeues cleanly
  resolveConflictItem({
    storage,
    userId,
    kind: "GRADE_DRAFT",
    itemId: draft.id,
    decision: "APPLY_MINE",
    serverVersion: 2,
  });
  const requeued = loadGradeDraftQueue(storage, userId)[0];
  assert.equal(requeued.state, "PENDING");
  assert.equal(requeued.expectedVersion, 2);

  let sentVersion = null;
  const resolvedPass = await runOfflineSyncPass({
    storage,
    userId,
    api: {
      updateGrade: async (_id, payload) => {
        sentVersion = payload.expectedVersion;
        return { id: 501, score: payload.score, version: 3 };
      },
    },
    now: 2000,
  });
  assert.equal(resolvedPass.synced, 1);
  assert.equal(sentVersion, 2);
});

test("Scenario 7 (Revoked assignment 403, JWT expiry 401 pause/resume, and account-switch/logout wipe)", async () => {
  const storage = createMemoryStorage();
  const userId = "teacher-7";
  enqueueAttendanceMutation(storage, userId, {
    assignmentId: 99,
    attendanceDate: "2027-01-02",
    entries: [{ studentId: 1, status: "ABSENT" }],
  });

  // 401 pauses queue without dropping or burning attempts
  const paused = await runOfflineSyncPass({
    storage,
    userId,
    api: {
      saveDailyAttendance: async () => {
        throw Object.assign(new Error("Token expired"), { status: 401 });
      },
    },
    now: 1000,
  });
  assert.equal(paused.pausedAuthRequired, true);
  assert.equal(loadAttendanceQueue(storage, userId)[0].attempts, 0);

  // Same user re-authenticates -> purgeOtherUsersOfflineData keeps teacher-7's queue intact
  purgeOtherUsersOfflineData(storage, userId);
  assert.equal(loadAttendanceQueue(storage, userId).length, 1);

  // 403 (revoked teacher assignment) marks REVOKED_ACCESS immediately with zero retry loop
  const revokedPass = await runOfflineSyncPass({
    storage,
    userId,
    api: {
      saveDailyAttendance: async () => {
        throw Object.assign(new Error("Assignment revoked"), { status: 403 });
      },
    },
    now: 2000,
  });
  assert.equal(revokedPass.revoked, 1);
  assert.equal(loadAttendanceQueue(storage, userId)[0].state, "REVOKED_ACCESS");

  // Switching to teacher-8 purges teacher-7's data completely
  purgeOtherUsersOfflineData(storage, "teacher-8");
  assert.equal(loadAttendanceQueue(storage, userId).length, 0);

  // Logout wipes everything unconditionally
  upsertGradeDraft(storage, "teacher-8", { assignmentId: 1, activityId: 2, studentId: 3, rawScore: "6.0" });
  purgeAllOfflineData(storage);
  assert.equal(storage.keys().length, 0);
});
