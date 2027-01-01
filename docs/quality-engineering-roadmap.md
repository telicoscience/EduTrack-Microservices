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
