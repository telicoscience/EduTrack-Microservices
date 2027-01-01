# EduTrack — Quality Engineering & Performance Roadmap (Sprint 29)

> **Parent Epic:** [#50 — Sprint 29: Quality Engineering & Performance](https://github.com/telicoscience/EduTrack-Microservices/issues/50) | **Milestone:** [Milestone 6](https://github.com/telicoscience/EduTrack-Microservices/milestone/6) | **Priority:** `P1`  
> **Status:** In progress. See section 4 for the current web pipeline.

---

## 1. Historical Quality Baseline (Verified on `main` `df95fc3`)

| Layer | Current Automated Verification | Verified Gaps |
| --- | --- | --- |
| **Backend (7 services)** | **175 passing JUnit 5 / Spring Boot tests** (`identity`: 6, `student`: 27, `classroom`: 74, `activity`: 21, `grade`: 32, `notification`: 11, `api-gateway`: 4) in GitHub Actions CI | All domain service integration tests run against **H2**, not real PostgreSQL 16 or RabbitMQ; no JaCoCo coverage metrics or static analysis gates |
| **EduTrack Web (`frontend/`)** | ESLint (0 errors), **35 unit tests** (`node:test`), Vite production build in CI; Playwright E2E suites run manually locally | Playwright E2E suites and axe-core accessibility audits are **not yet wired into GitHub Actions CI** |
| **Boletim+ Mobile (`mobile/`)** | **13 unit tests** in CI | `expo lint` fails locally due to ESLint version mismatch; no native Android/iOS physical-device verification matrix |
| **API Contracts & Load** | OpenAPI Swagger UI exposed on 6 domain services | No automated OpenAPI diff/contract compatibility checks; zero load/performance benchmarks (p50/p95/p99) |

---

## 2. Planned Workstreams (Sprint 29)

| Task | Issue | Priority | SP | Key Deliverables |
| --- | --- | --- | --- | --- |
| **PostgreSQL & RabbitMQ Testcontainers** | [#91](https://github.com/telicoscience/EduTrack-Microservices/issues/91) | P1 | 8 | Real PostgreSQL 16 & RabbitMQ integration suites validating Flyway migrations (#85), unique constraints, optimistic locking, transaction rollbacks, and downstream `503` unavailability |
| **End-to-End Playwright CI** | [#92](https://github.com/telicoscience/EduTrack-Microservices/issues/92) | P1 | 5 | Inventory all Playwright specs, run critical teacher/manager/student/guardian journeys against disposable synthetic environments in GitHub Actions, archive screenshots/traces/HTML reports on failure, document flake triage |
| **Code Quality & JaCoCo** | [#93](https://github.com/telicoscience/EduTrack-Microservices/issues/93) | P2 | 5 | Configure JaCoCo reports per backend service, record honest baseline coverage, set realistic non-vanity quality thresholds for critical domain engines (`GradeCalculationEngine`, `AttendanceService`, `EnrollmentService`, security filters), evaluate SpotBugs/Checkstyle |
| **API Contract Testing** | [#94](https://github.com/telicoscience/EduTrack-Microservices/issues/94) | P1 | 5 | Inventory all REST & inter-service contracts, validate OpenAPI spec generation in CI, detect breaking schema changes before merge, evaluate consumer-driven contract testing (e.g., Pact or OpenAPI diff) |
| **Controlled Performance Testing (k6)** | [#95](https://github.com/telicoscience/EduTrack-Microservices/issues/95) | P1 | 5 | Isolated synthetic k6 load scripts covering concurrent teacher logins, grade entry, attendance registration, report-card views, end-of-term submission, and report generation; measure p50/p95/p99 latency, throughput, error rate, CPU, RAM, and PostgreSQL pressure |
| **Accessibility Automation (axe-core)** | [#96](https://github.com/telicoscience/EduTrack-Microservices/issues/96) | P1 | 3 | Integrate `@axe-core/playwright` into E2E checks across desktop and 320px/360px mobile viewports; verify keyboard navigation, focus visibility, color contrast, screen-reader labels, and 200% zoom reflow |
| **Native Mobile Verification** | [#97](https://github.com/telicoscience/EduTrack-Microservices/issues/97) | P1 | 5 | Structured verification matrix for Android emulator/device (and iOS when hardware is available): keyboard handling, network transitions, Space Grotesk/DM Sans rendering, TalkBack/VoiceOver semantics, and documented Expo Web vs native differences |

---

## 3. Performance Testing Safety Rule

All k6 or load tests (`#95`) **must execute strictly against authorized, isolated local or staging environments populated exclusively with synthetic data** — never against shared or unapproved hosts.

## 4. Browser quality gate (#92, #96)

The Chromium journeys and accessibility job runs on pull requests to main. A disposable Vite server and Playwright request interception supply synthetic users, scores, attendance records and assignments. No school database or production credentials are required. Browser contexts are isolated per test. Keep test accounts restricted to the local server.

### Coverage inventory

| Specs in frontend/tests | Execution |
| --- | --- |
| manager.e2e.js | CI. Role boundaries, deep links, compact navigation, directory retry, registration shortcuts, read-only filters and stale supervision. |
| ihc-boletim-plus.e2e.js | CI. Login, shared devices, grade correction and partial save, attendance, lesson journal, closure, supervision, calendar, student results, guardian links, 401/403 isolation and axe checks. |
| school, classroom36, crud, portal, boletim-orbit | Separate .e2e.js suites outside this gate. Check fixtures and service requirements before running against disposable local resources. |
| sprint15-navigation, sprint16-workspace, sprint17-grading, sprint18-calendar, sprint19-attendance, sprint20-journal-scheduling, sprint21-teaching-plans, sprint22-diary-closure, sprint23-reports | Historical .e2e.js regression suites, outside this gate. Review legacy selectors and data prerequisites before promoting them. |

### Reproduce

From frontend run `npm ci`, `npx playwright install --with-deps chromium` and `npm run dev -- --host 127.0.0.1 --port 5180 --strictPort`. In another terminal in frontend run

```sh
EDUTRACK_DISPOSABLE=yes EDUTRACK_WEB_URL=http://127.0.0.1:5180 \
  node --test tests/manager.e2e.js tests/ihc-boletim-plus.e2e.js
```

Set EDUTRACK_CAPTURE to an existing directory to regenerate both manager screenshots. The browser tests require demo accounts enabled on the local Vite server. The production bundle does not use this CI server.

### Evidence and triage

Download the web-journeys artifact within seven days. It includes JUnit XML, Vite output and accessibility HTML/JSON. The separate artifact-probe intentionally fails on a synthetic static page. CI checks its expected message, nonempty PNG and valid trace ZIP. Real journey failures are never ignored. Inspect the failed test folder using `npx playwright show-trace path/to/trace.zip`. Treat traces as sensitive and keep them off public issue threads.

For an intermittent failure, record the SHA, browser version, viewport, failing action and first trace. Reproduce the same SHA three times with a clean browser. Compare intermediate network responses and focus targets. Replace timing assumptions with explicit conditions. Assign an owner and add a regression test before restoring a quarantined spec. A successful retry alone does not close the defect.

### Accessibility limits

Nine checkpoints cover login, grades, attendance, journal, closure, manager supervision, calendar, student results and guardian selection. Each uses 320, 360 and 1440 CSS px plus a 720 × 480 CSS viewport equivalent to 200% layout reflow on a 1440 × 960 screen. This models reflow, not native zoom or OS text scaling. The job checks the visible keyboard skip link, focus transfer, overflow, page errors and serious or critical violations under axe WCAG A/AA tags through 2.2. Review incomplete contrast targets in accessibility.json manually. Check real browser zoom, reading order, announcements and dialog focus with NVDA and VoiceOver before making accessibility claims. Automated scans cannot certify WCAG compliance.

---

## 5. JaCoCo Coverage Baseline & Static Analysis (#93)

`jacoco-maven-plugin` (`0.8.12`, Java 21 compatible) is configured across all 7 Java services with `prepare-agent` and `report` bound to the `test` phase. Running `./mvnw -B -ntp test jacoco:report` in any service generates `target/site/jacoco/jacoco.xml` and `target/site/jacoco/index.html`.

### Measured Service Coverage Baseline (`feat/sprint-29-quality-performance`)

| Service | Classes Analyzed | Line Coverage | Branch Coverage | Instruction Coverage |
| --- | ---: | ---: | ---: | ---: |
| `identity-service` | 41 | **88.8%** (752/847) | **69.0%** (156/226) | 86.9% (3114/3585) |
| `student-service` | 35 | **85.9%** (660/768) | **52.1%** (75/144) | 83.0% (2552/3073) |
| `classroom-service` | 117 | **84.9%** (2887/3401) | **52.7%** (575/1091) | 81.5% (12320/15108) |
| `activity-service` | 28 | **88.5%** (515/582) | **63.1%** (101/160) | 88.6% (2253/2542) |
| `grade-service` | 62 | **83.1%** (1264/1521) | **63.6%** (328/516) | 82.8% (5609/6776) |
| `notification-service` | 26 | **76.4%** (388/508) | **53.8%** (107/199) | 79.1% (1749/2212) |
| `api-gateway` | 5 | **89.6%** (103/115) | **45.8%** (11/24) | 94.4% (714/756) |

### Critical Calculation, Security & Access-Policy Targets

Global vanity thresholds (e.g., forcing 100% on DTOs or `SpringApplication.run`) are intentionally avoided. Quality targets focus on calculation engines, state machines, and authorization policies:

| Service | Critical Class | Baseline Line | Baseline Branch | Target Line | Target Branch | Status |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| `grade-service` | `GradeCalculationEngine` | 98.8% (84/85) | 84.6% (44/52) | ≥ 90% | ≥ 80% | Meets target |
| `grade-service` | `LearningAnalyticsEngine` | 97.8% (174/178) | 86.9% (73/84) | ≥ 90% | ≥ 80% | Meets target |
| `grade-service` | `GradeService` | 80.9% (131/162) | 59.8% (49/82) | ≥ 80% | ≥ 60% | Near target (branch) |
| `grade-service` | `GradeAccessPolicy` | 76.5% (65/85) | 62.0% (57/92) | ≥ 80% | ≥ 65% | Below target — add edge branches |
| `identity-service` | `PasswordPolicyValidator` | 100.0% (20/20) | 88.5% (23/26) | ≥ 95% | ≥ 85% | Meets target |
| `identity-service` | `ProductionSecurityProfileGuard` | 96.8% (30/31) | 64.7% (22/34) | ≥ 90% | ≥ 65% | Near target (branch) |
| `identity-service` | `AuthService` | 91.3% (263/288) | 71.8% (56/78) | ≥ 85% | ≥ 70% | Meets target |
| `identity-service` | `JwtTokenService` | 87.8% (65/74) | 67.5% (27/40) | ≥ 85% | ≥ 65% | Meets target |
| `classroom-service` | `AttendanceService` | 93.4% (281/301) | 61.1% (80/131) | ≥ 85% | ≥ 65% | Below target (branch) |
| `classroom-service` | `EnrollmentService` | 82.4% (89/108) | 68.8% (22/32) | ≥ 80% | ≥ 65% | Meets target |
| `classroom-service` | `DiaryClosureService` | 80.6% (150/186) | 64.0% (64/100) | ≥ 80% | ≥ 65% | Near target (branch) |
| `classroom-service` | `SchoolCalendarService` | 86.9% (253/291) | 58.9% (113/192) | ≥ 85% | ≥ 65% | Below target (branch) |
| `classroom-service` | `ClassroomAccessPolicy` | 58.6% (34/58) | 40.0% (20/50) | ≥ 80% | ≥ 65% | Priority branch gap |
| `student-service` | `StudentService` | 93.5% (43/46) | 50.0% (4/8) | ≥ 85% | ≥ 60% | Small branch denominator |
| `student-service` | `GuardianRelationshipService` | 85.2% (52/61) | 70.0% (14/20) | ≥ 80% | ≥ 65% | Meets target |
| `student-service` | `StudentAccessPolicy` | 68.1% (47/69) | 42.9% (18/42) | ≥ 80% | ≥ 65% | Priority branch gap |
| `activity-service` | `ActivityService` | 96.2% (175/182) | 71.6% (73/102) | ≥ 85% | ≥ 70% | Meets target |
| `notification-service` | `NotificationEventProcessor` | 91.7% (77/84) | 62.3% (33/53) | ≥ 85% | ≥ 65% | Near target (branch) |
| `notification-service` | `NotificationAccessPolicy` | 89.2% (58/65) | 70.6% (48/68) | ≥ 80% | ≥ 65% | Meets target |
| `api-gateway` | `CorrelationAndSecurityHeadersFilter` | 100.0% (17/17) | 66.7% (8/12) | ≥ 90% | ≥ 65% | Meets target |

### Static Analysis, Complexity & Duplication Review

| Tool / Area | Status | Evaluation & Decision |
| --- | --- | --- |
| **ESLint (Web & Mobile)** | Enforced in CI | Catches React Hooks, unused vars, and accessibility lint issues in `frontend/` and `mobile/`. |
| **ShellCheck (`scripts/`)** | Enforced in CI | Guards `scripts/edutrack.sh` and `scripts/test-edutrack.sh` against Bash pitfalls (`set -e`, quoting). |
| **SpotBugs + FindSecBugs** | Recommended next (non-blocking first) | High signal-to-noise for null dereferences, resource leaks, and security sinks in Java 21 bytecode without formatting churn; adopt via opt-in Maven profile before making blocking in CI. |
| **Checkstyle** | Deferred | Formatting-focused rules create high churn on a solo-maintained multi-module repo without a shared Maven parent POM; prefer SpotBugs over stylistic checks. |
| **Cross-service duplication (`JwtTokenVerifier`, `JwtAuthenticationFilter`)** | Documented trade-off | Five domain services share near-identical JWT HMAC verification code to preserve zero shared-library coupling during rapid iteration. Tracked in `docs/technical-debt-register.md` for optional extraction into an internal starter module once a parent POM is introduced. |
| **High-branch hotspots** | Tracked | `TeachingPlanService` (70.0% line / 37.9% branch, 174 branches), `SchoolCalendarService` (192 branches), `ClassroomAccessPolicy` (58.6% / 40.0%), and `StudentAccessPolicy` (68.1% / 42.9%) are the top candidates for focused branch tests and method decomposition. |

---

## 6. PostgreSQL 16 & RabbitMQ 3 Integration Suite with Testcontainers (#91)

Fast H2 unit/slice suites (`./mvnw test`) remain intact for sub-minute local iteration. Real infrastructure verification runs under the dedicated opt-in Maven profile **`-Pintegration-tc`** (`maven-failsafe-plugin` executing `**/*TCIT.java`) and in the parallel GitHub Actions job `testcontainers-integration`.

### Command to Reproduce Locally (Requires Docker)

```bash
# Run real PostgreSQL 16 / RabbitMQ 3 Testcontainers suite for any domain service
(cd notification-service && ./mvnw -B -ntp verify -Pintegration-tc -Dtest=NONE -Dsurefire.failIfNoSpecifiedTests=false)

# Or run full H2 + Testcontainers verification together
(cd grade-service && ./mvnw -B -ntp verify -Pintegration-tc)
```

### Real-Container Verification Scope

| Service | Suite (`*TCIT.java`) | Containers | Verified Real-Infrastructure Behavior |
| --- | --- | --- | --- |
| `identity-service` | `IdentityPostgresTCIT` | `postgres:16` | PostgreSQL DDL schema, case-insensitive login, rotating `RefreshSession` persistence, reuse-detection token family revocation (`401`), and unique email constraint (`409`). |
| `student-service` | `StudentPostgresTCIT` | `postgres:16` | PostgreSQL DDL schema, normalized unique guardian email (`409`), unique `active_relationship_key` enforcement (`409`), PostgreSQL FK constraint blocking hard delete of linked student (`409`), and revocation history + re-creation. |
| `classroom-service` | `ClassroomPostgresTCIT` | `postgres:16` | PostgreSQL DDL schema, 4-thread concurrent enrollment enforcing `enrollments_active_student_period_key_key` (1 created `201`, 3 conflicts `409`), and zero-row rollback when `student-service` returns `503 Service Unavailable`. |
| `activity-service` | `ActivityPostgresTCIT` | `postgres:16` | PostgreSQL DDL schema, activity persistence, and zero-row rollback on downstream `classroom-service` `503 Service Unavailable`. |
| `grade-service` | `GradePostgresTCIT` | `postgres:16` | PostgreSQL DDL schema (including `excused boolean default false`), unique `(student_id, activity_id)` constraint (`409`), `@Version` optimistic locking (`409` on stale version preserving latest score), audit history persistence, and zero-row rollback on `student-service` `503`. |
| `notification-service` | `NotificationPostgresAndRabbitMqTCIT` | `postgres:16` + `rabbitmq:3-management` | Real RabbitMQ `edutrack.events` → `grade.published` delivery → `NotificationEventConsumer` persistence in PostgreSQL (`STUDENT_AND_GUARDIAN`), authorized student read via REST API, duplicate `eventId` idempotency, and poison-message retry exhaustion routing via `edutrack.dlx` into `edutrack.notifications.dlq`. |

> **Flyway note (`#85`):** Services currently initialize PostgreSQL schemas via Hibernate DDL until Sprint 28 (`#85`) introduces versioned Flyway migrations. Once Flyway migrations are added, the exact same `-Pintegration-tc` profile will validate every migration script against real PostgreSQL 16 automatically.

---

## 7. API Contract Testing & OpenAPI Compatibility Gate (#94)

All 6 domain services expose live OpenAPI 3.1 JSON documents at `/v3/api-docs` and export them deterministically during `./mvnw test` (`OpenApiContractExportTest` → `target/openapi/<service>.json`). Committed baseline snapshots live under `docs/contracts/openapi/` (92 path templates, 99 DTO schemas).

### Cross-Service REST Contract Inventory

| Consumer | Provider | Endpoints Consumed | Critical Fields / Behavior |
| --- | --- | --- | --- |
| `classroom-service` | `student-service` | `GET /students/{id}`, `GET /students/me`, `GET /guardians/me/students` | `id`, `name`, `registration`, `status`; `404` on unknown student, `503` mapped to `ExternalServiceUnavailableException` |
| `activity-service` | `classroom-service` | `GET /classrooms/{id}`, `GET /subjects/{id}`, `GET /academic-periods/{id}`, `GET /teaching-assignments/{id}`, `GET /teachers/me/assignments` | Active period/assignment status & scope IDs; `503` blocks creation cleanly |
| `grade-service` | `student-service` | `GET /students/{id}`, `GET /students/me`, `GET /guardians/me/students` | `id`, `name`, `registration`, active guardian links (for strict ownership authorization) |
| `grade-service` | `activity-service` | `GET /activities/{id}` | `id`, `title`, `type`, `status`, `classroomId`, `subjectId`, `academicPeriodId`, `maxScore`, `weight` |
| `grade-service` | `classroom-service` | `GET /teachers/me/assignments`, `GET /classrooms/{id}/enrollments` | Teacher assignment ownership (`ACTIVE`) and classroom roster scope |
| `notification-service` | `student-service` & `classroom-service` | `GET /students/me`, `GET /guardians/me/students`, `GET /teachers/me/assignments` | Strict audience filtering (`STUDENT_AND_GUARDIAN` vs `STAFF_ONLY`) |
| `frontend` & `mobile` | All 6 via `api-gateway` (`:8080/api/*`) | Full REST surface (`docs/endpoints.md`) | `Authorization: Bearer`, `Idempotency-Key`, `expectedVersion`, `207 Multi-Status` batch grades |

### Automated Validation & Breaking-Change Detection

- **Structural validator & diff tool:** `scripts/check-openapi-contracts.py` validates OpenAPI 3.x structure, non-empty operations/responses, and `$ref` resolution, and fails CI on backwards-incompatible changes (removed paths/HTTP methods, removed 2xx responses, removed response DTO properties, changed property types, newly required request fields/parameters). Additive backwards-compatible fields pass.
- **Negative test suite:** `scripts/test-openapi-contracts.py` proves that removing `/grades`, deleting `GradeResponse.excused`, changing `GradeResponse.score` to `string`, or making `RecordGradeRequest.reason` required all trigger breaking-change failures, while additive fields pass.
- **CI integration:** `.github/workflows/ci.yml` executes `scripts/test-openapi-contracts.py` in `docker-and-scripts` and compares each service's freshly exported `target/openapi/<service>.json` against `docs/contracts/openapi/<service>.json` inside every `backend-tests` matrix job.

### Evaluation: OpenAPI Schema Diff vs. Spring Cloud Contract vs. Pact

| Approach | Strengths for EduTrack | Trade-offs / Decision |
| --- | --- | --- |
| **OpenAPI 3.x Snapshot + Breaking-Change Diff (`scripts/check-openapi-contracts.py`)** | Zero extra broker infrastructure; covers **both** cross-service Java RestClients **and** React Web / React Native clients from one authoritative SpringDoc source; sub-second CI execution. | **Adopted now.** Best ROI for a solo-maintained 6-service + Web + Mobile monorepo. |
| **Spring Cloud Contract** | Generates JVM WireMock stubs directly from Groovy/YAML contracts for Java-to-Java RestClients. | Does not naturally cover React/Expo consumers without duplicate specs; adds Maven plugin/stub-publishing complexity unnecessary while all services live in one repo. |
| **Pact (Consumer-Driven Contracts)** | Strongest guarantee when independent teams deploy consumers and providers on separate schedules with a Pact Broker. | Requires hosting/managing a Pact Broker and maintaining consumer pact tests in Java + JS + RN; revisit only if EduTrack splits into multi-team independent repositories. |

---

## 8. Controlled Performance & Load Baseline with k6 (#95)

Reproducible k6 scripts live in `perf/edutrack-load.js` (with usage and safety rules in `perf/README.md`). The script enforces a hard localhost-only safety guard unless `EDUTRACK_LOAD_AUTHORIZED=yes` is explicitly set.

### Hardware & Environment Specs (Isolated Local Synthetic Stack)

- **Host:** Linux `6.17.9-76061709-generic` `x86_64`, **4 CPU cores**, **7.5 GiB RAM**, Docker `29.4.2`, OpenJDK `21.0.8` (Temurin).
- **Target topology:** 7 local Spring Boot 3.5.15 services behind `api-gateway` (`http://127.0.0.1:8080/api`) + 6 PostgreSQL 16 Docker containers + RabbitMQ 3 container, seeded with synthetic demo records (`scripts/seed-demo-data.py`).
- **Command executed:** `docker run --rm --network host -v "$PWD/perf:/perf:ro" -e EDUTRACK_BASE_URL=http://127.0.0.1:8080/api grafana/k6:latest run /perf/edutrack-load.js`

### Measured Latency, Throughput & Error Rate (42.3s, 3,797 HTTP Requests, 89.74 req/s)

| Scenario | VUs / Profile | p50 (med) | p95 | p99 | Max | Notes |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| **Overall HTTP (`http_req_duration`)** | Up to 18 active / 30 max VUs | **16.49 ms** | **102.32 ms** | **252.92 ms** | 730.06 ms | **0.05%** HTTP error rate (2/3,797), **99.94%** checks passed |
| **Concurrent teacher auth (`POST /api/auth/login`)** | 4 VUs × 20s | **179.94 ms** | **376.97 ms** | **611.77 ms** | 730.06 ms | 100% `200 OK`; CPU-bound by BCrypt cost factor 10 |
| **Grade entry (`GET /grades` + `POST /grades/batch`)** | 4 VUs × 20s | **20.95 ms** | **58.20 ms** | **74.23 ms** | 109.32 ms | 100% `200/207`; idempotent synthetic writes |
| **Attendance registration (`GET /grid`, `PUT /daily`, `GET /daily`)** | 3 VUs × 20s | **17.45 ms** | **63.11 ms** | **102.98 ms** | 432.90 ms | 183/185 `PUT /daily` succeeded; 2 simultaneous first-insert conflicts |
| **Report-card consultation (`GET /report-cards/student/{id}`)** | 5 VUs × 20s | **32.96 ms** | **95.18 ms** | **124.74 ms** | 153.91 ms | 100% `200 OK`, `publishedOnly=true` verified |
| **Academic report generation (`GET /reports/assignments/{id}/diary`)** | 2 VUs × 20s | **29.13 ms** | **84.94 ms** | **112.86 ms** | 134.45 ms | 100% `200 OK` |
| **End-of-term burst (`GET /grades` + `GET /analytics/overview`)** | Ramp 2→12→0 VUs (20s) | **25.25 ms** | **79.76 ms** | **111.15 ms** | 306.89 ms | Combined pair duration; 100% `200 OK` |

### Mid-Run Resource & PostgreSQL Connection Pool Snapshot

| Component | CPU % (t+25s) | Memory / RSS | PostgreSQL `pg_stat_activity` |
| --- | ---: | ---: | --- |
| `edutrack-classroom-db` | 5.07% | 27.96 MiB | `active=1, idle=10` |
| `edutrack-grade-db` | 4.61% | 25.16 MiB | `active=1, idle=8, idle in transaction=2` |
| `edutrack-identity-db` | 0.01% | 16.85 MiB | `active=1, idle=10` |
| `edutrack-student-db` | 0.31% | 13.88 MiB | `active=1, idle=10` |
| `edutrack-activity-db` | 0.53% | 10.64 MiB | `active=1, idle=10` |
| `edutrack-notification-db` | 0.55% | 8.10 MiB | idle |
| `edutrack-rabbitmq` | 0.30% | 28.99 MiB | n/a |
| **7 Spring Boot JVMs combined** | ~6.6% total | **~1,480 MB RSS** | `classroom` 304 MB, `grade` 271 MB, `student` 238 MB, `identity` 220 MB, `gateway` 204 MB, `notification` 192 MB, `activity` 51 MB |

### Discovered Bottlenecks & Prioritized Follow-Ups

1. **BCrypt login tail latency (`p99 = 611.77 ms` at 4 VUs on 4 cores):** Expected defensive cost, but school-wide morning bursts (>50 concurrent logins/sec) will require CPU sizing or horizontal `identity-service` replicas (feeds Sprint 26 `#72` & Sprint 27 `#83` SLO targets).
2. **Concurrent first-insert race on `PUT /attendance/assignments/{id}/daily` (2/185 failures = 1.08%):** Two VUs creating the same unrecorded date at the exact same millisecond collided on the unique `(teaching_assignment_id, attendance_date)` constraint; add retry-on-conflict or PostgreSQL upsert handling in a follow-up reliability task.
3. **Combined JVM memory footprint (~1.48 GB RSS across 7 JVMs):** Directly informs Sprint 26 (`#72`, `#74`) container memory limits (`-XX:MaxRAMPercentage`) before deploying the public demonstration stack.

---

## 9. Native Mobile Verification & Expo Web Gap Matrix (#97)

- **Native UX fixes applied:** Added `KeyboardAvoidingView` (`padding` on iOS, `height` on Android) to `LoginScreen.js` and `TeacherGradesScreen.js`, added `"bottom"` safe-area protection to `App.js` `SafeAreaView`, and added automated regression checks in `mobile/tests/accessibility.test.mjs` (**14/14** mobile unit tests + `expo lint` 0 errors + clean `EXPO_PUBLIC_ENABLE_DEMO_ACCOUNTS=false npm run export:web`).
- **Honest hardware boundary:** `adb devices` reported 0 attached Android devices/emulators and macOS/iOS Simulator is unavailable on the Linux host. Neither Android physical-device execution nor iOS execution was fabricated; both are explicitly tracked with a reproducible owner verification matrix and Expo Web vs. Native gap table in [`docs/boletim-plus-mobile.md`](boletim-plus-mobile.md) §4.
