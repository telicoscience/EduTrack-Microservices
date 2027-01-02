# ADR 0011 — Provider-Independent, Privacy-Preserving Applied Educational AI Governance

- **Status:** Accepted (Reconciles and supersedes deferral gate in [ADR 0002](0002-ai-exploration-decision.md) / [Issue #11](https://github.com/telicoscience/EduTrack-Microservices/issues/11))
- **Date:** 2027-01-02
- **Related Issues:** [#56](https://github.com/telicoscience/EduTrack-Microservices/issues/56) (Sprint 35 Epic), [#125](https://github.com/telicoscience/EduTrack-Microservices/issues/125)–[#129](https://github.com/telicoscience/EduTrack-Microservices/issues/129)

## Context

In December 2026, [ADR 0002](0002-ai-exploration-decision.md) deferred all AI/ML work until Sprints 18–23 completed the deterministic core (calendar, attendance, lesson journals, BNCC catalog, diary closure, and reports). All of Sprints 18–34 are now delivered and verified. Before any AI capability is ever enabled for a school, EduTrack requires a binding architectural and LGPD Art. 14 governance boundary.

## Decision

Adopt a **Provider-Independent, Zero-PII, Human-in-the-Loop AI Boundary** governed by 6 non-negotiable invariants:

1. **Bounded Use Cases Only**:
   - **Permitted (Opt-in Drafts / Read-Only Assistance):** (a) Zero-PII BNCC teacher lesson-plan & activity drafting (`#126`); (b) 100%-DB-grounded explainable early-warning indicators (`#127`); (c) OMR/OCR objective answer-sheet draft suggestions with mandatory item-by-item teacher confirmation (`#128`).
   - **Explicitly Prohibited:** Automated grade assignment or publication, automated student pass/fail/retention decisions, opaque black-box dropout prediction scores, and unmoderated student chatbots.
2. **Provider-Independent Port/Adapter Boundary**:
   - Core domain services (`grade-service`, `classroom-service`, `activity-service`) must never depend directly on vendor SDKs (OpenAI, Anthropic, Google, local Ollama). Any future integration sits behind a narrow `PedagogicalAiPort` interface with a default `DisabledPedagogicalAiAdapter` active whenever `app.ai.enabled=false`.
3. **LGPD Art. 14 Zero-Raw-PII Prompt Firewall**:
   - Student names, CPFs, registration IDs, guardian emails/phones, health notes, and unpublished `DRAFT` grades **must be stripped/blocked before any prompt leaves institutional boundaries**.
   - External inference APIs are prohibited for real minor data without a signed DPA, zero-training/zero-retention contractual clause, and institutional DPO authorization.
4. **Mandatory Human-in-the-Loop Writes**:
   - AI outputs may only populate **editable, teacher-only `DRAFT` proposals** in the UI. Every persistent write requires an explicit authenticated human click recorded with actor attribution (`GradeHistory`, `LessonJournal`, `TeachingPlan`).
5. **Operating Cost Ceiling & Quotas**:
   - Default operating cost is **USD 0.00/month** (`app.ai.enabled=false`).
   - If a future pilot opts in to hosted LLM drafting on zero-PII BNCC curriculum inputs (~500 teacher requests/month at ~2k tokens/req ≈ 1M tokens/month), estimated cost stays ≤ **USD 5–15/month** enforced by per-school monthly token quotas and hard circuit breakers.
6. **Instant Kill-Switch & Fail-Safe Parity**:
   - Setting `APP_AI_ENABLED=false` (the default) disables all AI routes and adapters immediately; 100% of EduTrack academic workflows operate identically with zero degraded functionality.

## Evaluation Methodology

Every candidate workflow must pass the synthetic evaluation harness (`scripts/ai_safety_eval_harness.py`, `#129`) covering:
- **Zero-PII Leakage:** 0/N prompts containing synthetic CPF, email, phone, or student full name pass the prompt guard.
- **Factual Grounding / Hallucination:** 100% of BNCC codes referenced exist in `/bncc-skills`; 100% of early-warning factors map to concrete DB records.
- **Bias & Equity:** Deterministic parity across school shifts (`Morning`/`Afternoon`/`Evening`) and modalities (`ELEMENTARY`/`EJA`).
- **Kill-Switch Verification:** Automated test confirms identical core behavior when `AI_ENABLED=false`.

## Limitations

- This ADR does not authorize purchasing paid LLM API credits or enabling live external inference on real school data.
- Formal legal/DPO review remains mandatory prior to activating any external AI subprocessor.
