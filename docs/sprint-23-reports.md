# Sprint 23 — Accessible Attendance and Diary Reports

**Issue:** [#20](https://github.com/telicoscience/EduTrack-Microservices/issues/20)  
**Status:** Implemented & verified  
**Delivery order reference:** Order 6 (`docs/platform-capabilities.md`, `R08`, Flow `F08`, `P37`)

## Scope Delivered

1. **Accessible Reports & Export in `classroom-service` (`:8082`)**:
   - `GET /reports/assignments/{assignmentId}/diary` (`?includeDraftJournals=false`): `MANAGER` or assigned `TEACHER` (`403` otherwise). Aggregates attendance grid totals, recorded lesson journals, calendar events, and diary closure status with explicit `privacyNotice` (LGPD minimized — excludes CPF, phone numbers, home addresses, and guardian PII).
   - `GET /reports/assignments/{assignmentId}/diary/export?format=csv|html`:
     - **UTF-8 CSV (with BOM)**: neutralizes spreadsheet formula injection (`=`, `+`, `-`, `@` prefixed with `'`) and sets `Content-Disposition: attachment`.
     - **Semantic Accessible HTML**: valid HTML5 (`lang="en"`), `<main>`, `<caption>`, `<th scope="col">`, high-contrast print styles, and full HTML escaping to prevent XSS.

2. **API Gateway (`api-gateway`, `:8080`)**:
   - Routed `/api/reports/**` to `classroom-service`, verified in `ApiGatewayIntegrationTest` (15 verified routes).

3. **EduTrack Web (`TeacherWorkspacePage` — `Reports` tab)**:
   - [ClassReportsPanel.jsx](file:///home/telico/EduTrack-Microservices/frontend/src/components/ClassReportsPanel.jsx) + [ReportsApi.js](file:///home/telico/EduTrack-Microservices/frontend/src/api/ReportsApi.js): renders the full accessible report preview with `@media print` styling, requiring explicit preview verification (**Flow F08**) before activating **Export CSV (UTF-8)**, **Export Accessible HTML**, or **Print / Save PDF**.

## Verification Evidence

- **Full 7-Service Backend Regression (`./mvnw test`, H2 PostgreSQL mode)**: **171/171 passing** (`identity`: 6, `student`: 27, `classroom`: **72**, `activity`: 21, `grade`: 30, `notification`: 11, `api-gateway`: 4).
- **EduTrack Web**: ESLint 0 errors, **31/31 unit tests**, clean Vite production build, and **5/5 real Chromium Playwright E2E suites (Sprints 19–23)** passing with 0 `pageerror` and 0 overflow across `320px`, `360px`, `1015×954`, and `1366×768`.
- **Boletim+ Mobile**: **11/11 tests passing**.
