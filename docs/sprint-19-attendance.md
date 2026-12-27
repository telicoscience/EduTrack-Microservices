# Sprint 19 — Daily Attendance and Term Grid

**Issue:** [#16](https://github.com/telicoscience/EduTrack-Microservices/issues/16)  
**Status:** Implemented & verified  
**Delivery order reference:** Order 6 (`docs/platform-capabilities.md`, Flows `F01`, `F02`, `CW02`, `R04`)

## Scope Delivered

1. **Attendance Domain in `classroom-service` (`:8082`)**:
   - Models: `AttendanceStatus` (`PRESENT`, `ABSENT`, `EXCUSED`, `LATE`), `AttendanceSession` (`attendance_sessions`, unique `session_scope_key` per `(assignmentId, attendanceDate)` with actor attribution `recordedByUserId`/`recordedByEmail`/`recordedByRole`), and `AttendanceRecord` (`attendance_records`, unique per `(session_id, student_id)` with optional `justification`).
   - Configurable minimum attendance threshold (`edutrack.attendance.minimum-percentage`, default `75.00%`) returned directly by the server along with `denominatorUnit: "TEACHING_PERIODS"` and explicit `formulaDescription` — never hard-coded in the UI.
   - Server-side domain rules in `AttendanceService`:
     - Restricts reads and writes to `MANAGER` or the assigned active `TEACHER` via `ClassroomAccessPolicy.assertCanAccessTeachingAssignment` (`403` for unassigned teachers, students, or guardians).
     - Blocks mutations in `CLOSED` academic periods and dates outside `[period.startDate, period.endDate]`.
     - Blocks recording attendance on school-wide `HOLIDAY` / `RECESS` dates unless overridden by an active `MAKE_UP_SATURDAY` or `INSTRUCTIONAL_DAY` calendar event.
     - Validates every `studentId` is actively enrolled in `(classroomId, academicPeriodId)` and rejects duplicate student entries.
     - `PUT /attendance/assignments/{assignmentId}/daily` and `POST /attendance/assignments/{assignmentId}/daily/bulk` upsert only the targeted date without modifying any other date's attendance (`F01` + `F02`).
     - `GET /attendance/assignments/{assignmentId}/grid` computes per-student totals, attendance percentage (`null` when 0 recorded periods, distinct from `0.00%`), `belowThreshold`, and human-readable `thresholdReason`.
     - `GET /attendance/students/{studentId}/summary` provides read-only attendance summaries per subject with server-side Student/Guardian ownership & active-link enforcement (`403` for unauthorized students or revoked guardians).

2. **API Gateway Routing (`api-gateway`, `:8080`)**:
   - Routed `/api/attendance` and `/api/attendance/**` to `classroom-service` in `GatewayRoutesConfig` and `GatewayHealthController`, verified in `ApiGatewayIntegrationTest`.

3. **EduTrack Web Attendance Module (`frontend/src/components/ClassAttendancePanel.jsx`)**:
   - Added **Attendance** tab (`module=attendance`) to **Teacher Workspace** (`/workspace/:assignmentId`), mounted per `assignment.id` (`key={activeAssignment.id}`) to guarantee synchronous stale-data clearing on class switch.
   - **Daily Roll Call (`F01`)**: shows school calendar badges for the chosen date (auto-filling teaching periods on `MAKE_UP_SATURDAY`), quick bulk actions (`Set all Present`, `Set all Absent`, `Quick Save: All Present`), keyboard shortcuts (`P`/`A`/`E`/`L` and `↑`/`↓`), per-student justification notes, and dirty-state protection before class switch.
   - **Term Attendance Grid (`F02`)**: contained horizontally scrollable matrix (`.attendance-grid-wrap`) with sticky student header, single-day `All P` bulk button, single-cell edits that leave all other dates untouched, and accessible color + text below-threshold alerts.

## Verification Evidence

- **`classroom-service` (`./mvnw test`)**: **66/66 passing** (+3 new tests: 2 in `AttendanceServiceTest`, 1 comprehensive multi-role E2E integration test in `AttendanceIntegrationTest`).
- **`api-gateway` (`./mvnw test`)**: **4/4 passing** (verifying `/api/attendance/assignments/1/grid` forwarding + JWT passthrough).
- **EduTrack Web (`frontend`)**: ESLint 0 errors, **27/27 unit tests**, clean Vite build, and real Chromium Playwright E2E ([sprint19-attendance.e2e.js](file:///home/telico/EduTrack-Microservices/frontend/tests/sprint19-attendance.e2e.js)) passing with 0 `pageerror` and zero page horizontal overflow at `320×768`, `360×768`, `1015×954`, and `1366×768`.
