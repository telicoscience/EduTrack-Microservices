# EduTrack — Production Readiness Assessment & Gap Analysis

> **Audit Baseline:** `main` (`df95fc3`, audited 2026-12-27)  
> **Scope:** Honest engineering assessment distinguishing **Current implementation** from **Verified limitations**, **Proposed architecture**, **Pending decisions**, and **Future work**.

---

## 1. Current Maturity Classification (Audit of Sprints 1–23)

Every major area of EduTrack was inspected directly against source files, configuration, CI runs, and local runtime behavior — never relying solely on README claims or closed historical issues.

| Area | Classification | Verified Current Implementation | Key Verified Limitations / Gaps | Target Sprint / Issues |
| --- | --- | --- | --- | --- |
| **Core Academic Microservices (S1–S8)** | Implemented with limitations | 6 domain Spring Boot 3.5 services (`identity`, `student`, `classroom`, `activity`, `grade`, `notification`) + `api-gateway`; 175 passing automated tests; OpenAPI UI on all 6 domain services | Schema managed by Hibernate `ddl-auto=update` (caused live PostgreSQL upgrade failure on `grades.excused`, fixed in `8f2caf4`); automated tests run on H2, not PostgreSQL Testcontainers | Sprint 28 (#85, #90), Sprint 29 (#91) |
| **Authentication & RBAC (S9)** | Implemented with limitations | Stateless HS256 JWT, BCrypt hashing, role/ownership checks across services, grade audit history, CPF masking | Demo users seeded unconditionally (`IdentityBootstrapInitializer.java`); fallback `APP_JWT_SECRET` in `application.properties`; no password recovery/activation, refresh/revocation, or multi-school tenant isolation | Sprint 25 (#66–#69, #71) |
| **Boletim+ Mobile (S10)** | Implemented with limitations | React Native + Expo app (`mobile/`) with Student, Guardian, and Teacher flows; 13 unit tests pass | Online-only; `expo lint` fails locally due to ESLint version mismatch in `mobile/node_modules`; physical Android/iOS device matrix unverified; mixed `pt-BR`/`en-US` copy | Sprint 24 (#62), Sprint 29 (#97), Sprint 31 (#104–#108), Sprint 32 (#109–#114) |
| **Messaging & Notifications (S11)** | Implemented with limitations | RabbitMQ `edutrack.events` TopicExchange, durable queue + DLQ, `eventId` idempotency in `notification-service` | Publishers (`StudentEventPublisher`, `ActivityEventPublisher`, `GradeEventPublisher`) send directly without a Transactional Outbox; DB commit + broker crash can drop events | Sprint 28 (#89) |
| **API Gateway & Docker (S12)** | Implemented with limitations | `api-gateway` WebMVC (`:8080`), multi-stage non-root Dockerfiles, `docker-compose.full.yml`, Nginx HTTPS config | No cloud IaC (Terraform), no public demo environment, no container resource/memory limits or full healthcheck coverage across all 7 services, no CD pipeline | Sprint 26 (#72–#77) |
| **Learning Analytics (S13)** | Implemented and verified | `grade-service` `/analytics/overview`, `/analytics/data-quality`, `/analytics/students/{id}/trends`, Web `/analytics`, RBAC isolation | Needs real PostgreSQL performance benchmarks under load (100+ students) | Sprint 29 (#95), Sprint 34 (#121) |
| **AI Exploration (S14)** | Deferred (by design) | Explicitly deferred in closed Issue #11, ADR 0002, and `docs/sprint-14-ai-exploration.md` | Properly reconciled as Sprint 35 (#56, #125–#129) gated behind privacy, data quality, and pilot readiness | Sprint 35 (#125–#129) |
| **Teacher Workflows & Reports (S15–S23 + IHC)** | Implemented with limitations | Orbit portals, class workspace, school calendar/make-ups, attendance (`UNRECORDED` default), lesson journal, BNCC plans, diary closure, HTML/CSV reports, read-only supervision, batch grading (`207 Multi-Status`) | Empirical teacher usability timing hypotheses untested with human educators; no institutional accessible PDF export; no CSV/spreadsheet bulk import | Sprint 30 (#98–#103), Sprint 33 (#115–#119) |
| **Local DevOps & CI** | Partially implemented | `scripts/edutrack.sh`, `scripts/seed-demo-data.py`, `.github/workflows/ci.yml` passing on `main` | `scripts/edutrack.sh:85` still contains `((elapsed++))` under `set -euo pipefail`; CI lacks `concurrency`, bounded Maven 429 retry, ShellCheck, Testcontainers, Playwright E2E, JaCoCo, and axe-core | Sprint 24 (#61, #64), Sprint 29 (#91–#96) |
| **Observability & SRE** | Missing | `spring-boot-starter-actuator` present **only** in `api-gateway/pom.xml`; `X-Correlation-Id` header on gateway | Zero Actuator health probes in the 6 domain services; no Micrometer/Prometheus, Grafana dashboards, JSON/Loki structured logs, OpenTelemetry tracing, SLOs, or runbooks | Sprint 27 (#78–#84) |
| **Backup & Disaster Recovery** | Missing | Local Docker Compose PostgreSQL volumes only | Zero automated encrypted backups, zero restore drills, undefined RPO/RTO, undocumented restoration order | Sprint 28 (#86–#88) |
| **Privacy & LGPD Governance** | Partially implemented | CPF masking/redaction in `student-service` and reports; `docs/guardian-access-policy.md`; minor-data rules in ADR 0002 | No formal personal-data inventory, retention/anonymization policy, log PII redaction audit, or legal-review checklist | Sprint 25 (#70) |
| **Documentation & Portfolio Metadata** | Implemented with limitations | Rich `docs/` directory and `docs/engineering-journal.md` | Obsolete Sprint 13–23/14 statements in `README.md`; no `CHANGELOG.md` or `SECURITY.md`; empty GitHub About description and topics; stray `teste-e2e.sh` & 3,670-line `testes.md` at repo root | Sprint 24 (#59, #60, #65), Sprint 25 (#71), Portfolio (#130–#134) |

---

## 2. Production Readiness Gate Matrix

EduTrack **must not** onboard real school or student data until every **P0** and **P1** gate below has verifiable evidence.

| Readiness Dimension | Current Status | Required Objective Evidence | Target Sprint | Blocking Issues |
| --- | --- | --- | --- | --- |
| **Environment & Build Reproducibility** | At Risk | `edutrack.sh` passes regression & ShellCheck; deterministic npm sync; CI resilient to Maven 429; clean repo root | Sprint 24 | #59, #61, #62, #64 |
| **Security & Profile Isolation** | Blocking (Real Data) | `prod` profile fails fast without external `APP_JWT_SECRET`, seeds 0 demo accounts, strips demo login buttons, enforces multi-school boundaries, supports password reset & revocation | Sprint 25 | #66, #67, #68, #69, #71 |
| **LGPD & Minor Data Governance** | Blocking (Real Data) | Personal-data inventory, retention/anonymization runbook, verified PII-free logs, guardian revocation audit, legal-review checklist (no self-certified legal compliance) | Sprint 25 | #70 |
| **Cloud Infrastructure & FinOps** | Missing | Approved cloud ADR with cost ceiling, `terraform validate` + plan/destroy runbook, hardened containers, budget alerts active before public demo | Sprint 26 | #72, #73, #74, #75, #77 |
| **Observability & Incident Readiness** | Missing | Liveness/readiness probes on 7 services, Prometheus metrics, versioned Grafana JSON, redacted JSON logs with `X-Correlation-Id`, SLO definitions, runbooks | Sprint 27 | #78, #79, #80, #81, #83, #84 |
| **Schema Migrations & Disaster Recovery** | Blocking (Real Data) | Flyway/Liquibase migrations across 6 DBs (`ddl-auto=validate`), encrypted automated backups, timed disposable restore drill with cross-service integrity verification, RPO/RTO runbook | Sprint 28 | #85, #86, #87, #88, #90 |
| **Real-DB Quality, Load & Accessibility** | Partial | PostgreSQL + RabbitMQ Testcontainers green, Playwright E2E green in CI, k6 baseline under load, axe-core automated checks, native Android/iOS test report | Sprint 29 | #91, #92, #95, #96, #97 |
| **Empirical Usability Validation** | Unverified | Moderated sessions with synthetic data validating teacher & family workflows, consolidated Orbit tokens, measured SUS & task completion report | Sprint 30 | #98, #99, #100, #101, #103 |
| **Controlled Pilot Readiness** | Charter & gates published | Charter with exit/rollback criteria ([pilot-governance-charter.md](pilot-governance-charter.md)), 100+ synthetic student demo dataset, onboarding guides, documented owner sign-off for `v1.0.0-rc.1` | Sprint 34 | #120, #121, #122, #123, #124 |

---

## 3. Release Milestones (Planned — Not Yet Published)

- **`v0.9.0-beta` (Target: end of Sprint 24, Issue #65)**: Reproducible local baseline, reconciled documentation, `CHANGELOG.md`, reliable launcher and CI, documented technical debt. Requires explicit owner approval before tagging.
- **`v1.0.0-rc.1` (Target: end of Sprint 34, Issue #124)**: Readiness scorecard, draft release notes, known limitations, and owner sign-off checklist published in [docs/releases/v1.0.0-rc.1-readiness.md](releases/v1.0.0-rc.1-readiness.md). **Not tagged yet** — awaits explicit documented owner approval.
