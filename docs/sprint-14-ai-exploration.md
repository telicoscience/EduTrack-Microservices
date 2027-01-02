# Sprint 14 — AI Exploration & Governance Review

**Issue:** [#11](https://github.com/telicoscience/EduTrack-Microservices/issues/11)  
**Decision:** **DEFER** implementation until after Sprint 23 (see [ADR 0002](adr/0002-ai-exploration-decision.md))  
**Review Date:** 2026-12-26 (completed immediately after Sprint 17 per [docs/platform-capabilities.md](platform-capabilities.md))

---

## 1. Educational Need Assessment (Post-Sprint 17)

| Candidate AI Use Case | Current Deterministic Alternative in EduTrack | Real Gap Today? | Verdict |
| --- | --- | --- | --- |
| Automated student dropout / failure risk scoring | Sprint 13 Learning Analytics (`/analytics/overview`, `/analytics/students/{id}/trends`, `/analytics/data-quality`) | Missing attendance (S19) and lesson-journal data (S20); predictive ML on grades alone risks severe false positives and socioeconomic bias | **Defer** — complete S19/S22 attendance & diary signals first; keep risk flags rule-based and explainable |
| Automated essay/open-ended grading | Teacher-entered numeric scores with `GradeHistory` audit trail (S8/S9/S17) | EduTrack does not collect student submissions or essay text; high accountability risk | **Reject / Out of Scope** — grading authority stays strictly human |
| Teacher assistant for BNCC lesson-plan drafting | Planned deterministic reusable plan templates & BNCC skill catalog (S21) | S21 catalog does not exist yet | **Defer** — revisit only after S21 catalog is built; any future helper must be strictly opt-in and never touch student PII |
| Natural-language summary of class progress for guardians | Published report cards in Boletim+ Mobile + explicit `grade.published` notifications (S8/S10/S11) | Risk of hallucinating unpublished `DRAFT` grades or misstating recovery rules | **Defer** — deterministic templates are safer and fully auditable |

## 2. Privacy, Legal & LGPD Boundaries (Minors)

EduTrack processes academic records of minors. Under Brazil's **LGPD (Lei nº 13.709/2018, Art. 14)**, processing children's and adolescents' data must serve their best interest with strict purpose limitation and transparency:

- **No raw PII to external inference APIs**: Student names, registration numbers, CPFs, guardian details, and individual grades must never leave institutional control to third-party LLM endpoints without a signed DPA, explicit institutional consent, and zero-training/zero-retention guarantees.
- **Draft confidentiality boundary**: Unpublished `DRAFT` grades and pending attendance must never be indexed into shared embeddings or cross-role retrieval stores.
- **Role isolation preservation**: Any future AI feature must enforce the exact same server-side RBAC and ownership boundaries (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN` with active-link revocation checks) established in Sprint 9.

## 3. Human-in-the-Loop & Accountability Guardrails

- **No silent mutations**: AI outputs may only propose editable drafts in teacher-only views — never write directly to `grade-service`, `classroom-service`, or `notification-service`.
- **Explainability**: Every indicator presented to teachers or managers must trace directly back to verifiable database records (activities, grades, attendance counts, and policy version).
- **Fail-safe degradation**: All EduTrack core operations must function 100% identically if any future AI component is disabled or unreachable.

## 4. Exit Criteria to Re-Open AI Exploration (Post-Sprint 23)

AI exploration may only transition to a bounded technical prototype after **all** of the following are verified:

1. Sprints 18–23 (Calendar, Attendance, Lesson Journal, BNCC Plans, Term Closure, Reports) are delivered and verified.
2. A single concrete teacher workflow demonstrates measurable friction that deterministic UX cannot solve (e.g., drafting BNCC-tagged lesson outlines from public curriculum standards with zero student PII).
3. A superseding ADR specifies privacy architecture (local/on-prem model or DPA-backed zero-retention endpoint), bias/hallucination test suite on synthetic data, human approval UX, and operational cost ceiling.

## 5. Reconciliation in Sprint 35 (2027-01-02 — Epic #56, Issues #125–#129)

All Sprint 18–34 prerequisites defined in Section 4 have been met. Sprint 14's deferral gate is formally reconciled by **[ADR 0011 — Provider-Independent, Privacy-Preserving Applied Educational AI Governance](adr/0011-applied-educational-ai-governance.md)** (`#125`), accompanied by four bounded, zero-PII evaluation studies and automated safety harnesses:
- **#125 — Architecture & LGPD Governance:** [ADR 0011](adr/0011-applied-educational-ai-governance.md) (default `app.ai.enabled=false` kill-switch, zero raw PII, mandatory human writes).
- **#126 — Teacher Productivity Assistant Evaluation:** [ai-teacher-assistant-evaluation.md](ai-teacher-assistant-evaluation.md).
- **#127 — Explainable Early-Warning Indicators:** [learning-analytics.md](learning-analytics.md) + deterministic `ExplainableEarlyWarningEvaluator` in `grade-service`.
- **#128 — Assisted Assessment Correction Evaluation:** [ai-assisted-correction-evaluation.md](ai-assisted-correction-evaluation.md).
- **#129 — AI Safety, Bias, Privacy, Cost & Kill-Switch Harness:** [ai-safety-and-killswitch-evaluation.md](ai-safety-and-killswitch-evaluation.md) + `scripts/ai_safety_eval_harness.py`.
