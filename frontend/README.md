# EduTrack Web

React, Vite and React Router web client integrated with all five EduTrack microservices (`identity-service`, `student-service`, `classroom-service`, `activity-service`, and `grade-service`). Use synthetic development data only.

## Local setup

Start PostgreSQL (`docker compose up -d`) and the five Spring Boot services as described in the [project README](../README.md#running-the-project). From this directory, use Node 22.13+ or Node 24.

```sh
npm ci
npm run dev -- --strictPort
```

Open [http://localhost:5173](http://localhost:5173) and sign in at `/login` (e.g., synthetic `MANAGER` account `manager@edutrack.local` / `Manager123!`). All five backend services allow this web origin via CORS.

## Configuration

The defaults work with the local services. To change a service base URL, set the corresponding variable in `frontend/.env.local` and restart Vite. Do not include the resource path or any secrets.

```dotenv
VITE_IDENTITY_API_URL=http://localhost:8085
VITE_STUDENT_API_URL=http://localhost:8081
VITE_CLASSROOM_API_URL=http://localhost:8082
VITE_ACTIVITY_API_URL=http://localhost:8083
VITE_GRADE_API_URL=http://localhost:8084
```

`src/api/client.js` centralizes HTTP transport, Bearer JWT attachment (`Authorization: Bearer <token>`), empty DELETE responses, and error handling (`400`, `401`, `403`, `404`, `409`, `503`). Resource modules (`AuthApi.js`, `StudentsApi.js`, `ClassroomsApi.js`, `ActivitiesApi.js`, `GradesApi.js`) define the service endpoints.

## Routes

| Path | Task |
| --- | --- |
| `/login` | Authenticate against `identity-service` (with synthetic dev quick-fill accounts) |
| `/`, `/api-status` | View dashboard counts and check health/status across all 5 microservices |
| `/students`, `/students/search`, `/students/:id` | List, delete, search and inspect students (role-scoped + LGPD CPF projection) |
| `/students/new`, `/students/:id/edit` | Create or edit a student (`MANAGER` only) |
| `/classrooms` | List classrooms. Manager actions include details, edit and deletion |
| `/classrooms/:id` | Enrollment and teacher assignments by name and code (manager) |
| `/teachers`, `/teachers/new` | Teacher directory and registration (manager) |
| `/subjects`, `/academic-periods` | List and create records, optionally with classroomId context (manager) |
| `/classrooms/new`, `/classrooms/:id/edit` | Create or edit a classroom (`MANAGER` only) |
| `/gradebook` | Record grades, view report cards and inspect actor-attributed grade audit history |

## Verification

```sh
npm run lint
npm test
npm run build
```

The API client tests stub HTTP (`tests/api.test.js`, 8 tests). For browser E2E tests (`tests/crud.e2e.js`), use **disposable local databases** with `identity-service`, `student-service`, `classroom-service` and the Vite dev server running on their default ports:

```sh
npx playwright install chromium
npm run test:e2e
```

Alternatively, set `CHROMIUM_PATH` to an installed Chromium executable.

## Author

Télico Oliveira
