# Guardian-Student Relationships and Future Access Policy

> [!NOTE]
> **Implementation status (updated in Sprint 9):** Domain modeling and revocation history were implemented in **Sprint 6**. Server-side JWT authentication, role-based authorization, active guardian-student link verification (`/guardians/me/students`), immediate revocation enforcement (`403 Forbidden`), and CPF masking/redaction (LGPD data minimization) are now **enforced at runtime in Sprint 9** across `identity-service`, `student-service`, `classroom-service`, `activity-service`, and `grade-service`. See [identity-and-access.md](identity-and-access.md) for the full RBAC matrix. Continue using synthetic data in local HTTP development environments until HTTPS/TLS is configured in production (Sprint 12).

---

## 1. Service Ownership and Cardinalities

`Guardian` and `GuardianStudentRelationship` belong to **`student-service`** (`student_db`), alongside `Student`.

- **One guardian to many students (`1 : 0..*`)**: A single guardian can monitor multiple dependents (e.g., siblings attending the same school).
- **One student to many guardians (`1 : 0..*`)**: A student can have more than one authorized guardian (e.g., mother, father, and legal guardian).
- The many-to-many relationship is modeled explicitly as the `GuardianStudentRelationship` entity (`guardian_student_relationships` table) so that link type, primary flag, access scope, validity dates, and revocation audit data are preserved.

---

## 2. Relationship Types and Access Scopes

### Relationship types (`GuardianRelationshipType`)
| Value | Meaning |
| --- | --- |
| `MOTHER` | Maternal parent |
| `FATHER` | Paternal parent |
| `LEGAL_GUARDIAN` | Court-designated or legally documented guardian |
| `OTHER` | Other school-authorized responsible party |

### Declared future access scopes (`GuardianAccessScope`)
| Value | Intended future capability (enforced in Sprint 9+) |
| --- | --- |
| `READ_ONLY_REPORT_CARD` | Read-only access to published grades and report cards for the linked student (default) |
| `FULL_ACADEMIC_FOLLOWUP` | Read-only access to published grades, attendance summaries, and school announcements for the linked student |

Neither scope grants write access to grades, attendance, enrollments, or unrelated students' records.

---

## 3. Association and Revocation Rules (Implemented in Sprint 6)

1. **Both records must exist**: Linking requires valid `guardianId` and `studentId` in `student_db`.
2. **Active guardian required**: An inactive guardian (`active = false`) cannot receive new active student links (`400 Bad Request`).
3. **No duplicate active link**: At most one `ACTIVE` relationship can exist for a given `(guardianId, studentId)` pair (`409 Conflict`).
4. **Non-destructive revocation**: Disassociating a guardian transitions `status` from `ACTIVE` to `REVOKED`, stamps `endedAt` and `revocationReason`, and preserves the row for auditability. A revoked relationship cannot be revoked a second time (`400 Bad Request`); if legal custody is later restored, a new `ACTIVE` link record is created so the historical gap remains auditable.
5. **Legacy field preservation**: `Student.guardianName` remains intact in Sprint 6 to prevent regressions in the Sprint 5 CRUD UI until clients migrate to `/students/{studentId}/guardians` (see ADR-003 in [academic-domain.md](academic-domain.md)).

---

## 4. Future Access Restrictions (Target Contract for Sprint 9 & Sprint 10)

When Identity & Access (Sprint 9) and Boletim+ (Sprint 10) are implemented, backend enforcement **must** guarantee:

1. **Identity binding**: Resolve the authenticated principal's `identityUserId` to a `Guardian` record (`active = true`) on the server — never trust a client-supplied `guardianId`.
2. **Server-side link check on every request**: Before returning any report card, grade, enrollment, or attendance record for `studentId`, verify that an `ACTIVE` `GuardianStudentRelationship` exists between the authenticated guardian and `studentId`.
3. **Read-only isolation**: Guardians must never be permitted to mutate academic records (`POST`/`PUT`/`PATCH`/`DELETE` on grades, activities, enrollments, or teaching assignments).
4. **Immediate effect of revocation**: Once a relationship transitions to `REVOKED` or the guardian is deactivated, subsequent API calls for that student must return `403 Forbidden` (or `404` to avoid leaking student existence).
5. **Client state hygiene (Boletim+)**: Switching between linked dependents must clear cached report data from the previously viewed student so data from one dependent is never displayed under another dependent's name.

---

## 5. Privacy and Protection of Minors' Data

Handling data of minors requires strict privacy controls aligned with **LGPD (Lei Geral de Proteção de Dados — Art. 14)** and child-protection principles:

- **Synthetic data only until Sprint 9**: No real names, CPFs, phone numbers, emails, or academic records may be stored in local or shared environments without authentication, TLS/HTTPS, and authorization controls.
- **Data minimization**: Responses exposed to teachers, guardians, and exports must include only attributes strictly needed for the role and task (avoid exposing `documentNumber`, `cpf`, or unrelated guardian contacts in shared views).
- **Auditability of custody/access changes**: Soft revocation (`REVOKED` + `endedAt` + `revocationReason`) ensures schools can demonstrate who was authorized to view a minor's academic records during any date range.
- **Separation of academic identity and credentials**: `Guardian.identityUserId` is only a nullable external correlation key; passwords, MFA, and session tokens must remain isolated in the dedicated Identity & Access layer (Sprint 9).
