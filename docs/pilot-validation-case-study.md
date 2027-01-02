# Pilot Product Validation Rubric & Baseline Comparison Case Study

- **Issue:** [#123](https://github.com/telicoscience/EduTrack-Microservices/issues/123) (Sprint 34 — [#55](https://github.com/telicoscience/EduTrack-Microservices/issues/55))
- **Status:** Validation framework & baseline metrics published; **human pilot execution status: `N = 0` sessions conducted** (zero fabricated metrics).

> **Integrity Rule:** Per Issue #123 (*Out of Scope: Inventing pilot metrics before execution occurs*), this document strictly separates **verified engineering baselines** (measured in Sprints 28–33) from **pending human pilot measurements** (`TBD — awaiting moderated sessions`).

---

## 1. Verified Pre-Pilot Engineering Baselines

| Dimension | Verified Baseline | Evidence Source |
| --- | --- | --- |
| **API Throughput & Latency (k6)** | `89.74 req/s`, `p50 = 16.49ms`, `p95 = 102.32ms`, `p99 = 252.92ms`, HTTP error rate `0.05%` across `3,797` requests (`1.48 GB` combined JVM RSS) | Sprint 29 (`#95`, `perf/edutrack-load.js`) |
| **Backup & 6-DB Disaster Recovery** | `2s` AES-256 encrypted backup, `6s` full 6-DB disposable restore, `0` cross-service orphans | Sprint 28 (`#86`–`#88`, `scripts/test-dr-pipeline.sh`) |
| **Web Accessibility & Responsive Parity** | `0` critical/serious `axe-core` violations, `0` horizontal overflow at `320px`/`360px`/`720px`/`1440px` across `pt-BR`/`en-US`/`es`/`x-pseudo` | Sprints 30–31 (`frontend/tests/sprint30-*.e2e.js`, `sprint31-i18n.e2e.js`) |
| **Mobile Offline-First Resilience** | `7/7` automated disruption scenarios passing (airplane mode, flaky Wi-Fi, HTTP `207`, restart, TTL, `409` conflict, `403`/`401` + logout wipe) | Sprint 32 (`#114`, `mobile/tests/offlineResilience.test.mjs`) |
| **Synthetic School Scale** | `104` synthetic students, `5` teachers, `4` classrooms, `4` bimesters, `35` guardians (`100%` idempotent double-run) | Sprint 34 (`#121`, `scripts/test-seed-pilot.py`) |
| **Human Usability & Pilot Sessions** | **`N = 0` moderated sessions conducted** (SUS & human task-completion timings remain unmeasured until real educators execute [pilot-execution-playbook.md](pilot-execution-playbook.md)) | Sprint 30 (`#98`–`#100`, `#103`) |

---

## 2. Empirical Pilot Comparison Matrix (To Be Populated Only From Recorded Session Logs)

Use `python3 scripts/pilot_metrics_report.py <session-logs.json>` to compute objective aggregates from anonymized session logs (refuses `N = 0` fabrication and rejects PII keys like `cpf`/`email`/`fullName`):

| Metric | Paper / Legacy Baseline | EduTrack Pilot Target | Measured Pilot Result | Sample Size (`N`) & Date |
| --- | --- | --- | --- | --- |
| Daily Attendance (30 students) | Recorded in pre-pilot observation | ≤ 90s median, ≥ 90% completion | *Pending (`N = 0`)* | — |
| Term Gradebook Entry (30 students) | Recorded in pre-pilot observation | ≤ 180s median, 0 accidental draft leaks | *Pending (`N = 0`)* | — |
| Class Diary & PDF Report Export | Recorded in pre-pilot observation | ≤ 60s median, 100% preview-first | *Pending (`N = 0`)* | — |
| Guardian Report Consultation | Recorded in pre-pilot observation | ≥ 90% unassisted completion | *Pending (`N = 0`)* | — |
| System Usability Scale (SUS) | N/A | Median ≥ 70 | *Pending (`N = 0`)* | — |

---

## 3. Workflow Gap → Backlog Prioritization Protocol

Every friction event or defect observed during pilot rehearsals maps deterministically to a GitHub issue:
1. **P0 (Blocker / Privacy / Data Integrity):** Pause pilot per [pilot-governance-charter.md](pilot-governance-charter.md) §7; fix before resuming.
2. **P1 (Core Teacher/Secretariat Friction):** Prioritize into immediate patch sprint before `v1.0.0` GA.
3. **P2/P3 (Network Scale / Discovery Candidates):** Link to Epic [#138](https://github.com/telicoscience/EduTrack-Microservices/issues/138) or Commercial Discovery [#58](https://github.com/telicoscience/EduTrack-Microservices/issues/58) (`#135`–`#136`).
