# Controlled Educational Pilot Governance & Readiness Charter

- **Issue:** [#120](https://github.com/telicoscience/EduTrack-Microservices/issues/120) (Sprint 34 — [#55](https://github.com/telicoscience/EduTrack-Microservices/issues/55))
- **Status:** Ready for owner & partner-institution governance sign-off
- **Rule:** **No real-school or real-student pilot may start automatically.** Every Go/No-Go gate below requires explicit documented sign-off.

---

## 1. Pilot Objectives

1. Validate EduTrack Web + Boletim+ Mobile in a controlled academic cycle (minimum 4 weeks / 1 bimester rehearsal) focusing on daily teacher attendance, gradebook entry, class diary closure, and family report-card visibility.
2. Measure operational time savings, error rates, and System Usability Scale (SUS) against the Sprint 30 baseline protocol ([usability-research-plan.md](usability-research-plan.md)) and Sprint 29 k6 performance baselines ([quality-engineering-roadmap.md](quality-engineering-roadmap.md)).
3. Confirm operational resilience (backups, restore drills, observability alerts, incident response, and safe exit portability) before any multi-school production rollout.

---

## 2. Institution Selection Criteria

A candidate pilot institution must satisfy all criteria:
- **Scale:** 1 school, 100–350 enrolled students, 4–12 classrooms, 5–15 active teachers, 1 principal/director, and 1 school secretariat focal point.
- **Technical Readiness:** Reliable administrative internet at the secretariat plus intermittent/mobile connectivity in classrooms (to validate Boletim+ offline-first queue `#109`–`#114`).
- **Governance Readiness:** Written authorization from school leadership, named Privacy/LGPD focal point (DPO or institutional legal representative), and agreement to run **Phase 0 on 100% synthetic data** (`--profile pilot`) before any real-data onboarding.
- **Parallel-Run Safety:** During the first bimester, the school maintains its existing statutory register in parallel until final reconciliation confirms zero discrepancies.

---

## 3. Participant Roles & Approval Requirements

| Role | Responsibility | Required Sign-Off |
| --- | --- | --- |
| **Project Owner / Platform Lead** | Infrastructure operation, backups, monitoring, incident response, release sign-off | Technical Go/No-Go & `v1.0.0-rc.1` approval |
| **School Director / Principal** | Institutional sponsorship, academic calendar & grading policy approval, teacher onboarding | Institutional Pilot Agreement |
| **School Secretariat Lead** | Roster validation, CSV preview/import, enrollments, official document verification | Data-accuracy & exit-export verification |
| **Institutional Legal / DPO** | Legal basis under LGPD Arts. 7º, 11º, and 14º (minors), privacy notice, DPA with hosting provider | Mandatory Legal Sign-Off (blocking real data) |
| **Pilot Teachers (5+)** | Daily attendance, lesson journals, grade entry, structured feedback & incident reporting | Voluntary informed consent |
| **Pilot Students & Guardians** | Read-only Boletim+ Web/Mobile consultation and usability feedback | Informed consent + legal guardian consent for minors |

---

## 4. Objective Go / No-Go Prerequisites

| Gate | Reference Evidence | Blocking Real Data? |
| --- | --- | --- |
| **1. Security & Profile Isolation (Sprint 25)** | `prod` profile fail-fast secret guard, 0 demo accounts/credentials in prod bundles, password policy + 5-attempt lockout, session revocation (`#66`–`#71`) | **YES (P0)** |
| **2. Privacy & LGPD Technical Safeguards (Sprint 25)** | Column-level data inventory, `PiiRedactor` log safety tests, CPF masking, live guardian revocation (`#70`) | **YES (P0)** |
| **3. Qualified Legal / DPO Review** | Signed privacy notice, retention schedule reconciled with LDB/MEC, and hosting DPA | **YES (P0 — Human/Legal)** |
| **4. Flyway Migrations & Verified Backup/Restore (Sprint 28)** | All 6 DBs on `ddl-auto=validate`, AES-256 encrypted backup (`scripts/backup-postgres.sh`), timed disposable restore drill (`scripts/restore-drill.sh --disposable`, verified 6s restore / 0 orphans, `#85`–`#90`) | **YES (P0)** |
| **5. Observability & Incident Runbooks (Sprint 27)** | `/actuator/health/readiness` probes, Prometheus/Grafana alerts (`SEV1`–`SEV4`), redacted JSON logs, 4 runbooks (`#78`–`#84`) | **YES (P1)** |
| **6. Automated Quality & Synthetic Scale (Sprints 29–34)** | CI 17/17 green (PostgreSQL 16 + RabbitMQ 3 Testcontainers, Playwright + `axe-core`, OpenAPI contract gate), 100+ synthetic student demo (`#121`) | **YES (P1)** |
| **7. Usability & Physical Mobile Verification (Sprints 29, 30, 32)** | Moderated synthetic sessions (`#99`, `#100`, `#103`) and physical Android/iOS airplane-mode QA (`#97`) | **YES (P1 — Human/Device)** |

---

## 5. Privacy Safeguards

1. **Zero Real PII in Demos/Logs/Telemetry:** Synthetic-only data in dev/staging; automated regex PII redaction in JSON logs; zero student identifiers in Prometheus metrics or traces.
2. **Minimization by Role:** Teachers never view student CPF; students and guardians never view unpublished `DRAFT` grades; revoked guardians lose access immediately across `student-service`, `grade-service`, `classroom-service`, and `notification-service`.
3. **Offline Mobile Safety:** Boletim+ stores only `{ studentId, name, registration }` with 24h/72h cache TTL and performs synchronous wipe on logout or account switch ([ADR 0009](adr/0009-boletim-plus-offline-first.md)).
4. **No External AI or Outbound Blasts:** AI features remain off by default (`app.ai.enabled=false`); external email/push channels remain disabled (`externalChannelsActive=false`) until formal opt-in and provider DPA.

---

## 6. Support Procedures & Incident SLAs

All pilot incidents follow the severity matrix and runbooks established in Sprint 27 ([docs/runbooks/](runbooks/)):
- **SEV1 (Full outage / data integrity or unauthorized PII exposure):** Acknowledge ≤ 30 min during school hours; immediate containment (rollback or maintenance mode); blameless post-mortem within 48h ([docs/postmortems/](postmortems/)).
- **SEV2 (Degraded gradebook/attendance or sync queue failure):** Acknowledge ≤ 2 business hours; mitigation or workaround within same school day.
- **SEV3 (Single-report formatting issue or non-blocking UI friction):** Logged in pilot feedback tracker; triaged weekly.
- **SEV4 (Enhancement request):** Captured in backlog without interrupting pilot stability.

---

## 7. Quantitative Success & Failure (Abort) Criteria

### Success Criteria (for Pilot Graduation)
- ≥ 90% task completion on core teacher routines (daily attendance, grade entry, diary closure) without engineer intervention.
- Zero unauthorized cross-role or revoked-guardian data disclosures (`0` SEV1 privacy incidents).
- Availability ≥ 99.5% during school hours (07:00–22:00 BRT) and zero confirmed data loss across backups/syncs.
- Median SUS score ≥ 70 across participating educators (minimum sample defined in [usability-research-plan.md](usability-research-plan.md)).

### Automatic Pause / Abort Criteria
- Any confirmed cross-tenant, cross-student, or revoked-guardian data leak (`SEV1` privacy incident).
- Confirmed data corruption or unrecoverable loss of submitted grades/attendance.
- Unresolved outage exceeding 4 consecutive school hours during grade-closing week.
- Institutional Director or DPO written request to suspend or terminate the pilot.

---

## 8. Guaranteed Rollback & Safe Exit Strategy

At any moment (scheduled end or early termination), the school retains 100% ownership of its academic data:
1. **Freeze Writes:** Switch pilot instance to read-only maintenance mode after notifying the School Director.
2. **Full Institutional Export:** Generate and hand over verified, LGPD-scoped archives:
   - Student roster CSV (`GET /students/export`), individual & classroom report cards (CSV/HTML/PDF via `/report-cards/.../export`), class attendance & diaries (CSV/HTML/PDF via `/reports/assignments/{id}/diary/export`), teacher workload summary (`/reports/workload/export`), and encrypted PostgreSQL backup checksum manifest.
3. **Signed Receipt:** Obtain written confirmation from the School Director/Secretariat that exported archives were opened and reconciled.
4. **Verified Data Deletion & Retention Compliance:** Destroy pilot PostgreSQL volumes, encrypted backups beyond legally mandated statutory retention windows, and revoke all pilot JWT signing keys/sessions, issuing a written **Pilot Data Erasure Certificate** referencing container/volume IDs and UTC timestamps.
