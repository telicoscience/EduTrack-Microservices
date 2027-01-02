# EduTrack — Architecture Case Study: Microservices vs. Modular Monolith & Real Trade-Offs

> **Tracked Issue:** [#132 — Portfolio 03: Architecture case study](https://github.com/telicoscience/EduTrack-Microservices/issues/132) | **Parent Epic:** [#57 — Developer Portfolio & Engineering Evidence](https://github.com/telicoscience/EduTrack-Microservices/issues/57)  
> **Audience:** Staff/Senior Backend Engineers, Software Architects, and Technical Interviewers evaluating architectural judgment beyond textbook patterns.

---

## 1. Executive Thesis — Why This Case Study Exists

EduTrack runs **7 Spring Boot 3.5 microservices (Java 21)**, **6 isolated PostgreSQL 16 databases**, **RabbitMQ 3**, **React 19 (EduTrack Web)**, and **React Native + Expo (Boletim+ Mobile)** — built and maintained primarily by a **solo developer** with AI engineering assistance.

Any experienced interviewer will immediately ask the right question:

> *"If you were founding a 1-person EdTech startup tomorrow, would you really deploy 7 microservices and 6 databases on day one?"*

**Candid answer: No.** For a commercial solo startup racing to product-market fit, a **Spring Modulith / Modular Monolith** on a single PostgreSQL database with clear package boundaries would ship faster with ~70% less operational overhead. EduTrack intentionally adopted microservices as a **deliberate engineering laboratory and portfolio system** to confront real distributed-systems problems firsthand — cross-service authorization, partial failures, dual-write event loss, schema migrations across 6 databases, contract compatibility, and cloud cost ceilings — rather than merely reading about them.

This case study documents **what worked, what hurt, what real incidents taught us, and the concrete conditions under which a Modular Monolith wins over Microservices**.

---

## 2. Why Microservices Were Adopted (and Where They Pay Off)

EduTrack decomposed the school domain into 6 bounded contexts behind a single gateway ([`docs/architecture.md`](architecture.md), [`docs/academic-domain.md`](academic-domain.md), [`docs/diagrams/service-boundaries.mmd`](diagrams/service-boundaries.mmd)):

| Bounded Context | Service & Port | Owned DB | Why Isolated |
| --- | --- | --- | --- |
| Identity & Sessions | `identity-service` (`:8085`) | `identity_db` | Isolates BCrypt CPU load (`p99 = 611.77 ms` under k6), refresh session rotation, lockout policy, and JWT signing |
| People & LGPD PII | `student-service` (`:8081`) | `student_db` | Concentrates minors' PII (`cpf`), guardian N:M revocation, LGPD access audit logs, export & anonymization |
| Academic Structure & Daily Ops | `classroom-service` (`:8082`) | `classroom_db` | Owns classrooms, periods, enrollments, attendance, lesson journals, BNCC plans, Educacenso `2026-v1`, transport & dropout reports |
| Assessments | `activity-service` (`:8083`) | `activity_db` | Clean lifecycle (`DRAFT`/`PUBLISHED`/`CLOSED`/`CANCELLED`) decoupled from grade computation |
| Grading, Analytics & Official PDFs | `grade-service` (`:8084`) | `grade_db` | High-integrity `BigDecimal` calculation engine, `@Version` optimistic locking, immutable `GradeHistory`, Transactional Outbox, PDF/UA-1 documents |
| Async Delivery & Family Feed | `notification-service` (`:8086`) | `notification_db` | Absorbs RabbitMQ bursts, retries, DLQ isolation, and read-receipt fan-out without slowing teacher grade entry |
| Edge Routing | `api-gateway` (`:8080`) | Stateless | Single `/api/*` entry point, CORS, `X-Correlation-Id`, HSTS/security headers, structured `503` mapping |

### Genuine Benefits Observed
1. **Blast-radius isolation:** RabbitMQ broker glitches or `notification-service` restarts never block a teacher saving attendance or grades.
2. **Independent security & PII boundaries:** Only `student-service` stores raw CPF and LGPD offboarding audit logs (`V3__data_access_audit_logs.sql`); downstream services reference only numeric `studentId` values and receive masked/minimized projections.
3. **Workload isolation:** CPU-bound BCrypt logins in `identity-service` do not starve HikariCP connection pools in `classroom-service` or `grade-service` (verified in k6 load testing, [`docs/quality-engineering-roadmap.md`](quality-engineering-roadmap.md) §8).

---

## 3. Balanced Comparison: Microservices vs. Modular Monolith (Solo / Small Team)

| Dimension | EduTrack Today (7 Microservices + 6 DBs) | Alternative: Spring Modulith / Modular Monolith (1 App + 1 DB) | Winner for a Solo / 3-Dev Team |
| --- | --- | --- | --- |
| **Local RAM Footprint** | `~1.48 GB` RSS across 7 JVMs + 6 PG containers + RabbitMQ (measured in `#95`) | `~350–500 MB` RSS for 1 JVM + 1 PG container | **Modular Monolith** |
| **Cross-Domain Joins & Reports** | Requires REST calls across `student`, `classroom`, `activity`, `grade` + client-side aggregation or explicit orchestration | Single SQL `JOIN` / `@Transactional(readOnly = true)` query | **Modular Monolith** |
| **Schema & Data Consistency** | 16 Flyway SQL files across 6 DBs; no cross-DB FKs; requires `scripts/reconcile-academic-data.sh` & Transactional Outbox | Single Flyway sequence + native ACID FKs across modules | **Modular Monolith** |
| **Auth / Shared Code** | Near-identical `JwtTokenVerifier` & `JwtAuthenticationFilter` copied across 5 services (consciously accepted in [`docs/technical-debt-register.md`](technical-debt-register.md) to avoid a coupled shared library) | Defined once in one security module | **Modular Monolith** |
| **CI Build & Test Matrix** | 17 GitHub Actions jobs (7 Maven builds + 6 Testcontainers suites + Web + Mobile + Scripts) | 1 Maven build + 1 Testcontainers PostgreSQL container | **Modular Monolith** |
| **Independent Scaling & Fault Isolation** | Can scale `identity-service` (BCrypt CPU) or isolate `notification-service` (RabbitMQ consumer) independently | Entire JVM scales/restarts together | **Microservices** (at multi-school scale) |
| **Independent Team Autonomy** | Separate deploy pipelines per domain team | Requires coordination on shared release cadence | **Microservices** (for > 15–20 engineers) |
| **Cloud Cost (Demo / Early Pilot)** | `~$33.40/mo` consolidated EC2 (or `~$195–240/mo` managed ECS+RDS, [ADR 0007](adr/0007-cloud-deployment-architecture.md)) | `~$15–25/mo` single small VM or PaaS container + 1 DB | **Modular Monolith** |

**Rule of Thumb Adopted:** If EduTrack were rebuilt purely to maximize time-to-market for a single school, start with **Spring Modulith** enforcing strict module boundaries + logical DB schemas, and extract `identity-service`, `grade-service`, or `notification-service` only when team size, compliance isolation, or measured scaling bottlenecks demand it.

---

## 4. Data Ownership & Zero Cross-Database Joins

EduTrack enforces strict **database-per-service** discipline:
- Zero JPA `@ManyToOne` relationships cross microservice boundaries.
- Cross-service references store service-owned scalar IDs (`studentId`, `classroomId`, `activityId`, `academicPeriodId`) validated synchronously via Spring `RestClient` contracts (`docs/contracts/openapi/` — 92 paths, 99 schemas).
- Every database uses **Flyway** (`16` SQL migrations across `V1`–`V5`, [ADR 0005](adr/0005-database-migrations-flyway.md)) with `spring.jpa.hibernate.ddl-auto=validate` verified against real PostgreSQL 16 on every CI push (`testcontainers-integration`).
- Nullable unique keys (`active_relationship_key`, `active_student_period_key`, `active_replaces_key`) enforce uniqueness strictly for `ACTIVE` rows while preserving immutable historical `REVOKED`/`TRANSFERRED`/`CANCELLED` audit rows.

---

## 5. Distributed Consistency Patterns Used in Production Paths

Without two-phase commit (2PC), EduTrack combines five complementary consistency mechanisms:

1. **Pessimistic Row Locking (`PESSIMISTIC_WRITE`) for Capacity Invariants:** `EnrollmentService` and `NetworkEnrollmentService` lock the target `Classroom` row (`SELECT ... FOR UPDATE`) before verifying seat capacity, preventing overbooking under concurrent enrollments (verified under 4-thread PostgreSQL 16 concurrency in `ClassroomPostgresTCIT`).
2. **Optimistic Locking (`@Version`) for Concurrent Grade Edits:** `Grade` carries JPA `@Version` plus explicit `expectedVersion` validation, returning `409 Conflict` on stale writes so a teacher never silently overwrites a newer grade (verified in `GradePostgresTCIT`).
3. **Client-Provided `Idempotency-Key` & `207 Multi-Status` Partial Batching:** `POST /grades` honors `Idempotency-Key` for safe retries (crucial for Boletim+ offline-first replay, [ADR 0009](adr/0009-boletim-plus-offline-first.md)). `GradeBatchService` intentionally executes **outside** a single `@Transactional` wrapper, delegating each row to `GradeService` so 1 invalid score does not roll back 29 valid grades.
4. **Polling Transactional Outbox ([ADR 0006](adr/0006-transactional-outbox-pattern.md)):** `grade-service` persists `OutboxEvent` (`V2__outbox_events.sql`) inside the **exact same PostgreSQL transaction** as `grades` + `grade_history`. `OutboxRelayWorker` relays pending rows to RabbitMQ `edutrack.events` with exponential backoff, eliminating dual-write loss when RabbitMQ is transiently down.
5. **Read-Only Cross-Service Reconciliation:** [`scripts/reconcile-academic-data.sh`](../scripts/reconcile-academic-data.sh) runs with `default_transaction_read_only=on` across all 6 databases to detect any orphaned `student_id`, `classroom_id`, `activity_id`, overbooked classroom, or grade missing `grade_history`.

---

## 6. Synchronous REST vs. Asynchronous RabbitMQ Boundaries

| Interaction | Transport | Why This Choice | Failure Handling |
| --- | --- | --- | --- |
| Authorization & Ownership (`student`, `guardian`, `teacher` scope) | **Sync REST** (`RestClient` + Bearer JWT passthrough) | Revoking a guardian link must deny report-card access **immediately** (`403`), not eventually | Downstream outage maps to `ExternalServiceUnavailableException` (`503`) — fail closed, never skip auth |
| Pre-Write Reference Validation (student exists, period is open, teacher assigned) | **Sync REST** | Prevents creating orphan grades/activities for closed periods or unassigned classes | `503` blocks write cleanly with zero-row PostgreSQL rollback (tested in `*TCIT`) |
| Notifications (`student.created`, `activity.created`, `grade.created`, `grade.published`, `attendance.absent`) | **Async RabbitMQ** (`edutrack.events` TopicExchange) | Family alerts tolerate 1–2s eventual consistency and must never slow teacher saves | Outbox + `eventId` DB uniqueness (`uk_notifications_event_id`) + 3 exponential retries + DLQ (`edutrack.notifications.dlq`) |

---

## 7. Infrastructure Cost Realities ([ADR 0007](adr/0007-cloud-deployment-architecture.md))

Running microservices carelessly in the cloud creates a disproportionate fixed-cost floor ("microservices tax"):

| Deployment Option (`us-east-1`) | Est. Monthly Cost (24/7) | Est. Monthly Cost (12h/day Demo) | Architectural Verdict |
| --- | ---: | ---: | --- |
| **Option A (Selected):** 1 × EC2 `t3.medium` (4 GiB) + Docker Compose + 1 consolidated PostgreSQL 16 (6 isolated logical DBs) | **~$33.40/mo** | **~$20.02/mo** | Fits **≤ USD 35/mo** ceiling; preserves logical DB-per-service isolation; single-command `terraform destroy` |
| **Option B (Deferred):** Managed ECS Fargate (7 services) + RDS + Amazon MQ + ALB + NAT | **~$195–240/mo** | — | 6–7× higher cost for identical demo functionality |
| **Option C (Deferred):** Managed Kubernetes (EKS) + 2 nodes + RDS + ALB | **~$260–320/mo** | — | Unjustifiable control-plane overhead for a solo maintainer |

Notice the pragmatic compromise in Option A: **logical** database-per-service isolation (6 separate databases, 6 separate roles, 6 separate Flyway histories) is preserved on **1 physical PostgreSQL 16 server** in demo deployment (`docker-compose.demo.yml`), saving ~500 MB RAM and avoiding 6 RDS instances.

---

## 8. Candid Lessons Learned from Real EduTrack Incidents

These five real failures occurred during EduTrack's development and permanently shaped the platform:

1. **Issue `#44` — Cascading Partial Failure & Missing `.env` Loading (commit `d84a1dc`, merged `cdeee06`):**
   - *What broke:* A signed-in teacher opening Attendance saw `"Authentication required"`.
   - *Root causes:* (a) `classroom-service` lacked `spring.config.import=optional:file:../.env[.properties]`, causing a JWT secret mismatch against `identity-service`; (b) `TeacherWorkspacePage.jsx` used `Promise.all()`, so one failing service blocked unrelated tabs (Attendance).
   - *Fix & lesson:* Added `.env` import parity across all 7 services and switched the workspace loader to `Promise.allSettled()` with distinct `401` (expired session) vs. `403` (missing permission) handling.
2. **H2 Hid a Real PostgreSQL DDL Upgrade Failure + Misleading HTTP `401` (commit `8f2caf4`, merged `df95fc3`):**
   - *What broke:* Adding `boolean excused` (`nullable = false`) passed all H2 tests (fresh empty tables) but crashed on a populated PostgreSQL database (`ADD COLUMN excused boolean not null` fails without a default), and Spring Security intercepted Tomcat's `/error` dispatch, turning an HTTP `500` into a deceptive `401 Unauthorized`.
   - *Fix & lesson:* Added explicit `columnDefinition = "boolean default false"`, permitted `DispatcherType.ERROR` in `SecurityConfig`, replaced `ddl-auto=update` with **Flyway + `ddl-auto=validate`** (Sprint 28 `#85`), and added **Testcontainers PostgreSQL 16** suites to CI (Sprint 29 `#91`).
3. **Maven Central HTTP `429 Too Many Requests` in Parallel CI (commits `bde0cdc`, `8a143ba`; [`docs/postmortems/2026-12-maven-central-http-429.md`](postmortems/2026-12-maven-central-http-429.md)):**
   - *What broke:* 7 concurrent Maven matrix jobs burst-downloading dependencies tripped Maven Central rate limits.
   - *Fix & lesson:* Capped `max-parallel: 4`, enabled `cache: maven`, and added bounded 3-attempt exponential backoff **strictly around `./mvnw dependency:go-offline`** while keeping `./mvnw test` unretried so deterministic test failures are never masked.
4. **Dual-Write Notification Loss Risk (`#89`, [ADR 0006](adr/0006-transactional-outbox-pattern.md)):**
   - *What was wrong:* Direct `rabbitTemplate.convertAndSend(...)` inside `GradeService` silently dropped `grade.published` events whenever RabbitMQ restarted.
   - *Fix & lesson:* Implemented a lightweight Polling Transactional Outbox (`V2__outbox_events.sql` + `OutboxRelayWorker`) with zero extra infrastructure (no Kafka/Debezium needed).
5. **DRAFT Grade Leak in Official Final Minutes Caught by Integration Testing (commit `b9b4421`, `#143`):**
   - *What broke:* While building `SchoolDocumentService`, `FINAL_MINUTES` initially included `"PROVISIONAL"` report rows that contained unpublished `DRAFT` grades.
   - *Fix & lesson:* `SchoolDocumentIssuanceIntegrationTest` caught the leak before commit; `FINAL_MINUTES` was locked strictly to `"FINAL".equals(row.publicationStatus())`, reinforcing that legal/official document generators require negative-case integration tests for draft/revoked states.

---

## 9. Review & Evolution Triggers

Re-evaluate EduTrack's architecture when any of these concrete triggers occur:
- **Shared Security Starter:** Introduce a Maven parent POM / internal `edutrack-security-starter` once JWT verification logic diverges across services (currently tracked in [`docs/technical-debt-register.md`](technical-debt-register.md)).
- **Managed Cloud Migration:** Graduate from single-EC2 Option A to managed RDS + horizontal `identity-service` / `grade-service` replicas when active school usage exceeds ~50 concurrent morning logins/sec or > 3 concurrent schools require multi-AZ SLAs.
- **Multi-Tenant Isolation:** Follow [ADR 0004](adr/0004-multi-school-isolation.md) and [`docs/product-strategy.md`](product-strategy.md) before onboarding independent paying institutions on shared infrastructure.
