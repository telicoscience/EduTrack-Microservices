# Academic Domain Model — Sprint 6

This document defines the academic domain entities, relationships, business rules, lifecycles, service boundaries, and architectural decisions for EduTrack Microservices (Sprint 6 — Issue #3).

It also ensures compatibility with downstream services (`activity-service`, `grade-service`, Identity & Access in Sprint 9, Boletim+ in Sprint 10) and the teacher usability roadmap (Sprints 15–23 in [teacher-ux-roadmap.md](teacher-ux-roadmap.md)).

---

## 1. Bounded Contexts and Service Boundaries

EduTrack follows a **database-per-service** architecture. **Cross-database JPA relationships are strictly forbidden.** References across services use service-owned identifiers validated through explicit REST contracts.

```mermaid
flowchart LR
    subgraph StudentContext["student-service (:8081) — student_db"]
        S["Student"]
        G["Guardian"]
        GSR["GuardianStudentRelationship"]
        S --- GSR
        G --- GSR
    end

    subgraph ClassroomContext["classroom-service (:8082) — classroom_db"]
        C["Classroom"]
        SUB["Subject"]
        AP["AcademicPeriod"]
        T["Teacher"]
        TA["TeachingAssignment"]
        E["Enrollment (studentId: Long)"]
        C --- TA
        SUB --- TA
        AP --- TA
        T --- TA
        C --- E
        AP --- E
    end

    E -. "REST validation: GET /students/{studentId}" .-> S
```

Editable source: [service-boundaries.mmd](diagrams/service-boundaries.mmd).

### Responsibility Matrix

| Service | Database | Owned Entities | Core Responsibilities |
| --- | --- | --- | --- |
| `student-service` | `student_db` | `Student`, `Guardian`, `GuardianStudentRelationship` | Student profile directory, guardian profiles, N:M guardian-student links, minor privacy rules and future access-scope metadata. |
| `classroom-service` | `classroom_db` | `Classroom`, `Subject`, `AcademicPeriod`, `Teacher`, `TeachingAssignment`, `Enrollment` | Academic structure: classrooms, subjects, academic periods, academic teacher registry, teaching assignments (`teachingAssignmentId`), and student enrollments with academic history. |

---

## 2. Entity-Relationship Model

```mermaid
erDiagram
    %% student_db (student-service)
    STUDENTS {
        bigint id PK
        varchar name
        varchar cpf
        varchar registration
        varchar grade "Legacy transitional field"
        varchar class_group "Legacy transitional field"
        varchar shift "Legacy transitional field"
        varchar status
        varchar guardian_name "Legacy transitional field"
        double average_score "Legacy transitional field"
        double attendance_rate "Legacy transitional field"
    }

    GUARDIANS {
        bigint id PK
        varchar name
        varchar email UK
        varchar phone
        varchar document_number
        varchar identity_user_id "Nullable placeholder for Sprint 9"
        boolean active
        timestamp created_at
    }

    GUARDIAN_STUDENT_RELATIONSHIPS {
        bigint id PK
        bigint student_id FK
        bigint guardian_id FK
        varchar relationship_type "MOTHER, FATHER, LEGAL_GUARDIAN, OTHER"
        boolean primary_guardian
        varchar access_scope "READ_ONLY_REPORT_CARD, FULL_ACADEMIC_FOLLOWUP"
        varchar status "ACTIVE, REVOKED"
        date started_at
        date ended_at
        varchar revocation_reason
        varchar active_relationship_key UK "guardianId:studentId when ACTIVE, NULL when REVOKED"
        timestamp created_at
    }

    STUDENTS ||--o{ GUARDIAN_STUDENT_RELATIONSHIPS : "has"
    GUARDIANS ||--o{ GUARDIAN_STUDENT_RELATIONSHIPS : "monitors"

    %% classroom_db (classroom-service)
    CLASSROOMS {
        bigint id PK
        varchar name
        varchar grade
        integer school_year
        varchar shift
        integer capacity
        varchar school_code "Optional multi-school context (S15-S23)"
    }

    SUBJECTS {
        bigint id PK
        varchar code UK
        varchar name
        varchar description
        integer workload_hours
        boolean active
    }

    ACADEMIC_PERIODS {
        bigint id PK
        varchar code UK
        varchar name
        integer school_year
        varchar period_type "ANNUAL, SEMESTER, TRIMESTER, BIMESTER"
        date start_date
        date end_date
        varchar status "PLANNED, ACTIVE, CLOSED"
        varchar school_code "Optional multi-school calendar context (S15-S23)"
    }

    TEACHERS {
        bigint id PK
        varchar employee_code UK
        varchar name
        varchar email UK
        varchar specialization
        varchar identity_user_id "Nullable placeholder for Sprint 9"
        boolean active
    }

    TEACHING_ASSIGNMENTS {
        bigint id PK
        bigint teacher_id FK
        bigint classroom_id FK
        bigint subject_id FK
        bigint academic_period_id FK
        integer weekly_hours
        date start_date
        date end_date
        varchar status "ACTIVE, INACTIVE"
        varchar active_assignment_key UK "teacher:classroom:subject:period when ACTIVE, NULL when INACTIVE"
    }

    ENROLLMENTS {
        bigint id PK
        bigint student_id "External ID from student-service (no DB FK)"
        bigint classroom_id FK
        bigint academic_period_id FK
        date enrollment_date
        varchar status "ACTIVE, TRANSFERRED, COMPLETED, CANCELLED"
        timestamp status_changed_at
        varchar status_reason
        varchar active_student_period_key UK "studentId:periodId when ACTIVE, NULL when terminal"
    }

    TEACHERS ||--o{ TEACHING_ASSIGNMENTS : "assigned_to"
    CLASSROOMS ||--o{ TEACHING_ASSIGNMENTS : "offers"
    SUBJECTS ||--o{ TEACHING_ASSIGNMENTS : "taught_in"
    ACADEMIC_PERIODS ||--o{ TEACHING_ASSIGNMENTS : "scheduled_for"

    CLASSROOMS ||--o{ ENROLLMENTS : "receives"
    ACADEMIC_PERIODS ||--o{ ENROLLMENTS : "scopes"
```

Editable source: [academic-domain-er.mmd](diagrams/academic-domain-er.mmd).

---

## 3. Domain Concepts, Attributes and Cardinalities

### 3.1 `Student` (`student-service`)
- **Role**: Aggregate root for student demographic and registration identity.
- **Cardinality**:
  - `1 Student` to `0..* GuardianStudentRelationship` (in `student_db`).
  - `1 Student` to `0..* Enrollment` (logical cross-service relation via `Enrollment.studentId` in `classroom_db`).
- **Legacy field retention**: `grade`, `classGroup`, `shift`, `guardianName`, `averageScore`, and `attendanceRate` remain intact to prevent regressions in Sprint 5 CRUD and frontend screens. See ADR-003 for the documented migration strategy.

### 3.2 `Guardian` and `GuardianStudentRelationship` (`student-service`)
- **Role**: Represents legal or authorized guardians and their explicit, auditable relationship to one or more students.
- **Cardinalities**:
  - A guardian can be linked to many students (`1 Guardian` -> `0..* GuardianStudentRelationship`).
  - A student can have multiple guardians (`1 Student` -> `0..* GuardianStudentRelationship`).
- **Relationship types**: `MOTHER`, `FATHER`, `LEGAL_GUARDIAN`, `OTHER`.
- **Lifecycle**: `ACTIVE` -> `REVOKED` (soft revocation preserves audit trail of who had access to a minor's records and when).
- **Access and privacy rules (documented for Sprint 9 / Sprint 10 enforcement)**:
  - Only `ACTIVE` relationships will grant future read-only access to the linked student's report cards and attendance.
  - Switching dependents in Boletim+ must clear previous dependent state and validate `(authenticatedGuardian.identityUserId, studentId)` server-side on every request.
  - Revoking a relationship immediately ends future access without erasing historical audit metadata.
  - **No authentication or authorization enforcement is implemented in Sprint 6**; `identityUserId` is strictly a nullable linking placeholder for Sprint 9.

### 3.3 `Classroom` (`classroom-service`)
- **Role**: Represents a school class group (e.g., `8th Grade - A - Morning - 2026`).
- **Attributes**: `id`, `name`, `grade`, `schoolYear`, `shift`, `capacity`, optional `schoolCode` (backward-compatible nullable attribute supporting multi-school teacher workflows in Sprints 15–23).
- **Cardinalities**:
  - `1 Classroom` to `0..* TeachingAssignment` (a classroom can offer many subjects).
  - `1 Classroom` to `0..* Enrollment`.

### 3.4 `Subject` (`classroom-service`)
- **Role**: Represents a curricular subject (e.g., Mathematics, Portuguese, History).
- **Attributes**: `id`, `code` (unique, normalized uppercase/trimmed), `name`, `description`, `workloadHours` (positive integer), `active` (boolean, default `true`).
- **Business rules**:
  - `code` is required and unique (case-insensitive).
  - `name` is required.
  - `workloadHours` must be `>= 1` when informed.

### 3.5 `AcademicPeriod` (`classroom-service`)
- **Role**: Represents a bounded academic term or school year (e.g., `2026-B1`, `2026-S1`, `2026-ANNUAL`).
- **Attributes**: `id`, `code` (unique), `name`, `schoolYear`, `periodType` (`ANNUAL`, `SEMESTER`, `TRIMESTER`, `BIMESTER`), `startDate`, `endDate`, `status` (`PLANNED`, `ACTIVE`, `CLOSED`), optional `schoolCode`.
- **Business rules**:
  - `code` is required and unique (case-insensitive).
  - `startDate` must be strictly before `endDate`.
  - `schoolYear` must be a valid four-digit year (`>= 2000` and `<= 2100`).
  - Closed periods (`CLOSED`) cannot receive new enrollments or new active teaching assignments.

### 3.6 `Teacher` (`classroom-service`)
- **Role**: Academic representation of a teacher in the school domain.
- **Attributes**: `id`, `employeeCode` (unique), `name`, `email` (unique, valid email format), `specialization`, `active` (boolean, default `true`), `identityUserId` (nullable placeholder for Sprint 9).
- **Critical separation**: `Teacher` is **not** an authentication account (no password, roles, or tokens). Linking to identity accounts belongs to Sprint 9.

### 3.7 `TeachingAssignment` (`classroom-service`)
- **Role**: Connects a `Teacher`, `Classroom`, `Subject`, and `AcademicPeriod` as a first-class entity with its own `id`.
- **Attributes**: `id`, `teacher`, `classroom`, `subject`, `academicPeriod`, `weeklyHours`, `startDate`, `endDate`, `status` (`ACTIVE`, `INACTIVE`).
- **Cardinalities**:
  - A teacher can hold multiple assignments across different classrooms, subjects, and periods.
  - A classroom can have multiple subjects taught by different (or the same) teachers in the same period.
- **Business rules**:
  - Referenced `teacher`, `classroom`, `subject`, and `academicPeriod` must exist.
  - Inactive teachers, inactive subjects, or `CLOSED` academic periods cannot receive new `ACTIVE` assignments.
  - Prevents duplicate `ACTIVE` assignment for the exact tuple `(teacherId, classroomId, subjectId, academicPeriodId)`.
  - When `startDate` and `endDate` are provided, `startDate <= endDate` and dates must fall within the `AcademicPeriod` date range (`[period.startDate, period.endDate]`).
- **IHC Sprints 15–23 alignment**: `TeachingAssignment.id` acts as the authoritative context key recommended by [teacher-ux-roadmap.md](teacher-ux-roadmap.md), allowing API responses to expose human-readable `schoolCode`, `schoolYear`, `classroomName`, `grade`, `shift`, `subjectName`, `periodName`, and `teacherName` so teachers never write grades or attendance to the wrong class.

### 3.8 `Enrollment` (`classroom-service`)
- **Role**: Represents the formal academic link between a student (`studentId` owned by `student-service`) and a `Classroom` within an `AcademicPeriod`, preserving full academic history across years and transfers.
- **Attributes**: `id`, `studentId` (Long, external reference), `classroom`, `academicPeriod`, `enrollmentDate`, `status` (`ACTIVE`, `TRANSFERRED`, `COMPLETED`, `CANCELLED`), `statusChangedAt`, `statusReason`.
- **Business rules**:
  - `studentId` is validated synchronously against `student-service` (`GET /students/{studentId}`).
    - Missing student (`404`) rejects enrollment with `404 Not Found`.
    - `student-service` downtime/timeout returns `503 Service Unavailable` cleanly.
  - `classroom` and `academicPeriod` must exist, and `academicPeriod.status` cannot be `CLOSED`.
  - A student can hold **at most one `ACTIVE` enrollment per `AcademicPeriod`** (preventing conflicting concurrent active enrollments in the same period; transferring requires transitioning the prior enrollment to `TRANSFERRED` before or during re-enrollment, preserving history).
  - A student can hold multiple enrollments across different `AcademicPeriod`s (e.g., 2025 `COMPLETED`, 2026 `ACTIVE`).
  - If `classroom.capacity != null`, the number of `ACTIVE` enrollments for `(classroom, academicPeriod)` must not exceed `classroom.capacity` (`409 Conflict`). Concurrent capacity checks are serialized via `PESSIMISTIC_WRITE` row locks on `Classroom` (`findByIdForUpdate`, locked in ascending ID order on transfers to avoid deadlocks) AFTER validating `studentId` over REST so network I/O never holds a DB lock.
  - Database-level uniqueness under concurrency is enforced via nullable unique keys (`active_student_period_key`, `active_assignment_key`, `active_relationship_key`) that are populated while `ACTIVE` and cleared to `NULL` on terminal/inactive transitions; `DataIntegrityViolationException` is mapped to `409 Conflict` in both services.
  - Status transitions are audited (`statusChangedAt`, `statusReason`) and records are **never deleted** on transfer/completion/cancellation, preserving academic history.

---

## 4. Entity Lifecycles

```mermaid
stateDiagram-v2
    direction LR
    state "AcademicPeriod" as AP {
        [*] --> PLANNED
        PLANNED --> ACTIVE
        ACTIVE --> CLOSED
        PLANNED --> CLOSED
    }
```

```mermaid
stateDiagram-v2
    direction LR
    state "Enrollment" as ENR {
        [*] --> ACTIVE
        ACTIVE --> TRANSFERRED : Transfer to another class/school
        ACTIVE --> COMPLETED : End of academic period
        ACTIVE --> CANCELLED : Enrollment cancelled
    }
```

```mermaid
stateDiagram-v2
    direction LR
    state "GuardianStudentRelationship" as GSR {
        [*] --> ACTIVE
        ACTIVE --> REVOKED : Legal/administrative revocation
    }
```

---

## 5. Architectural Decision Records (ADRs)

### ADR-001: Keep Academic Structure in `classroom-service` and Guardian Links in `student-service`
- **Decision**: Place `Subject`, `AcademicPeriod`, `Teacher`, `TeachingAssignment`, and `Enrollment` in `classroom-service` (`classroom_db`), and `Guardian` + `GuardianStudentRelationship` in `student-service` (`student_db`).
- **Rationale**: Respects existing service boundaries in `docs/architecture.md`, avoids premature proliferation of microservices, keeps local joins inside each service's database, and isolates minor-privacy/family data inside `student-service`.
- **Alternatives considered**: Creating separate `teacher-service` and `guardian-service` immediately — rejected as unnecessary distributed complexity at this stage.

### ADR-002: Cross-Service Validation by Service-Owned ID via Synchronous REST (`RestClient`)
- **Decision**: `Enrollment` stores `studentId` as a plain `Long` column with no JPA `@ManyToOne` to `Student`. `classroom-service` validates `studentId` via `StudentServiceClient` (`GET /students/{studentId}`) using Spring's `RestClient` with explicit timeouts and error translation (`404` -> `StudentReferenceNotFoundException`, network/`5xx` -> `ExternalServiceUnavailableException` / HTTP `503`).
- **Rationale**: Preserves database independence per microservice while preventing orphan enrollments referencing nonexistent students.

### ADR-003: Non-Destructive Retention and Migration Strategy for Legacy `Student` Fields
- **Decision**: Keep `Student.grade`, `Student.classGroup`, `Student.shift`, `Student.guardianName`, `Student.averageScore`, and `Student.attendanceRate` untouched in Sprint 6.
- **Migration path**:
  1. **Sprint 6 (Current)**: Introduce `Enrollment` (`classroom-service`) and `GuardianStudentRelationship` (`student-service`) as authoritative relational models alongside existing `Student` fields.
  2. **Sprints 7–8**: `activity-service` and `grade-service` bind strictly to `enrollmentId` / `teachingAssignmentId` / `studentId` (not legacy `Student` text fields).
  3. **Sprint 9–10**: Web and mobile clients migrate UI reads/writes to the structured endpoints; data backfill scripts migrate any existing legacy records.
  4. **Post-migration**: Deprecate and remove legacy text columns only after automated regression verification proves zero active consumers.

### ADR-004: Separate Academic Identities (`Teacher`, `Guardian`, `Student`) from Authentication Accounts
- **Decision**: Include nullable `identityUserId` fields on `Teacher` and `Guardian` (future-proofing for Sprint 9) without introducing passwords, tokens, sessions, or ad-hoc authorization logic in Sprint 6.
- **Rationale**: Avoids fake security controls and keeps Sprint 9 (Identity & Access) clean and centralized.

### ADR-005: Future-Proofing for IHC Teacher Workflows (Sprints 15–23)
- **Decision**: Make `TeachingAssignment` a first-class entity with its own `id` and rich read DTO (`classroomName`, `grade`, `shift`, `schoolYear`, `schoolCode`, `subjectCode`, `subjectName`, `periodCode`, `periodName`, `teacherName`), and add optional `schoolCode` to `Classroom` and `AcademicPeriod`.
- **Rationale**: Directly satisfies the teacher context-preservation rule in [teacher-ux-roadmap.md](teacher-ux-roadmap.md) ("Display human-readable school, year, class, subject, shift and period before any write. Use the assignment identifier in the request.") and supports multi-school calendars in Sprints 16–23 without breaking existing Sprint 4/5 contracts.

---

## 6. Acceptance Criteria Summary (Sprint 6)

1. All 8 required academic domain concepts modeled with editable Mermaid diagrams, attributes, cardinalities, lifecycles, and service boundaries.
2. `Subject` and `AcademicPeriod` full CRUD/lifecycle implemented with validation, uniqueness rules, OpenAPI docs, and automated tests.
3. `Teacher` and `TeachingAssignment` implemented with separation from authentication, duplicate prevention, period date-bound checks, and automated tests.
4. `Enrollment` implemented with cross-service REST validation of `studentId`, unavailable-service (`503`) handling, capacity and duplicate-active-period guards, and history preservation across status changes.
5. `Guardian` and `GuardianStudentRelationship` implemented in `student-service` with N:M cardinality, soft revocation, documented access/privacy rules, and no improvised auth.
6. Zero regressions in existing `Student` and `Classroom` CRUD endpoints and frontend test suite; all unit and integration tests green.
