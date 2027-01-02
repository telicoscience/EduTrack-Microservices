# EduTrack — Technical Interview Preparation & Hands-On Mastery Roadmap

> **Tracked Issue:** [#134 — Portfolio 05: Technical interview preparation and hands-on mastery checklist](https://github.com/telicoscience/EduTrack-Microservices/issues/134)  
> **Parent Epic:** [#57 — Developer Portfolio & Engineering Evidence](https://github.com/telicoscience/EduTrack-Microservices/issues/57)  
> **Goal:** Ensure the project owner can explain, debug, extend, and defend every engineering decision in EduTrack independently during senior-level technical interviews.

---

## How to Use This Guide

Work through one topic per study session:
1. Open the cited **Relevant Source Files** in the repository.
2. Answer the **Recruiter / Interview Questions** aloud without reading notes.
3. Complete the **Practical Exercise** and **Debugging Exercise** locally.
4. Attempt the **Small Implementation Challenge** on a scratch branch (without committing unless scheduled).
5. Check off **Concepts to Explain Independently** only when you can whiteboard them from memory.

---

## 1. Java & Object-Oriented Programming
- **Relevant source files**: `grade-service/src/main/java/br/com/telico/grade_service/service/GradeCalculationEngine.java`, `grade-service/src/main/java/br/com/telico/grade_service/model/Grade.java`, `classroom-service/src/main/java/br/com/telico/classroom_service/model/SchoolCalendarEvent.java`
- **Recruiter questions**: Why use `BigDecimal` instead of `double` for academic scores and weights? How do Java records and enums strengthen DTOs and domain invariants?
- **Practical exercise**: Trace how `GradeCalculationEngine` distinguishes `null` (pending), `0.00` (zero), and `excused = true` (excluded from denominator).
- **Debugging exercise**: Introduce a floating-point rounding discrepancy in a scratch unit test and verify how `BigDecimal` + `RoundingMode.HALF_UP` prevents grade drift.
- **Small implementation challenge**: Add a pure Java value object `WeightedScore` encapsulating score, weight, and max score validation.
- **Explain independently**: Value semantics, immutability, `BigDecimal` scale/rounding, Java 21 records & pattern matching, encapsulation of domain invariants.

## 2. Spring Boot
- **Relevant source files**: `grade-service/src/main/java/br/com/telico/grade_service/GradeServiceApplication.java`, `classroom-service/src/main/resources/application.properties`, `grade-service/src/main/java/br/com/telico/grade_service/exception/GlobalExceptionHandler.java`
- **Recruiter questions**: How does Spring Boot auto-configuration work? What is the lifecycle of an HTTP request through Tomcat, filters, `DispatcherServlet`, and `@RestControllerAdvice`?
- **Practical exercise**: Inspect `spring.config.import=optional:file:../.env[.properties]` across all 7 services and trace how environment overrides work.
- **Debugging exercise**: Review commit `d84a1dc` (Issue #44) where a missing `spring.config.import` caused JWT signature mismatch in `classroom-service`.
- **Small implementation challenge**: Create an `application-prod.properties` skeleton that fails fast when `APP_JWT_SECRET` is unset (previewing `#69`).
- **Explain independently**: Auto-configuration, externalized property precedence, profiles (`local`/`test`/`prod`), servlet filters vs Spring MVC interceptors vs `@RestControllerAdvice`.

## 3. Dependency Injection
- **Relevant source files**: `student-service/src/main/java/br/com/telico/student_service/service/StudentService.java`, `grade-service/src/main/java/br/com/telico/grade_service/service/GradeBatchService.java`
- **Recruiter questions**: Why prefer constructor injection over field `@Autowired`? How does constructor injection improve unit testability without starting a Spring context?
- **Practical exercise**: Compare `GradeCalculationEngineTest` (pure unit test) vs `GradeAndReportCardIntegrationTest` (`@SpringBootTest`).
- **Debugging exercise**: Inspect how `StudentService` overloaded constructors caused bean ambiguity until `@Autowired` disambiguated the primary constructor.
- **Small implementation challenge**: Refactor a mock-heavy test to instantiate a service directly via constructor injection with plain fakes/mocks.
- **Explain independently**: Inversion of Control (IoC), bean scopes (singleton vs prototype), circular dependency pitfalls, constructor vs setter vs field injection.

## 4. JPA & Hibernate
- **Relevant source files**: `grade-service/src/main/java/br/com/telico/grade_service/model/Grade.java`, `classroom-service/src/main/java/br/com/telico/classroom_service/model/Enrollment.java`, `student-service/src/main/java/br/com/telico/student_service/model/GuardianStudentRelationship.java`
- **Recruiter questions**: What is the difference between `@Version` optimistic locking and pessimistic locking? Why is `spring.jpa.hibernate.ddl-auto=update` dangerous in production?
- **Practical exercise**: Inspect commit `8f2caf4` (`@Column(nullable = false, columnDefinition = "boolean default false")`) and explain why PostgreSQL rejected `ADD COLUMN excused boolean not null` on populated rows.
- **Debugging exercise**: Reproduce an `ObjectOptimisticLockingFailureException` in a test by loading the same `Grade` twice and updating both, verifying HTTP `409 Conflict`.
- **Small implementation challenge**: Write a Spring Data JPA `@Query` projection DTO to avoid loading unused entity columns or triggering N+1 queries.
- **Explain independently**: Persistence context, dirty checking, lazy vs eager fetching, N+1 problem, optimistic locking (`@Version`), why Flyway replaces `ddl-auto=update`.

## 5. Transactions
- **Relevant source files**: `grade-service/src/main/java/br/com/telico/grade_service/service/GradeBatchService.java`, `classroom-service/src/main/java/br/com/telico/classroom_service/service/EnrollmentService.java`, `classroom-service/src/main/java/br/com/telico/classroom_service/service/ClassReportService.java`
- **Recruiter questions**: Why does `GradeBatchService` intentionally avoid a single `@Transactional` wrapper around the whole batch? How does `@Transactional(readOnly = true)` help supervision reports?
- **Practical exercise**: Trace how `POST /grades/batch` delegates each item to `GradeService` so one invalid row does not roll back 29 valid grades (`207 Multi-Status`).
- **Debugging exercise**: Explain why self-invocation (`this.saveOne()`) bypasses Spring AOP `@Transactional` proxies and why batch orchestration lives in a separate Spring bean.
- **Small implementation challenge**: Write a test verifying that a runtime exception inside an enrollment transfer rolls back both the old and new enrollment updates atomically.
- **Explain independently**: ACID properties, Spring AOP proxy boundaries, propagation levels (`REQUIRED`, `REQUIRES_NEW`), rollback rules for checked vs unchecked exceptions, read-only transactions.

## 6. PostgreSQL
- **Relevant source files**: `docker-compose.yml`, `classroom-service/src/main/java/br/com/telico/classroom_service/model/SchoolCalendarEvent.java`, `student-service/src/main/java/br/com/telico/student_service/model/GuardianStudentRelationship.java`
- **Recruiter questions**: How does a nullable unique key (`activeReplacesKey`, `activeRelationshipKey`) enforce uniqueness only for active rows while preserving historical cancelled/revoked records?
- **Practical exercise**: Connect to local `edutrack-grade-db` (`psql`) and run `\d grades` and `EXPLAIN ANALYZE` on a filtered grade query.
- **Debugging exercise**: Trigger a unique constraint violation (`SQLState 23505`) and trace how `GlobalExceptionHandler` translates `DataIntegrityViolationException` to HTTP `409`.
- **Small implementation challenge**: Design a composite index for `grades(classroom_id, academic_period_id, subject_id)` and compare `EXPLAIN` plans before/after on 1,000 synthetic rows.
- **Explain independently**: B-Tree indexes, unique constraints & NULL semantics in PostgreSQL, isolation levels (`READ COMMITTED` default), connection pooling (HikariCP), MVCC.

## 7. REST APIs
- **Relevant source files**: `docs/endpoints.md`, `grade-service/src/main/java/br/com/telico/grade_service/controller/GradeController.java`, `api-gateway/src/main/resources/application.properties`, `scripts/check-openapi-contracts.py`
- **Recruiter questions**: When should an endpoint return `200`, `201`, `207`, `400`, `401`, `403`, `404`, `409`, or `503`? How does `Idempotency-Key` make `POST /grades` safe to retry?
- **Practical exercise**: Send the same `POST /grades` request twice with an identical `Idempotency-Key` header via `curl` and verify identical resource ID and zero duplicates.
- **Debugging exercise**: Explain why a 500 error in `grade-service` previously surfaced as `401 Unauthorized` on `/error` before `DispatcherType.ERROR` was permitted (`8f2caf4`).
- **Small implementation challenge**: Add a contract check verifying an OpenAPI `/v3/api-docs` JSON document contains expected status codes and bearer security schemes.
- **Explain independently**: REST resource modeling, idempotency vs safety, HTTP status code semantics, pagination/filtering, CORS preflight (`OPTIONS`) & custom headers (`Idempotency-Key`).

## 8. JWT & RBAC
- **Relevant source files**: `identity-service/src/main/java/br/com/telico/identity_service/security/JwtTokenService.java`, `grade-service/src/main/java/br/com/telico/grade_service/security/SecurityConfig.java`, `docs/identity-and-access.md`, `docs/guardian-access-policy.md`
- **Recruiter questions**: What is the difference between authentication (`401`) and authorization (`403`)? Why can't a pure stateless JWT be revoked immediately without server-side state?
- **Practical exercise**: Decode a local EduTrack JWT payload (base64url) and trace how `studentId`, `guardianId`, `teacherId`, and `role` claims authorize requests across services.
- **Debugging exercise**: Revoke a guardian-student link in `student-service` and verify that the guardian's existing valid JWT immediately receives `403` on report cards.
- **Small implementation challenge**: Sketch the revocation architecture for Sprint 25 (`#67`), comparing short-lived access tokens + refresh token table vs JWT denylist.
- **Explain independently**: HS256 vs RS256 signing, stateless JWT trade-offs, BCrypt salting & work factor, RBAC vs resource ownership checks, shared-device storage risks (`localStorage` vs memory vs HttpOnly cookies).

## 9. RabbitMQ
- **Relevant source files**: `grade-service/src/main/java/br/com/telico/grade_service/messaging/GradeEventPublisher.java`, `grade-service/src/main/java/br/com/telico/grade_service/messaging/OutboxRelayWorker.java`, `notification-service/src/main/java/br/com/telico/notification_service/messaging/NotificationEventConsumer.java`, `notification-service/src/main/java/br/com/telico/notification_service/messaging/NotificationEventProcessor.java`, `docs/messaging-and-notifications.md`
- **Recruiter questions**: How does a Topic Exchange route `grade.published` vs `grade.created`? Why is consumer idempotency (`eventId`) mandatory under at-least-once delivery?
- **Practical exercise**: Open RabbitMQ Management (`http://localhost:15672`), inspect `edutrack.events`, `edutrack.notifications.queue`, and `edutrack.notifications.dlq`, and publish a test event.
- **Debugging exercise**: Simulate a malformed JSON message to observe retry backoff and dead-letter routing into `edutrack.notifications.dlq`.
- **Small implementation challenge**: Whiteboard the Transactional Outbox Pattern (`#89`) showing how `grade-service` avoids losing `grade.published` if RabbitMQ crashes right after DB commit.
- **Explain independently**: Exchanges/queues/bindings, at-least-once vs at-most-once delivery, acknowledgments (ACK/NACK), exponential retry, DLX/DLQ, idempotent consumers, Transactional Outbox.

## 10. React
- **Relevant source files**: `frontend/src/pages/TeacherWorkspacePage.jsx`, `frontend/src/components/ClassAttendancePanel.jsx`, `frontend/src/components/ClassGradeGrid.jsx`, `frontend/src/api/client.js`
- **Recruiter questions**: Why did switching `Promise.all` to `Promise.allSettled` fix Issue #44 in `TeacherWorkspacePage.jsx`? Why did React 19 ESLint flag `setState` inside `useEffect`?
- **Practical exercise**: Trace `sharedLessonDate` state lifting between `ClassAttendancePanel` and `ClassLessonJournalPanel` in `TeacherWorkspacePage.jsx`.
- **Debugging exercise**: Use browser DevTools Network tab to force a `403` on `/grades` and verify Attendance remains fully functional while Grades shows an isolated permission banner.
- **Small implementation challenge**: Add a keyboard shortcut or accessible focus target to a form error summary and verify with `npm test`.
- **Explain independently**: React reconciliation & state lifting, `Promise.all` vs `Promise.allSettled`, controlled vs uncontrolled inputs, effect pitfalls, SPA routing & auth state hygiene.

## 11. React Native (Expo)
- **Relevant source files**: `mobile/src/screens/LoginScreen.js`, `mobile/src/screens/GuardianDependentsScreen.js`, `mobile/src/screens/TeacherGradesScreen.js`, `mobile/src/screens/FamilyCommunicationsScreen.js`, `mobile/src/offline/syncEngine.js`, `mobile/src/offline/attendanceQueue.js`, `mobile/src/offline/gradeDraftQueue.js`, `docs/boletim-plus-mobile.md`, `docs/offline-first-roadmap.md`
- **Recruiter questions**: How does React Native differ from React DOM in rendering, styling, and navigation? Why must guardian dependent switching clear state synchronously?
- **Practical exercise**: Run Boletim+ in Expo Web (`http://localhost:8088`) and trace how `EXPO_PUBLIC_API_GATEWAY_URL` resolves endpoints for web vs Android emulator (`10.0.2.2`).
- **Debugging exercise**: Diagnose the local `mobile/` ESLint version mismatch noted in `#62` and inspect `mobile/package.json` dependency constraints.
- **Small implementation challenge**: Design the local SQLite schema and sync queue table for offline attendance in Sprint 32 (`#109`, `#111`).
- **Explain independently**: Expo managed workflow vs native builds, secure mobile storage (`expo-secure-store`), offline-first conflict detection, touch targets & TalkBack/VoiceOver accessibility.

## 12. Docker
- **Relevant source files**: `docker-compose.yml`, `docker-compose.full.yml`, `grade-service/Dockerfile`, `frontend/Dockerfile`, `deploy/nginx/edutrack-https.conf`
- **Recruiter questions**: Why use multi-stage Docker builds and non-root users for Spring Boot services? What is the difference between a Docker image, container, and named volume?
- **Practical exercise**: Inspect `grade-service/Dockerfile` and run `docker compose -f docker-compose.full.yml config` to see the resolved network and environment graph.
- **Debugging exercise**: Simulate a service starting before PostgreSQL is ready and trace how `depends_on` with `condition: service_healthy` prevents crash loops.
- **Small implementation challenge**: Add a container `HEALTHCHECK` and JVM memory limit (`-XX:MaxRAMPercentage=75.0`) to a scratch Dockerfile (previewing `#74`).
- **Explain independently**: Layer caching, multi-stage builds, non-root runtime security, bridge networking & DNS service discovery, volumes vs bind mounts, container resource limits.

## 13. CI/CD
- **Relevant source files**: `.github/workflows/ci.yml`, `scripts/edutrack.sh`
- **Recruiter questions**: Why is `fail-fast: false` useful in a microservices test matrix? How do you handle transient registry throttling (Maven Central HTTP 429) without hiding real test bugs?
- **Practical exercise**: Read `.github/workflows/ci.yml` and identify every job, cache key, and missing gate (concurrency, ShellCheck, Testcontainers, Playwright, axe-core).
- **Debugging exercise**: Reproduce the `set -euo pipefail` + `((elapsed++))` exit-code-1 bug in `scripts/edutrack.sh:85` inside an isolated bash subshell.
- **Small implementation challenge**: Write a small bash wrapper demonstrating bounded exponential backoff solely around `./mvnw dependency:go-offline`, keeping `./mvnw test` unretried (`#64`).
- **Explain independently**: Build reproducibility (`npm ci`, Maven wrapper), dependency caching, workflow concurrency cancellation, staging promotion & rollback strategies.

## 14. AWS (IaC Codified — Sprint 26)
- **Relevant source files**: `docs/cloud-deployment-roadmap.md`, `docs/adr/0007-cloud-deployment-architecture.md`, `deploy/README.md`, `docker-compose.demo.yml`, `infra/terraform/modules/compute/main.tf`, `infra/terraform/modules/finops/main.tf`
- **Recruiter questions**: For a solo-maintained 7-microservice demo, when does a single EC2 instance + Docker Compose beat ECS Fargate + RDS on cost vs operational complexity?
- **Practical exercise**: Walkthrough the monthly AWS cost breakdown in `docs/adr/0007-cloud-deployment-architecture.md` comparing 1 EC2 `t3.medium` (`~$33.40/mo`) vs 7 Fargate tasks + RDS PostgreSQL + ALB (`~$195–240/mo`).
- **Debugging exercise**: Trace which ports stay private inside `infra/terraform/modules/network/main.tf` (PostgreSQL `5433–5438`, RabbitMQ `5672/15672`, service ports `8081–8086`) vs public (`80`, `443`).
- **Small implementation challenge**: Inspect the least-privilege IAM backup policy in `infra/terraform/modules/compute/main.tf` and verify why static AWS access keys are never placed in `.env`.
- **Explain independently**: VPC public/private subnets, Security Groups vs NACLs, IAM instance profiles & SSM Session Manager vs SSH keys, TLS termination (`deploy/nginx/edutrack-demo-https.conf`), FinOps budget alerts & teardown discipline.

## 15. Terraform (Implemented — Sprint 26)
- **Relevant source files**: `infra/terraform/main.tf`, `infra/terraform/variables.tf`, `infra/terraform/outputs.tf`, `infra/terraform/versions.tf`, `infra/terraform/backend.tf.example`, `infra/terraform/README.md`
- **Recruiter questions**: Why must Terraform state never be committed to Git? How do remote state locking and `terraform plan` prevent accidental infrastructure destruction?
- **Practical exercise**: Trace how `infra/terraform/main.tf` composes `modules/network`, `modules/compute`, and `modules/finops` and how `Project = "edutrack"` tags guarantee auditable teardown.
- **Debugging exercise**: Explain what happens during configuration drift when someone edits a Security Group manually in the AWS console and then runs `terraform plan`.
- **Small implementation challenge**: Add a `terraform fmt -check` validation step or extend `infra/terraform/variables.tf` with a validation rule capping `monthly_budget_limit_usd <= 50`.
- **Explain independently**: Declarative IaC, remote state & locking, plan/apply/destroy lifecycle, drift detection, secret handling (`sensitive = true`, external secret managers).

## 16. Observability (Implemented — Sprint 27)
- **Relevant source files**: `docs/observability-roadmap.md`, `docs/sre-slos-and-error-budgets.md`, `api-gateway/src/main/java/br/com/telico/api_gateway/filter/CorrelationAndSecurityHeadersFilter.java`, `docker-compose.observability.yml`, `observability/prometheus/prometheus.yml`, `observability/prometheus/alerts.yml`, `observability/grafana/dashboards/01-platform-overview.json`, `observability/grafana/dashboards/07-academic-workflow-performance.json`, `scripts/validate-observability.py`
- **Recruiter questions**: What are the differences between metrics, structured logs, and distributed traces? How do SLIs, SLOs, and Error Budgets guide engineering prioritization?
- **Practical exercise**: Follow `X-Correlation-Id` from `CorrelationAndSecurityHeadersFilter` (`:8080/api/grades`) into downstream structured JSON logs (`api-gateway/src/main/resources/logback-spring.xml`) and Loki/Tempo configs.
- **Debugging exercise**: Run `python3 scripts/validate-observability.py` and trace how `04-database-health.json` (HikariCP) and `05-rabbitmq-operations.json` (DLQ/outbox) expose slow dependencies before teachers report timeouts.
- **Small implementation challenge**: Write a new PromQL burn-rate alert in a scratch copy of `observability/prometheus/alerts.yml` using `edutrack_grades_submitted_total` without introducing high-cardinality labels.
- **Explain independently**: Liveness vs readiness probes, RED/USE methods, cardinality explosion (why never put `studentId` in Prometheus labels!), MDC correlation IDs, W3C traceparent, blameless post-mortems (`docs/postmortems/2026-12-maven-central-http-429.md`).

## 17. Distributed Systems
- **Relevant source files**: `classroom-service/src/main/java/br/com/telico/classroom_service/client/StudentServiceClient.java`, `grade-service/src/main/java/br/com/telico/grade_service/client/`, `api-gateway/src/main/resources/application.properties`, `perf/edutrack-load.js`, `docs/architecture-case-study.md`
- **Recruiter questions**: How does EduTrack behave when `student-service` is down during an enrollment or grade save? Why return `503 Service Unavailable` instead of silently skipping validation?
- **Practical exercise**: Stop `student-service` locally and observe how `classroom-service` and `grade-service` handle unavailability via `ExternalServiceUnavailableException`, or inspect the zero-row rollback assertions in `classroom-service` and `grade-service` `*TCIT.java` suites.
- **Debugging exercise**: Trace cascading failure risks when `TeacherWorkspacePage` loads 4 microservices concurrently and review how `Promise.allSettled` (commit `d84a1dc`) isolates partial failures.
- **Small implementation challenge**: Review `perf/edutrack-load.js` and explain why `PUT /attendance/assignments/{id}/daily` showed a 1.08% concurrent first-insert race and how an idempotent upsert fixes it.
- **Explain independently**: Fallacies of distributed computing, synchronous vs asynchronous coupling, timeouts/retries/backoff, circuit breakers, graceful degradation, partial failure modes.

## 18. Data Consistency
- **Relevant source files**: `docs/academic-domain.md`, `docs/disaster-recovery-plan.md`, `docs/adr/0005-database-migrations-flyway.md`, `docs/adr/0006-transactional-outbox-pattern.md`, `grade-service/src/main/resources/db/migration/V2__outbox_events.sql`, `grade-service/src/main/java/br/com/telico/grade_service/service/GradeService.java`, `classroom-service/src/main/java/br/com/telico/classroom_service/service/EnrollmentService.java`, `scripts/reconcile-academic-data.sh`, `scripts/test-dr-pipeline.sh`
- **Recruiter questions**: Without cross-database foreign keys or 2PC distributed transactions, how does EduTrack preserve consistency across `student_db`, `classroom_db`, and `grade_db`?
- **Practical exercise**: Trace the complete lifecycle of a student enrollment (`PESSIMISTIC_WRITE`) and a grade publication (atomic `grades` + `grade_history` + `outbox_events` commit → `OutboxRelayWorker` → RabbitMQ → `notification-service` `uk_notifications_event_id`).
- **Debugging exercise**: Explain what happens if a student is anonymized under LGPD (`student-service` `V3__data_access_audit_logs.sql`) or a guardian link is revoked after grades are already stored in `grade_db`.
- **Small implementation challenge**: Inspect `scripts/reconcile-academic-data.sh` and `scripts/test-dr-pipeline.sh`, then add a new read-only invariant check for unlinked transport boarding events.
- **Explain independently**: Database-per-service trade-offs, Flyway `ddl-auto=validate`, strong vs eventual consistency, pessimistic vs optimistic locking, idempotency keys, Transactional Outbox vs CDC, point-in-time & 6-DB coordinated recovery.

## 19. Architectural Decisions
- **Relevant source files**: `docs/architecture-case-study.md`, `docs/adr/0001-web-mobile-strategy.md`, `docs/adr/0002-ai-exploration-decision.md`, `docs/adr/0005-database-migrations-flyway.md`, `docs/adr/0006-transactional-outbox-pattern.md`, `docs/adr/0007-cloud-deployment-architecture.md`, `docs/adr/0011-applied-educational-ai-governance.md`, `docs/adr/0012-school-transport-attendance-integration.md`, `docs/architecture.md`, `docs/product-strategy.md`
- **Recruiter questions**: If you started EduTrack again for a 1-person startup, would you choose 7 microservices or a modular monolith — and why? Why was Sprint 14 (AI) deferred and later governed with `app.ai.enabled=false`?
- **Practical exercise**: Walk through `docs/architecture-case-study.md` and summarize ADRs 0001, 0006, 0007, and 0011 (context, rejected alternatives, decision, consequences) in under 2 minutes each.
- **Debugging exercise**: Challenge one existing decision in EduTrack (e.g., duplicating `JwtTokenVerifier` across 5 services vs introducing a shared starter module, or 1 consolidated PG16 server in `docker-compose.demo.yml`) and defend both sides objectively.
- **Small implementation challenge**: Draft a new ADR outline evaluating whether EduTrack should introduce a shared Maven parent POM / `edutrack-security-starter` once a second developer joins.
- **Explain independently**: Bounded contexts (DDD), microservices vs modular monolith trade-offs, ADR discipline, YAGNI vs evolutionary architecture, aligning engineering roadmaps with user/product value (`"Less paperwork. More teaching."`).

---

## Automated Verification

Verify every single cited file path in this 19-topic mastery guide exists on `main`:

```bash
python3 scripts/verify-portfolio-links.py --check-backticks docs/learning-roadmap.md
```
