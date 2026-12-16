# Sprint 6 · Academic domain

[GitHub task](https://github.com/telicoscience/EduTrack-Microservices/issues/3) · [Classroom screen](../screenshot/frontend-academic.png)

## Try the workflow

Use fictional data. Start both databases, both services and the web client with the [local setup](../README.md#running-the-project). Hibernate adds the tables on startup using the existing development configuration.

1. Create a student and a classroom with a year and capacity. Open **Classrooms → View Details**.
2. Choose the student and select **Enroll student**. Reload and verify the roster and seat count.
3. Expand **Add a subject or academic period**. Create a subject and a period, select both, enter a positive demo teacher ID and select **Assign teacher**.
4. Confirm a withdrawal. The student leaves the active roster and the enrollment remains in history.

## Record ownership

| Owner | Records | External references |
| --- | --- | --- |
| classroom-service | Classroom, subject, academic period, teaching assignment, enrollment | Student ID from student-service and a teacher ID reserved for the identity service |
| student-service | Student profile and explicit guardian links | Guardian ID reserved for the identity service |

Relationships in the same database use local foreign keys. Neither service opens the other's database. Existing class group, guardian name and attendance percentage fields are descriptive. Editing them never creates an enrollment, a guardian link or daily attendance records.

## Classroom API · port 8082

| Method | Resource | Meaning |
| --- | --- | --- |
| GET, POST | `/subjects` | Catalog with unique normalized codes |
| POST | `/academic-periods` | Create a named range with a school year |
| GET | `/academic-periods?schoolYear=2026` | Periods ordered by start date |
| GET, POST | `/classrooms/{id}/assignments` | Assign a teacher to a subject and period in this class |
| POST | `/classrooms/{id}/students/{studentId}` | Enroll a student, optionally passing `?enrolledOn=2026-02-05` |
| DELETE | `/classrooms/{id}/students/{studentId}` | End the active enrollment, optionally passing `?endedOn=2026-04-23` |
| GET | `/classrooms/{id}/students` | Enrollment IDs, classroom and student IDs, start and end dates. Add `?history=true` for ended records |
| GET | `/enrollments/active?studentId=1` | Boolean lookup for deletion checks |

Example POST bodies, in the order used by the assignment workflow. Substitute IDs returned by your own API.

```json
{"code":"MAT","name":"Mathematics"}
```

```json
{"schoolYear":2026,"name":"1st Term","startsOn":"2026-02-05","endsOn":"2026-04-23"}
```

```json
{"teacherId":17,"subjectId":1,"periodId":1}
```

- A period name is unique within its year. The end cannot precede the start. Period and classroom must share the same school year. The catalog is shared across the development instance. Separate institutional calendars remain future work.
- An assignment is unique by class, subject, period and teacher. Teacher IDs are provisional until identity integration. They grant no permissions.
- Enrollment and withdrawal take effect on submission. Dates record the event and default to the service's current date. A new enrollment can begin on the withdrawal date. History is retained under distinct IDs. No scheduled changes are processed.
- A classroom row lock serializes changes to membership and capacity. A legacy null capacity has no seat limit. An enrollment history or assignment prevents deleting the classroom or changing its year. Capacity cannot fall below the active count.
- New academic records return 201. Withdrawal returns 204. Invalid input returns 400, missing references 404, duplicates and capacity conflicts 409, and an unavailable dependency 503.

## Student API · port 8081

`GET /students/directory` returns only ID, name and registration for the roster picker. The classroom service checks the student with `HEAD /students/{id}` before enrolling. Student deletion checks for active enrollments and is blocked by guardian links. Ended enrollments retain the original numeric reference.

The server base URLs default to `STUDENT_SERVICE_URL=http://localhost:8081` and `CLASSROOM_SERVICE_URL=http://localhost:8082`. Set these in the corresponding backend process when using different hosts. Enrollment and deletion fail closed when their lookup fails. These checks span independent transactions. Simultaneous deletion of a student and their first enrollment can still race. A coordinated lifecycle is needed before production.

## Guardian policy

A guardian may consult a published report only for a student with an explicit current link. One guardian can have several dependents and one student can have several guardians. Drafts, grade edits, link management and unknown actions are denied. Revocation removes the relationship. The existing guardian name never participates in this decision.

The policy is tested independently from authentication. Sprint 8 owns report publication and Sprint 9 must derive identity and role from a trusted session, verify link administrators and enforce the policy on every protected read. Existing development endpoints are unauthenticated. Do not use real school records.

Only the **academic-demo** Spring profile exposes the following test fixture routes. Use it on an isolated local instance with synthetic IDs. The default profile exposes none of them.

| Method | Path under `/demo/guardians/{guardianId}/students/{studentId}` | Purpose |
| --- | --- | --- |
| PUT | Base path | Create a synthetic link |
| DELETE | Base path | Revoke it |
| GET | `/access?action=READ_PUBLISHED_REPORT` | Evaluate a decision only. Other test actions are `READ_DRAFT`, `EDIT_GRADES` and `MANAGE_LINKS` |

## Verification

Run unit tests with `./mvnw test` inside each service. For integration tests use disposable PostgreSQL databases with the normal local ports. Start student-service with `./mvnw spring-boot:run -Dspring-boot.run.profiles=academic-demo`, classroom-service normally, and Vite on localhost port 5173. The Python suite uses only the standard library.

```sh
python3 tests/academic_api.py
cd frontend
npm run lint
npm test
npm run build
npx playwright install chromium
npm run test:e2e
npm run test:academic
```

The academic tests create persistent demo rows, including history. Discard the test databases after the run. Use the default profile again for ordinary development.
