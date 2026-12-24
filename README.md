# EduTrack Microservices

EduTrack is an educational management and academic progress platform built with Java, Spring Boot, and React. It combines EduTrack Web (academic management) and Boletim+ (planned mobile companion) on a shared backend.

## Product vision

Teachers manage classes, assessments and grades; students monitor their own progress; guardians monitor linked students; school managers review authorized academic indicators. The mobile client is planned with React Native and Expo. Both clients will use shared API contracts and role- and resource-based authorization. No mobile app or production authentication is currently implemented.

---

# Architecture

![Architecture](docs/diagrams/architecture.png)

Current target architecture for the EduTrack ecosystem.

# Application Preview

<p align="center">
  <img src="./screenshot/frontend-dashboard.png" width="950">
</p>

---

# Product and User Interfaces

EduTrack combines a web workspace for academic management with Boletim+, a planned mobile companion for school grade monitoring. Both clients are intended to share the same backend and academic records.

## EduTrack Web — current implementation

The React client supports full student and classroom CRUD, student search and separate service status checks. Gradebook, assessment management, role-specific dashboards and authentication are future deliveries.

[Students](screenshot/frontend-students.png) · [Edit student](screenshot/frontend-student-edit.png) · [Classrooms](screenshot/frontend-classrooms.png)

See [product vision, personas and interaction journeys](docs/product-discovery.md) for the current walkthrough and proposed role-specific usability tasks.

## Boletim+ — interactive mobile prototype

[Explore the original Figma prototype](https://www.figma.com/design/MLTzBnX2hQAwLdYAk0jAas).

The screenshots below are exported from the original Portuguese-language HCI prototype. They use demonstration data and depict intended interaction, not a deployed mobile application. Login, local saving and synchronization are simulated in Figma.

<p align="center"><img src="screenshot/boletim-plus/login.png" alt="Boletim+ role selection screen" width="220"></p>

### 1. Teacher

Teachers select their assigned class, subject and academic period, enter grades, review class performance and manage recovery grades. The prototype includes validation cues, unsaved-change warnings and simulated offline saving and synchronization. The planned web workspace will support bulk grade entry and academic management; mobile provides a compact workflow.

<p align="center"><img src="screenshot/boletim-plus/teacher-classes.png" alt="Teacher class selection" width="220"> <img src="screenshot/boletim-plus/teacher-grades.png" alt="Teacher grade entry" width="220"> <img src="screenshot/boletim-plus/teacher-performance.png" alt="Teacher class performance" width="220"></p>

### 2. Student

Students consult their own subjects and grade history, including provisional and final academic results. The mobile interface prioritizes clear subject selection and understandable grades. Future access must be restricted to the authenticated student's records.

<p align="center"><img src="screenshot/boletim-plus/student-subjects.png" alt="Student subject list" width="220"> <img src="screenshot/boletim-plus/student-report.png" alt="Student mathematics grades" width="220"></p>

### 3. Parent / Guardian

Guardians select a linked dependent, view their report card and inspect subject-level results. The mobile interface supports switching between dependents without exposing unrelated students. Guardian links and read-only permissions must be enforced by the backend.

<p align="center"><img src="screenshot/boletim-plus/guardian-dependents.png" alt="Guardian dependent selection" width="220"> <img src="screenshot/boletim-plus/guardian-report.png" alt="Guardian student report card" width="220"></p>

### 4. School Manager — planned interface

The school manager will primarily use EduTrack Web to oversee authorized classes, teaching assignments, enrollment and academic indicators. Proposed screens include an overview dashboard, class and subject filters, grade publication status and aggregate performance reports. This role has no dedicated Figma prototype yet; the existing web dashboard above is not a manager-specific implementation.

## Interface delivery status

| User role | Primary interface | Current status |
| --- | --- | --- |
| Teacher | Web and mobile | Mobile interaction prototyped; web CRUD foundations available |
| Student | Mobile | Mobile interaction prototyped |
| Parent / Guardian | Mobile | Mobile interaction prototyped |
| School Manager | Web | Planned; dedicated interface not designed |

The production system must enforce role and resource authorization, audit grade changes, protect minors' data and prevent unauthorized access. Real student data must not be used in the current unauthenticated development environment.

---

# Purpose

This portfolio project was created to consolidate knowledge of modern backend development, microservices, and frontend integration.

The main goal is to build an incremental application that can be clearly explained in technical interviews, demonstrating:

- REST APIs
- Microservices
- Layered architecture
- Frontend and backend integration
- Docker
- PostgreSQL
- Messaging
- Automated tests
- Software engineering best practices

---

# Technology Stack

## Currently Used

### Backend

- Java 21
- Spring Boot
- Spring Web
- Spring Data JPA
- Hibernate
- OpenAPI
- Swagger UI

### Frontend

- React
- Vite
- JavaScript
- Fetch API
- React Router

### Database

- PostgreSQL

### Infrastructure in Use

- Docker
- Docker Compose

### Infrastructure Available for Future Integration

- RabbitMQ

### Testing

- JUnit
- Mockito

## Planned

- RabbitMQ messaging integration
- Spring Cloud Gateway
- GitHub Actions
- HTTPS-ready deployment configuration

---

# Project Architecture

The system is being developed with a microservices architecture in which each domain has its own responsibility and structural independence.

## Planned Microservices

The planned service boundaries are shown below:

| Service | Responsibility |
| --- | --- |
| `student-service` | Student directory, guardian profiles and N:M guardian-student relationships (`student_db`) |
| `classroom-service` | Classrooms, subjects, academic periods, teachers, teaching assignments and student enrollments (`classroom_db`) |
| `activity-service` | Activity management |
| `grade-service` | Grade and average management |
| `notification-service` | Event consumption and notifications |
| `api-gateway` | Centralized application gateway |
| Identity and access (planned) | Authentication, role and resource authorization |
| Academic analytics (planned) | Progress indicators and reporting |

---

# Current Project Structure

```text
edutrack-microservices/
|-- frontend/
|-- student-service/
|-- classroom-service/
|-- activity-service/
|-- grade-service/
|-- notification-service/
|-- api-gateway/
|-- screenshot/
|-- docs/
|-- docker-compose.yml
`-- README.md
```

At this stage, `student-service`, `classroom-service`, `activity-service`, `grade-service` and the web frontend contain application code. Other service directories are placeholders. The Boletim+ mobile client is planned.

---

# Current Development Status

The project currently includes:

- A functional `student-service` (students, guardians and N:M guardian-student relationships)
- A functional `classroom-service` (classrooms, subjects, academic periods, teachers, teaching assignments and student enrollments)
- A functional `activity-service` (assessment and academic activity registration, types, lifecycle and scheduling validated against `classroom-service`)
- A functional `grade-service` (grade recording, immutable audit history, configurable versioned grading policies, weighted/arithmetic averages, recovery rules and report card API)
- Cross-service REST validation (`classroom-service` -> `student-service`, `activity-service` -> `classroom-service`, `grade-service` -> `student-service` & `activity-service`) with explicit `404` and `503` handling
- Academic domain documentation with editable Mermaid diagrams, ADRs and future guardian access/privacy policy ([academic-domain.md](docs/academic-domain.md), [guardian-access-policy.md](docs/guardian-access-policy.md))
- A React frontend integrated with both backend services
- Input validation and centralized global exception handling (`400`, `404`, `409`, `503`)
- OpenAPI / Swagger documentation for all endpoints
- Unit, Spring Boot integration and Playwright E2E tests
- PostgreSQL persistence (database-per-service)

---

# Implemented Features

## Backend

- Spring Boot structure
- Controller layer
- Service layer
- DTO layer
- Dependency injection
- Bean Validation
- Global validation exception handling
- Custom exception handling for student not found cases
- Missing students requested through GET, PUT or DELETE operations return an HTTP 404 Not Found response.
- JSON serialization
- Service layer unit tests
- PostgreSQL persistence
- Repository layer with Spring Data JPA
- Queries with Spring Data query methods
- Extended student profile with registration, academic, and guardian data
- Full student data mapping for create and update requests
- Student deletion endpoint
- OpenAPI documentation
- Interactive Swagger UI

### Classroom Service

- Full classroom CRUD (with optional `schoolCode` for multi-school workflows)
- Curricular subjects (`/subjects`) with unique normalized codes and soft deactivation
- Academic periods (`/academic-periods`) with date validation, status transitions (`PLANNED` -> `ACTIVE` -> `CLOSED`) and closed-period immutability
- Academic teacher registry (`/teachers`, separated from authentication) and teaching assignments (`/teaching-assignments`) with rich context DTOs for future teacher workflows (Sprints 15–23)
- Student enrollments (`/enrollments`) with cross-service `RestClient` validation against `student-service`, capacity enforcement, duplicate-active-period prevention, transactional transfers and immutable academic history
- Centralized `400`, `404`, `409`, and `503` exception handling
- Unit and `@SpringBootTest` integration tests
- OpenAPI / Swagger documentation

### Student Service (Sprint 6 additions)

- Guardian profiles (`/guardians`) with unique normalized emails and soft deactivation
- Explicit N:M guardian-student links (`/guardian-relationships`, `/students/{id}/guardians`, `/guardians/{id}/students`) with soft revocation audit trail
- Documented future authorization contract and minor-privacy guidelines in [guardian-access-policy.md](docs/guardian-access-policy.md) (authentication/authorization deferred to Sprint 9)

### Activity Service (Sprint 7)

- Activity and assessment registration (`/activities`, `/activities/classroom/{classroomId}`, `/activities/assignment/{teachingAssignmentId}`)
- Explicit activity types (`EXAM`, `ASSIGNMENT`, `PROJECT`, `QUIZ`, `PARTICIPATION`, `RECOVERY`), `BigDecimal` `maxScore` and `weight` (preparing Sprint 8 weighted averages and recovery rules), `dueDate` and optional `dueTime`
- Lifecycle transitions (`DRAFT` -> `PUBLISHED` -> `CLOSED` or `CANCELLED`) with soft cancellation preserving historical records
- Cross-service `RestClient` validation against `classroom-service` (verifying classroom, active subject, open academic period, `dueDate` within period range, and optional `teachingAssignmentId` consistency) with `404` and `503` handling
- Database-level uniqueness under concurrency (`active_activity_key`) and centralized `400`/`404`/`409`/`503` exception handling
- OpenAPI / Swagger documentation and unit + integration tests

### Grade Service (Sprint 8)

- Configurable, versioned grading policies (`/grading-policies`) with `passingScore`, `WEIGHTED_AVERAGE` / `ARITHMETIC_AVERAGE`, recovery rules (`REPLACE_IF_HIGHER`, `AVERAGE_WITH_REGULAR`, `HIGHEST_SCORE`), rounding scale/mode and `missingGradeAsZero`
- Grade recording (`/grades`), optimistic locking (`@Version` / `expectedVersion` -> `409 Conflict`), DB uniqueness on `(student_id, activity_id)` and immutable `GradeHistory` audit trail (`/grades/{id}/history`, `/grades/student/{studentId}/history`)
- Explicit distinction between `0.00` and missing (`null`) grades, plus `DRAFT` (`PROVISIONAL`) vs `PUBLISHED` (`FINAL`)
- Student averages (`/grades/student/{studentId}/average`) and consolidated report cards (`/report-cards/student/{studentId}`) exposing full applied policy metadata
- Cross-service `RestClient` validation against `student-service` and `activity-service` (`404`/`503`)
- OpenAPI / Swagger documentation and calculation edge-case + concurrency tests

## Frontend (Sprint 8 additions)

- Web Gradebook & Report Cards view (`/gradebook`) integrated with `student-service`, `activity-service` and `grade-service`
- Centralized API client (`VITE_ACTIVITY_API_URL`, `VITE_GRADE_API_URL`) and 4-service health view in `/api-status`

## Frontend

- Dashboard with student and classroom counts and independent service status
- Navigation with React Router
- Student listing, creation, editing and deletion
- Student details page
- Student search page
- Classroom listing page
- Classroom creation page
- Classroom editing and deletion
- Spring Boot API integration
- Basic API error handling
- Frontend routing

---

# Implemented Endpoints

## List Students

```http
GET /students
```

### Example Response

```json
[
  {
    "id": 1,
    "name": "Joao"
  },
  {
    "id": 2,
    "name": "Maria"
  }
]
```

## Get Student by ID

```http
GET /students/{id}
```

### Example Request

```http
GET /students/1
```

### Example Response

```json
{
  "id": 1,
  "name": "Joao"
}
```

### Not Found Response

```http
GET /students/999
{
  "error": "Student not found",
  "message": "Student not found with id: 999",
  "status": 404
}
```

## Search Students by Name

```http
GET /students/search?name=Ana
```

### Example Response

```json
[
  {
    "id": 1,
    "name": "Ana"
  }
]
```

## Create Student

```http
POST /students
```

### Request Body

```json
{
  "name": "Carlos",
  "cpf": "12345678900",
  "registration": "2026-001",
  "grade": "8th Grade",
  "classGroup": "A",
  "shift": "Morning",
  "status": "Active",
  "guardianName": "Maria Silva",
  "averageScore": 8.7,
  "attendanceRate": 96.5
}
```

### Example Response

```json
{
  "id": 3,
  "name": "Carlos",
  "cpf": "12345678900",
  "registration": "2026-001",
  "grade": "8th Grade",
  "classGroup": "A",
  "shift": "Morning",
  "status": "Active",
  "guardianName": "Maria Silva",
  "averageScore": 8.7,
  "attendanceRate": 96.5
}
```

## Update Student

```http
PUT /students/{id}
```

### Request Body

```json
{
  "name": "Carla",
  "cpf": "12345678900",
  "registration": "2026-001",
  "grade": "8th Grade",
  "classGroup": "A",
  "shift": "Morning",
  "status": "Active",
  "guardianName": "Maria Silva",
  "averageScore": 9.1,
  "attendanceRate": 97.0
}
```

### Example Response

```json
{
  "id": 3,
  "name": "Carla",
  "cpf": "12345678900",
  "registration": "2026-001",
  "grade": "8th Grade",
  "classGroup": "A",
  "shift": "Morning",
  "status": "Active",
  "guardianName": "Maria Silva",
  "averageScore": 9.1,
  "attendanceRate": 97.0
}
```

## Delete Student

```http
DELETE /students/{id}
```

## List Classrooms

```http
GET /classrooms
```

### Example Response

```json
[
  {
    "id": 1,
    "name": "A",
    "grade": "8th Grade",
    "schoolYear": 2026,
    "shift": "Morning",
    "capacity": 30
  }
]
```

## Get Classroom by ID

```http
GET /classrooms/{id}
```

### Example Request

```http
GET /classrooms/1
```

### Example Response

```json
{
  "id": 1,
  "name": "A",
  "grade": "8th Grade",
  "schoolYear": 2026,
  "shift": "Morning",
  "capacity": 30
}
```

## Create Classroom

```http
POST /classrooms
```

### Request Body

```json
{
  "name": "A",
  "grade": "8th Grade",
  "schoolYear": 2026,
  "shift": "Morning",
  "capacity": 30
}
```

### Example Response

```json
{
  "id": 1,
  "name": "A",
  "grade": "8th Grade",
  "schoolYear": 2026,
  "shift": "Morning",
  "capacity": 30
}
```

## Update Classroom

```http
PUT /classrooms/{id}
```

### Request Body

```json
{
  "name": "B",
  "grade": "8th Grade",
  "schoolYear": 2026,
  "shift": "Afternoon",
  "capacity": 28
}
```

### Example Response

```json
{
  "id": 1,
  "name": "B",
  "grade": "8th Grade",
  "schoolYear": 2026,
  "shift": "Afternoon",
  "capacity": 28
}
```

## Delete Classroom

```http
DELETE /classrooms/{id}
```

## Academic Domain Endpoints (Sprint 6)

Full contracts and `curl` examples for `/subjects`, `/academic-periods`, `/teachers`, `/teaching-assignments`, `/enrollments`, `/guardians`, and `/guardian-relationships` are documented in [docs/endpoints.md](docs/endpoints.md) and interactively via Swagger UI:

- `student-service`: `http://localhost:8081/swagger-ui/index.html`
- `classroom-service`: `http://localhost:8082/swagger-ui/index.html`
- `activity-service`: `http://localhost:8083/swagger-ui/index.html`
- `grade-service`: `http://localhost:8084/swagger-ui/index.html`
- `identity-service`: `http://localhost:8085/swagger-ui/index.html`

Security architecture, role/resource authorization matrix, LGPD CPF masking/redaction, and grade audit logging are documented in [docs/identity-and-access.md](docs/identity-and-access.md).

---

# Validation and Error Handling

The project includes basic input validation with Bean Validation.

## Invalid Request Example

```http
POST /students
```

### Invalid Request Body

```json
{
  "name": ""
}
```

### Example Response

```json
{
  "error": "Validation failed",
  "fields": {
    "name": "must not be blank"
  },
  "status": 400
}
```

Global validation error handling is implemented with:

- `@RestControllerAdvice`
- `@ExceptionHandler`
- `MethodArgumentNotValidException`

Missing students requested through `GET /students/{id}` or `PUT /students/{id}` return an HTTP `404 Not Found` response.

---

# Frontend

EduTrack Web is the React + Vite client for both services. It includes list, create and edit screens, confirmed deletion, student details and search. The dashboard shows independent counts and API availability. Browser tests cover both CRUD flows against Spring Boot and PostgreSQL.

See the [frontend guide](frontend/README.md) for routes, API configuration and verification commands.

---

# Implemented Concepts

The project already demonstrates:

- REST APIs
- Spring controllers
- Service layer
- DTO pattern
- Dependency injection
- Inversion of control
- JSON serialization
- Bean Validation
- Global validation exception handling
- Custom exceptions
- HTTP status handling
- Centralized error handling with `@RestControllerAdvice`
- Path variables
- Query parameters
- Request bodies
- Layered architecture
- Object-oriented programming
- Initial Docker Compose setup
- Unit testing with JUnit and Mockito
- Frontend and backend integration
- CRUD frontend integration
- Form handling with React
- React consuming a Java API
- Browser Fetch API
- Client-side routing with React Router
- Cross-Origin Resource Sharing (CORS) configuration for local development
- JPA entity mapping
- Repository pattern
- Spring Data JPA query methods
- PostgreSQL persistence
- API documentation
- OpenAPI specification
- Swagger UI

---

# Implemented Tests

The backend includes unit tests and `@SpringBootTest` + `MockMvc` integration tests (using H2 in PostgreSQL compatibility mode) across both services:

- **`identity-service` (6 tests)**: `JwtTokenServiceTest` (2 — HS256 issuance/verification and tampered/expired/wrong-secret rejection), `IdentityIntegrationTest` (4 — BCrypt login without `passwordHash`, `/auth/me`, `401`/`403` enforcement, manager-only user creation/deactivation, OpenAPI Bearer scheme).
- **`student-service` (24 tests)**: `StudentServiceTest` (7), `GuardianServiceTest` (4), `GuardianRelationshipServiceTest` (4), `GuardianRelationshipIntegrationTest` (3 — including multi-threaded concurrency and `409` referential integrity guard), `StudentCrudAndOpenApiRegressionTest` (2), `StudentSecurityAuthorizationTest` (4 — `401`, teacher CPF redaction & read-only, student own-profile isolation with masked CPF, guardian active-link & immediate revocation `403`).
- **`classroom-service` (57 tests)**: `ClassroomServiceTest` (6), `SubjectServiceTest` (6), `AcademicPeriodServiceTest` (6), `TeacherServiceTest` (4), `TeachingAssignmentServiceTest` (7), `EnrollmentServiceTest` (8), `RestStudentServiceClientTest` (4), `SubjectAndAcademicPeriodIntegrationTest` (3), `TeacherAndAssignmentIntegrationTest` (2), `EnrollmentIntegrationTest` (3), `EnrollmentConcurrencyIntegrationTest` (4), `ClassroomCrudAndOpenApiRegressionTest` (2), `ClassroomSecurityAuthorizationTest` (2 — `401`/`403` role enforcement, `/teachers/me/assignments`, student/guardian enrollment isolation).
- **`activity-service` (18 tests)**: `RestClassroomServiceClientTest` (4), `ActivityServiceTest` (9), `ActivityIntegrationTest` (4 — full lifecycle, filters, soft-cancel re-scheduling, 6-thread concurrency, `400`/`404`/`503` handling and OpenAPI `/v3/api-docs`), `ActivitySecurityAuthorizationTest` (1 — teacher assignment scope `403`, student/guardian draft hiding & mutation denial).
- **`grade-service` (18 tests)**: `GradeClientsTest` (3), `GradeCalculationEngineTest` (8 — weighted/arithmetic averages, `0.00` vs `null` missing, rounding, recovery rules, `PROVISIONAL`/`FINAL`), `GradeAndReportCardIntegrationTest` (3 — policy versioning, optimistic lock `409`, audit history, 6-thread concurrency, `503` and OpenAPI `/v3/api-docs`), `GradeSecurityAndAuditTest` (4 — `GradeHistory` actor attribution `actorUserId`/`actorEmail`/`actorRole`, teacher scope `403`, student/guardian `publishedOnly=true` & revocation `403`, teacher report-card/average scope, enrollment-based authorization and fail-closed `503`).
- **`frontend`**: ESLint, API client unit tests (`tests/api.test.js`, 8 tests — including Bearer JWT attachment and `401`/`403` handling), Vite production build, and Playwright E2E scenarios (`tests/crud.e2e.js`, 2 scenarios).
- **`mobile` (Boletim+ Mobile — 10 tests + Expo Web export + 360px Playwright smoke check)**: `tests/api.test.mjs` (3 — host config, Bearer JWT attachment/logout, `401`/`403`/`409`/`503`/network mapping), `tests/academicHelpers.test.mjs` (4 — blank vs zero `0,0` parsing, `guardianReportReducer` dependent-switch state clearing & stale-response guard, class performance summary), `tests/accessibility.test.mjs` (3 — WCAG 2.1 AA contrast `>= 4.5:1` across all color pairs, touch targets `>= 44pt`, screen-reader `accessibilityRole` headers), plus `expo export --platform web` and Playwright 360×800 verification across Student, Guardian and Teacher flows.

## Run Tests

```bash
(cd identity-service && ./mvnw test)
(cd student-service && ./mvnw test)
(cd classroom-service && ./mvnw test)
(cd activity-service && ./mvnw test)
(cd grade-service && ./mvnw test)
(cd frontend && npm ci && npm run lint && npm test && npm run build)
(cd mobile && npm ci && npm test && npm run export:web)
```

Run the [browser scenarios](frontend/README.md#verification) with disposable local databases and both APIs running.

---

# Technical Roadmap

## Sprint 1 - `student-service`

- [x] Spring Boot structure
- [x] REST endpoints
- [x] `Student` model
- [x] Service layer
- [x] DTOs
- [x] Validation
- [x] Global validation exception handling
- [x] Basic unit tests
- [x] Initial React frontend
- [x] PostgreSQL integration

## Sprint 2 - PostgreSQL Persistence

- [x] PostgreSQL configuration
- [x] Spring Data JPA
- [x] Hibernate
- [x] `Student` entity
- [x] Repository layer
- [x] Search by name with a query method
- [x] Database persistence

## Sprint 3 - Complete Student Service CRUD

- [x] `GET /students`
- [x] `GET /students/{id}`
- [x] `GET /students/search?name={name}`
- [x] `POST /students`
- [x] `PUT /students/{id}`
- [x] `DELETE /students/{id}`
- [x] 404 Not Found handling
- [x] Update tests
- [x] Delete tests
- [x] OpenAPI / Swagger

## Sprint 4 - `classroom-service`

- [x] Classroom CRUD
- [x] `GET /classrooms`
- [x] `GET /classrooms/{id}`
- [x] `POST /classrooms`
- [x] `PUT /classrooms/{id}`
- [x] `DELETE /classrooms/{id}`
- [x] Classroom 404 handling
- [x] Classroom unit tests
- [x] OpenAPI / Swagger

## Sprint 5 - Frontend and Product Discovery

- [x] React + Vite setup
- [x] Navigation with React Router
- [x] Dashboard
- [x] Student listing
- [x] Student details
- [x] Student search
- [x] Classroom listing
- [x] Classroom creation
- [x] Classroom editing page implementation
- [x] Verify classroom editing end to end
- [x] Classroom edit navigation and deletion
- [x] Student creation integration
- [x] Student editing
- [x] Student deletion
- [x] Centralize API configuration and requests
- [x] Document product vision, personas and IHC journeys

## Sprint 6 - Academic Domain

- [x] Model enrollment, subjects, teaching assignments and academic periods ([academic-domain.md](docs/academic-domain.md))
- [x] Implement enrollment and subject relationships using service-owned IDs
- [x] Define guardian-student relationships and access rules ([guardian-access-policy.md](docs/guardian-access-policy.md))

## Sprint 7 - `activity-service`

- [x] Activity registration
- [x] Activity types
- [x] Classroom integration

## Sprint 8 - `grade-service` and Report Cards

- [x] Grade registration
- [x] Average calculation
- [x] Academic history
- [x] Configurable grading periods, weights and recovery rules
- [x] Report card API and web views

## Sprint 9 - Identity and Access

- [x] Authentication and role-based authorization (`identity-service` + Spring Security HS256 JWT across all services)
- [x] Enforce student, guardian, teacher and school resource boundaries ([identity-and-access.md](docs/identity-and-access.md))
- [x] Audit grade changes (`actorUserId`, `actorEmail`, `actorRole`) and protect personal data (LGPD CPF redaction/masking)
- [x] Verify unauthorized access and academic scope ([validation evidence](docs/sprint-9-validation.md))

## Sprint 10 - Boletim+ Mobile

- [x] Validate IHC prototypes and user journeys ([boletim-plus-mobile.md](docs/boletim-plus-mobile.md))
- [x] Initialize React Native + Expo client (`mobile/`, Expo SDK 58 + Expo Web `:8088`)
- [x] Implement authenticated report cards and progress views (Student, Guardian with dependent-switch state hygiene, and Teacher grades/performance)
- [x] Test accessibility and usability with synthetic data (WCAG 2.1 AA contrast, `>= 44pt` touch targets, screen-reader semantics, and 360×800 Playwright viewport validation)

## Sprint 11 - RabbitMQ and Notifications

- [ ] Events between services
- [ ] Message publishing and consumption

### `notification-service`

- [ ] Event consumption
- [ ] Notification simulation

## Sprint 12 - API Gateway

- [ ] Centralized gateway
- [ ] Service routing

### Quality and DevOps

- [ ] GitHub Actions
- [ ] Complete Dockerization
- [ ] HTTPS-ready deployment configuration
- [ ] Integration tests
- [ ] Final README

## Sprint 13 - Learning Analytics

- [ ] Descriptive performance indicators and progress trends
- [ ] Authorized dashboards and data quality checks

## Sprint 14 - AI Exploration

- [ ] Evaluate educational use cases, privacy and human oversight before implementation

## Sprints 15–23 - Teacher workflows and accessibility

[Teacher experience guidelines, evidence and acceptance checks](docs/teacher-ux-roadmap.md)

- [ ] [Sprint 15 — Accessible Web Navigation and Sign-In](https://github.com/telicoscience/EduTrack-Microservices/issues/12)
- [ ] [Sprint 16 — Teacher Workspace and Class Switching](https://github.com/telicoscience/EduTrack-Microservices/issues/13)
- [ ] [Sprint 17 — Draft Recovery and Keyboard Grade Entry](https://github.com/telicoscience/EduTrack-Microservices/issues/14)
- [ ] [Sprint 18 — School Calendar and Batch Make-Up Classes](https://github.com/telicoscience/EduTrack-Microservices/issues/15)
- [ ] [Sprint 19 — Daily Attendance and Term Grid](https://github.com/telicoscience/EduTrack-Microservices/issues/16)
- [ ] [Sprint 20 — Lesson Journal and Assessment Scheduling](https://github.com/telicoscience/EduTrack-Microservices/issues/17)
- [ ] [Sprint 21 — Reusable Teaching Plans and BNCC Skills](https://github.com/telicoscience/EduTrack-Microservices/issues/18)
- [ ] [Sprint 22 — Class Diary Closure and Actionable Reminders](https://github.com/telicoscience/EduTrack-Microservices/issues/19)
- [ ] [Sprint 23 — Accessible Attendance and Diary Reports](https://github.com/telicoscience/EduTrack-Microservices/issues/20)

---

# Running the Project

This project currently runs in a local development environment over HTTP. HTTPS configuration is planned for production deployment.

## Configure Local Environment

Copy the example environment file before starting Docker Compose:

```bash
cp .env.example .env
```

Update `.env` with your local credentials as needed. Real credentials should never be committed to the repository.

## Start the Local Infrastructure

```bash
docker compose up -d
```

## Run the Student Service

```bash
cd student-service
./mvnw spring-boot:run
```

The backend is available at:

```text
http://localhost:8081
```

## Run the Classroom Service

```bash
cd classroom-service
./mvnw spring-boot:run
```

The classroom service is available at:

```text
http://localhost:8082
```

Classroom service Swagger UI:

```text
http://localhost:8082/swagger-ui/index.html
```

## Run the Activity Service

```bash
cd activity-service
./mvnw spring-boot:run
```

The activity service is available at:

```text
http://localhost:8083
```

Activity service Swagger UI:

```text
http://localhost:8083/swagger-ui/index.html
```

## Run the Grade Service

```bash
cd grade-service
./mvnw spring-boot:run
```

The grade service is available at:

```text
http://localhost:8084
```

Grade service Swagger UI:

```text
http://localhost:8084/swagger-ui/index.html
```

## Run the Identity Service

```bash
cd identity-service
./mvnw spring-boot:run
```

The identity service is available at:

```text
http://localhost:8085
```

Identity service Swagger UI:

```text
http://localhost:8085/swagger-ui/index.html
```

## Run the Frontend

```bash
cd frontend
npm ci
npm run dev -- --strictPort
```

The frontend is available at:

```text
http://localhost:5173
```

The frontend currently communicates with:

| Service | URL |
| --- | --- |
| identity-service | http://localhost:8085 |
| student-service | http://localhost:8081 |
| classroom-service | http://localhost:8082 |
| activity-service | http://localhost:8083 |
| grade-service | http://localhost:8084 |

## Run Boletim+ Mobile (React Native + Expo)

```bash
cd mobile
npm ci
npm run web      # Expo Web on http://localhost:8088
```

For Android Emulator (`EXPO_PUBLIC_API_HOST=10.0.2.2 npm run android`) or Expo Go on a physical phone (`EXPO_PUBLIC_API_HOST=<LAN_IP> npm start`), see [mobile/README.md](mobile/README.md) and [docs/boletim-plus-mobile.md](docs/boletim-plus-mobile.md).

---

# Available Local Services

## RabbitMQ

Management interface:

```text
http://localhost:15672
```

Username:

```text
Configured by `RABBITMQ_USER` in `.env`
```

Password:

```text
Configured by `RABBITMQ_PASSWORD` in `.env`
```

## PostgreSQL

The local PostgreSQL service ports are listed below:

| Service | Port |
| --- | --- |
| `student-db` | `5433` |
| `classroom-db` | `5434` |
| `activity-db` | `5435` |
| `grade-db` | `5436` |
| `identity-db` | `5437` |

---

# Frontend Roadmap

The web client supports student and classroom CRUD. Upcoming work covers enrollment and subject relationships, assessments, report cards and authenticated role-specific views. See the [technical roadmap](#technical-roadmap) for sequencing.

---

# Learning Goals

This project is being used to consolidate knowledge of:

- Modern Java
- Spring Boot
- Microservices
- REST APIs
- React
- Frontend and backend integration
- DTO pattern
- Bean Validation
- Automated tests
- Global exception handling
- Docker
- PostgreSQL
- RabbitMQ
- Backend architecture
- Software engineering best practices
- Basic DevOps

---

# Notes

The `student-service` and `classroom-service` currently use PostgreSQL persistence with Spring Data JPA and Hibernate.

The frontend communicates directly with both services during local development. Classroom CORS permits the local web origin (http://localhost:5173); production access policies remain planned. Use synthetic data until authentication, authorization and privacy controls are implemented.

Additional microservices will be implemented incrementally following the project roadmap.
