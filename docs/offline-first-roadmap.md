# EduTrack — Boletim+ Offline-First Experience Roadmap (Sprint 32)

> **Parent Epic:** [#53 — Sprint 32: Boletim+ Offline-First Experience](https://github.com/telicoscience/EduTrack-Microservices/issues/53) | **Milestone:** [Milestone 9](https://github.com/telicoscience/EduTrack-Microservices/milestone/9) | **Priority:** `P1`  
> **Core Safety Invariant:** **Never silently overwrite conflicting academic records.** Every synchronization conflict between local mobile drafts and server state must be surfaced explicitly for teacher-assisted resolution.

---

## 1. Problem Context & Current Baseline

Many Brazilian schools have intermittent or absent Wi-Fi inside classrooms. Today, **Boletim+ Mobile** (`mobile/`) requires live connectivity to `api-gateway` / backend services for every screen and write operation.

Existing backend foundations that directly support offline-first sync:
- `grade-service` already implements optimistic locking (`@Version`) on `Grade`, `Idempotency-Key` on `POST /grades`, and partial-success `POST /grades/batch` (`207 Multi-Status`) — introduced during Boletim+ IHC hardening.
- `classroom-service` enforces unique daily attendance keys and closed-diary locks server-side.

Verified gaps:
- No encrypted/scoped local mobile storage layer (e.g., `expo-sqlite` + `expo-secure-store` key management).
- No offline mutation queue, explicit sync status indicators, conflict resolution UI, or automatic local cache wipe on account switch / logout.

---

## 2. Planned Workstreams (Sprint 32)

| Task | Issue | Priority | SP | Key Deliverables |
| --- | --- | --- | --- | --- |
| **Offline Architecture ADR** | [#109](https://github.com/telicoscience/EduTrack-Microservices/issues/109) | P1 | 5 | Evaluate `expo-sqlite` / WatermelonDB vs AsyncStorage, define encryption/secure storage boundaries, cache TTL/expiration, offline JWT handling, and write ADR before coding |
| **Offline Classroom Access** | [#110](https://github.com/telicoscience/EduTrack-Microservices/issues/110) | P1 | 5 | Cache only authorized teacher assignments and **minimized** roster fields (student ID, display name, registration code — **never** CPF, address, phone, or guardian PII), explicit offline indicator, and last-synced timestamp |
| **Offline Attendance Queue** | [#111](https://github.com/telicoscience/EduTrack-Microservices/issues/111) | P1 | 8 | Record daily attendance without network (preserving `UNRECORDED` initial state), persist pending mutations locally with idempotency keys, show unsynchronized badges, and flush safely on reconnect without duplicate records |
| **Offline Grade Drafting** | [#112](https://github.com/telicoscience/EduTrack-Microservices/issues/112) | P1 | 8 | Local grade drafts strictly preserving `null` (pending) vs `0.00` (zero) vs `excused`, client-side range validation against cached activity `maxScore`, server version tracking, and mandatory online confirmation before publishing official `PUBLISHED` grades |
| **Synchronization Reliability Engine** | [#113](https://github.com/telicoscience/EduTrack-Microservices/issues/113) | P1 | 8 | Exponential backoff retry queue, `Idempotency-Key` enforcement, HTTP `409` conflict detection with side-by-side teacher resolution UI, partial-batch failure recovery (`207 Multi-Status`), graceful JWT expiration re-auth without dropping pending drafts, strict per-user namespace isolation, and guaranteed local data wipe on logout/account switch |
| **Offline Resilience Test Matrix** | [#114](https://github.com/telicoscience/EduTrack-Microservices/issues/114) | P1 | 5 | Automated & device test scenarios: airplane mode toggle, flaky/high-latency Wi-Fi, mid-sync interruption, app kill/restart, device reboot, concurrent Web + Mobile edits to the same grade/attendance, and revoked teacher assignment (`403`) while drafts are queued |

---

## 3. Privacy & Security Guardrails for Local Mobile Cache

1. **Data minimization**: Local cache stores only the fields strictly required to take attendance and draft grades for the authenticated teacher's active assignments.
2. **Account isolation**: Switching accounts or signing out **synchronously purges** all cached rosters, drafts, and sync queues for the previous user (extending Sprint 10 dependent-switch state hygiene).
3. **Authorization authority stays server-side**: If a teacher's assignment is revoked or a diary is closed while offline, sync rejects the stale mutation cleanly (`403`/`409`) and explains why to the teacher without data corruption.
