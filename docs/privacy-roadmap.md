# EduTrack — Privacy & LGPD Readiness Roadmap (Sprint 25)

> **Primary Issue:** [#70 — Task 25.5: Privacy and LGPD readiness inventory, retention and log redaction](https://github.com/telicoscience/EduTrack-Microservices/issues/70)  
> **Parent Epic:** [#46 — Sprint 25: Identity, Security & Privacy](https://github.com/telicoscience/EduTrack-Microservices/issues/46) | **Priority:** `P0`  
> **Legal Disclaimer:** Engineering controls documented or implemented under this roadmap **do not by themselves constitute legal compliance** with Brazil's LGPD (Lei nº 13.709/2018) or any other data-protection statute. Formal institutional and qualified legal review is explicitly required before processing real personal data of minors.

---

## 1. Current Privacy Posture (Verified on `main`)

- **Implemented protections**:
  - LGPD CPF masking/redaction in `student-service` (`StudentResponse` projections based on caller role) and exclusion of CPF, address, phone, and guardian PII from Sprint 23 attendance/diary HTML & CSV reports.
  - Explicit guardian-student access policy documented in [docs/guardian-access-policy.md](guardian-access-policy.md), enforced server-side in `student-service`, `grade-service`, and `notification-service` with immediate revocation checks.
  - Draft grade confidentiality: `DRAFT` grades are hidden from students and guardians and never trigger `grade.published` notifications.
  - Minor-data AI boundary established in [ADR 0002](adr/0002-ai-exploration-decision.md) and [docs/sprint-14-ai-exploration.md](sprint-14-ai-exploration.md).
- **Verified limitations**:
  - No unified personal-data inventory (ROPA-style mapping) across all 6 PostgreSQL databases and RabbitMQ payloads.
  - `spring.jpa.show-sql=true` is enabled in local configs, and log outputs have not been audited/filtered for PII (names, emails, CPFs, JWT headers).
  - No documented data retention schedules, anonymization procedures, or data-subject deletion workflows preserving mandatory educational history constraints.
  - No institutional privacy notice template or legal-review checklist.

---

## 2. Planned Personal Data Inventory Scope (Task 25.5 / #70)

| Service / Store | Personal / Sensitive Data Categories | Special Protection Considerations |
| --- | --- | --- |
| `identity_db` | User email, display name, BCrypt hash, role, linked `studentId`/`guardianId`/`teacherId` | Credentials & access audit records; account deactivation must revoke access immediately |
| `student_db` | Student full name, birth date, CPF, registration code, address, contact info, guardian name/email/phone, guardian-student links & revocation history | **Minors' personal data (LGPD Art. 14)** — strictest minimization, purpose limitation, and active-link validation |
| `classroom_db` | Teacher employee record, enrollments, daily attendance records & absence justifications, lesson journals, diary closures | Justified-absence notes may inadvertently contain health/medical context (sensitive data) — UI guidance & access restriction required |
| `activity_db` | Assessment metadata, teacher authorship, classroom/subject references | Minimal direct student PII; verify no student identifiers leak into descriptions |
| `grade_db` | Student scores, excused flags, teacher feedback, `GradeHistory` actor attribution, analytics trends | Academic performance records of minors; strict distinction between teacher `DRAFT` and `PUBLISHED` visibility |
| `notification_db` & RabbitMQ | Event payloads (`student.created`, `activity.created`, `grade.created`, `grade.published`), recipient IDs, read status | Minimize PII inside RabbitMQ event payloads (prefer IDs over full student names/CPFs) and DLQ retention caps |

---

## 3. Planned Deliverables & Controls (Future Work)

1. **Data Inventory & Purpose Mapping**: Document legal-basis assumptions, data controller vs operator boundaries (school vs platform), and minimum fields per endpoint.
2. **Retention, Deletion & Anonymization Procedures**: Reconcile data-subject deletion requests with statutory Brazilian school-record retention duties (preserving official academic transcripts while removing non-essential contact/operational records where legally permitted).
3. **Log & Telemetry PII Redaction**: Disable `show-sql` in non-local profiles, scrub Authorization headers, emails, CPFs, and free-text notes from structured JSON logs (coordinating with Sprint 27 `#81`).
4. **Guardian Access & Revocation Verification**: Automated verification that revoking a `GuardianStudentRelationship` immediately blocks report cards, trends, and notifications across all services.
5. **Privacy Notice & Legal Review Gate**: Draft plain-language privacy notice requirements and a formal list of questions requiring a qualified DPO / legal counsel before any real-data pilot (`#120`).
