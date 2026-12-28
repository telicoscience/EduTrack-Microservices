# EduTrack — HCI & Usability Research Plan (Sprint 30)

> **Parent Epic:** [#51 — Sprint 30: Human-Computer Interaction & User Research](https://github.com/telicoscience/EduTrack-Microservices/issues/51) | **Milestone:** [Milestone 7](https://github.com/telicoscience/EduTrack-Microservices/milestone/7) | **Priority:** `P1`  
> **Research Ethics Guardrail:** All usability sessions use **synthetic educational records only**, require informed consent, and are coordinated manually by the project owner. **No automated outreach to participants will be performed, and no usability data will ever be fabricated.**

---

## 1. Current HCI Posture (Verified on `main`)

- **Implemented HCI foundations (Cycle I + Boletim+ IHC Hardening)**:
  - Orbit role-based portals for Teacher, Student, Guardian, and Manager (`docs/orbit.md`).
  - Prevention of false attendance defaults (`UNRECORDED` initial state with bulk preview + undo), shared lesson date between Attendance and Lesson Journal, GOV.UK-style focusable error summary with `#score-{id}` anchor links, `excused` vs `null` vs `0.00` distinction, shared-computer memory-only login mode, read-only supervision overview, and transparent average breakdown (*"Como minha média foi calculada?"*).
  - WCAG 2.1 AA design tokens and keyboard/narrow-viewport smoke tests (`320px`, `360px`, `1015×954`, `1366×768`).
- **Verified Gaps**:
  - Zero empirical sessions conducted yet with external teachers, school managers, students, or guardians.
  - Orbit design tokens exist across Web CSS and Mobile theme files but are not yet consolidated into a single documented design-system specification covering all 15 component/state categories.
  - Several historical Figma frames predate Sprints 18–23 and Orbit updates.

---

## 2. Proposed Participant Plan & Ethics Protocol (Task 30.1 / #98)

When recruited ethically by the owner, the target moderated study sample is:
- **5 teachers** (primary operational persona — EduTrack Web & Boletim+ Mobile)
- **2 school managers** (academic setup, supervision & diary closure — EduTrack Web)
- **Students and guardians** (only when ethically and legally appropriate, with guardian consent for minors)

All sessions operate exclusively on synthetic school fixtures (no real student names, CPFs, or grades), with data minimization, voluntary withdrawal, and anonymized session notes.

---

## 3. Proposed Operational Hypotheses (Task 30.2 / #99 & Task 30.3 / #100)

The targets below are **unvalidated initial hypotheses** to be empirically measured — not claimed achievements:

### Teacher Workflow Hypotheses (`#99`)
| Task | Proposed Target | Measurement Method |
| --- | --- | --- |
| Authenticate into assigned workspace | ≤ 15 seconds | Stopwatch from login screen to class list render |
| Locate an assigned class and subject | ≤ 10 seconds | Time from landing view to opening target class |
| Record daily attendance for 30 synthetic students | ≤ 45 seconds | Time from opening Attendance tab to confirmed save |
| Enter 30 numeric/excused grades for an assessment | ≤ 3 minutes | Time from opening Grade grid to batch save confirmation |
| Record a lesson journal entry | ≤ 1 minute | Time from opening Contents tab to saved taught entry |
| Identify a pending academic task (missing grades / unclosed diary) | ≤ 20 seconds | Time from workspace entry to clicking actionable reminder |

### Student & Guardian Comprehension Tasks (`#100`)
- Locate published grades for a specific subject and academic period.
- Distinguish missing assessments (`null`) from zero (`0.00`) and excused (`excused`) entries.
- Understand recovery requirements and how the current average was calculated.
- Switch between linked dependents safely (Guardian) without stale data carryover.
- Differentiate provisional (mid-term) vs final closed results.

---

## 4. Orbit Design System & Figma Consistency (Tasks 30.4–30.6 / #101–#103)

- **Orbit Consolidation (`#101`)**: Standardize color tokens, typography tokens, spacing scale, responsive breakpoints, buttons, forms, tables, navigation, loading states, empty states, error states, notifications, confirmation dialogs, disabled states, and accessibility states — strictly preserving **Space Grotesk**, **DM Sans**, and the **cobalt, mint, and amber** palette.
- **Figma Audit & Refresh (`#102`)**: Reconcile Figma frames with implemented Sprints 15–23/Orbit screens, fill missing states (empty/error/loading/offline), validate interactive prototypes with the owner, and refresh repository screenshots using synthetic fixtures.
- **Empirical Metrics Synthesis (`#103`)**: Report actual measured **task completion rate**, **time on task**, **error count**, **unnecessary interactions**, **help requests**, **qualitative satisfaction**, and **System Usability Scale (SUS)** score (when sample size is appropriate), explicitly documenting methodology and limitations.
