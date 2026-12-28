# EduTrack — Developer Portfolio & Engineering Evidence Roadmap

> **Parent Epic:** [#57 — Developer Portfolio & Engineering Evidence](https://github.com/telicoscience/EduTrack-Microservices/issues/57) | **Priority:** `P1` | **Total Effort:** 19 SP  
> **Track Mode:** Runs in parallel across Sprints 24–34, turning verified engineering milestones into clear, honest, recruiter- and technical-reviewer-ready evidence.

---

## 1. Portfolio Track Principles

1. **Verifiable evidence only**: Every badge, benchmark, screenshot, and architectural claim must trace directly to a real commit, CI run, or reproducible local/staging command — never projected metrics.
2. **Honest trade-offs**: Senior engineering portfolios stand out by clearly articulating *why* microservices were chosen for learning/domain isolation, *when* a modular monolith would have been simpler, and *what* limitations remain open.
3. **Owner mastery**: The repository owner must be able to walk through, debug, extend, and defend every layer independently (supported by [docs/learning-roadmap.md](learning-roadmap.md)).

---

## 2. Portfolio Deliverables (Issues #130–#134)

| Deliverable | Issue | Priority | SP | Trigger / Best Timing | Key Artifacts |
| --- | --- | --- | --- | --- | --- |
| **Portfolio 01 — Professional README** | [#130](https://github.com/telicoscience/EduTrack-Microservices/issues/130) | P1 | 3 | After Sprint 24 (#60, #65) & updated after Sprint 26 (#75) | Executive summary, `"Less paperwork. More teaching."` value proposition, updated synthetic screenshots, architecture diagram, stack/CI badges, quickstart & demo instructions, honest known limitations, roadmap links, live demo link (only once `#75` is live) |
| **Portfolio 02 — Technical Demonstration Video** | [#131](https://github.com/telicoscience/EduTrack-Microservices/issues/131) | P2 | 3 | After Sprint 26 (#75) / Sprint 27 (#80) | 2–3 minute English walkthrough script using synthetic data demonstrating: JWT/RBAC isolation, teacher Attendance + Gradebook flow, guardian dependent switching in Boletim+, microservices + RabbitMQ architecture, and Grafana monitoring once live |
| **Portfolio 03 — Architecture Case Study** | [#132](https://github.com/telicoscience/EduTrack-Microservices/issues/132) | P1 | 5 | After Sprint 26 (#72) & Sprint 28 (#89) | Deep engineering write-up comparing EduTrack's 7-service architecture vs a Spring Modulith / modular monolith, database-per-service ownership, distributed consistency (`Idempotency-Key`, `207 Multi-Status`, Transactional Outbox trade-offs), sync REST vs async RabbitMQ boundaries, real infrastructure cost numbers, and candid lessons learned |
| **Portfolio 04 — DevOps & SRE Evidence Pack** | [#133](https://github.com/telicoscience/EduTrack-Microservices/issues/133) | P2 | 3 | After Sprint 27 (#80, #84), Sprint 28 (#87) & Sprint 29 (#95) | Curated links/screenshots of Terraform IaC (`infra/`), GitHub Actions CI/CD runs, Grafana dashboards, real incident post-mortems (Maven Central HTTP 429 & `grades.excused` PostgreSQL DDL upgrade), timed backup/restore drill logs, and k6 p50/p95/p99 reports |
| **Portfolio 05 — Technical Interview Preparation** | [#134](https://github.com/telicoscience/EduTrack-Microservices/issues/134) | P1 | 5 | Continuous across Cycle II | Complete 19-topic hands-on mastery checklist and exercises maintained in [docs/learning-roadmap.md](learning-roadmap.md) |

---

## 3. Target Audience Mapping

- **Hiring Managers & Engineering Leads**: Portfolio 01 (README) + Portfolio 02 (2–3 min video) + Portfolio 03 (Architecture trade-offs).
- **Senior Backend / Distributed Systems Interviewers**: Portfolio 03 (Case study) + Portfolio 05 (19-topic code mastery) + `docs/engineering-journal.md`.
- **DevOps / SRE / Platform Reviewers**: Portfolio 04 (Terraform, CI/CD, Grafana, DR drills, k6) + `docs/disaster-recovery-plan.md` + `docs/observability-roadmap.md`.
