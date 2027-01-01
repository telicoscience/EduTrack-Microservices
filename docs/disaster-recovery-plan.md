# EduTrack — Data Reliability & Disaster Recovery Plan (Sprint 28)

> **Parent Epic:** [#49 — Sprint 28: Data Reliability & Disaster Recovery](https://github.com/telicoscience/EduTrack-Microservices/issues/49) | **Milestone:** [Milestone 5](https://github.com/telicoscience/EduTrack-Microservices/milestone/5) | **Priority:** `P0`  
> **Status:** Flyway versioned migrations (`#85`), automated encrypted 6-DB backups (`#86`), disposable restore drill (`#87`), DR runbook (`#88`), Transactional Outbox (`#89`), and PostgreSQL consistency invariants + reconciliation (`#90`) implemented and verified against real PostgreSQL 16.

---

## 1. Six-Database Inventory & Ownership (`#85`, `#86`)

EduTrack preserves strict **database-per-service** isolation on PostgreSQL 16, with every schema versioned by **Flyway** ([ADR 0005](adr/0005-database-migrations-flyway.md)) and validated at startup (`spring.jpa.hibernate.ddl-auto=validate`):

| Order | Logical Database | Owning Service | Local Port | Core Tables | Recovery Priority |
| :---: | --- | --- | :---: | --- | :---: |
| 1 | `identity_db` | `identity-service` (`:8085`) | `5437` | `user_accounts`, `account_tokens`, `refresh_sessions` | **Tier 0 — Critical** |
| 2 | `student_db` | `student-service` (`:8081`) | `5433` | `students`, `guardians`, `guardian_student_relationships` | **Tier 0 — Critical** |
| 3 | `classroom_db` | `classroom-service` (`:8082`) | `5434` | `academic_periods`, `subjects`, `teachers`, `classrooms`, `teaching_assignments`, `enrollments`, `school_calendar_events`, `attendance_sessions`, `attendance_records`, `lesson_journal_entries`, `bncc_skills`, `teaching_plans`, `class_diary_closures` | **Tier 0 — Critical** |
| 4 | `activity_db` | `activity-service` (`:8083`) | `5435` | `activities` | **Tier 1 — High** |
| 5 | `grade_db` | `grade-service` (`:8084`) | `5436` | `grading_policies`, `grades`, `grade_history`, `outbox_events` | **Tier 0 — Critical** |
| 6 | `notification_db` | `notification-service` (`:8086`) | `5438` | `notifications` | **Tier 2 — Standard** |

---

## 2. Automated Encrypted Backup Pipeline (`#86`)

Implemented in [`scripts/backup-postgres.sh`](../scripts/backup-postgres.sh):

- **Format:** PostgreSQL custom binary archive (`pg_dump --format=custom --no-owner --no-privileges`), auto-selecting a `postgres:16` client container if the host `pg_dump` is older than PostgreSQL 16.
- **Encryption at rest:** Every dump is encrypted immediately with **OpenSSL AES-256-CBC + PBKDF2 (`200,000` iterations, salted)** into `<db>.dump.enc`, and unencrypted temporary dumps are removed immediately.
- **Key separation guardrail:** Passphrases are supplied strictly via `BACKUP_PASSPHRASE_FILE` (chmod `600`, external to backup storage) or `BACKUP_ENCRYPTION_PASSPHRASE`. The script **refuses** plaintext backups and **refuses** any key file stored inside `--output-dir`. Zero credentials are written to stdout, stderr, or `manifest.json`.
- **Integrity & retention:** Generates and immediately verifies `SHA256SUMS` + `manifest.json`; prunes timestamped backup directories older than `BACKUP_RETENTION_DAYS` (default **14 days** daily; **4 weekly** and **3 monthly** archives recommended when off-host object storage is enabled).
- **Failure signaling:** Exits non-zero on any single database failure and emits a structured JSON alert on `stderr`:
  ```json
  {"tag":"BACKUP_ALERT","timestamp":"...","severity":"CRITICAL","stage":"pg_dump","database":"identity_db","detail":"..."}
  ```

### Recommended Backup Schedule
- **Daily off-peak (02:00 UTC):** Full encrypted 6-DB backup (`BACKUP_RETENTION_DAYS=14`).
- **Term-closure peak weeks (optional):** Every 6 hours (`00:00`, `06:00`, `12:00`, `18:00` UTC) to tighten RPO during end-of-bimester grade entry.
- **Pre-migration gate:** Always run a fresh backup before applying any new Flyway `V<N>__*.sql` migration in staging or production.

---

## 3. Disposable Restore Drill & Measured Evidence (`#87`)

Implemented in [`scripts/restore-drill.sh`](../scripts/restore-drill.sh) and verified end-to-end by [`scripts/test-dr-pipeline.sh`](../scripts/test-dr-pipeline.sh):

- **Dev-volume safety:** Requires explicit `--disposable` flag and always spins up an isolated ephemeral `postgres:16` container (`edutrack-dr-drill-<pid>`), tearing it down via `trap EXIT`. Active local volumes (`5433`–`5438`) are never touched.
- **Verification steps:**
  1. Verifies `SHA256SUMS` across all 6 `.dump.enc` archives.
  2. Decrypts and restores all 6 databases via `pg_restore --exit-on-error` in canonical dependency order.
  3. Queries restored row counts across `user_accounts`, `students`, `guardian_student_relationships`, `classrooms`, `enrollments`, `attendance_sessions`, `attendance_records`, `activities`, `grades`, `grade_history`, and `notifications`.
  4. Executes cross-service referential integrity checks confirming **0 orphaned IDs** (`enrollments.student_id`, `grades.student_id`, `grades.activity_id`, `activities.classroom_id`).

### Recorded Drill Execution Evidence (2027-01-01)

| Metric | Measured Result (`scripts/test-dr-pipeline.sh`) | Notes |
| --- | --- | --- |
| **Environment** | Local Linux host (`postgres:16` Docker containers, 4 CPUs / 7.5 GiB RAM) | Synthetic 6-DB Flyway V1 dataset (11 core/audit tables) |
| **Encrypted 6-DB Backup Duration** | **2 seconds** | All 6 DBs dumped, AES-256-CBC encrypted, `SHA256SUMS` verified, 0 leaked secrets |
| **Failure Alert Test** | **Pass** | Unreachable DB exited non-zero and emitted structured `BACKUP_ALERT` JSON |
| **Disposable 6-DB Restore Duration** | **6 seconds** | Includes container startup, decryption, `pg_restore` × 6, row-count & orphan checks |
| **Restored Integrity** | **100% match / 0 orphans** | All 11 tables restored verbatim; refusal without `--disposable` verified |
| **Reconciliation Negative Test** | **Pass** | Synthetic orphan `enrollments.student_id=99999` detected with non-zero exit |

> **Scaling Caveat:** 6 seconds reflects the baseline synthetic fixture (~75 KB total dumps). Production datasets (10k–100k grade/attendance rows) scale roughly linearly with dump size and disk IOPS; therefore RTO targets include conservative headroom for container image pull, service startup, and post-restore smoke verification.

---

## 4. RPO, RTO & Canonical Service Restoration Order (`#88`)

| Target | Value | Justification |
| --- | --- | --- |
| **RPO (Recovery Point Objective)** | **≤ 24 hours** (standard daily backup) / **≤ 6 hours** (end-of-term peak schedule) | Grounded directly in `scripts/backup-postgres.sh` cadence (no multi-region streaming replication in Cycle II) |
| **RTO (Recovery Time Objective)** | **≤ 30 minutes** (single-VM Docker Compose recovery) | Grounded in measured 6s DB restore + ~3–5 min container boot/healthcheck + ~5 min reconciliation & smoke verification + operator margin |

### Canonical Restoration Sequence

1. **Freeze ingress:** Keep `api-gateway` (`:8080`) and reverse proxy (`edge-https`) stopped or in maintenance mode so no writes occur during partial restoration.
2. **Restore PostgreSQL databases in dependency order:**
   `identity_db` → `student_db` → `classroom_db` → `activity_db` → `grade_db` → `notification_db`
3. **Run read-only reconciliation before opening traffic:**
   ```bash
   ./scripts/reconcile-academic-data.sh
   ```
   Confirm `0` orphaned cross-service references, `0` overbooked classrooms, `0` duplicate active enrollments, and `0` grades missing `grade_history`.
4. **Start RabbitMQ broker** (`rabbitmq:3-management`) and verify healthy AMQP port `5672` (`rabbitmq-diagnostics -q ping`).
5. **Start Spring Boot services in dependency order** (each runs Flyway validation `ddl-auto=validate` on boot):
   1. `identity-service` (`:8085`)
   2. `student-service` (`:8081`)
   3. `classroom-service` (`:8082`)
   4. `activity-service` (`:8083`)
   5. `grade-service` (`:8084`) — `OutboxRelayWorker` automatically drains any `PENDING` outbox rows once RabbitMQ is reachable
   6. `notification-service` (`:8086`) — consumes pending events idempotently via `uk_notifications_event_id`
6. **Reopen ingress & run smoke checks:** Start `api-gateway` (`:8080`) and `frontend` / `edge-https`, verify `GET /gateway/health`, test manager login, student report card read, and calendar read.

---

## 5. Operational DR Runbooks & Exercise Cadence (`#88`)

### Runbook A — Accidental Table Drop / Bad Schema Migration
1. Stop the affected microservice immediately to halt new writes.
2. Run `./scripts/restore-drill.sh --disposable --backup-dir <latest_verified_backup>` to confirm the target backup is healthy.
3. Restore the affected database from the verified encrypted archive (or full 6-DB snapshot if cross-service IDs diverged).
4. Roll back the microservice to the previous immutable container image tag (matching the restored Flyway schema version).
5. Run `./scripts/reconcile-academic-data.sh`, reopen traffic, and record an incident post-mortem.

### Runbook B — Complete Host / Volume Loss
1. Provision clean compute + storage via Terraform (`infra/terraform/`, Sprint 26 `#73`).
2. Fetch latest verified encrypted backup set + external passphrase from secret manager.
3. Follow the **Canonical Restoration Sequence** (Section 4) end-to-end.
4. Rotate `APP_JWT_SECRET` and database credentials if host compromise is suspected.

### Controlled Recovery Exercise Schedule
- **Every CI push:** Automated Flyway `V1/V2` + `ddl-auto=validate` PostgreSQL 16 verification across all 6 services (`testcontainers-integration` job) + DR script syntax/ShellCheck verification.
- **Monthly (pre-pilot / pilot):** Run `./scripts/test-dr-pipeline.sh` (or `./scripts/restore-drill.sh --disposable` against the latest staging backup) and log elapsed seconds here.
- **Quarterly:** Full tabletop + disposable end-to-end recovery drill verifying RPO/RTO compliance and secret rotation readiness.

---

## 6. Academic Data Consistency & Reconciliation Runbook (`#90`)

### Verified PostgreSQL 16 Concurrency & Integrity Invariants
- **Enrollment uniqueness & classroom capacity (no overbooking):** `EnrollmentService.create` acquires a pessimistic row lock (`SELECT ... FOR UPDATE`) on `classrooms` + enforces `uk_enrollments_active_student_period`. Verified under concurrent PostgreSQL 16 threads in `ClassroomPostgresTCIT`.
- **Optimistic locking on grades:** `Grade.@Version` + explicit `expectedVersion` check returns `409 Conflict` on stale concurrent updates while preserving `grade_history` immutability. Verified on PostgreSQL 16 in `GradePostgresTCIT`.
- **Duplicate daily attendance prevention:** `uk_attendance_sessions_scope_key` (`assignmentId:date`) and `uk_attendance_records_session_student` guarantee zero duplicate sessions/records under concurrent classroom roll calls. Verified on PostgreSQL 16 in `ClassroomPostgresTCIT`.
- **Closed academic period & diary immutability:** Closed periods block new enrollments and attendance mutations (`400 Bad Request`); closed diaries block attendance/journal edits until explicitly reopened by a manager.
- **Read-only cross-service reconciliation:** [`scripts/reconcile-academic-data.sh`](../scripts/reconcile-academic-data.sh) executes with `PGOPTIONS="-c default_transaction_read_only=on"` across all 6 databases and flags any orphaned `student_id`, `classroom_id`, `academic_period_id`, `activity_id`, overbooked classrooms, duplicate active enrollments, or grades lacking `grade_history` rows.
