# Endpoints — EduTrack Microservices

> [!NOTE]
> Use only synthetic data in local development. Authentication and resource-based authorization are planned for Sprint 9.

---

## 1) `student-service` (`http://localhost:8081`)

Swagger UI: `http://localhost:8081/swagger-ui/index.html` · OpenAPI JSON: `http://localhost:8081/v3/api-docs`

### Students (Implemented)
- `GET /students`
- `GET /students/{id}`
- `GET /students/search?name={name}`
- `POST /students`
- `PUT /students/{id}`
- `DELETE /students/{id}`

### Guardians (Implemented — Sprint 6)
- `GET /guardians` (`?activeOnly=true`)
- `GET /guardians/{id}`
- `POST /guardians`
- `PUT /guardians/{id}`
- `DELETE /guardians/{id}` (soft deactivate)

### Guardian-Student Relationships (Implemented — Sprint 6)
- `GET /guardian-relationships` (`?guardianId=&studentId=&status=ACTIVE|REVOKED`)
- `GET /guardian-relationships/{id}`
- `GET /students/{studentId}/guardians` (`?activeOnly=true`)
- `GET /guardians/{guardianId}/students` (`?activeOnly=true`)
- `POST /guardian-relationships`
- `PATCH /guardian-relationships/{id}/revoke`

#### Example HTTP requests (`student-service`)

```bash
# Register a guardian (synthetic data)
curl -X POST http://localhost:8081/guardians \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Maria Demo",
    "email": "maria.demo@example.com",
    "phone": "11999990000"
  }'

# Associate guardian with student
curl -X POST http://localhost:8081/guardian-relationships \
  -H "Content-Type: application/json" \
  -d '{
    "guardianId": 1,
    "studentId": 1,
    "relationshipType": "MOTHER",
    "primaryGuardian": true,
    "accessScope": "READ_ONLY_REPORT_CARD"
  }'

# List active dependents for a guardian
curl "http://localhost:8081/guardians/1/students?activeOnly=true"

# Revoke relationship preserving audit history
curl -X PATCH http://localhost:8081/guardian-relationships/1/revoke \
  -H "Content-Type: application/json" \
  -d '{ "reason": "Updated legal authorization" }'
```

---

## 2) `classroom-service` (`http://localhost:8082`)

Swagger UI: `http://localhost:8082/swagger-ui/index.html` · OpenAPI JSON: `http://localhost:8082/v3/api-docs`

### Classrooms (Implemented)
- `GET /classrooms`
- `GET /classrooms/{id}`
- `POST /classrooms`
- `PUT /classrooms/{id}`
- `DELETE /classrooms/{id}`

### Subjects (Implemented — Sprint 6)
- `GET /subjects` (`?activeOnly=true`)
- `GET /subjects/{id}`
- `POST /subjects`
- `PUT /subjects/{id}`
- `DELETE /subjects/{id}` (soft deactivate)

### Academic Periods (Implemented — Sprint 6)
- `GET /academic-periods` (`?schoolYear=2026&status=PLANNED|ACTIVE|CLOSED`)
- `GET /academic-periods/{id}`
- `POST /academic-periods`
- `PUT /academic-periods/{id}`
- `PATCH /academic-periods/{id}/status`

### Teachers (Implemented — Sprint 6)
- `GET /teachers` (`?activeOnly=true`)
- `GET /teachers/{id}`
- `POST /teachers`
- `PUT /teachers/{id}`
- `DELETE /teachers/{id}` (soft deactivate)

### Teaching Assignments (Implemented — Sprint 6)
- `GET /teaching-assignments` (`?teacherId=&classroomId=&subjectId=&academicPeriodId=&status=ACTIVE|INACTIVE`)
- `GET /teaching-assignments/{id}`
- `POST /teaching-assignments`
- `PATCH /teaching-assignments/{id}/deactivate`

### Enrollments (Implemented — Sprint 6)
- `GET /enrollments` (`?studentId=&classroomId=&academicPeriodId=&status=ACTIVE|TRANSFERRED|COMPLETED|CANCELLED`)
- `GET /enrollments/{id}`
- `GET /enrollments/student/{studentId}/history`
- `GET /classrooms/{classroomId}/enrollments` (`?academicPeriodId=&status=`)
- `POST /enrollments` (validates `studentId` via `student-service` REST contract; returns `404` if missing, `503` if `student-service` is unreachable)
- `PATCH /enrollments/{id}/status`
- `POST /enrollments/{id}/transfer`

#### Example HTTP requests (`classroom-service`)

```bash
# Create subject
curl -X POST http://localhost:8082/subjects \
  -H "Content-Type: application/json" \
  -d '{
    "code": "MAT-101",
    "name": "Mathematics",
    "description": "Algebra and geometry",
    "workloadHours": 80
  }'

# Create academic period
curl -X POST http://localhost:8082/academic-periods \
  -H "Content-Type: application/json" \
  -d '{
    "code": "2026-S1",
    "name": "1st Semester 2026",
    "schoolYear": 2026,
    "periodType": "SEMESTER",
    "startDate": "2026-02-02",
    "endDate": "2026-06-30",
    "status": "ACTIVE",
    "schoolCode": "SCH-01"
  }'

# Register teacher (academic profile, not login account)
curl -X POST http://localhost:8082/teachers \
  -H "Content-Type: application/json" \
  -d '{
    "employeeCode": "PROF-001",
    "name": "Prof. Ana Demo",
    "email": "ana.demo@school.example",
    "specialization": "Mathematics"
  }'

# Create teaching assignment
curl -X POST http://localhost:8082/teaching-assignments \
  -H "Content-Type: application/json" \
  -d '{
    "teacherId": 1,
    "classroomId": 1,
    "subjectId": 1,
    "academicPeriodId": 1,
    "weeklyHours": 4
  }'

# Enroll student (validates studentId against student-service)
curl -X POST http://localhost:8082/enrollments \
  -H "Content-Type: application/json" \
  -d '{
    "studentId": 1,
    "classroomId": 1,
    "academicPeriodId": 1,
    "enrollmentDate": "2026-02-05"
  }'

# Transfer enrollment to another classroom preserving history
curl -X POST http://localhost:8082/enrollments/1/transfer \
  -H "Content-Type: application/json" \
  -d '{
    "targetClassroomId": 2,
    "reason": "Shift change requested by guardian"
  }'

# Query student enrollment history
curl http://localhost:8082/enrollments/student/1/history
```

---

## 3) `activity-service` (`http://localhost:8083`)

Swagger UI: `http://localhost:8083/swagger-ui/index.html` · OpenAPI JSON: `http://localhost:8083/v3/api-docs`

### Activities (Implemented — Sprint 7)
- `GET /activities` (`?classroomId=&subjectId=&academicPeriodId=&teachingAssignmentId=&type=&status=`)
- `GET /activities/{id}`
- `GET /activities/classroom/{classroomId}` (`?subjectId=&academicPeriodId=&type=&status=`)
- `GET /activities/assignment/{teachingAssignmentId}` (`?type=&status=`)
- `POST /activities` (validates `classroomId`, `subjectId`, `academicPeriodId`, and optional `teachingAssignmentId` via `classroom-service`; returns `404` if missing, `400` if subject inactive / period closed / `dueDate` outside period / assignment mismatch, `409` on duplicate scheduled activity, `503` if `classroom-service` is unreachable)
- `PUT /activities/{id}` (blocked for `CLOSED` and `CANCELLED` activities)
- `PATCH /activities/{id}/status` (`DRAFT -> PUBLISHED -> CLOSED` or `-> CANCELLED`)
- `DELETE /activities/{id}` (soft cancel `CANCELLED`, blocked for `CLOSED` activities)

Supported types (`ActivityType`): `EXAM`, `ASSIGNMENT`, `PROJECT`, `QUIZ`, `PARTICIPATION`, `RECOVERY`.

#### Example HTTP requests (`activity-service`)

```bash
# Register an assessment linked to classroom, subject, period and optional teachingAssignment
curl -X POST http://localhost:8083/activities \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Prova Bimestral 1",
    "description": "Álgebra e Geometria",
    "type": "EXAM",
    "classroomId": 1,
    "subjectId": 1,
    "academicPeriodId": 1,
    "teachingAssignmentId": 1,
    "maxScore": 10.00,
    "weight": 2.00,
    "dueDate": "2026-04-20",
    "dueTime": "08:30:00"
  }'

# List activities by classroom
curl "http://localhost:8083/activities/classroom/1?type=EXAM"

# Publish an activity
curl -X PATCH http://localhost:8083/activities/1/status \
  -H "Content-Type: application/json" \
  -d '{ "status": "PUBLISHED" }'

# Soft-cancel an activity (preserves history and releases scheduling uniqueness)
curl -X DELETE http://localhost:8083/activities/1
```

---

## 4) `grade-service` (`http://localhost:8084`)

Swagger UI: `http://localhost:8084/swagger-ui/index.html` · OpenAPI JSON: `http://localhost:8084/v3/api-docs`

### Grading Policies (Implemented — Sprint 8)
- `GET /grading-policies` (`?activeOnly=true`)
- `GET /grading-policies/{id}`
- `POST /grading-policies`
- `PUT /grading-policies/{id}` (increments `policyVersion`)
- `DELETE /grading-policies/{id}` (soft deactivate)

### Grades & Audit History (Implemented — Sprint 8)
- `GET /grades` (`?studentId=&activityId=&classroomId=&subjectId=&academicPeriodId=&status=DRAFT|PUBLISHED`)
- `GET /grades/{id}`
- `GET /grades/student/{studentId}` (`?academicPeriodId=&subjectId=&status=`)
- `GET /grades/student/{studentId}/average` (`?academicPeriodId=&subjectId=&publishedOnly=true|false`)
- `GET /grades/{id}/history`
- `GET /grades/student/{studentId}/history`
- `POST /grades` (validates `studentId` in `student-service` and `activityId` in `activity-service`; supports optional `Idempotency-Key` header for retry deduplication and optional `excused: boolean` flag for excused assessments excluded from average denominator; rejects `excused=true` with numeric score, cancelled activity, or `score > maxScore` with `400`, duplicate `(studentId, activityId)` with `409`, unreachable dependencies with `503`)
- `POST /grades/batch` (processes a batch of up to 200 grade creations/updates item-by-item without a shared rollback; returns `200 OK` when all succeed or `207 Multi-Status` with `{ totalCount, savedCount, failedCount, partialSuccess, saved, failed }` when some fail so confirmed entries stay persisted)
- `PUT /grades/{id}` (records `GradeHistory` audit entry; supports `excused: boolean` and enforces optional `expectedVersion` optimistic lock returning `409 Conflict` on stale writes)

### Report Cards (Implemented — Sprint 8)
- `GET /report-cards/student/{studentId}` (`?academicPeriodId=&publishedOnly=true|false`)

### Learning Analytics (Implemented — Sprint 13)
- `GET /analytics/overview` (`MANAGER` and `TEACHER` only; optional `?classroomId=&subjectId=&academicPeriodId=&publishedOnly=false`)
- `GET /analytics/data-quality` (`MANAGER` and `TEACHER` only; optional `?classroomId=&subjectId=&academicPeriodId=`)
- `GET /analytics/students/{studentId}/trends` (`MANAGER`, assigned `TEACHER`, own `STUDENT` and active `GUARDIAN`; optional `?subjectId=&publishedOnly=false`, forced `publishedOnly=true` for students/guardians)

#### Example HTTP requests (`grade-service`)

```bash
# Configure a grading policy
curl -X POST http://localhost:8084/grading-policies \
  -H "Content-Type: application/json" \
  -d '{
    "code": "POL-2026",
    "name": "School 2026 Weighted Policy",
    "academicPeriodId": 1,
    "passingScore": 6.00,
    "averageStrategy": "WEIGHTED_AVERAGE",
    "recoveryStrategy": "REPLACE_IF_HIGHER",
    "roundingScale": 2,
    "roundingStrategy": "HALF_UP",
    "missingGradeAsZero": false
  }'

# Record a grade (score may be null for pending, or 0.00 for explicit zero)
curl -X POST http://localhost:8084/grades \
  -H "Content-Type: application/json" \
  -d '{
    "studentId": 1,
    "activityId": 1,
    "score": 8.50,
    "status": "PUBLISHED",
    "reason": "Initial exam grading"
  }'

# Generate student report card
curl "http://localhost:8084/report-cards/student/1?publishedOnly=true"

# Inspect grade audit history
curl http://localhost:8084/grades/student/1/history
```

---

## 5) `identity-service` (`http://localhost:8085`) — Implemented (Sprint 9)

Swagger UI: `http://localhost:8085/swagger-ui/index.html` · OpenAPI JSON: `http://localhost:8085/v3/api-docs`

All domain endpoints across `student-service`, `classroom-service`, `activity-service`, and `grade-service` now require an `Authorization: Bearer <token>` header obtained from `POST /auth/login`. Full RBAC matrix and resource boundaries are documented in [identity-and-access.md](identity-and-access.md).

### Authentication & Accounts
- `GET /auth/health` (public health check)
- `POST /auth/login` (public — validates BCrypt password for active account, returns HS256 `accessToken` + user profile without `passwordHash`)
- `GET /auth/me` (authenticated — returns current user profile)
- `GET /auth/users` (`MANAGER` only — optional `?role=MANAGER|TEACHER|STUDENT|GUARDIAN`)
- `POST /auth/users` (`MANAGER` only — creates user account with role and optional `linkedEntityId`; `409` on duplicate email)
- `PATCH /auth/users/{id}/link` (`MANAGER` only — links account to domain entity ID)
- `PATCH /auth/users/{id}/deactivate` (`MANAGER` only — deactivates account so subsequent logins fail with `401`)

### Additional Role-Scoped Endpoints Added in Sprint 9
- `GET http://localhost:8081/students/me` (`STUDENT` only — returns authenticated student's own profile with masked CPF)
- `GET http://localhost:8081/guardians/me/students` (`GUARDIAN` only — returns only `ACTIVE` relationships for the authenticated active guardian)
- `GET http://localhost:8082/teachers/me/assignments` (`TEACHER` only — returns only `ACTIVE` teaching assignments for the authenticated active teacher)

#### Example HTTP requests (`identity-service`)

```bash
# Authenticate as synthetic development manager
TOKEN=$(curl -s -X POST http://localhost:8085/auth/login \
  -H "Content-Type: application/json" \
  -d '{ "email": "manager@edutrack.local", "password": "Manager123!" }' \
  | python3 -c "import sys, json; print(json.load(sys.stdin)['accessToken'])")

# Inspect current user profile
curl http://localhost:8085/auth/me \
  -H "Authorization: Bearer $TOKEN"

# Call protected domain API with Bearer JWT
curl http://localhost:8081/students \
  -H "Authorization: Bearer $TOKEN"
```

---

## 6) `notification-service` (`http://localhost:8086`) — Implemented (Sprint 11)

Swagger UI: `http://localhost:8086/swagger-ui/index.html` · OpenAPI JSON: `http://localhost:8086/v3/api-docs`

Consumes domain events from RabbitMQ (`edutrack.events` → `edutrack.notifications.queue` with exponential retry and DLQ `edutrack.notifications.dlq`). All REST endpoints require a valid Bearer JWT and enforce role/ownership rules (students and active guardians see only `STUDENT_AND_GUARDIAN` `grade.published` notifications; revoked guardians lose access immediately). See [messaging-and-notifications.md](messaging-and-notifications.md).

### Notifications
- `GET /notifications` (`?studentId=&eventType=&unreadOnly=false`) — returns notifications scoped to the caller's role
- `GET /notifications/unread-count` (`?studentId=`) — returns `{ "unreadCount": N }` for authorized unread notifications
- `GET /notifications/{id}` — returns a single notification after role/ownership validation (`403` if outside scope, `404` if missing)
- `PATCH /notifications/{id}/read` — marks an authorized notification as read, recording `readAt` and `readByUserId`

#### Example HTTP requests (`notification-service`)

```bash
# List authorized notifications
curl http://localhost:8086/notifications \
  -H "Authorization: Bearer $TOKEN"

# Count unread notifications
curl http://localhost:8086/notifications/unread-count \
  -H "Authorization: Bearer $TOKEN"

# Mark notification as read
curl -X PATCH http://localhost:8086/notifications/1/read \
  -H "Authorization: Bearer $TOKEN"
```

---

## 7) `api-gateway` (`http://localhost:8080`) — Implemented (Sprint 12)

Centralized Spring Cloud Gateway Server WebMVC entry point forwarding `/api/*` (stripping `/api`) to all six domain microservices while preserving `Authorization: Bearer <token>`, injecting `X-Correlation-Id` and security headers (including HSTS on HTTPS/`X-Forwarded-Proto: https`), and returning structured `503` responses if a downstream service is unreachable. See [api-gateway-and-devops.md](api-gateway-and-devops.md).

### Gateway Operations & Unified Routes
- `GET /gateway/health` (public — gateway status and route count)
- `GET /gateway/routes` (public — route catalog)
- `GET /actuator/health` (public — container health probe)
- `/api/auth/**` → `identity-service` (`:8085`)
- `/api/students/**`, `/api/guardians/**`, `/api/guardian-relationships/**` → `student-service` (`:8081`)
- `/api/classrooms/**`, `/api/subjects/**`, `/api/academic-periods/**`, `/api/teachers/**`, `/api/teaching-assignments/**`, `/api/enrollments/**`, `/api/calendar-events/**`, `/api/attendance/**`, `/api/lesson-journals/**`, `/api/bncc-skills/**`, `/api/teaching-plans/**`, `/api/diary-closures/**`, `/api/reports/**` → `classroom-service` (`:8082`)
- `/api/activities/**` → `activity-service` (`:8083`)
- `/api/grades/**`, `/api/grading-policies/**`, `/api/report-cards/**`, `/api/analytics/**` → `grade-service` (`:8084`)
- `/api/notifications/**` → `notification-service` (`:8086`)

#### Example HTTP requests (`api-gateway`)

```bash
# Check gateway health and route catalog
curl http://localhost:8080/gateway/health
curl http://localhost:8080/gateway/routes

# Login through unified API Gateway
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"manager@edutrack.local","password":"Manager123!"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")

# Call any domain service through the single gateway port (:8080)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/students
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/notifications
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/calendar-events
```

---

## 8) School Calendar & Batch Make-Up Classes (`classroom-service` `:8082` / `api-gateway` `:8080/api/calendar-events`) — Implemented (Sprint 18)

- `GET /calendar-events` (`?academicPeriodId=&classroomId=&schoolCode=&fromDate=&toDate=&includeInactive=false`) — Authenticated (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN`); filtering by `classroomId` includes inherited school-wide events for that classroom's school.
- `GET /calendar-events/{id}` — Authenticated.
- `POST /calendar-events` — `MANAGER` only. Creates a single school-wide or classroom-specific event (`INSTRUCTIONAL_DAY`, `MAKE_UP_SATURDAY`, `HOLIDAY`, `RECESS`, `PEDAGOGICAL_MEETING`, `EXAM_WINDOW`). Instructional events support optional `referenceWeekday` (e.g., `MONDAY` on a Tuesday make-up) and `replacesDate` with active uniqueness protection (`409 Conflict` on duplicate make-up for the same replaced date).
- `POST /calendar-events/batch-makeup/preview` — `MANAGER` only. Read-only dry run returning `eligibleTargets`, `conflicts` (duplicates, school/year mismatch, or active school-wide `HOLIDAY`/`RECESS`), and `canApply`.
- `POST /calendar-events/batch-makeup` — `MANAGER` only. Atomically creates make-up / instructional Saturday events for selected classrooms (`skipConflicts=false` blocks partial writes with `409`; `skipConflicts=true` applies only eligible targets).
- `DELETE /calendar-events/{id}` — `MANAGER` only. Soft-cancels (`active=false`) while preserving historical record.

All calendar responses explicitly expose `countsAsAttendance: false` and `countsAsLessonJournal: false`.

---

## 9) Daily Attendance & Term Grid (`classroom-service` `:8082` / `api-gateway` `:8080/api/attendance`) — Implemented (Sprint 19)

- `PUT /attendance/assignments/{assignmentId}/daily` — `MANAGER` or assigned active `TEACHER`. Upserts attendance for a single date without modifying other dates; validates period range, active enrollment, and school-wide holidays/recesses.
- `POST /attendance/assignments/{assignmentId}/daily/bulk` — `MANAGER` or assigned active `TEACHER`. Marks all actively enrolled students for a single date (`PRESENT`, `ABSENT`, `EXCUSED`, `LATE`) without affecting other dates.
- `GET /attendance/assignments/{assignmentId}/daily?date=YYYY-MM-DD` — `MANAGER` or assigned active `TEACHER`.
- `GET /attendance/assignments/{assignmentId}/grid` — `MANAGER` or assigned active `TEACHER`. Returns term matrix (students × dates), configurable `minimumAttendancePercentage` (default `75.00%`), `denominatorUnit: "TEACHING_PERIODS"`, and per-student threshold flags.
- `GET /attendance/students/{studentId}/summary` (`?academicPeriodId=`) — Authenticated with server-side Student/Guardian ownership and active-link checks (`403` otherwise).

---

## 10) Lesson Journals & Reviewed Multi-Class Copy (`classroom-service` `:8082` / `api-gateway` `:8080/api/lesson-journals`) — Implemented (Sprint 20)

- `GET /lesson-journals/assignments/{assignmentId}` (`?includeCancelled=false`) — `MANAGER` or assigned active `TEACHER`.
- `POST /lesson-journals/assignments/{assignmentId}` — `MANAGER` or assigned active `TEACHER`. Creates a `DRAFT` or `RECORDED` lesson entry with period range, holiday and active-date uniqueness validation.
- `PUT /lesson-journals/{id}` — `MANAGER` or assigned active `TEACHER`. Updates content/metadata or promotes `DRAFT -> RECORDED`.
- `DELETE /lesson-journals/{id}` — `MANAGER` or assigned active `TEACHER`. Soft-cancels (`CANCELLED`) while preserving history.
- `POST /lesson-journals/{sourceId}/copy/preview` — `MANAGER` or assigned active `TEACHER`. Read-only dry run validating destination ownership, period dates, holidays and duplicates (defaults `targetStatus` to `DRAFT`).
- `POST /lesson-journals/{sourceId}/copy` — `MANAGER` or assigned active `TEACHER`. Atomically copies reviewed lesson content into only chosen eligible destinations (`copiedFromEntryId` provenance preserved).

---

## 11) BNCC Skills & Reusable Teaching Plans (`classroom-service` `:8082` / `api-gateway` `:8080`) — Implemented (Sprint 21)

- `GET /bncc-skills` (`?query=&subjectCode=&gradeLevel=`) — Authenticated search over curated BNCC curriculum skills.
- `POST /bncc-skills` — `MANAGER` only. Adds a new BNCC/regional curriculum skill.
- `GET /teaching-plans` (`?subjectId=&query=&includeArchived=false`) — `MANAGER` (all) or `TEACHER` (own + `sharedWithSchool=true`).
- `POST /teaching-plans`, `PUT /teaching-plans/{id}`, `DELETE /teaching-plans/{id}` — `MANAGER` or owning `TEACHER`.
- `POST /teaching-plans/{planId}/apply/preview` & `POST /teaching-plans/{planId}/apply` — Applies reusable plan to chosen classes/dates strictly as `DRAFT` lesson journal entries (`createsDraftOnly: true`, `recordsTaughtLesson: false`).

---

## 12) Class Diary Closure & Actionable Reminders (`classroom-service` `:8082` / `api-gateway` `:8080/api/diary-closures`) — Implemented (Sprint 22)

- `GET /diary-closures/assignments/{assignmentId}` — `MANAGER` or assigned `TEACHER`. Evaluates closure blockers, warnings, status (`OPEN`/`SUBMITTED`/`CLOSED`) and actionable reminders.
- `GET /diary-closures/reminders/me` — Aggregated actionable reminders across active assignments.
- `POST /diary-closures/assignments/{assignmentId}/submit` — `MANAGER` or assigned `TEACHER` (requires zero blockers; locks teacher writes).
- `POST /diary-closures/assignments/{assignmentId}/close` — `MANAGER` only. Finalizes and locks the class diary.
- `POST /diary-closures/assignments/{assignmentId}/reopen` — `MANAGER` only. Reopens to `OPEN` with mandatory audit reason.

---

## 13) Accessible Attendance & Diary Reports (`classroom-service` `:8082` / `api-gateway` `:8080/api/reports`) — Implemented (Sprint 23)

- `GET /reports/supervision/overview` (`?academicPeriodId=&schoolCode=`) — `MANAGER` only. Strictly read-only (`readOnly: true`, zero attendance writes) supervision overview comparing `plannedPeriods`, `recordedPeriods`, `makeupPeriods`, `unrecordedPeriods`, `recordedJournals`, `diaryStatus` and actionable `attentionReasons` per active assignment.
- `GET /reports/assignments/{assignmentId}/diary` (`?includeDraftJournals=false`) — `MANAGER` or assigned `TEACHER`. Structured LGPD-minimized preview of attendance, recorded lessons, calendar context, and closure status.
- `GET /reports/assignments/{assignmentId}/diary/export?format=csv|html|pdf&schoolName=&lang=pt-BR` — Downloads UTF-8 CSV (with BOM and formula-injection neutralization), semantic WCAG 2.2 AA HTML (`<caption>`, `<th scope="col">`, HTML-escaped), or versioned accessible PDF 1.4 (`EduTrack Template v1.0`, ADR 0010).
- `GET /reports/workload` & `GET /reports/workload/export?format=csv|html` (`?academicPeriodId=&schoolCode=`) — `MANAGER` only. Teacher workload and end-of-term diary closure summary (Sprint 33 — `#116`).

---

## 14) Academic Documents, Bulk Operations & Announcements (Sprint 33 — `#54`, `#115`–`#119`)

### `grade-service` (`:8084` / `api-gateway` `:8080/api/report-cards`)
- `GET /report-cards/student/{studentId}/yearly` (`?academicPeriodIds=&publishedOnly=false`) — Multi-period yearly academic consolidation preserving per-period `policyVersion`, detecting mid-year classroom transfers without duplicating records, and marking incomplete years `PARTIAL` (`#115`).
- `GET /report-cards/student/{studentId}/export?format=csv|html|pdf&academicPeriodId=&publishedOnly=false&schoolName=&lang=pt-BR` — LGPD-minimized individual report card export with RBAC + `publishedOnly` enforcement, CSV formula neutralization, semantic HTML, and versioned PDF 1.4 (`#116`, `#117`).
- `GET /report-cards/classroom/{classroomId}/operations` & `/export?format=csv|html` (`?academicPeriodId=`) — `MANAGER` / assigned `TEACHER`. Classroom academic performance, recovery queue, and missing/draft grades operational report (`#116`).

### `student-service` (`:8081` / `api-gateway` `:8080/api/students`)
- `POST /students/import/preview` — `MANAGER` only. Zero-write dry-run CSV preview returning exact valid, duplicate, and validation error counts with formula sanitization (`#118`).
- `POST /students/import/apply` — `MANAGER` only. `@Transactional` CSV student import recording an immutable `ImportAuditLog` (`#118`).
- `GET /students/import/audit` — `MANAGER` only. Lists immutable CSV import audit history (`#118`).
- `GET /students/export` — `MANAGER` only. LGPD-minimized UTF-8 CSV roster export excluding CPF (`#118`).

### `notification-service` (`:8086` / `api-gateway` `:8080/api/notifications`)
- `POST /notifications/announcements` — `MANAGER` only. Publishes `SCHOOL_ALL` or `CLASSROOM_SCOPE` institutional announcements; revoked guardians with zero active dependents are strictly excluded (`#119`).
- `GET /notifications/preferences` & `PUT /notifications/preferences` — Authenticated caller manages in-app and opt-in channel preferences (`emailOptIn`/`pushOptIn` default `false`; external outbound delivery stays disabled pending DPA & consent approval, `#119`).

---

## 15) Education Network Management & Public-Sector Capabilities (Epic `#138`, Issues `#139`–`#148`)

### `student-service` (`:8081` / `api-gateway` `:8080/api/students`)
- `GET /students/audit-logs` — `MANAGER` only. Immutable personal-data access & mutation audit logs (`#140`).
- `GET /students/{id}/lgpd/export` — `MANAGER` only. Portable LGPD Art. 18 student bundle (`#140`).
- `POST /students/{id}/lgpd/anonymize` — `MANAGER` only. Two-step (`confirmAnonymization: true`) LGPD exit anonymization scrubbing direct PII while preserving statutory academic IDs (`#140`).

### `classroom-service` (`:8082` / `api-gateway` `:8080`)
- `GET /reports/educacenso/validate` & `GET /reports/educacenso/export` (`?schoolCode=&censusYear=2026`) — `MANAGER` only. INEP Educacenso `2026-v1` structural validation and UTF-8 pipe-delimited Registros `00`–`60` export (`#141`).
- `POST /enrollments/pre-enrollments`, `GET /enrollments/pre-enrollments/{protocolCode}`, `POST /enrollments/pre-enrollments/{id}/allocate`, `GET /enrollments/seats`, `POST /enrollments/batch-reenroll/preview|apply`, `POST /enrollments/{id}/network-transfer` — Concurrency-safe online pre-enrollment waitlist, seat control, batch re-enrollment, and inter-school network transfers (`#142`).
- `POST /reports/descriptive`, `PATCH /reports/descriptive/{id}/publish`, `GET /reports/descriptive/student/{studentId}`, `GET /reports/descriptive/classrooms/{classroomId}/numeric-grading-check` — Early Childhood Education (`EARLY_CHILDHOOD`) BNCC 5 Fields of Experience descriptive reports & LDB non-numeric guard, plus `EJA` stage/segment metadata (`#144`).
- `POST /attendance/transport/roster`, `POST /attendance/transport/boardings`, `GET /attendance/transport/reconcile`, `GET /attendance/transport/dashboard` — `MANAGER`/`TEACHER`. School transport boarding-vs-attendance cross-check alerts and route-failure absence dashboard (`#146`, ADR 0012).
- `GET /reports/network/overview`, `GET /reports/network/dropout-alerts`, `GET /reports/network/export?format=csv|html` — `MANAGER` only. Multi-school indicators, rankings, deterministic `< 75.00%` LDB Art. 24 dropout alerts, and aggregate LGPD-safe accountability exports (`#148`).

### `grade-service` (`:8084` / `api-gateway` `:8080`)
- `POST /report-cards/documents/issue` (`MANAGER`), `GET /report-cards/documents/{code}/pdf` (authenticated), `GET /report-cards/documents/verify/{code}` (public, zero student PII) — Branded tagged PDF/UA-1 structural issuance (`TRANSCRIPT`, 4 declarations, `FINAL_MINUTES`) with SHA-256 verification codes (`#143`).
- `POST /analytics/bncc-diagnostics`, `GET /analytics/bncc-diagnostics/classroom/{id}/skill-map`, `GET /analytics/bncc-diagnostics/student/{id}/skill-map`, `POST /analytics/reinforcement-tracks`, `PATCH /analytics/reinforcement-tracks/{id}/complete`, `GET /analytics/reinforcement-tracks/student/{id}` — Non-summative BNCC diagnostic skill maps & reinforcement tracks (`#145`).
