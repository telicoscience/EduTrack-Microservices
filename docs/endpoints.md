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

## 3) Planned Services (Sprints 7–11)

- **`activity-service` (Sprint 7)**: `POST /activities`, `GET /activities`, `GET /activities/classroom/{classroomId}`
- **`grade-service` (Sprint 8)**: `POST /grades`, `GET /grades/student/{studentId}`, `GET /grades/student/{studentId}/average`
- **`notification-service` (Sprint 11)**: RabbitMQ consumer for `student.created`, `activity.created`, `grade.created`
