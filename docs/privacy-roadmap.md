# EduTrack — Privacy & LGPD Readiness Inventory (Sprint 25 / #70)

> **Primary Issue:** [#70 — Task 25.5: Privacy and LGPD readiness inventory, retention and log redaction](https://github.com/telicoscience/EduTrack-Microservices/issues/70)  
> **Parent Epic:** [#46 — Sprint 25: Identity, Security & Privacy](https://github.com/telicoscience/EduTrack-Microservices/issues/46) | **Priority:** `P0`  
> **Mandatory Legal Disclaimer:** Technical and architectural safeguards documented in this repository **do not by themselves constitute legal compliance** with Brazil's LGPD (Lei nº 13.709/2018) or any other data-protection law. Qualified legal counsel and an institutional Data Protection Officer (DPO / Encarregado) **must** review and approve legal bases, contracts, retention periods, and notices before any real student or family data is processed.

---

## 1. Column-Level Personal Data Inventory Across All 6 Databases

| Service / Database | Table | Personal / Sensitive Columns | Classification | Processing Purpose | LGPD Legal Basis Hypothesis (Requires Legal Review) | Retention & Deletion / Anonymization Rule |
| --- | --- | --- | --- | --- | --- | --- |
| `identity-service` (`identity_db`) | `user_accounts` | `email`, `full_name`, `password_hash`, `role`, `linked_entity_id`, `school_code`, `active`, `activated`, `failed_login_attempts`, `locked_until` | Personal + Credential | Authentication, RBAC authorization, account lifecycle & lockout defense | Execution of educational contract / Legitimate interest (security) | Deactivate on offboarding; purge/anonymize `email` & `full_name` after institutional audit window while keeping surrogate `id` references if required |
| `identity-service` (`identity_db`) | `account_tokens`, `refresh_sessions` | `user_id`, `token_hash` (SHA-256 only), `expires_at`, `revoked_at` | Security Metadata | Single-use activation/reset & revocable refresh sessions | Security & fraud prevention | Expire automatically; purge revoked/expired rows after 30–90 days |
| `student-service` (`student_db`) | `students` | `name`, `cpf`, `registration`, `grade`, `class_group`, `shift`, `status`, `guardian_name`, `identity_user_id` | **Minors' Personal Data (LGPD Art. 14)** | Student identification, academic enrollment, official transcript reference | Legal/regulatory obligation (LDB/MEC) + Best interest of child/adolescent (Art. 14) | Academic identity & transcript fields subject to statutory school archive rules; mask/redact `cpf` in non-manager views; anonymize non-statutory fields upon validated deletion request |
| `student-service` (`student_db`) | `guardians` | `name`, `email`, `phone`, `document_number`, `identity_user_id`, `active` | Personal Data | Legal guardian identification & read-only academic follow-up | Execution of educational contract / Parental authority (Art. 14 §1º) | Deactivate and anonymize contact details (`email`, `phone`, `document_number`) after link termination + statutory custody audit window |
| `student-service` (`student_db`) | `guardian_student_relationships` | `guardian_id`, `student_id`, `relationship_type`, `access_scope`, `status`, `started_at`, `ended_at`, `revocation_reason` | Access & Custody Audit | Enforce active guardian authorization and prove historical access boundaries | Legal obligation & regular exercise of rights | Soft revocation (`REVOKED` + `ended_at`); retain audit history per institutional legal schedule |
| `classroom-service` (`classroom_db`) | `teachers` | `employee_code`, `name`, `email`, `specialization`, `identity_user_id`, `active` | Staff Personal Data | Academic assignment & class diary attribution | Execution of employment/teaching contract | Deactivate on offboarding; retain academic attribution (`employee_code`/name) on historical class diaries per education rules |
| `classroom-service` (`classroom_db`) | `enrollments` | `student_id`, `classroom_id`, `academic_period_id`, `status`, `enrolled_at`, `ended_at` | Academic History (Pseudonymized ID) | Track student enrollment lifecycle & capacity | Legal/regulatory obligation (LDB) | Immutable academic history; never hard-delete closed periods |
| `classroom-service` (`classroom_db`) | `attendance_records` | `student_id`, `status`, `justification`, `updated_at` | **Minors' Attendance + Potential Sensitive Health Data (`justification`)** | Mandatory 75% attendance tracking (LDB Art. 24, VI) | Legal obligation (LDB) — **Special caution for Art. 11 health data in free-text `justification`** | UI/policy must instruct teachers NOT to enter clinical diagnoses in `justification` (record generic code e.g. *"Atestado entregue à secretaria"*); restrict visibility to authorized staff/student/active guardian |
| `classroom-service` (`classroom_db`) | `class_diary_closures` | `submitted_by_user_id`, `closed_by_user_id`, `reopened_by_user_id`, `reopen_reason` | Staff Audit Trail | Accountability for term diary closure & reopening | Legal obligation / Institutional accountability | Retain alongside closed term records |
| `activity-service` (`activity_db`) | `activities` | `title`, `description`, `teaching_assignment_id` | Minimal / Non-Student PII | Assessment scheduling | Execution of educational service | Avoid entering student names inside activity descriptions |
| `grade-service` (`grade_db`) | `grades` | `student_id`, `score`, `excused`, `status` (`DRAFT`/`PUBLISHED`), `feedback` | **Minors' Academic Performance** | Formative & summative assessment, report cards, recovery | Legal obligation (LDB) + Best interest of minor | Hide `DRAFT` from students/guardians; preserve published grades per statutory transcript rules |
| `grade-service` (`grade_db`) | `grade_history` | `student_id`, `previous_score`, `new_score`, `change_reason`, `actor_user_id`, `actor_email`, `actor_role`, `changed_at` | Audit Trail | Immutable academic grade tamper-resistance | Legal obligation / Institutional audit | Append-only; restricted to `MANAGER` and assigned `TEACHER` |
| `notification-service` (`notification_db`) & RabbitMQ | `notifications` + AMQP events | `student_id`, `audience`, `title`, `message`, `read_by_user_id` | Operational Messaging | Notify active guardians/students of published grades (never `DRAFT`) | Legitimate interest / Educational contract | Minimize PII in event payloads (IDs + assessment title only — no CPF, address, or phone); enforce retention cap (e.g., 12–24 months) |

---

## 2. Data Minimization & Log Safety Controls

### Verified Technical Safeguards (Implemented on `main`)
1. **Role-based CPF projection**: `student-service` exposes full CPF only to `MANAGER`, redacts CPF for `TEACHER`, and masks CPF for `STUDENT` / active `GUARDIAN`.
2. **Report minimization**: Sprint 23 attendance and class diary CSV/HTML reports exclude CPF, address, phone, and guardian contact PII.
3. **Draft confidentiality**: Unpublished `DRAFT` grades are blocked from student/guardian endpoints and never trigger `grade.published` notifications.
4. **Live guardian revocation**: Revoking a `GuardianStudentRelationship` immediately returns `403 Forbidden` on student profiles, grades, report cards, analytics trends, and notifications (see [guardian-access-policy.md](guardian-access-policy.md)).
5. **Production SQL log suppression**: All 6 domain services set `spring.jpa.show-sql=false` and `spring.jpa.properties.hibernate.format_sql=false` in `application-staging.properties` and `application-prod.properties` (`#69`).
6. **Zero raw credentials/tokens in logs**: Audited all `log.*` calls across all 6 services — logs emit technical IDs only (`eventId`, `userId`, `studentId`, `gradeId`). `PiiRedactor` (`identity-service`) provides deterministic redaction for CPF, Bearer/JWT tokens, passwords, and emails, verified by `PiiRedactorAndLogSafetyTest`.
7. **Shared-computer browser hygiene**: EduTrack Web shared-device mode writes `0` keys to `localStorage`, and sign-out clears access/refresh tokens and all `edutrack_grade_draft:*` entries (`#67`).

---

## 3. Privacy Notice Requirements (Institutional Deployment Template)

Before any real school uses EduTrack, the school (as Data Controller / *Controlador*) must publish an accessible, plain-language Privacy Notice covering:
- Identity and contact details of the **Controller (School/Network)**, **Operator (Platform hosting provider)**, and **DPO (*Encarregado*)**.
- Exact categories of personal data collected for students (minors), guardians, and teachers.
- Explicit processing purposes (attendance, grading, report cards, notifications, mandatory census/transcripts) and legal bases under LGPD Arts. 7º, 11º, and 14º.
- Subprocessors and hosting region (cloud provider, encrypted backup storage, optional email/push gateway).
- Data retention timelines distinguishing operational data (sessions, notifications) from statutory academic transcripts.
- Clear channels for data-subject rights (LGPD Art. 18: confirmation, access, correction, portability/export, revocation of optional consent, and deletion where legally permissible).

---

## 4. Technical Safeguards vs. Requirements Requiring Qualified Legal Review

| Area | Technical Readiness in EduTrack | Requires Qualified Legal / DPO Review Before Real Data |
| --- | --- | --- |
| **Access isolation & revocation** | Implemented (`MANAGER`/`TEACHER`/`STUDENT`/`GUARDIAN` RBAC + live guardian revocation + session revocation) | Validation of institutional custody documentation workflows and multi-guardian conflict rules |
| **Minors' data (LGPD Art. 14)** | Implemented minimization, CPF masking, `DRAFT` isolation, zero raw PII to external AI (ADR 0002) | Formal verification of parental/guardian consent vs statutory legal-obligation basis per municipal/private school |
| **Absence justifications (Art. 11 health data)** | Free-text field restricted to authorized roles | Institutional policy prohibiting medical diagnoses in notes and retention rules for medical certificates |
| **Retention, export & deletion** | Architecture documented (`#70`, `#140`); encrypted backups/DR scheduled in Sprint 28 (`#86`–`#88`) | Binding retention schedule harmonizing LGPD deletion requests with Brazilian LDB / MEC / state archive statutes |
| **Subprocessors & DPA** | Local synthetic dev only today; cloud architecture pending Sprint 26 (`#72`) | Executed Data Processing Agreements (DPAs) and international transfer review (LGPD Art. 33) for any cloud/email vendor |
| **Incident notification** | Security governance baseline in `SECURITY.md` (`#71`) | Legal procedures and ANPD / data-subject breach notification timelines (LGPD Art. 48) |
| **Announcements & external channels** | Scoped announcements exclude revoked guardians immediately; `emailOptIn`/`pushOptIn` default `false` and `externalChannelsActive=false` (`#119`) | Explicit opt-in consent wording, provider DPA (SES/FCM), and institutional notice policy before enabling outbound email/push |
