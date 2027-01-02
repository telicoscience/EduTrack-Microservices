# Blameless Post-Mortem Template (EduTrack SRE)

> **Culture Principle:** Post-mortems focus on systems, tooling, detection, and process gaps — **never** on blaming individuals. Every human mistake is treated as a symptom of missing guardrails or unclear operational feedback.

## Metadata
- **Incident Title:** `<Short descriptive title>`
- **Incident Date (UTC):** `YYYY-MM-DD`
- **Severity:** `SEV1 | SEV2 | SEV3`
- **Incident Commander:** `<Name / Role>`
- **Duration:** `<Start UTC> -> <Resolved UTC> (Total: Xh Ym)`
- **Related Issues / PRs:** `#...`

---

## 1. Executive Summary
2–3 sentences summarizing what happened, who was affected, how it was mitigated, and the systemic fix.

## 2. User & Operational Impact
- **Affected Services / Pipelines:**
- **Affected Users / Workflows:**
- **Error Budget Consumed:** `<X% of 30-day budget>` (or N/A for CI-only incidents)
- **Data Loss / Privacy Impact:** `<None | Details>`

## 3. Timeline (UTC)
| Time (UTC) | Event / Detection / Action |
| --- | --- |
| `HH:MM` | Trigger event or first symptom |
| `HH:MM` | Alert fired / failure detected |
| `HH:MM` | Mitigation applied |
| `HH:MM` | Recovery verified |

## 4. Root Cause & Contributing Factors
- **Direct Technical Cause:**
- **Contributing Systemic Factors (5 Whys):**
  1. ...
  2. ...

## 5. What Went Well
- Fast detections, helpful logs/metrics, effective isolation, etc.

## 6. What Could Be Improved / Where We Got Lucky
- Missing retries, missing alerts, unclear error messages, manual bottlenecks, etc.

## 7. Action Items
| Action Item | Type (`Prevent` / `Detect` / `Mitigate`) | Owner | Tracking Issue | Status |
| --- | --- | --- | --- | --- |
| | | | `#` | Open / Done |
