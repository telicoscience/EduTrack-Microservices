# EduTrack — Developer Portfolio & Engineering Evidence Roadmap

> **Parent Epic:** [#57 — Developer Portfolio & Engineering Evidence](https://github.com/telicoscience/EduTrack-Microservices/issues/57) | **Priority:** `P1` | **Total Effort:** 19 SP  
> **Status:** Deliverables `#130`, `#132`, `#133`, and `#134` published and link-verified; `#131` timed English script & storyboard ready (awaiting owner screen recording to publish final video file).

---

## 1. Portfolio Track Principles

1. **Verifiable evidence only**: Every badge, benchmark, screenshot, and architectural claim must trace directly to a real commit, CI run, or reproducible local/staging command — never projected metrics.
2. **Honest trade-offs**: Senior engineering portfolios stand out by clearly articulating *why* microservices were chosen for learning/domain isolation, *when* a modular monolith would have been simpler, and *what* limitations remain open.
3. **Owner mastery**: The repository owner must be able to walk through, debug, extend, and defend every layer independently (supported by [docs/learning-roadmap.md](learning-roadmap.md)).

---

## 2. Portfolio Deliverables (Issues #130–#134)

| Deliverable | Issue | Priority | SP | Status | Delivered Artifact |
| --- | --- | :---: | :---: | --- | --- |
| **Portfolio 01 — Professional README** | [#130](https://github.com/telicoscience/EduTrack-Microservices/issues/130) | P1 | 3 | **Delivered & Verified** | [`README.md`](../README.md) (executive showcase, CI & stack badges, architecture diagram, Orbit & Boletim+ galleries, quickstart/demo profiles, ADRs, honest open gates) + [`scripts/verify-portfolio-links.py`](../scripts/verify-portfolio-links.py) |
| **Portfolio 02 — Technical Demonstration Video** | [#131](https://github.com/telicoscience/EduTrack-Microservices/issues/131) | P2 | 3 | **Script Ready (Awaiting Owner Recording)** | [`docs/demo-video-script.md`](demo-video-script.md) (timed 155s / 2m35s English voiceover & storyboard, synthetic reset commands, zero-PII checklist) |
| **Portfolio 03 — Architecture Case Study** | [#132](https://github.com/telicoscience/EduTrack-Microservices/issues/132) | P1 | 5 | **Delivered & Verified** | [`docs/architecture-case-study.md`](architecture-case-study.md) (Microservices vs. Modular Monolith matrix, data ownership, consistency patterns, ADR 0007 cost math, 5 real EduTrack incidents) |
| **Portfolio 04 — DevOps & SRE Evidence Pack** | [#133](https://github.com/telicoscience/EduTrack-Microservices/issues/133) | P2 | 3 | **Delivered & Verified** | [`docs/devops-sre-evidence-pack.md`](devops-sre-evidence-pack.md) (Terraform IaC, 17-job CI/CD runs, 7 Grafana dashboards, SLOs/runbooks, Maven 429 post-mortem, 6s DR restore drill, k6 `102.32 ms` p95 baseline) |
| **Portfolio 05 — Technical Interview Preparation** | [#134](https://github.com/telicoscience/EduTrack-Microservices/issues/134) | P1 | 5 | **Delivered & Verified** | [`docs/learning-roadmap.md`](learning-roadmap.md) (19 stack topics mapped to verified EduTrack source paths, recruiter Q&As, debugging drills & oral defense checkpoints) |

---

## 3. Target Audience Mapping

- **Hiring Managers & Engineering Leads**: [Executive README](../README.md) (`#130`) + [2–3 Min Demo Script](demo-video-script.md) (`#131`) + [Architecture Case Study](architecture-case-study.md) (`#132`).
- **Senior Backend / Distributed Systems Interviewers**: [Architecture Case Study](architecture-case-study.md) (`#132`) + [19-Topic Mastery Guide](learning-roadmap.md) (`#134`) + [Engineering Journal](engineering-journal.md).
- **DevOps / SRE / Platform Reviewers**: [DevOps & SRE Evidence Pack](devops-sre-evidence-pack.md) (`#133`) + [Disaster Recovery Plan](disaster-recovery-plan.md) + [Observability Roadmap](observability-roadmap.md).

---

## 4. Automated Integrity Verification

```bash
python3 scripts/verify-portfolio-links.py --check-backticks docs/learning-roadmap.md
```
