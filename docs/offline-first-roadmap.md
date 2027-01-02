# EduTrack — Boletim+ Offline-First Experience (Sprint 32)

> **Parent Epic:** [#53 — Sprint 32: Boletim+ Offline-First Experience](https://github.com/telicoscience/EduTrack-Microservices/issues/53) | **Milestone:** [Milestone 9](https://github.com/telicoscience/EduTrack-Microservices/milestone/9) | **Priority:** `P1`  
> **Status:** Implemented and verified via deterministic automated resilience suite across all 7 classroom disruption scenarios. Physical Android/iOS airplane-mode QA remains tracked alongside `#97`.  
> **Core Safety Invariant:** **Never silently overwrite conflicting academic records.**

---

## 1. Delivered Workstreams (Sprint 32)

| Task | Issue | Status | Delivered Artifacts |
| --- | --- | --- | --- |
| **Offline Architecture ADR** | [#109](https://github.com/telicoscience/EduTrack-Microservices/issues/109) | Implemented & Verified | [ADR 0009](adr/0009-boletim-plus-offline-first.md) specifying pluggable `OfflineStorageAdapter`, LGPD minimization (`{ studentId, name, registration }` only), 24h soft / 72h hard cache TTL, durable outbox, conflict policy, and auth/revocation boundaries |
| **Offline Classroom Access** | [#110](https://github.com/telicoscience/EduTrack-Microservices/issues/110) | Implemented & Verified | `mobile/src/offline/storageAdapter.js`, `mobile/src/offline/classroomCache.js` (0 CPF/email/phone/address/guardian PII), updated `TeacherClassesScreen.js` with **Offline mode** banner and **Last synced** timestamp, unit tests (`offlineCache.test.mjs`) |
| **Offline Attendance Queue** | [#111](https://github.com/telicoscience/EduTrack-Microservices/issues/111) | Implemented & Verified | `mobile/src/offline/attendanceQueue.js` (`UNRECORDED` default, deterministic `Idempotency-Key`), `TeacherAttendanceScreen.js`, `getDailyAttendance`/`saveDailyAttendance` in `boletimApi.js`, `TEACHER_ATTENDANCE` route in `mobile/App.js` |
| **Offline Grade Drafting** | [#112](https://github.com/telicoscience/EduTrack-Microservices/issues/112) | Implemented & Verified | `mobile/src/offline/gradeDraftQueue.js` (scoped by `(userId, assignmentId, activityId)`, strict `null` vs `0.00` vs `excused`, HTTP `207 Multi-Status` reconciliation, mandatory online publication confirmation) integrated in `TeacherGradesScreen.js` |
| **Sync Reliability Engine** | [#113](https://github.com/telicoscience/EduTrack-Microservices/issues/113) | Implemented & Verified | `mobile/src/offline/syncEngine.js` (bounded exponential backoff, `409 Conflict` side-by-side resolution without auto-overwrite, `401` pause/resume for same user, `403` revoked halt), `SyncConflictCard.js`, and synchronous account-switch + logout wipe in `AuthContext.js` |
| **Offline Resilience Matrix** | [#114](https://github.com/telicoscience/EduTrack-Microservices/issues/114) | Automated Suite Verified | `mobile/tests/offlineResilience.test.mjs` covering all 7 disruption scenarios (airplane mode, unstable Wi-Fi, mid-sync 207 interruption, app restart, device reboot + TTL, concurrent Web+Mobile `409` edit, revoked assignment `403` + `401` pause + logout purge) |

---

## 2. Verified 7-Scenario Disruption Matrix (`mobile/tests/offlineResilience.test.mjs`)

| # | Disruption Scenario | Verified Behavior | Automated Result |
| --- | --- | --- | --- |
| 1 | **Airplane mode** | Queues `UNRECORDED`-default attendance + `DRAFT` grades (`0.00` vs `null` vs `excused`), blocks offline publish, syncs idempotently on reconnect | PASS |
| 2 | **Unstable Wi-Fi** | Applies bounded exponential backoff (`1s -> 2s -> 4s...`), skips premature retries, recovers automatically | PASS |
| 3 | **Interrupted mid-sync (`207`)** | Clears confirmed batch items while retaining failed items with original `Idempotency-Key` | PASS |
| 4 | **Application restart** | Persisted storage retains 100% of queued attendance and grade drafts across restart | PASS |
| 5 | **Device reboot + TTL** | Roster cache expires cleanly at 72h while pending outbox mutations remain durable | PASS |
| 6 | **Concurrent Web + Mobile (`409`)** | Flags `CONFLICT` with server snapshot; never auto-overwrites; supports explicit `KEEP_SERVER` / `APPLY_MINE` | PASS |
| 7 | **Revoked assignment (`403`) & Auth (`401`)** | `401` pauses without losing drafts (resumes for same `userId`); `403` halts retries cleanly (`REVOKED_ACCESS`); logout/account switch wipes 100% of local data | PASS |

> **Honest Physical-Device Caveat:** Automated verification runs deterministically in Node/Expo Web storage. Native `expo-secure-store` + encrypted `expo-sqlite` activation and physical Android/iOS airplane-mode testing remain required before piloting with real minor student data (tracked with `#97` and Sprint 34 `#120`).
