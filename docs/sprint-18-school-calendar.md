# Sprint 18 — School Calendar and Batch Make-Up Classes

**Issue:** [#15](https://github.com/telicoscience/EduTrack-Microservices/issues/15)  
**Status:** Implemented & verified  
**Delivery order reference:** Order 6 (`docs/platform-capabilities.md`, Flow `F07` — Instructional Saturdays)

## Scope Delivered

1. **School Calendar Domain in `classroom-service` (`:8082`)**:
   - `SchoolCalendarEventType` enum: `INSTRUCTIONAL_DAY`, `MAKE_UP_SATURDAY`, `HOLIDAY`, `RECESS`, `PEDAGOGICAL_MEETING`, `EXAM_WINDOW`.
   - `SchoolCalendarEvent` JPA entity (`school_calendar_events` in `classroom_db`), referencing `AcademicPeriod` and optionally `Classroom` (`classroom == null` represents a school-wide or global event), with normalized `schoolCode`, `teachingPeriods` (`0–12`), soft cancellation (`active = false`, `activeScopeKey = null`), and database-enforced active uniqueness (`active_scope_key`).
   - Strict domain validation in `SchoolCalendarService`:
     - Rejects changes to `CLOSED` academic periods (`400`).
     - Enforces `eventDate` inside `[period.startDate, period.endDate]` (`400`).
     - Enforces `MAKE_UP_SATURDAY` on `Saturday` with `teachingPeriods >= 1` (weekday make-ups use `INSTRUCTIONAL_DAY`), and `HOLIDAY`/`RECESS` with `teachingPeriods == 0`.
     - Validates classroom `schoolYear` and `schoolCode` compatibility with the selected `AcademicPeriod`.
     - Explicitly marks every response with `countsAsAttendance: false` and `countsAsLessonJournal: false` — calendar events organize instructional dates without implying attendance or taught lessons.
   - **School Inheritance on Read (`GET /calendar-events`)**: filtering by `classroomId` returns both class-specific events and inherited school-wide events matching that classroom's `schoolCode` (or global events), supporting multi-school teachers with distinct calendars.
   - **Batch Make-Up / Instructional Saturday Flow (`F07`)**:
     - `POST /calendar-events/batch-makeup/preview`: read-only dry run returning `eligibleTargets`, `conflicts` (duplicates, missing classrooms, school/year mismatch, or active school-wide `HOLIDAY`/`RECESS` on that date), and `canApply`.
     - `POST /calendar-events/batch-makeup`: `@Transactional` atomic creation — zero partial writes when `skipConflicts=false` and conflicts exist (`409 Conflict` / `400`), or atomic creation of eligible targets when `skipConflicts=true`.
   - **RBAC (`SecurityConfig`)**: `GET /calendar-events/**` authenticated for all signed-in roles; `POST` and `DELETE` restricted strictly to `MANAGER` (`403` for `TEACHER`, `STUDENT`, `GUARDIAN`).

2. **API Gateway Routing (`api-gateway`, `:8080`)**:
   - Routed `/api/calendar-events` and `/api/calendar-events/**` to `classroom-service` in `GatewayRoutesConfig` and `GatewayHealthController`, covered by `ApiGatewayIntegrationTest`.

3. **EduTrack Web School Calendar UI (`frontend/src/pages/CalendarPage.jsx`, `/calendar`)**:
   - Linked in `roleNavigation.js` (`Calendar` item for `MANAGER` and read-only for `TEACHER`), with descriptive route title `School Calendar & Make-Up Classes — EduTrack`.
   - Manager-only two-mode scheduler:
     - **Batch Make-Up Classes (Instructional Saturday)**: select period, date, type, teaching periods, and target classrooms -> **Preview affected classes** -> review eligible destinations & conflicts (optional `Skip conflicting classrooms`) -> **Confirm & Create**.
     - **Single School / Class Event**: create school-wide holidays, recesses, pedagogical meetings, exam windows, or single-class overrides.
     - Soft **Cancel** action with `Show cancelled events` history filter.
   - Read-only mode for non-manager roles (no mutation controls rendered; enforced server-side).

## Verification Evidence

- **`classroom-service` (`./mvnw test`)**: **63/63 passing** (+6 new tests: 4 in `SchoolCalendarServiceTest`, 2 in `SchoolCalendarIntegrationTest` covering batch preview, holiday conflict detection, atomic batch creation, `409` duplicate block, multi-school inheritance, soft cancellation, and RBAC `401`/`403`).
- **`api-gateway` (`./mvnw test`)**: **4/4 passing** (verifying `/api/calendar-events` stripping + Bearer JWT forwarding).
- **Web (`frontend`)**: ESLint 0 errors, **26/26 unit tests** (including `CalendarApi` filter/preview/apply/cancel coverage), clean Vite production build.
- **Real Chromium Playwright E2E**: **4/4 passing** (`sprint15-navigation.e2e.js`, `sprint16-workspace.e2e.js`, `sprint17-grading.e2e.js`, `sprint18-calendar.e2e.js`, 0 `pageerror`), including responsive zero-overflow verification at `320×768`, `360×768`, `1015×954`, and `1366×768`.
