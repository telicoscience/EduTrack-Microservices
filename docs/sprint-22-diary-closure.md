# Sprint 22 — Class Diary Closure and Actionable Reminders

**Issue:** [#19](https://github.com/telicoscience/EduTrack-Microservices/issues/19)  
**Status:** Implemented & verified  
**Delivery order reference:** Order 6 (`docs/platform-capabilities.md`, `CW05`, `R07`, `P30`, `P31`, `P40`)

## Scope Delivered

1. **Class Diary Closure & Actionable Reminders in `classroom-service` (`:8082`)**:
   - `DiaryClosureStatus` (`OPEN`, `SUBMITTED`, `CLOSED`) and `ClassDiaryClosure` entity (`class_diary_closures`) storing full audit history (`submittedAt`/`submittedByEmail`, `closedAt`/`closedByEmail`, `closureNotes`, `reopenedAt`/`reopenedByEmail`/`reopenReason`).
   - Live readiness evaluation (`GET /diary-closures/assignments/{assignmentId}`) & cross-class reminder aggregation (`GET /diary-closures/reminders/me`):
     - Detects **BLOCKER**s (missing attendance, unconfirmed `DRAFT` lesson journals, zero `RECORDED` taught lessons) and **WARNING**s (attendance dates missing lesson journal content, students below `minimumAttendancePercentage`).
     - Every reminder includes `targetModule` and `actionLabel` so the UI navigates directly to the exact tab needing resolution.
   - Explicit workflow transitions:
     - `POST /diary-closures/assignments/{assignmentId}/submit` (`MANAGER` or assigned `TEACHER`; rejected with `400` if any blocker remains).
     - `POST /diary-closures/assignments/{assignmentId}/close` (`MANAGER` only; `403` for `TEACHER`).
     - `POST /diary-closures/assignments/{assignmentId}/reopen` (`MANAGER` only; requires mandatory audit reason).
   - **Server-Side Write Lock**: `AttendanceService` and `LessonJournalService` reject writes when a diary is `CLOSED` (or `SUBMITTED` for teachers).

2. **API Gateway (`api-gateway`, `:8080`)**:
   - Routed `/api/diary-closures/**` to `classroom-service`, verified in `ApiGatewayIntegrationTest`.

3. **EduTrack Web (`TeacherWorkspacePage` — `Diary Closure` tab)**:
   - [ClassDiaryClosurePanel.jsx](file:///home/telico/EduTrack-Microservices/frontend/src/components/ClassDiaryClosurePanel.jsx) + [DiaryClosureApi.js](file:///home/telico/EduTrack-Microservices/frontend/src/api/DiaryClosureApi.js): live readiness KPIs, actionable reminder cards with direct tab navigation (including unpublished `DRAFT` grades cross-check), and accessible confirmation dialogs explaining lock consequences (`CW05`).

## Verification Evidence

- **`classroom-service` (`./mvnw test`)**: **71/71 passing** (including `DiaryClosureIntegrationTest`).
- **`api-gateway` (`./mvnw test`)**: **4/4 passing** (14 verified routes including `/api/diary-closures/reminders/me`).
- **EduTrack Web**: ESLint 0 errors, **30/30 unit tests**, clean Vite build, and real Chromium Playwright E2E ([sprint22-diary-closure.e2e.js](file:///home/telico/EduTrack-Microservices/frontend/tests/sprint22-diary-closure.e2e.js)) passing with 0 `pageerror` and 0 overflow across `320px`, `360px`, `1015×954`, and `1366×768`.
