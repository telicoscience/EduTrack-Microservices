# EduTrack — Quality Engineering & Performance Roadmap (Sprint 29)

> **Parent Epic:** [#50 — Sprint 29: Quality Engineering & Performance](https://github.com/telicoscience/EduTrack-Microservices/issues/50) | **Milestone:** [Milestone 6](https://github.com/telicoscience/EduTrack-Microservices/milestone/6) | **Priority:** `P1`  
> **Status:** Planned work.

---

## 1. Current Quality Baseline (Verified on `main` `df95fc3`)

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
