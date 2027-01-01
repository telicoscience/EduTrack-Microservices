# EduTrack Microservices

EduTrack is an educational management and academic progress platform built with Java 21, Spring Boot, Spring Cloud Gateway, PostgreSQL, RabbitMQ, React, and React Native (Expo). It combines **EduTrack Web** (academic administration and gradebook) and **Boletim+ Mobile** (authenticated mobile companion for students, guardians, and teachers) on top of six domain microservices behind a centralized **API Gateway** (`:8080`), with JWT authentication, role/resource authorization, grade auditing, LGPD data minimization, event-driven asynchronous notifications, complete Dockerization, HTTPS-ready edge configuration, and GitHub Actions CI.

## Product vision

**EduTrack Web** is the full workspace for managers and teachers. **Boletim+** supports quick classroom tasks and personal progress. Teachers start with an assigned class on the web. Students open their own grades and guardians choose a linked student. The individual gradebook remains available to staff.

[Product direction](docs/product-vision.md) · [Role matrix and delivery order](docs/platform-capabilities.md) · [Acceptance journeys](docs/user-journeys.md) · [ADR 0001](docs/adr/0001-web-mobile-strategy.md) · [Cycle II Roadmap](docs/roadmap-cycle-2.md) · [Changelog](CHANGELOG.md) · [Release checklist](docs/release-checklist.md) · [Dependency health](docs/dependency-health.md)

Teachers manage assigned classes, assessments and grades; students monitor their own published progress; guardians follow actively linked dependents; school managers oversee registrations, enrollments, grading policies and audit trails. Both **EduTrack Web** (`frontend/`) and **Boletim+ Mobile** (`mobile/`) share the same REST contracts and server-side RBAC/ownership enforcement, supporting either direct local ports or unified routing via `api-gateway` (`:8080/api`). Local development uses synthetic data over HTTP, while HTTPS/TLS termination is provided via `deploy/nginx/edutrack-https.conf` (`docker-compose.full.yml --profile https`).

---

# Architecture

![Architecture](docs/diagrams/architecture.png)

Current target architecture for the EduTrack ecosystem.

# Application Preview

<p align="center">
  <img alt="EduTrack Web manager dashboard" src="./screenshot/frontend-dashboard.png" width="950">
</p>

---

# Product and User Interfaces

EduTrack Web and Boletim+ Mobile share the same academic services. Managers set up classes on the web. Teachers can record grades on either client.

## EduTrack Web — current implementation

### Orbit · role-based navigation

[![Teacher class list with direct Attendance and Grades links](screenshot/orbit/teacher.png)](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-3)

| Start here | React browser captures | Editable Figma flow |
| --- | --- | --- |
| My Classes | [Teacher](screenshot/orbit/teacher.png) · [4-Term Spreadsheet Gradebook (#182)](screenshot/orbit/sprint30-gradebook-spreadsheet.png) | [Grades and attendance](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-3) |
| School Calendar | [Semantic Month Table & Make-Up Saturday (#183)](screenshot/orbit/sprint30-calendar-month.png) | [Orbit parity audit](docs/orbit.md#figma-to-implementation-consistency-audit--drift-matrix-sprint-30--102) |
| My Grades | [Subjects](screenshot/orbit/student.png) · [Activities](screenshot/orbit/activities.png) · [Printable School Report Card (#184)](screenshot/orbit/sprint30-report-card.png) | [Student](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-184) |
| My Students | [Guardian](screenshot/orbit/guardian.png) · [A4 Print Preview (#184)](screenshot/orbit/sprint30-report-card-print-preview.png) · [Mobile list](screenshot/orbit/guardian-mobile.png) · [Mobile report](screenshot/orbit/family-mobile.png) | [Switch students](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-286) |

Captured with synthetic fixtures. See [Orbit design decisions, tests and follow-up](docs/orbit.md).

Managers can open **Teachers → Add Teacher** (`/teachers/new`) and verify the saved record in the [teacher directory](docs/teacher-registration.md) (`/teachers`). Registration creates an academic record only. Sign-in accounts are managed separately.

The React + Vite client (`frontend/`, port `5173`) is integrated with all seven backend services (supporting optional unified `VITE_API_GATEWAY_URL`) and provides JWT sign-in (`/login`), full student and classroom CRUD, student search, web Gradebook & Report Cards (`/gradebook`), and 7-service status monitoring (`/api-status`).

Managers can create shared **Subjects** and **Academic Periods** directly from the navigation. Open **Classrooms → View Details** to enroll students and select an active teacher by name and employee code. Periods opened from a classroom retain its year and school.

### Academic setup

[![Classroom roster and teacher selection](screenshot/frontend-classroom-details.png)](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-220)

| Subject directory | Academic periods |
| --- | --- |
| [![Subject registration](screenshot/frontend-subjects.png)](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-509) | [![Period registration and status](screenshot/frontend-periods.png)](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-594) |

### Web gallery

[Open the editable design file](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr) · [Regenerate the browser captures](docs/academic-setup.md#refresh-the-gallery)

The PNGs show the running web application with synthetic data. Login and Dashboard link to the new Orbit designs. The other Figma frames document the original layouts. The isolated status example intentionally runs five services without the gateway or notification service.

| Screen | Running application | Figma |
| --- | --- | --- |
| Sign in | [Browser capture](screenshot/frontend-login.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=23-2) |
| Dashboard | [Browser capture](screenshot/frontend-dashboard.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=23-14) |
| Classrooms | [Browser capture](screenshot/frontend-classrooms.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-136) |
| Classroom details | [Browser capture](screenshot/frontend-classroom-details.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-220) |
| Teacher directory | [Browser capture](screenshot/frontend-teachers.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-339) |
| Teacher registration (360 px) | [Browser capture](screenshot/frontend-teacher-form.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-445) |
| Subjects | [Browser capture](screenshot/frontend-subjects.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-509) |
| Academic periods | [Browser capture](screenshot/frontend-periods.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-594) |
| Students | [Browser capture](screenshot/frontend-students.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-759) |
| Edit student | [Browser capture](screenshot/frontend-student-edit.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-852) |
| Individual gradebook | [Browser capture](screenshot/frontend-gradebook.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-935) |
| Classroom (360 px) | [Browser capture](screenshot/frontend-classroom-narrow.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-1116) |
| Service status | [Browser capture](screenshot/frontend-api-status.png) | [Editable frame](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=1-1235) |

See [product vision, personas and interaction journeys](docs/product-discovery.md) and [frontend/README.md](frontend/README.md) for routes and walkthroughs.

## Boletim+ Mobile — implemented app (Sprint 10) and Figma IHC prototype

**Boletim+ Mobile** (`mobile/`) is now implemented in **React Native + Expo** (supporting Android, iOS, and Expo Web at `http://localhost:8088`), authenticated against `identity-service` (`POST /auth/login`) and connected to all five microservices. See [docs/boletim-plus-mobile.md](docs/boletim-plus-mobile.md) and [mobile/README.md](mobile/README.md).

### Boletim+ Orbit · Expo Web (390×844, synthetic API fixtures)

[Mobile sign-in](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=25-2) · [Teacher classes](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=25-34) · [Capture instructions](docs/orbit.md#school-management-and-boletim)

<p align="center">
  <img src="screenshot/boletim-plus-app/login.png" alt="Boletim+ Mobile real login screen" width="200">
  <img src="screenshot/boletim-plus-app/student-subjects.png" alt="Boletim+ Mobile student subjects" width="200">
  <img src="screenshot/boletim-plus-app/student-detail.png" alt="Boletim+ Mobile student subject detail" width="200">
</p>

<p align="center">
  <img src="screenshot/boletim-plus-app/guardian-dependents.png" alt="Boletim+ Mobile guardian dependents" width="200">
  <img src="screenshot/boletim-plus-app/guardian-report.png" alt="Boletim+ Mobile guardian report card" width="200">
  <img src="screenshot/boletim-plus-app/teacher-classes.png" alt="Boletim+ Mobile teacher classes" width="200">
  <img src="screenshot/boletim-plus-app/teacher-grades.png" alt="Boletim+ Mobile teacher grade entry" width="200">
  <img src="screenshot/boletim-plus-app/teacher-performance.png" alt="Boletim+ Mobile teacher class performance" width="200">
</p>

### Original Figma HCI prototype (design reference)

[Explore the original Figma prototype](https://www.figma.com/design/MLTzBnX2hQAwLdYAk0jAas).

The reference screenshots below are preserved from the original Portuguese-language HCI design study (`screenshot/boletim-plus/`), which guided the Sprint 10 mobile implementation:

<p align="center"><img src="screenshot/boletim-plus/login.png" alt="Boletim+ prototype role selection screen" width="200"></p>

#### 1. Teacher (prototype reference)

<p align="center"><img src="screenshot/boletim-plus/teacher-classes.png" alt="Teacher class selection prototype" width="200"> <img src="screenshot/boletim-plus/teacher-grades.png" alt="Teacher grade entry prototype" width="200"> <img src="screenshot/boletim-plus/teacher-performance.png" alt="Teacher class performance prototype" width="200"></p>

#### 2. Student (prototype reference)

<p align="center"><img src="screenshot/boletim-plus/student-subjects.png" alt="Student subject list prototype" width="200"> <img src="screenshot/boletim-plus/student-report.png" alt="Student mathematics grades prototype" width="200"></p>

#### 3. Parent / Guardian (prototype reference)

<p align="center"><img src="screenshot/boletim-plus/guardian-dependents.png" alt="Guardian dependent selection prototype" width="200"> <img src="screenshot/boletim-plus/guardian-report.png" alt="Guardian student report card prototype" width="200"></p>

#### 4. School Manager — EduTrack Web

The school manager primarily uses **EduTrack Web** (`frontend/`) for administrative CRUD, academic setup, enrollments, grading policies, Learning Analytics (`/analytics`), read-only supervision overview, and audit trails. All Sprints 15–23 teacher and manager workflows are now implemented on `main`; production-readiness, security hardening, observability, and empirical UX validation are planned under [Development Cycle II](docs/roadmap-cycle-2.md).

## Interface delivery status

| User role | Primary interface | Current status |
| --- | --- | --- |
| Teacher | Web and mobile | Implemented in **Boletim+ Mobile** (classes, grade entry, class performance) + Web My Classes, class workspace, reports and individual Gradebook |
| Student | Web and mobile | Web My Grades and activity details.  Implemented in **Boletim+ Mobile** (own published subjects, averages, recovery & policy details; `403` isolation enforced server-side) |
| Parent / Guardian | Web and mobile | Web My Students and published reports.  Implemented in **Boletim+ Mobile** (active dependents list, dependent switcher with synchronous state clearing, read-only published report cards, immediate revocation enforcement) |
| School Manager | Web | Authenticated CRUD, Gradebook, **Learning Analytics (`/analytics`)** & 7-Service API Status available on **EduTrack Web** |

Role and resource authorization, actor-attributed grade auditing, and LGPD CPF masking/redaction are enforced server-side across all five microservices (Sprint 9). Continue using synthetic data locally until HTTPS/TLS and gateway hardening are configured (Sprint 12).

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
- Spring Boot 3.5
- Spring Web & `RestClient`
- Spring Security (stateless HS256 JWT + BCrypt)
- Spring Data JPA & Hibernate
- Bean Validation
- OpenAPI / Swagger UI (with HTTP Bearer security scheme)

### Web Frontend (`frontend/`)

- React 19
- Vite
- JavaScript
- Fetch API
- React Router

### Mobile (`mobile/` — Boletim+ Mobile)

- React Native 0.88
- Expo SDK 58 (Android, iOS & Expo Web)
- WCAG 2.1 AA design tokens & screen-reader semantics

### Database

- PostgreSQL 16 (database-per-service)
- H2 (PostgreSQL compatibility mode for automated tests)

### Infrastructure in Use

- Docker
- Docker Compose
- RabbitMQ 3 (TopicExchange `edutrack.events`, durable queues, exponential retry & Dead-Letter Queue `edutrack.notifications.dlq`)

### Testing

- JUnit 5 & Mockito
- Spring Boot Test (`@SpringBootTest`, `MockMvc`, `MockRestServiceServer`)
- Node Test Runner (`node:test`)
- Playwright (Web E2E & Mobile 360px viewport smoke validation)

## Planned (Development Cycle II — Sprints 24–35)

> The capabilities below are **planned** and tracked on GitHub; they are **not yet implemented**. See [docs/roadmap-cycle-2.md](docs/roadmap-cycle-2.md) and [docs/production-readiness.md](docs/production-readiness.md).

- Engineering audit, launcher/CI hardening, and `v0.9.0-beta` baseline (Sprint 24)
- Identity lifecycle, profile separation, and LGPD privacy readiness (Sprint 25)
- Cloud deployment with Terraform IaC, public demo, and FinOps guardrails (Sprint 26)
- Full-stack observability (Actuator probes, Micrometer/Prometheus, Grafana, Loki, OpenTelemetry) (Sprint 27)
- Versioned database migrations (Flyway/Liquibase), encrypted backups/DR, and Transactional Outbox evaluation (Sprint 28)
- Testcontainers, Playwright & axe-core in CI, k6 load testing, and native mobile verification (Sprint 29)
- Empirical usability research, consolidated Orbit design system, `en-US`/`pt-BR`/`es` i18n, Boletim+ offline-first sync, institutional PDF documents, controlled synthetic pilot (`v1.0.0-rc.1`), and governed Applied AI exploration reconciling deferred Sprint 14 (Sprints 30–35)

---

# Project Architecture

The system is being developed with a microservices architecture in which each domain has its own responsibility and structural independence.

## Microservices and Service Boundaries

The service boundaries and delivery status are shown below (see editable Mermaid source in [docs/diagrams/service-boundaries.mmd](docs/diagrams/service-boundaries.mmd)):

| Service | Port | Status | Responsibility |
| --- | --- | --- | --- |
| `identity-service` | `8085` | Implemented (Sprint 9) | User accounts, BCrypt password hashing, roles (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN`), and HS256 JWT issuance (`identity_db`) |
| `student-service` | `8081` | Implemented (Sprints 1–6, 9, 11) | Student directory, guardian profiles, N:M guardian-student links, LGPD CPF projection, and `student.created` RabbitMQ producer (`student_db`) |
| `classroom-service` | `8082` | Implemented (Sprints 4, 6, 9, 18–23) | Classrooms, subjects, academic periods, teachers, teaching assignments, enrollments, school calendar, attendance, lesson journals, BNCC teaching plans, diary closure & accessible reports (`classroom_db`) |
| `activity-service` | `8083` | Implemented (Sprints 7, 9, 11) | Assessments/activities lifecycle (`DRAFT`/`PUBLISHED`/`CLOSED`/`CANCELLED`), teacher scope validation, and `activity.created` RabbitMQ producer (`activity_db`) |
| `grade-service` | `8084` | Implemented (Sprints 8, 9, 11) | Versioned grading policies, grades (`@Version`), actor-attributed `GradeHistory`, report cards, and `grade.created` / `grade.published` RabbitMQ producer (`grade_db`) |
| `notification-service` | `8086` | Implemented (Sprint 11) | RabbitMQ consumer (`edutrack.notifications.queue`), `eventId` idempotency, exponential retry + DLQ (`edutrack.notifications.dlq`), and JWT-authorized notifications API (`notification_db`) |
| `api-gateway` | `8080` | Implemented (Sprint 12) | Centralized Spring Cloud Gateway WebMVC (`/api/*` routing, Bearer JWT passthrough, CORS, `X-Correlation-Id`, security headers/HSTS, `503` handling) |

---

# Current Project Structure

```text
edutrack-microservices/
|-- identity-service/     # Spring Boot (:8085) — BCrypt + HS256 JWT auth
|-- student-service/      # Spring Boot (:8081) — Students, guardians & PII protection
|-- classroom-service/    # Spring Boot (:8082) — Classrooms, subjects, periods, teachers & enrollments
|-- activity-service/     # Spring Boot (:8083) — Assessments & activities
|-- grade-service/        # Spring Boot (:8084) — Grading policies, grades, audit & report cards
|-- frontend/             # EduTrack Web (React + Vite, :5173)
|-- mobile/               # Boletim+ Mobile (React Native + Expo, :8088 / Expo Go)
|-- scripts/              # Local stack launcher (edutrack.sh) & synthetic seeder (seed-demo-data.py)
|-- notification-service/ # Spring Boot (:8086) — RabbitMQ consumer, DLQ & authorized notifications
|-- api-gateway/          # Spring Cloud Gateway (:8080) — Unified /api/* edge routing & hardening
|-- deploy/               # HTTPS-ready Nginx TLS reverse proxy config & deployment guide
|-- .github/workflows/    # GitHub Actions CI pipeline (7 services + Web + Mobile + Docker)
|-- screenshot/           # Web screenshots, Boletim+ app screenshots & Figma prototypes
|-- docs/                 # Architecture, domain model, security, messaging, gateway & journal
|-- docker-compose.yml    # Local dev infrastructure (6 PostgreSQL 16 DBs + RabbitMQ)
|-- docker-compose.full.yml # Complete Dockerized stack (DBs + RabbitMQ + 7 services + Nginx + HTTPS profile)
`-- README.md
```

At this stage, all **seven** backend microservices (`identity-service`, `student-service`, `classroom-service`, `activity-service`, `grade-service`, `notification-service`, and `api-gateway`), **EduTrack Web** (`frontend/`), **Boletim+ Mobile** (`mobile/`), complete Dockerization, HTTPS-ready edge configuration, and GitHub Actions CI are implemented and tested.

---

# Current Development Status

The project currently includes:

- Seven functional Spring Boot microservices (`identity-service`, `student-service`, `classroom-service`, `activity-service`, `grade-service`, `notification-service`, `api-gateway`) with database-per-service PostgreSQL 16 persistence
- Centralized **API Gateway** (`api-gateway`, `:8080`, Spring Cloud Gateway Server WebMVC) exposing unified `/api/*` routing, transparent JWT forwarding, `X-Correlation-Id`, security headers/HSTS, and structured `503` handling ([api-gateway-and-devops.md](docs/api-gateway-and-devops.md))
- Complete Dockerization (`docker-compose.full.yml` + multi-stage non-root Dockerfiles for all 7 Java services and Nginx `frontend`), HTTPS-ready Nginx TLS reverse proxy ([deploy/README.md](deploy/README.md)), and automated **GitHub Actions CI** ([.github/workflows/ci.yml](.github/workflows/ci.yml))
- Asynchronous event-driven messaging with RabbitMQ (`edutrack.events` TopicExchange, `student.created`, `activity.created`, `grade.created`, and `grade.published` — never notifying on `DRAFT` grades), idempotent consumption by `eventId`, exponential retry + Dead-Letter Queue (`edutrack.dlx` → `edutrack.notifications.dlq`), and JWT-authorized notifications API ([messaging-and-notifications.md](docs/messaging-and-notifications.md))
- Stateless HS256 JWT authentication, BCrypt password hashing, role- and resource-based authorization, cross-service Bearer JWT propagation, actor-attributed grade audit history, and LGPD CPF redaction/masking ([identity-and-access.md](docs/identity-and-access.md))
- Cross-service REST validation (`classroom-service` -> `student-service`, `activity-service` -> `classroom-service`, `grade-service` -> `student-service`, `activity-service` & `classroom-service`, `notification-service` -> `student-service` & `classroom-service`) with explicit `401`, `403`, `404`, `409`, and `503` handling
- **Learning Analytics** (`grade-service` `/analytics/overview`, `/analytics/data-quality`, `/analytics/students/{studentId}/trends`, routed via `/api/analytics/**` and visualized in EduTrack Web `/analytics`) with descriptive indicators, period trends, data quality checks, and strict RBAC/ownership isolation ([learning-analytics.md](docs/learning-analytics.md))
- **EduTrack Web** (`frontend/`, React + Vite) integrated with all seven services (Login, CRUDs, Gradebook/Report Cards, Learning Analytics dashboard, 7-service API Status, optional `VITE_API_GATEWAY_URL`)
- **Boletim+ Mobile** (`mobile/`, React Native + Expo) with authenticated Student, Guardian (dependent-switch state hygiene), and Teacher (grade entry & class performance) journeys, WCAG 2.1 AA contrast & touch targets, and optional `EXPO_PUBLIC_API_GATEWAY_URL` ([boletim-plus-mobile.md](docs/boletim-plus-mobile.md))
- Single-command local launcher ([scripts/edutrack.sh](scripts/edutrack.sh)) and idempotent synthetic dataset seeder ([scripts/seed-demo-data.py](scripts/seed-demo-data.py))
- OpenAPI / Swagger documentation across all six domain services + gateway health/routes endpoints
- 175 backend automated tests (`identity-service`: 6, `student-service`: 27, `classroom-service`: 74, `activity-service`: 21, `grade-service`: 32, `notification-service`: 11, `api-gateway`: 4), 35 web unit tests, 13 mobile unit tests, Vite/Expo production builds, Docker Compose validation, and local Playwright E2E suites (classroom setup, Sprints 15–23 teacher workflows, Orbit portals, Boletim+ IHC hardening, and Issue #44 regression)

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

# Frontend & Mobile Clients

- **EduTrack Web** (`frontend/`, `:5173`): React + Vite client integrated with all five services (JWT login, student/classroom CRUD, search, Gradebook & Report Cards, and 5-service API Status). See [frontend/README.md](frontend/README.md).
- **Boletim+ Mobile** (`mobile/`, `:8088` / Expo Go): React Native + Expo companion app implementing authenticated Student, Guardian and Teacher journeys with WCAG 2.1 AA contrast and dependent-switch state hygiene. See [mobile/README.md](mobile/README.md) and [docs/boletim-plus-mobile.md](docs/boletim-plus-mobile.md).
- **Synthetic demo dataset**: run `python3 scripts/seed-demo-data.py` with the five services running to populate fictional students, a guardian with two dependents, teacher assignments, enrollments, activities and grades.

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

The repository includes automated unit, `@SpringBootTest` + `MockMvc` integration tests (using H2 in PostgreSQL compatibility mode), frontend tests, mobile tests, and Playwright verification across all five backend services, EduTrack Web, and Boletim+ Mobile:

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

- [x] Define grade publication events (`grade.published` only on `PUBLISHED` / `DRAFT -> PUBLISHED`; never on `DRAFT`) plus `student.created`, `activity.created`, `grade.created`
- [x] Implement message publishing (`student-service`, `activity-service`, `grade-service`) and idempotent consumption (`notification-service`)

### `notification-service`

- [x] Event consumption (`edutrack.events` → `edutrack.notifications.queue`, `eventId` uniqueness, `TypePrecedence.INFERRED`)
- [x] Notification delivery simulation (`[NOTIFICATION_DELIVERY]` structured logs + PostgreSQL `notification_db`)
- [x] Authorized notifications API (`GET /notifications`, `GET /notifications/unread-count`, `GET /notifications/{id}`, `PATCH /notifications/{id}/read`) with RBAC, student/guardian ownership and immediate revocation enforcement
- [x] Exponential retry (`max-attempts=3`) and Dead-Letter Queue (`edutrack.dlx` → `edutrack.notifications.dlq`) ([messaging-and-notifications.md](docs/messaging-and-notifications.md))

## Sprint 12 - API Gateway

- [x] Centralized gateway (`api-gateway` on `:8080`, Spring Cloud Gateway Server WebMVC)
- [x] Service routing (`/api/*` across all 6 domain microservices, JWT passthrough, CORS, `X-Correlation-Id`, security headers/HSTS, `503` handling) ([api-gateway-and-devops.md](docs/api-gateway-and-devops.md))

### Quality and DevOps

- [x] GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml) — 7 backend services + Web + Mobile + Docker Compose validation)
- [x] Complete Dockerization (multi-stage non-root Dockerfiles for all 7 services + Nginx `frontend` + `docker-compose.full.yml`)
- [x] HTTPS-ready deployment configuration (`server.forward-headers-strategy=framework`, HSTS, `deploy/nginx/edutrack-https.conf`, [deploy/README.md](deploy/README.md))
- [x] Integration tests (`ApiGatewayIntegrationTest` + 149 total backend tests + 9 web + 11 mobile)
- [x] Final README and architecture documentation updated

## Sprint 13 - Learning Analytics

- [x] Descriptive performance indicators and progress trends (`grade-service` `/analytics/overview`, `/analytics/students/{studentId}/trends` — mean, median, min/max, policy bands, period deltas `IMPROVING`/`STABLE`/`DECLINING`/`BASELINE`, strict null vs `0.00` separation)
- [x] Authorized dashboards and data quality checks (`/analytics/data-quality`, RBAC/ownership isolation for `MANAGER`/`TEACHER`/`STUDENT`/`GUARDIAN`, EduTrack Web `/analytics` dashboard and `/api/analytics/**` gateway route) ([learning-analytics.md](docs/learning-analytics.md))

## Delivery priorities after Sprint 13

Start with [classroom validation #36](https://github.com/telicoscience/EduTrack-Microservices/issues/36), then teacher registration (#34), selection by name (#33) and independent subjects and periods (#35). Repeat #36 after the changes. Deliver S15 → S16 → S17 before reviewing AI. Sprint numbers remain stable. See [delivery order and evidence](docs/platform-capabilities.md#delivery-order).

## Sprint 14 - AI Exploration

- [x] [Post-S17 AI Exploration Review — Deferred](https://github.com/telicoscience/EduTrack-Microservices/issues/11) ([ADR 0002](docs/adr/0002-ai-exploration-decision.md) · [evaluation report](docs/sprint-14-ai-exploration.md)). Recorded explicit **DEFER** decision grounded in educational need, LGPD minors privacy, human oversight and evaluation criteria; continuing directly with Sprint 18.

## Sprints 15–23 - Teacher workflows and accessibility

[Teacher experience guidelines, evidence and acceptance checks](docs/teacher-ux-roadmap.md)

- [x] [Sprint 15 — Accessible Web Navigation and Sign-In](https://github.com/telicoscience/EduTrack-Microservices/issues/12) ([validation evidence](docs/sprint-15-navigation.md))
- [x] [Sprint 16 — Teacher Workspace and Class Switching](https://github.com/telicoscience/EduTrack-Microservices/issues/13) ([validation evidence](docs/sprint-16-teacher-workspace.md))
- [x] [Sprint 17 — Draft Recovery and Keyboard Grade Entry](https://github.com/telicoscience/EduTrack-Microservices/issues/14) ([validation evidence](docs/sprint-17-draft-recovery-grading.md))
- [x] [Sprint 18 — School Calendar and Batch Make-Up Classes](https://github.com/telicoscience/EduTrack-Microservices/issues/15) ([validation evidence](docs/sprint-18-school-calendar.md))
- [x] [Sprint 19 — Daily Attendance and Term Grid](https://github.com/telicoscience/EduTrack-Microservices/issues/16) ([validation evidence](docs/sprint-19-attendance.md))
- [x] [Sprint 20 — Lesson Journal and Assessment Scheduling](https://github.com/telicoscience/EduTrack-Microservices/issues/17) ([validation evidence](docs/sprint-20-lesson-journal.md))
- [x] [Sprint 21 — Reusable Teaching Plans and BNCC Skills](https://github.com/telicoscience/EduTrack-Microservices/issues/18) ([validation evidence](docs/sprint-21-teaching-plans.md))
- [x] [Sprint 22 — Class Diary Closure and Actionable Reminders](https://github.com/telicoscience/EduTrack-Microservices/issues/19) ([validation evidence](docs/sprint-22-diary-closure.md))
- [x] [Sprint 23 — Accessible Attendance and Diary Reports](https://github.com/telicoscience/EduTrack-Microservices/issues/20) ([validation evidence](docs/sprint-23-reports.md))

## Development Cycle II — Production Readiness, Reliability & Product Maturity (Planned: Sprints 24–35)

> **Status:** Planned backlog — not yet implemented. Full dependency graph, readiness gates, technical debt register, and GitHub tracking links live in [docs/roadmap-cycle-2.md](docs/roadmap-cycle-2.md).

- [ ] [Sprint 24 — Engineering Audit & Technical Debt](https://github.com/telicoscience/EduTrack-Microservices/issues/45) (`P0`, [Milestone 1](https://github.com/telicoscience/EduTrack-Microservices/milestone/1))
- [ ] [Sprint 25 — Identity, Security & Privacy](https://github.com/telicoscience/EduTrack-Microservices/issues/46) (`P0`, [Milestone 2](https://github.com/telicoscience/EduTrack-Microservices/milestone/2))
- [ ] [Sprint 26 — Cloud Deployment & Infrastructure as Code](https://github.com/telicoscience/EduTrack-Microservices/issues/47) (`P1`, [Milestone 3](https://github.com/telicoscience/EduTrack-Microservices/milestone/3))
- [ ] [Sprint 27 — Observability, Monitoring & SRE](https://github.com/telicoscience/EduTrack-Microservices/issues/48) (`P1`, [Milestone 4](https://github.com/telicoscience/EduTrack-Microservices/milestone/4))
- [ ] [Sprint 28 — Data Reliability & Disaster Recovery](https://github.com/telicoscience/EduTrack-Microservices/issues/49) (`P0`, [Milestone 5](https://github.com/telicoscience/EduTrack-Microservices/milestone/5))
- [ ] [Sprint 29 — Quality Engineering & Performance](https://github.com/telicoscience/EduTrack-Microservices/issues/50) (`P1`, [Milestone 6](https://github.com/telicoscience/EduTrack-Microservices/milestone/6))
- [ ] [Sprint 30 — Human-Computer Interaction & User Research](https://github.com/telicoscience/EduTrack-Microservices/issues/51) (`P1`, [Milestone 7](https://github.com/telicoscience/EduTrack-Microservices/milestone/7))
- [ ] [Sprint 31 — Internationalization & Localization](https://github.com/telicoscience/EduTrack-Microservices/issues/52) (`P2`, [Milestone 8](https://github.com/telicoscience/EduTrack-Microservices/milestone/8))
- [ ] [Sprint 32 — Boletim+ Offline-First Experience](https://github.com/telicoscience/EduTrack-Microservices/issues/53) (`P1`, [Milestone 9](https://github.com/telicoscience/EduTrack-Microservices/milestone/9))
- [ ] [Sprint 33 — Academic Documents & School Operations](https://github.com/telicoscience/EduTrack-Microservices/issues/54) (`P2`, [Milestone 10](https://github.com/telicoscience/EduTrack-Microservices/milestone/10))
- [ ] [Sprint 34 — Controlled Educational Pilot](https://github.com/telicoscience/EduTrack-Microservices/issues/55) (`P1`, [Milestone 11](https://github.com/telicoscience/EduTrack-Microservices/milestone/11))
- [ ] [Sprint 35 — Applied Artificial Intelligence for Education (reconciles deferred Sprint 14)](https://github.com/telicoscience/EduTrack-Microservices/issues/56) (`P3`, [Milestone 12](https://github.com/telicoscience/EduTrack-Microservices/milestone/12))
- [ ] [Parallel Track — Developer Portfolio & Engineering Evidence](https://github.com/telicoscience/EduTrack-Microservices/issues/57) (`P1`, [portfolio-roadmap.md](docs/portfolio-roadmap.md) · [learning-roadmap.md](docs/learning-roadmap.md))
- [ ] [Discovery Backlog — Product Strategy & Commercial Validation](https://github.com/telicoscience/EduTrack-Microservices/issues/58) (`P3`, unscheduled, [product-strategy.md](docs/product-strategy.md))

---

# Running the Project

This project currently runs in a local development environment over HTTP. HTTPS configuration is planned for production deployment.

## Configure Local Environment

Copy the example environment file before starting Docker Compose:

```bash
cp .env.example .env
```

Update `.env` with your local credentials as needed. Real credentials should never be committed to the repository.

## Quick Start — Single Command (`scripts/edutrack.sh`)

Instead of opening separate terminal tabs for each service, you can start, inspect, tail logs, restart, and stop the entire local stack with one script:

```bash
./scripts/edutrack.sh start             # Docker (6 DBs + RabbitMQ) + 7 microservices (incl. API Gateway) + Web + Mobile
./scripts/edutrack.sh start --seed      # Same as above + runs scripts/seed-demo-data.py automatically
./scripts/edutrack.sh start --no-mobile # Skip Boletim+ Expo Web (:8088)
./scripts/edutrack.sh status            # Show UP/DOWN status for all services and databases
./scripts/edutrack.sh logs grade-service # Tail logs for a specific service (stored in logs/)
./scripts/edutrack.sh restart student-service
./scripts/edutrack.sh stop              # Stop local processes cleanly (keeps Docker containers & volumes intact)
```

Logs are written to `logs/<service>.log` (ignored by Git). Services already listening on their ports are automatically skipped to avoid port-binding conflicts.

## Start the Local Infrastructure (Manual Mode)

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

## Run the Notification Service

```bash
cd notification-service
./mvnw spring-boot:run
```

The notification service is available at:

```text
http://localhost:8086
```

Notification service Swagger UI:

```text
http://localhost:8086/swagger-ui/index.html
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

The frontend communicates either directly with the local services below or via the unified `api-gateway` (`VITE_API_GATEWAY_URL=http://localhost:8080/api`):

| Service | Direct Local URL |
| --- | --- |
| api-gateway | http://localhost:8080 |
| identity-service | http://localhost:8085 |
| student-service | http://localhost:8081 |
| classroom-service | http://localhost:8082 |
| activity-service | http://localhost:8083 |
| grade-service | http://localhost:8084 |
| notification-service | http://localhost:8086 |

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
| `notification-db` | `5438` |

---

# Client Roadmap

**EduTrack Web** (`frontend/`) supports authenticated student/classroom/teacher/subject/period management, Gradebook & Report Cards, Learning Analytics (`/analytics`), complete Sprints 15–23 teacher workflows (school calendar, attendance, lesson journals, BNCC teaching plans, diary closure, accessible HTML/CSV reports, read-only supervision), 7-service API status, and optional unified gateway routing (`VITE_API_GATEWAY_URL`). **Boletim+ Mobile** (`mobile/`) implements authenticated Student, Guardian, and Teacher mobile flows with optional gateway routing (`EXPO_PUBLIC_API_GATEWAY_URL`). Planned Development Cycle II client work covers empirical usability validation & consolidated Orbit design system (Sprint 30), multi-language i18n (`en-US`/`pt-BR`/`es`, Sprint 31), offline-first mobile synchronization (Sprint 32), and accessible institutional PDFs & validated imports (Sprint 33). See [docs/roadmap-cycle-2.md](docs/roadmap-cycle-2.md) for full sequencing.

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

All six domain microservices (`identity-service`, `student-service`, `classroom-service`, `activity-service`, `grade-service`, and `notification-service`) use PostgreSQL 16 persistence (database-per-service) with Spring Data JPA and Hibernate, and enforce stateless HS256 JWT authentication and role/resource authorization behind the centralized **API Gateway** (`api-gateway`, `:8080`).

Both clients (`http://localhost:5173` for EduTrack Web and `http://localhost:8088` for Boletim+ Expo Web) support either direct local service ports or unified routing via `api-gateway` (`http://localhost:8080/api`). For full Dockerized execution and HTTPS/TLS termination, see `docker-compose.full.yml` and [deploy/README.md](deploy/README.md). Always use synthetic data in local HTTP development environments.
