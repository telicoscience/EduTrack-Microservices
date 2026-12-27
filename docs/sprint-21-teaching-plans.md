# Sprint 21 — Reusable Teaching Plans and BNCC Skills

**Issue:** [#18](https://github.com/telicoscience/EduTrack-Microservices/issues/18)  
**Status:** Implemented & verified  
**Delivery order reference:** Order 6 (`docs/platform-capabilities.md`, `R08`, `CW04 extension`, `P34`, `P35`)

## Scope Delivered

1. **BNCC Skills Catalog & Reusable Teaching Plans in `classroom-service` (`:8082`)**:
   - `BnccSkill` entity + `BnccCatalogSeeder` (14 curated BNCC skills across Mathematics, Languages, Natural Sciences, and Human Sciences seeded idempotently on startup) + `GET /bncc-skills?query=&subjectCode=&gradeLevel=` (authenticated) + `POST /bncc-skills` (`MANAGER` only).
   - `TeachingPlan` entity (`teaching_plans`, referencing `Subject`, `bnccCodes`, `ownerTeacherId`, `sharedWithSchool`, soft-archive `active`) + `/teaching-plans` CRUD (`MANAGER` or `TEACHER` for own plans + school-shared read access; `403` on mutating another teacher's plan).
   - **Strictly-Draft Plan Application** (`POST /teaching-plans/{planId}/apply/preview` & `/apply`): validates destination assignment ownership, period range, holidays, and journal duplicates, and **always creates `DRAFT` lesson journal entries** (`createsDraftOnly: true`, `recordsTaughtLesson: false`) so reusing a template never silently records an untaught lesson.

2. **API Gateway (`api-gateway`, `:8080`)**:
   - Routed `/api/bncc-skills/**` and `/api/teaching-plans/**` to `classroom-service`, verified in `ApiGatewayIntegrationTest`.

3. **EduTrack Web (`TeacherWorkspacePage` — `Teaching Plans` tab)**:
   - [ClassTeachingPlansPanel.jsx](file:///home/telico/EduTrack-Microservices/frontend/src/components/ClassTeachingPlansPanel.jsx) + [TeachingPlanApi.js](file:///home/telico/EduTrack-Microservices/frontend/src/api/TeachingPlanApi.js): searchable BNCC skill picker, private/school-shared plan templates, and preview-before-apply draft wizard.

## Verification Evidence

- **`classroom-service` (`./mvnw test`)**: **70/70 passing** (including `TeachingPlanAndBnccIntegrationTest`).
- **`api-gateway` (`./mvnw test`)**: **4/4 passing** (13 verified routes including `/api/bncc-skills` & `/api/teaching-plans`).
- **EduTrack Web**: ESLint 0 errors, **29/29 unit tests**, clean Vite build, and real Chromium Playwright E2E ([sprint21-teaching-plans.e2e.js](file:///home/telico/EduTrack-Microservices/frontend/tests/sprint21-teaching-plans.e2e.js)) passing with 0 `pageerror` and 0 overflow across `320px`, `360px`, `1015×954`, and `1366×768`.
