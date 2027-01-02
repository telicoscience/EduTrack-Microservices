# Controlled Educational Pilot — Onboarding Guides & End-to-End Execution Playbook

- **Issue:** [#122](https://github.com/telicoscience/EduTrack-Microservices/issues/122) (Sprint 34 — [#55](https://github.com/telicoscience/EduTrack-Microservices/issues/55))
- **Prerequisites:** [Pilot Governance Charter](pilot-governance-charter.md) (`#120`), 104-student synthetic dataset (`python3 scripts/seed-demo-data.py --profile pilot`, `#121`).
- **Audience:** School directors, secretariats, teachers, and pilot facilitators (plain operational language, zero internal developer jargon).

---

## 1. Environment Preparation (Facilitator — 5 Minutes)

```bash
./scripts/edutrack.sh start
python3 scripts/seed-demo-data.py --profile pilot
```

Verify synthetic accounts ready for the walkthrough:
- **Director / Manager (Web `:5173`):** `manager@edutrack.local` / `Manager123!`
- **Teachers (Web `:5173` & Boletim+ Mobile `:8088`):** `prof1@pilot.edutrack.local` through `prof5@pilot.edutrack.local` / `Teacher123!`
- **Student / Guardian (Boletim+ `:8088` or Web Portal):** `student@edutrack.local` / `Student123!`, `guardian@edutrack.local` / `Guardian123!`

---

## 2. Manager / Secretariat Onboarding Checklist

1. **Sign In & Verify Dashboard:** Open EduTrack Web (`http://localhost:5173`), sign in as `MANAGER`, and inspect the **Supervision Overview** (read-only indicator showing classes with unrecorded attendance, pending lesson journals, or `< 75%` attendance alerts).
2. **School Calendar & Make-Up Day Setup (`/calendar`):** Confirm academic periods (`2026-PIL-B1`..`B4`), holidays, and test a dry-run preview of a Make-Up Saturday (`Sábado letivo`) before confirming.
3. **Bulk Roster Onboarding (`POST /students/import/preview` → `/apply`):** Run a dry-run CSV import preview first, review duplicate/validation diagnostics, and commit only clean batches.
4. **Operational Reports & PDF Issuance:** Export Teacher Workload & Diary Closure report (`/reports/workload/export?format=csv|html`) and inspect classroom recovery/missing-grade queues (`/report-cards/classroom/{id}/operations`).
5. **Scoped Institutional Announcement:** Publish a `SCHOOL_ALL` or `CLASSROOM_SCOPE` notice (`POST /notifications/announcements`) and verify that revoked guardians receive zero visibility.

---

## 3. Teacher Onboarding Checklist

1. **Sign In (Shared-Computer Mode when in school lab):** Check *"Computador compartilhado"* on shared lab PCs so no session token persists in `localStorage`.
2. **Open My Classes (`/teacher/classes` or Boletim+ Mobile):** Confirm your assigned classrooms (`6º A`–`9º A`) and switch language if desired (`pt-BR` / `en-US` / `es`).
3. **Daily Attendance Walkthrough (`Frequência`):**
   - Notice students start as **`UNRECORDED` (*Sem registro*)** — never silently marked present.
   - Mark individual absences or use bulk *"Mark remaining as Present"* with preview + Undo.
   - On Boletim+ Mobile, toggle offline mode to verify queued attendance persists and syncs idempotently when back online.
4. **Lesson Journal Walkthrough (`Conteúdos`):**
   - Notice the date synchronizes automatically with Attendance.
   - Record topic, summary, and BNCC skill codes (`EF...`), or apply a reusable Teaching Plan (always inserted strictly as `DRAFT`).
5. **Grade Submission Walkthrough (`Notas`):**
   - Enter grades in the 4-term annual grid using keyboard (`Enter`, `Arrow*`, `Escape`).
   - Verify explicit distinction between **`null` (Pendente)**, **`0,00` (Zero explícito)**, and **`Justificada` (Excused)**.
   - Save drafts first; confirm explicit online publication only when ready for students and guardians to see.
6. **Diary Closure & Accessible Reports (`Fechamento` / `Relatórios`):**
   - Resolve any blockers highlighted by actionable reminders.
   - Preview the Class Attendance & Diary Report, then export **UTF-8 CSV**, **Accessible HTML**, or **Versioned PDF (`?format=pdf`)**.

---

## 4. Guardian & Student Consultation Walkthrough

1. Sign in as Guardian (`guardian@edutrack.local`) on EduTrack Web Portal or Boletim+ Mobile.
2. Switch between linked dependents; verify only **`PUBLISHED`** grades appear (zero `DRAFT` grades and zero raw CPF).
3. Open *"Como minha média foi calculada?"* to inspect the applied grading policy version, recovery rule, and excused evaluations.
4. Export/Print A4 Student Report Card (`?format=pdf`) and verify the non-official internal conference disclaimer.

---

## 5. Structured Feedback Capture Template (Zero PII)

| Field | Value to Record |
| --- | --- |
| Session Date & Role | `YYYY-MM-DD` · `MANAGER` / `TEACHER` / `GUARDIAN` / `STUDENT` |
| Participant Code | Anonymized (`P-01`, `P-02` — never record real name/CPF) |
| Core Task | Attendance / Lesson Journal / Grade Entry / Reports / Guardian Portal |
| Completed Without Help? | Yes / Partial / No |
| Elapsed Time (seconds) | Measured wall-clock time |
| Friction / Error Observed | Objective behavioral observation |
| SUS Score (End of Session) | Aggregated via `python3 scripts/sus_report.py` |

---

## 6. Pilot Incident Recording Template (Linked to Sprint 27 SRE Runbooks)

| Field | Required Entry |
| --- | --- |
| **Incident ID & UTC Timestamp** | `PILOT-INC-YYYYMMDD-NN` |
| **Severity Level** | `SEV1` / `SEV2` / `SEV3` / `SEV4` (see [docs/runbooks/README.md](runbooks/README.md)) |
| **Correlation ID (`X-Correlation-Id`)** | Copied from browser network header or error toast |
| **Affected Module & Role** | e.g., `grade-service` / `TEACHER` |
| **Runbook Triggered** | [01-service-outage.md](runbooks/01-service-outage.md) · [02-database-degradation.md](runbooks/02-database-degradation.md) · [03-rabbitmq-outbox-backlog.md](runbooks/03-rabbitmq-outbox-backlog.md) · [04-auth-lockout-spike.md](runbooks/04-auth-lockout-spike.md) |
| **Immediate Mitigation** | Action taken and recovery timestamp |
| **Post-Mortem Required?** | Mandatory within 48h for `SEV1`/`SEV2` ([postmortem template](postmortems/TEMPLATE.md)) |
