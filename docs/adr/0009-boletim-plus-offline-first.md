# ADR 0009 — Boletim+ Mobile Offline-First Storage, Security & Sync Architecture

- **Status:** Accepted
- **Date:** 2027-01-02
- **Related Issues:** [#109](https://github.com/telicoscience/EduTrack-Microservices/issues/109), [#53](https://github.com/telicoscience/EduTrack-Microservices/issues/53), [#110](https://github.com/telicoscience/EduTrack-Microservices/issues/110)–[#114](https://github.com/telicoscience/EduTrack-Microservices/issues/114)

---

## 1. Context

Classroom connectivity in many Brazilian schools is intermittent or absent. Teachers using **Boletim+ Mobile** (`mobile/`) must be able to view their assigned classes, record daily attendance, and draft assessment grades without Wi-Fi, then synchronize cleanly once connectivity returns—without risking LGPD exposure of minor student data or silently overwriting grades edited concurrently on EduTrack Web.

## 2. Options Considered for Local Persistence

| Option | Pros | Cons / Trade-offs |
| --- | --- | --- |
| **WatermelonDB** | Reactive SQLite ORM built for large datasets | Requires native JSI build plugins incompatible with lightweight Expo Go / Expo Web workflows; high maintenance overhead for a small roster (< 50 students/class). |
| **Direct `expo-sqlite` / `expo-secure-store` coupling** | Strong native SQLite durability and hardware-backed Keychain/Keystore | Breaks pure Node ESM tests (`node --test`) and Expo Web unless abstracted behind a clean adapter interface. |
| **Pluggable `OfflineStorageAdapter` (Chosen)** | Uniform key-value/JSON contract backed by `localStorage` on Expo Web, pluggable `expo-sqlite` + `expo-secure-store` encryption key on native builds, and deterministic in-memory storage in automated tests; zero native build friction while enforcing strict schema, TTL, namespace scoping, and instant purge invariants. | Requires explicit native `expo-secure-store` + `expo-sqlite` driver activation before storing real (non-synthetic) student data on physical pilot devices. |

## 3. Decision & Non-Negotiable Invariants

### 3.1 Strict Data Minimization (LGPD Art. 6 III)
Local offline caches store **only** the minimal fields required for classroom roll call and grade drafting:
- Authorized `TeachingAssignment` summaries (`id`, `classroomId`, `classroomName`, `subjectId`, `subjectName`, `academicPeriodId`, `academicPeriodCode`, `academicPeriodName`, `schoolCode`, `status`).
- Minimized student roster entries: **`{ studentId, name, registration }` only**.
- **Explicitly forbidden offline:** CPFs, dates of birth, addresses, phone numbers, guardian names/emails/phones, unauthorized classes, or school-wide directories.

### 3.2 Namespace Isolation & Mandatory Logout/Switch Purge
- Every local key is strictly namespaced under `boletim_offline:<userId>:*`.
- Calling `signOut()` or signing in with a different `userId` **synchronously purges 100%** of cached rosters, grade drafts, and attendance queues for the prior user so shared tablets/phones never leak student data across accounts.

### 3.3 Cache Expiration (TTL) vs Durable Pending Outbox
- Classroom roster & activity snapshots carry `syncedAt` and expire softly at **24 hours** (stale warning) and hard-expire at **72 hours** (requiring refresh when online).
- **Pending local mutations (attendance & grade drafts) never expire silently**: they remain durable across app restarts until explicitly synced, resolved, or discarded by the teacher.

### 3.4 Conflict Safety — Zero Silent Overwrites
- Every queued mutation carries a deterministic `Idempotency-Key` and (for grade updates) `expectedVersion`.
- On HTTP **`409 Conflict`**, the sync engine halts that item in `CONFLICT` state (preserving both local draft and server state) and surfaces explicit teacher-assisted resolution: **"Keep server value"** or **"Apply my value"** (re-submitting with the refreshed server version). Last-write-wins overwrites are forbidden.
- **Explicit Online Publication:** Offline grade entries are persisted strictly as `DRAFT`. Transitioning grades to `PUBLISHED` requires online connectivity and explicit teacher confirmation.

### 3.5 Offline Authorization & Session Expiry
- Server-side RBAC remains the sole authority.
- **HTTP `401 Unauthorized` (JWT expired while offline):** Sync pauses in `PAUSED_AUTH_REQUIRED` while preserving 100% of queued items; re-authenticating as the **same `userId`** resumes sync cleanly. Signing in as a **different `userId`** triggers full local wipe.
- **HTTP `403 Forbidden` (teacher assignment revoked or diary closed while offline):** Item transitions immediately to `REVOKED_ACCESS` (zero infinite retries) with clear guidance to review/discard.

## 4. Consequences & Rollback

- Offline features live in isolated modules under `mobile/src/offline/` and can be toggled cleanly without altering server APIs.
- Before any controlled school pilot with real minor data (Sprint 34 `#120`), native builds must enable `expo-secure-store` + encrypted SQLite storage per Section 2.
