# ADR 0002 — Defer AI Implementation Until Core Operational Workflows (S18–S23) Are Delivered

**Accepted · 2026-12-26** · [Issue #11 — Sprint 14 AI Exploration](https://github.com/telicoscience/EduTrack-Microservices/issues/11)

## Context

In the delivery sequence defined by [docs/platform-capabilities.md](../platform-capabilities.md), Sprint 14 is an explicit post-S17 governance gate: evaluate whether educational AI features should be explored further or deferred, grounded in real user needs, LGPD privacy constraints for minors, human oversight requirements, and objective evaluation criteria. Exploration does not authorize shipping AI code.

Following Sprints 15–17, EduTrack Web now delivers role-based navigation, a multi-school Teacher Workspace with safe class switching, and a keyboard-first class grading grid with scoped local draft recovery, HTTP `409` conflict reconciliation, and deliberate publishing. However, the core daily teaching workflows required for real classroom operations — school calendar & batch make-up scheduling (S18), daily attendance (S19), lesson journals (S20), reusable BNCC teaching plans (S21), term closure (S22), and accessible compliance reports (S23) — are not yet implemented.

## Decision

**Defer all AI/ML implementation** until Sprints 18–23 deliver the complete deterministic academic dataset (calendar, attendance, lesson journals, grades, and term closure) and governance prerequisites below are satisfied. Continue immediately with **Sprint 18 — School Calendar and Batch Make-Up Classes** ([#15](https://github.com/telicoscience/EduTrack-Microservices/issues/15)).

No LLM SDKs, external inference API calls, vector databases, automated grading models, or predictive student-risk classifiers are added to the codebase under this decision.

## Key Constraints for Any Future AI Re-evaluation

1. **LGPD & Minors Data Protection (Lei nº 13.709/2018, Art. 14)**:
   - Student PII (names, CPFs, guardian contact details, individual health/behavioral observations) must **never** be transmitted to third-party hosted LLM providers without explicit legal basis, institutional Data Processing Agreements (DPAs), data minimization/pseudonymization, and zero-retention contractual guarantees.
2. **Mandatory Human-in-the-Loop Oversight**:
   - AI must **never** autonomously assign, adjust, or publish grades, determine pass/fail/recovery status, mark attendance, or send automated alerts to guardians. Every teacher-facing suggestion (e.g., draft lesson plan alignment to BNCC codes or deterministic anomaly summary) must require explicit teacher inspection and confirmation.
3. **Deterministic First, AI Second**:
   - Descriptive indicators (mean, median, passing bands, missing-grade counts, period trends — already implemented deterministically in Sprint 13) and attendance thresholds (S19/S22) must remain 100% auditable, deterministic calculations — never delegated to stochastic language models.
4. **Evaluation & Bias Exit Criteria**:
   - Before any future prototype is approved, a superseding ADR must define: (a) a curated synthetic benchmark dataset, (b) hallucination/factual-grounding thresholds, (c) demographic/socioeconomic fairness checks across schools and shifts, (d) latency/cost budgets, and (e) graceful fallback when inference is unavailable.

## Consequences and Review

- Zero additional operational complexity, cloud billing dependency, or privacy exposure is introduced while core school operations are still under construction.
- Engineering focus moves directly to **Sprint 18** (`classroom-service` school calendar & batch make-up classes) and the remaining S19–S23 roadmap.
- Revisit this decision only after **Sprint 23** is completed and verified, via a superseding ADR.

[Full Sprint 14 AI Exploration Evaluation](../sprint-14-ai-exploration.md) · [Platform Capabilities & Delivery Order](../platform-capabilities.md)
