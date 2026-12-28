# EduTrack — Data Reliability & Disaster Recovery Plan (Sprint 28)

> **Parent Epic:** [#49 — Sprint 28: Data Reliability & Disaster Recovery](https://github.com/telicoscience/EduTrack-Microservices/issues/49) | **Milestone:** [Milestone 5](https://github.com/telicoscience/EduTrack-Microservices/milestone/5) | **Priority:** `P0`  
> **Mandatory Gate:** A minimum viable encrypted backup and verified restore pipeline (`#86`, `#87`, `#88`) **must** be established and proven in a disposable environment before any deployment holding persistent real academic data.

---

## 1. Current Data Architecture & Verified Risks

EduTrack uses a database-per-service PostgreSQL 16 topology (`identity_db`, `student_db`, `classroom_db`, `activity_db`, `grade_db`, `notification_db`) plus RabbitMQ (`edutrack.events` + `edutrack.notifications.dlq`).

### Verified Data Reliability Gaps
1. **Hibernate `ddl-auto=update` risk (proven live on 2026-12-27)**: Adding a non-nullable `boolean excused` column to `Grade.java` caused PostgreSQL to reject Hibernate's auto-DDL (`ERROR: column "excused" of relation "grades" contains null values`) on a populated `grade_db`, breaking `grade-service` reads until fixed with an explicit column default (`8f2caf4`). Versioned SQL migrations are strictly required.
2. **Zero automated backups or restore drills**: All 6 databases persist only in local Docker named volumes.
3. **Dual-write messaging risk**: `StudentEventPublisher`, `ActivityEventPublisher`, and `GradeEventPublisher` publish to RabbitMQ after JPA transactions without a Transactional Outbox, risking silent event loss if the broker is down or the JVM terminates between DB commit and AMQP publish.
4. **Cross-service eventual consistency**: Referential integrity across service boundaries relies on REST validation at write time; no automated reconciliation job currently detects orphaned IDs after partial failures or restores.

---

## 2. Planned Workstreams (Sprint 28)

| Task | Issue | Priority | SP | Key Deliverables |
| --- | --- | --- | --- | --- |
| **Versioned Database Migrations** | [#85](https://github.com/telicoscience/EduTrack-Microservices/issues/85) | P0 | 8 | Evaluate Flyway vs Liquibase (ADR), create V1 baselines for all 6 DBs preserving existing data, validate both fresh installs and upgrades from pre-migration schemas, switch runtime Hibernate to `ddl-auto=validate` |
| **Automated Encrypted Backups** | [#86](https://github.com/telicoscience/EduTrack-Microservices/issues/86) | P0 | 5 | Inventory all 6 DBs, define scheduled `pg_dump`/logical backup cadence, client/storage-side encryption, retention tiers, integrity checksums, and backup-failure alerting |
| **Disposable Restore Validation** | [#87](https://github.com/telicoscience/EduTrack-Microservices/issues/87) | P0 | 5 | Automated restore script into disposable PostgreSQL instances verifying row counts, academic history, grades (`GradeHistory`), attendance, and cross-service IDs; record actual recovery duration |
| **Disaster Recovery Runbook** | [#88](https://github.com/telicoscience/EduTrack-Microservices/issues/88) | P0 | 3 | Formal RPO/RTO targets, recovery priority tiers, explicit restoration order (`identity_db` → `student_db` → `classroom_db` → `activity_db` → `grade_db` → `notification_db` → RabbitMQ), step-by-step runbooks, and controlled exercise schedule |
| **Transactional Outbox Evaluation** | [#89](https://github.com/telicoscience/EduTrack-Microservices/issues/89) | P1 | 8 | Document dual-write failure modes, evaluate Transactional Outbox Pattern (ADR), define outbox table + relay + consumer `eventId` idempotency and DLQ replay checks |
| **Academic Data Consistency** | [#90](https://github.com/telicoscience/EduTrack-Microservices/issues/90) | P0 | 5 | Verify concurrency invariants under real PostgreSQL: enrollment capacity & duplicate prevention, optimistic locking (`@Version`) on grades, duplicate attendance prevention, closed-period & closed-diary immutability, and cross-service reconciliation audit script |

---

## 3. Proposed Service Restoration Order (To Be Validated in #88)

1. `identity_db` + `identity-service` (authentication backbone)
2. `student_db` + `student-service` (student & guardian identities)
3. `classroom_db` + `classroom-service` (turmas, periods, teachers, enrollments, calendar, attendance, diary)
4. `activity_db` + `activity-service` (assessments referencing classrooms/subjects/periods)
5. `grade_db` + `grade-service` (policies, grades, `GradeHistory`, report cards, analytics)
6. RabbitMQ broker + `notification_db` + `notification-service` (async consumer & notification feed)
7. `api-gateway` + `frontend` / `mobile` endpoints (public ingress reopened only after smoke verification)
