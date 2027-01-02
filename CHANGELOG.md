# Changelog

All notable changes to **EduTrack Microservices** (EduTrack Web + Boletim+ Mobile + 7 Spring Boot Microservices) are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

> **Release Policy:** Tags and GitHub Releases (`v0.9.0-beta`, `v1.0.0-rc.1`) are created only after explicit owner validation against [docs/release-checklist.md](docs/release-checklist.md).

---

## [Unreleased] — Candidate for `v0.9.0-beta` (Sprint 24 Baseline)

### Added
- **Sprint 35 Applied Artificial Intelligence Governance & Evaluations (`#56`, `#125`–`#129`)**:
  - Reconciled deferred Sprint 14 (`#11` / ADR 0002) with [ADR 0011](docs/adr/0011-applied-educational-ai-governance.md) defining provider-independent `PedagogicalAiPort` boundaries, LGPD Art. 14 zero-raw-PII prompt firewall, cost ceilings, mandatory human writes, and default-off `app.ai.enabled=false` kill-switch (`#125`).
  - Published zero-PII teacher productivity assistant evaluation (`docs/ai-teacher-assistant-evaluation.md`, `#126`) and OMR/OCR assisted correction evaluation with `imageRetention=0` and mandatory human confirmation (`docs/ai-assisted-correction-evaluation.md`, `#128`).
  - Implemented pure deterministic, 100%-DB-grounded `ExplainableEarlyWarningEvaluator` + unit tests in `grade-service` excluding `DRAFT` and `excused` grades with `automatedDecisionAllowed=false` (`#127`).
  - Added offline AI safety, PII-firewall, BNCC-grounding, cost-ceiling, and kill-switch evaluation harness (`scripts/ai_safety_eval_harness.py` + `docs/ai-safety-and-killswitch-evaluation.md`, `#129`).
- **Sprint 34 Controlled Educational Pilot Readiness (`#55`, `#120`–`#124`)**:
  - Published Controlled Educational Pilot Governance & Readiness Charter with Go/No-Go gates, LGPD safeguards, incident SLAs, abort thresholds, and guaranteed CSV/HTML/PDF exit + erasure workflow in `docs/pilot-governance-charter.md` (`#120`).
  - Added 100%-idempotent `--profile pilot` synthetic school seeder (`104` synthetic students, `5` teachers, `4` classrooms, `5` subjects, `4` bimesters, `35` guardians including multi-dependent & revoked links, diverse grade states, and `< 75%` attendance alerts) in `scripts/seed-demo-data.py` verified by `scripts/test-seed-pilot.py` (`#121`).
  - Authored Manager/Teacher/Guardian onboarding & guided simulation playbook with Sprint 27 runbook-linked incident capture template in `docs/pilot-execution-playbook.md` (`#122`).
  - Published empirical pilot validation rubric & baseline comparison template (`docs/pilot-validation-case-study.md`) plus zero-PII/`N=0`-guarded telemetry aggregator `scripts/pilot_metrics_report.py` (`#123`).
  - Prepared `v1.0.0-rc.1` readiness scorecard, draft release notes, and owner sign-off checklist in `docs/releases/v1.0.0-rc.1-readiness.md` without prematurely creating the git tag (`#124`).
- **Sprint 33 Academic Documents & School Operations (`#54`, `#115`–`#119`)**:
  - Added multi-period yearly academic consolidation (`GET /report-cards/student/{studentId}/yearly`) preserving each period's original `policyVersion`, detecting mid-year classroom transfers without duplicating records, and marking incomplete years `PARTIAL` without fabricating annual averages (`#115`).
  - Expanded the LGPD-minimized HTML/CSV school operations report catalog across `grade-service` (`GET /report-cards/student/{studentId}/export`, `GET /report-cards/classroom/{classroomId}/operations` + `/export` for recovery and missing grades) and `classroom-service` (`GET /reports/workload` + `/export` for teacher workload and end-of-term diary closure summaries), reusing CSV formula-injection neutralization and semantic HTML escaping (`#116`).
  - Authored [ADR 0010](docs/adr/0010-accessible-pdf-generation.md) and added lightweight zero-dependency PDF 1.4 generation (`?format=pdf` on student report cards and class diaries) with selectable vector text, `/Title`, `/Lang`, `/DisplayDocTitle`, configurable school branding header, `Page X of Y` pagination, `EduTrack Template v1.0` footer, and explicit non-official transcript disclaimer (`#117`).
  - Added preview-first transactional CSV student import (`POST /students/import/preview`, `POST /students/import/apply`), immutable Flyway-migrated audit history (`V2__import_audit_logs.sql`, `GET /students/import/audit`), formula neutralization, and `MANAGER`-only LGPD-minimized CSV roster export (`GET /students/export`) in `student-service` (`#118`).
  - Added `MANAGER`-only scoped administrative announcements (`POST /notifications/announcements` supporting `SCHOOL_ALL` and `CLASSROOM_SCOPE`, strictly excluding revoked guardians with zero active dependents), read receipts (`readAt`), Flyway-backed user delivery preferences (`V2__announcements_and_preferences.sql`, `GET/PUT /notifications/preferences` defaulting `emailOptIn`/`pushOptIn` to `false`), and email/push LGPD & cost evaluation in `docs/messaging-and-notifications.md` and `docs/privacy-roadmap.md` (`#119`).
- **Sprint 32 Boletim+ Offline-First Experience (`#53`, `#109`–`#114`)**:
  - Published [ADR 0009](docs/adr/0009-boletim-plus-offline-first.md) defining pluggable offline storage, strict LGPD data minimization (`{ studentId, name, registration }` only — zero CPF/address/phone/guardian PII), 24h/72h cache TTL, and zero-silent-overwrite sync invariants (`#109`).
  - Added user-scoped `OfflineStorageAdapter` and minimized `classroomCache.js` with explicit **Offline mode** banner and **Last synced** timestamp in `TeacherClassesScreen.js` (`#110`).
  - Added offline daily attendance queue (`attendanceQueue.js`, `UNRECORDED` default, deterministic `Idempotency-Key`) and `TeacherAttendanceScreen.js` (`#111`).
  - Added persistent scoped offline grade draft queue (`gradeDraftQueue.js`, `null` vs `0.00` vs `excused`, HTTP `207` partial-batch reconciliation, mandatory online publication confirmation) in `TeacherGradesScreen.js` (`#112`).
  - Built conflict-safe `syncEngine.js` (bounded exponential backoff, `409` conflict capture + `SyncConflictCard.js`, `401` pause/resume for same user, `403` revoked-assignment halt) and synchronous logout + account-switch wipe in `AuthContext.js` (`#113`).
  - Added 7-scenario automated offline resilience test matrix in `mobile/tests/offlineResilience.test.mjs` (`#114`).
- **Sprint 31 Internationalization & Localization (`#52`, `#104`–`#108`)**:
  - Published [ADR 0008](docs/adr/0008-internationalization-architecture.md) and implemented a shared, zero-dependency `Intl`-backed i18n engine across EduTrack Web and Boletim+ Mobile with `pt-BR`, `en-US`, `es`, and `x-pseudo` support (`#104`, `#105`).
  - Added live accessible language switchers (`LanguageSwitcher.jsx`, `BoletimHeader.js`) updating `<html lang>`, ARIA labels, navigation, and shared-device-safe locale persistence (`#105`).
  - Centralized regional `Intl` formatters for UTC-drift-free `LocalDate`, IANA time zones, decimals/percentages, `Intl.PluralRules`, comma/dot numeric parsing preserving `null` vs `0`, and localized academic/calendar glossaries (`#106`).
  - Added `ScaleMode` (`POINTS` / `PERCENTAGE`) and configurable `maxScore` via Flyway `V3__grading_policy_scale.sql` in `grade-service`, tested across `0–10`, `0–15`, and `0–100%` scales with historical `policyVersion` preservation (`#107`).
  - Added CI translation-parity gate `scripts/check-i18n-parity.mjs`, structured backend error code localization (`errorMapper.js`), and Playwright `360px` multi-locale + `x-pseudo` overflow suite `frontend/tests/sprint31-i18n.e2e.js` (`#108`).
- **Sprint 27 Observability, Monitoring & SRE (`#48`, `#78`–`#84`)**:
  - Added `spring-boot-starter-actuator` with secured Kubernetes-standard `/actuator/health/liveness` and `/actuator/health/readiness` probes (`db` + `rabbit` health indicators, `show-details=never`, locked-down `SecurityConfig`, Dockerfile `HEALTHCHECK` updates, and `scripts/edutrack.sh` readiness polling) across all 7 Java microservices (`#78`).
  - Added `micrometer-registry-prometheus` across all 7 services with HTTP latency histograms, internal-only `/actuator/prometheus` scrape targets (`observability/prometheus/prometheus.yml`, explicit Nginx `403` edge block), and zero-PII domain counters (`edutrack_auth_logins_total`, `edutrack_grades_submitted_total`, `edutrack_attendance_saved_total`, `edutrack_outbox_relayed_total`, `edutrack_notifications_processed_total`, `edutrack_notifications_failed_total`) verified by automated zero-PII tests (`#79`).
  - Provisioned 7 versioned Grafana JSON dashboards (`observability/grafana/dashboards/01-*.json`–`07-*.json`), Grafana datasource/dashboard provisioning, optional `docker-compose.observability.yml` overlay (Prometheus, Alertmanager, Grafana, Loki, Promtail, Tempo bound strictly to `127.0.0.1`), and CI validator `scripts/validate-observability.py` (`#80`).
  - Implemented structured single-line JSON logging (`StructuredJsonLogLayout` + `logback-spring.xml` with `plain-logs` rollback profile), automated log-time PII/secret redaction (CPF, JWT, Bearer, email, password), `X-Correlation-Id` MDC + Gateway + `RestClient` propagation, and Loki/Promtail configs with 14-day retention (`#81`).
  - Instrumented OpenTelemetry W3C `traceparent` distributed tracing (`micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp`) across API Gateway, outbound `RestClient`s, and RabbitMQ (`observation-enabled=true`), with `OTEL_TRACES_SAMPLER_ARG` (`1.0` local / `0.1` prod) and Grafana Tempo config (`#82`).
  - Published PromQL-backed SLIs, empirical k6 baseline vs proposed pilot/prod SLOs, error budget burn-rate policy (`docs/sre-slos-and-error-budgets.md`), Prometheus alert rules (`observability/prometheus/alerts.yml`), Alertmanager routing (`observability/alertmanager/alertmanager.yml`), 4 incident runbooks + severity matrix (`docs/runbooks/`), blameless post-mortem template + Maven Central HTTP 429 learning case (`docs/postmortems/`), and `scripts/sre-incident-drill.sh` with `promtool check rules` in CI (`#83`, `#84`).
- **Sprint 26 Cloud Deployment, IaC & FinOps (`#47`, `#72`–`#77`)**:
  - Authored [ADR 0007](docs/adr/0007-cloud-deployment-architecture.md) comparing single-VM EC2 Docker Compose (consolidated 6-DB PostgreSQL 16) vs managed ECS/RDS/EKS with USD/BRL cost ceilings (≤ USD 35/month), RAM/CPU budgets, and one-command teardown (`#72`).
  - Created modular Terraform IaC baseline under `infra/terraform/` (`network`, `compute`, `finops` with 50%/80%/100% AWS Budgets alerts + optional off-hours EC2 scheduler, least-privilege SG/IAM, IMDSv2, encrypted `gp3` EBS, `backend.tf.example`), validated offline via `terraform fmt -check -recursive && terraform validate` in CI (`#73`, `#77`).
  - Hardened all 8 Dockerfiles with `-XX:MaxRAMPercentage=65.0` JVM caps and `HEALTHCHECK`, and upgraded `docker-compose.full.yml` with `mem_limit`, `cpus`, `condition: service_healthy`, and bounded `json-file` log rotation (`#74`).
  - Prepared public demo specification (`docker-compose.demo.yml`, `deploy/postgres/init-six-databases.sql`, hardened `deploy/nginx/edutrack-demo-https.conf` with TLS 1.2/1.3 + rate limits + admin path blocking, `scripts/reset-demo-environment.sh`, and opt-in `VITE_DEMO_BANNER`) without provisioning paid cloud resources (`#75`).
  - Added `.github/workflows/cd.yml` for immutable SHA/SemVer GHCR publishing, staging `/gateway/health` probe with automatic rollback, and manual production reviewer gate (`#76`).
- **Sprint 28 Data Reliability & Disaster Recovery (`#49`, `#85`–`#90`)**:
  - Replaced Hibernate `ddl-auto=update` with Flyway versioned SQL migrations (`V1__baseline.sql` across all 6 domain databases + `V2__outbox_events.sql` in `grade-service`) and `ddl-auto=validate`, documented in [ADR 0005](docs/adr/0005-database-migrations-flyway.md) and verified on fresh & pre-existing PostgreSQL 16 databases (`#85`).
  - Added automated AES-256-CBC + PBKDF2 encrypted 6-database backup pipeline (`scripts/backup-postgres.sh`), disposable restore & cross-service integrity drill (`scripts/restore-drill.sh`, `scripts/test-dr-pipeline.sh` — verified 2s backup, 6s 6-DB restore, 0 orphans), and formal RPO/RTO/restoration runbook in `docs/disaster-recovery-plan.md` (`#86`, `#87`, `#88`).
  - Implemented Polling Transactional Outbox (`OutboxEvent`, `OutboxRelayWorker`, `V2__outbox_events.sql`) in `grade-service` with [ADR 0006](docs/adr/0006-transactional-outbox-pattern.md) and real PostgreSQL 16 + RabbitMQ 3 broker-outage recovery test `GradeOutboxRelayTCIT` (`#89`).
  - Added real PostgreSQL 16 concurrency invariant tests (classroom capacity without overbooking, duplicate daily attendance prevention, closed-period protection) in `ClassroomPostgresTCIT` and read-only cross-service reconciliation checker `scripts/reconcile-academic-data.sh` (`#90`).
- **Sprint 30 Human-Computer Interaction, Web UX & Orbit Design System (`#51`, `#98`, `#101`, `#102`, `#182`, `#183`, `#184`)**:
  - Consolidated EduTrack Orbit tokens 1-to-1 across Web (`frontend/src/Orbit.css`) and Mobile (`mobile/src/theme/tokens.js` + `EmptyState`), documenting all 15 component/state categories & WCAG 2.2 AA contrast in `docs/orbit.md` with cross-platform token sync checks (`#101`).
  - Replaced teacher grade entry with a 4-term annual spreadsheet gradebook (`Estudante | 1º bim. | 2º bim. | 3º bim. | 4º bim. | Média anual | Recuperação | Média final`) with visible pre-hover editable affordances, sticky student + registration, keyboard navigation (`Enter`/`Arrow*`/`Escape`), and honest `Pendente` annual state (`#182`).
  - Upgraded `/calendar` to a semantic month `<table>` with `<caption>`, 7 weekday `<th scope="col">` headers, words+symbols legend, make-up Saturday weekday timetable summaries, accessible detail panel with `Escape` focus return, `Mês / Lista` filter parity, and manager scheduling forms behind an explicit action (`#183`).
  - Unified Student/Guardian (`Portal.jsx`) and Manager/Teacher (`GradebookPage.jsx`) report cards via shared `SchoolReportCard` + `reportCardDocument.js` with A4 print preview, `@media print` header repetition, grayscale-safe symbols, secondary *"Como minha média foi calculada?"* drilldown, and non-official printout disclaimer (`#184`).
  - Audited Figma-to-implementation parity (`docs/orbit.md`), wired all three Sprint 30 Playwright + `axe-core` suites into CI `web-journeys`, and captured reproducible synthetic PNGs in `screenshot/orbit/sprint30-*.png` (`#102`).
  - Published complete ethical usability research plan, LGPD Art. 14 consent/minor-assent templates, zero-hint moderation scripts (`docs/usability-research-plan.md`), and Brooke (1996) SUS aggregator (`scripts/sus_report.py`), keeping human usability issues (`#99`, `#100`, `#103`) honestly open at `N = 0` (`#98`).
- **Sprint 29 Quality Engineering & Performance (`#50`, `#91`–`#97`)**:
  - Configured `jacoco-maven-plugin` across all 7 Java services with recorded line/branch baselines and critical-module targets (`#93`).
  - Added opt-in `-Pintegration-tc` Maven profile and parallel CI job verifying real PostgreSQL 16 schemas/constraints/optimistic locks/rollbacks and real RabbitMQ 3 `grade.published` delivery + `edutrack.notifications.dlq` routing (`#91`).
  - Added OpenAPI 3.1.0 contract snapshots (`docs/contracts/openapi/*.json`), `OpenApiContractExportTest` across all 6 domain services, and automated breaking-change gate `scripts/check-openapi-contracts.py` (`#94`).
  - Added localhost-guarded k6 load suite (`perf/edutrack-load.js`) with isolated measured p50/p95/p99 latency, throughput, CPU/RAM, and PostgreSQL pool baselines (`#95`).
  - Added native mobile `KeyboardAvoidingView` + 4-edge `SafeAreaView` fixes and documented honest Android/iOS/Expo Web verification matrix (`#97`).
- **Development Cycle II Planning & Governance (`PR #137`)**: Established 12 milestones (Sprints 24–35), 14 Epics (`#45`–`#58`), 78 implementation/portfolio/discovery issues (`#59`–`#136`), plus Education Network Management Epic (`#138`, issues `#139`–`#148`), and 16 planning documents under `docs/`.
- **Launcher Regression Suite (`#61`, `#62`)**: Added `scripts/test-edutrack.sh` (7 automated Bash regression tests covering `set -euo pipefail` polling, stale PID cleanup, process-group ownership protection, and deterministic npm lockfile synchronization).
- **Deterministic npm Sync (`#62`)**: Added `./scripts/edutrack.sh sync-deps` and SHA-256 `package-lock.json` stamping (`node_modules/.edutrack-lock.sha256`) for `frontend/` and `mobile/`.
- **Dependency Health & Automation (`#63`)**: Configured `.github/dependabot.yml` across all 7 Maven services, `frontend`, `mobile`, and GitHub Actions; documented prod vs dev audit baseline in `docs/dependency-health.md`.
- **Release Governance (`#65`)**: Added `CHANGELOG.md` and `docs/release-checklist.md`.

### Changed
- **CI Reliability (`#64`)**: Updated `.github/workflows/ci.yml` with workflow `concurrency`, `max-parallel: 4`, bounded exponential retry strictly on Maven dependency resolution (`HTTP 429`), unretried deterministic test execution, `mobile` ESLint (`expo lint`), ShellCheck validation, and `./scripts/test-edutrack.sh`.
- **Error Dispatch Standardization (`#59`)**: Standardized `.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` across all 6 domain microservices (`identity`, `student`, `classroom`, `activity`, `grade`, `notification`) so unexpected 500 errors are never masked as `401 Authentication required`.
- **Repository Hygiene (`#59`, `#60`)**: Removed obsolete pre-JWT `teste-e2e.sh`, archived `testes.md` into `docs/labs/api-and-sql-lab.md`, and replaced 10 machine-specific `file://` links inside `docs/` with portable relative paths.

### Fixed
- **`grade-service` PostgreSQL Upgrade (`8f2caf4`)**: Added `columnDefinition = "boolean default false"` to `Grade.excused` so populated PostgreSQL `grades` tables upgrade cleanly without `contains null values` DDL failures.
- **Launcher Arithmetic Exit (`#61`)**: Replaced `((elapsed++))` under `set -euo pipefail` in `scripts/edutrack.sh` with safe arithmetic (`elapsed=$((elapsed + 1))`) and added process-group/start-time ownership verification.

---

## Development Cycle I Summary (Sprints 1–23, Completed on `main`)

- **Sprints 1–6**: `student-service` (`:8081`), `classroom-service` (`:8082`), PostgreSQL 16 database-per-service persistence, EduTrack Web React + Vite frontend (`:5173`), subjects, academic periods, teachers, teaching assignments, enrollments, and guardian-student relationships.
- **Sprints 7–8**: `activity-service` (`:8083`), `grade-service` (`:8084`), versioned grading policies, `@Version` optimistic locking, immutable `GradeHistory`, and report cards.
- **Sprint 9**: `identity-service` (`:8085`) with BCrypt + stateless HS256 JWT, RBAC/ownership authorization across all services, actor-attributed grade audit, and LGPD CPF masking.
- **Sprint 10**: **Boletim+ Mobile** (`mobile/`, React Native + Expo, `:8088`) for Student, Guardian, and Teacher flows with WCAG 2.1 AA contrast & touch targets.
- **Sprint 11**: RabbitMQ `edutrack.events` TopicExchange + `notification-service` (`:8086`) with `eventId` idempotency, exponential retry, and DLQ (`edutrack.notifications.dlq`).
- **Sprint 12**: Centralized **API Gateway** (`api-gateway`, `:8080`), full multi-stage non-root Dockerization (`docker-compose.full.yml`), HTTPS-ready Nginx config, and GitHub Actions CI.
- **Sprint 13**: Learning Analytics (`/analytics/overview`, `/analytics/data-quality`, `/analytics/students/{id}/trends`) and Web `/analytics` dashboard.
- **Sprint 14**: Formally **DEFERRED** via Issue `#11` and `docs/adr/0002-ai-exploration-decision.md`; reconciled as Sprint 35 (`#56`).
- **Sprints 15–23 + Orbit + Boletim+ IHC Hardening + Issue `#44`**: Orbit role portals, resilient `Promise.allSettled` Teacher Workspace, school calendar & make-ups (`referenceWeekday`/`replacesDate`), daily attendance (`UNRECORDED` default), lesson journals, BNCC catalog & reusable teaching plans, diary closure (`OPEN -> SUBMITTED -> CLOSED`), accessible CSV/HTML reports, read-only supervision overview, `excused` grades, `Idempotency-Key`, and partial-success `POST /grades/batch` (`207 Multi-Status`).
