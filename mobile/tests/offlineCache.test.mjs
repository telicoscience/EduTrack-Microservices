import test from "node:test";
import assert from "node:assert/strict";
import { createMemoryStorage, purgeAllOfflineData, purgeUserOfflineData } from "../src/offline/storageAdapter.js";
import {
  DEFAULT_HARD_TTL_MS,
  DEFAULT_SOFT_TTL_MS,
  loadClassroomCache,
  sanitizeStudentForOfflineCache,
  saveClassroomCache,
} from "../src/offline/classroomCache.js";

test("offline roster cache strips CPF, email, phone, address, birthDate, and guardian PII (#110)", () => {
  const rawStudent = {
    id: 42,
    name: "Ana Clara",
    registration: "2026-0042",
    cpf: "123.456.789-01",
    email: "ana@school.edu",
    phone: "+55 11 99999-0000",
    address: "Rua das Flores, 100",
    birthDate: "2012-05-10",
    guardians: [{ name: "Maria", email: "maria@family.org" }],
  };

  const minimal = sanitizeStudentForOfflineCache(rawStudent);
  assert.deepEqual(minimal, { studentId: 42, name: "Ana Clara", registration: "2026-0042" });

  const storage = createMemoryStorage();
  const t0 = Date.UTC(2027, 0, 2, 10, 0, 0);
  saveClassroomCache(storage, "teacher-1", {
    assignments: [{ id: 10, classroomId: 5, classroomName: "8A", subjectId: 2, subjectName: "Math", academicPeriodId: 1 }],
    rostersByAssignment: { 10: [rawStudent] },
    now: t0,
  });

  const rawJson = JSON.stringify(storage.keys().map((k) => storage.getItem(k)));
  assert.ok(!rawJson.includes("123.456.789-01"));
  assert.ok(!rawJson.includes("ana@school.edu"));
  assert.ok(!rawJson.includes("Rua das Flores"));
  assert.ok(!rawJson.includes("maria@family.org"));
  assert.ok(!rawJson.includes("99999-0000"));
});

test("offline classroom cache enforces soft/hard TTL, user isolation, and full purge", () => {
  const storage = createMemoryStorage();
  const t0 = Date.UTC(2027, 0, 2, 10, 0, 0);
  saveClassroomCache(storage, "teacher-1", {
    assignments: [{ id: 10, classroomName: "8A" }],
    now: t0,
  });

  // Another teacher cannot read teacher-1's cache
  assert.equal(loadClassroomCache(storage, "teacher-2", { now: t0 }), null);

  // Fresh cache
  const fresh = loadClassroomCache(storage, "teacher-1", { now: t0 + 1000 });
  assert.equal(fresh.stale, false);
  assert.equal(fresh.expired, false);
  assert.equal(fresh.assignments.length, 1);

  // Soft TTL exceeded (> 24h)
  const stale = loadClassroomCache(storage, "teacher-1", { now: t0 + DEFAULT_SOFT_TTL_MS + 1000 });
  assert.equal(stale.stale, true);
  assert.equal(stale.expired, false);

  // Hard TTL exceeded (> 72h)
  const expired = loadClassroomCache(storage, "teacher-1", { now: t0 + DEFAULT_HARD_TTL_MS + 1000 });
  assert.equal(expired.expired, true);
  assert.equal(expired.assignments.length, 0);

  // Purge removes all user keys
  assert.equal(purgeUserOfflineData(storage, "teacher-1"), 1);
  assert.equal(loadClassroomCache(storage, "teacher-1", { now: t0 }), null);

  saveClassroomCache(storage, "teacher-9", { assignments: [{ id: 1 }], now: t0 });
  assert.equal(purgeAllOfflineData(storage), 1);
  assert.equal(storage.keys().length, 0);
});
