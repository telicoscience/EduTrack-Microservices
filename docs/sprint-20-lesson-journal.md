# Sprint 20 — Lesson Journal and Assessment Scheduling

**Issue:** [#17](https://github.com/telicoscience/EduTrack-Microservices/issues/17)  
**Status:** Implemented & verified  
**Delivery order reference:** Order 6 (`docs/platform-capabilities.md`, Flows `F04`, `CW04`, `R06`)

## Scope Delivered

1. **Lesson Journal Domain in `classroom-service` (`:8082`)**:
   - Models: `LessonJournalStatus` (`DRAFT`, `RECORDED`, `CANCELLED`) and `LessonJournalEntry` (`lesson_journal_entries`, unique active `active_scope_key` per `(assignmentId, lessonDate)` nulled on soft-cancel, optional `bnccCodes`, `methodology`, `homework`, and `copiedFromEntryId` provenance).
   - Server-side rules in `LessonJournalService`:
     - Enforces `MANAGER` or assigned active `TEACHER` ownership on every read, write, edit, cancel, and copy destination (`ClassroomAccessPolicy.assertCanAccessTeachingAssignment` -> `403` when attempting to read or copy into another teacher's class, or for students/guardians).
     - Rejects entries in `CLOSED` periods, dates outside `[period.startDate, period.endDate]`, active duplicates (`409`), and school-wide `HOLIDAY` / `RECESS` dates without an instructional override.
     - **Reviewed Multi-Class Copy (`F04`)**:
       - `POST /lesson-journals/{sourceId}/copy/preview`: read-only dry run validating each destination `(teachingAssignmentId, lessonDate)` for ownership, period range, holidays, and duplicates; defaults `targetStatus` to `DRAFT` so copying a lesson plan never silently marks an untaught class as taught.
       - `POST /lesson-journals/{sourceId}/copy`: `@Transactional` atomic copy into only the chosen eligible targets (zero partial writes when `skipConflicts=false` and conflicts exist; explicit skip report when `skipConflicts=true`).
     - Soft cancellation (`DELETE /lesson-journals/{id}`) preserves historical records and releases the date for re-recording.

2. **API Gateway Routing (`api-gateway`, `:8080`)**:
   - Routed `/api/lesson-journals` and `/api/lesson-journals/**` to `classroom-service` in `GatewayRoutesConfig` and `GatewayHealthController`, covered by `ApiGatewayIntegrationTest` (upgraded to `Map.ofEntries` for 11+ verified routes).

3. **EduTrack Web Lesson Journal & Assessment Scheduling (`TeacherWorkspacePage`)**:
   - **Lesson Journal Tab (`module=journal`, `ClassLessonJournalPanel.jsx`)**:
     - Create and edit `DRAFT` / `RECORDED` lesson entries with school calendar date awareness, BNCC codes field (ready for S21), one-click **Mark Recorded**, soft-cancel with `Show cancelled entries`, and the **Flow F04 Copy Wizard** (select destination assigned classes + target date -> **Preview copy destinations** -> review conflicts & optional skip -> **Confirm copy**).
   - **Assessment Scheduling Tab (`module=activities`, `ClassAssessmentScheduler.jsx` + `ActivitiesApi.js`)**:
     - Full `activity-service` lifecycle directly inside Teacher Workspace: schedule `DRAFT` or `PUBLISHED` assessments with `type`, `maxScore`, `weight`, `dueDate`, and instructions; live school calendar awareness on `dueDate` (highlighting `EXAM_WINDOW` and warning on `HOLIDAY`/`RECESS`); inline **Edit** (`PUT /activities/{id}`), **Publish** (`PATCH .../status`), **Close**, and soft **Cancel** (`DELETE /activities/{id}`) guarded by an accessible confirmation modal (`role="dialog"`, `Escape` to keep).

## Verification Evidence

- **`classroom-service` (`./mvnw test`)**: **69/69 passing** (+3 new tests: 2 in `LessonJournalServiceTest`, 1 comprehensive E2E integration test in `LessonJournalIntegrationTest`).
- **`api-gateway` (`./mvnw test`)**: **4/4 passing** (verifying `/api/lesson-journals/assignments/1` + 10 other routes).
- **Full 7-Service Backend & Mobile Regression**: all 7 backend services (**168 tests**) + Boletim+ Mobile (**11/11**).
- **EduTrack Web (`frontend`)**: ESLint 0 errors, **28/28 unit tests**, clean Vite production build, and real Chromium Playwright E2E (`sprint19-attendance.e2e.js` + `sprint20-journal-scheduling.e2e.js`) passing with 0 `pageerror` and zero horizontal overflow across `320×768`, `360×768`, `1015×954`, and `1366×768`.
