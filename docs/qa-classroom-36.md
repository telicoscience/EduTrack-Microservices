# Classroom validation · issue #36

**2026-12-26 · Baseline passed** · [Updated scenario and results](academic-setup.md) · [Final retest status on #36](https://github.com/telicoscience/EduTrack-Microservices/issues/36)

Application revision [8e92d09](https://github.com/telicoscience/EduTrack-Microservices/commit/8e92d0922a822adffce342502983bdd8da0e5597) after #32 and #38. [Playwright scenario](../frontend/tests/classroom36.e2e.js) · [Isolated launcher](../scripts/qa-classroom.sh) · [Issue #36](https://github.com/telicoscience/EduTrack-Microservices/issues/36).

## Result

The teacher could reach Gradebook from the main menu and directly at `/gradebook`. A valid score of 8 persisted as DRAFT for the enrolled student. The history showed the change after reload. This fixture did not reproduce a teacher authorization failure. The workflow still starts from an individual student. Finding the right class and grading in bulk remain separate UX work in #12, #13 and #14.

Chromium 158.0.8127.0, Playwright, Node 24.24.0, Java 21, Vite and five live Spring Boot services (identity, student, classroom, activity, grade). Separate in-memory H2 2.3.232 databases in PostgreSQL compatibility mode, test profile, messaging disabled. Direct localhost REST calls. Only the delayed classroom GET and subsequent 503 were injected.

| Check | Expected | Observed |
| --- | --- | --- |
| Manager navigation | Classrooms → View Details opens management | Opened the synthetic 8th QA36 class with no assignments |
| Restricted access | Other roles cannot open management or create subjects | Teacher, student and guardian had no details link, saw Access Restricted by URL and received 403 on POST /subjects. Signed-out visitor saw a sign-in alert |
| Accessibility and layout | Visible keyboard focus, associated labels and no document overflow | Tab reached enrollment period, Enter expanded setup. Tab from teacher ID reached Assign teacher with an outline at both widths. All visible form controls checked had labels. Document widths were 1366 and 360 px |
| Subject and period | Reject reversed dates and recover without retyping | POST /subjects 201. POST /academic-periods 400 with alert, then 201 after changing the end date |
| Enrollment | Empty roster becomes full, with no duplicate or extra seat | POST /enrollments 201. First learner removed from options, button disabled at 1 / 1. Duplicate and second learner requests both returned 409 |
| Assignment | Persist teacher and subject across reload | POST /teaching-assignments 201. Teacher ID and Mathematics visible after reload |
| Cancellation | Release seat and retain history | PATCH /enrollments/{id}/status 200 CANCELLED. Empty after reload. History GET 200 contained the cancelled ID. Second learner then enrolled with 201 |
| Unavailable service | Show loading, then an actionable error state without a form | Held GET /classrooms/{id} displayed loading. Injected 503 displayed the supplied error and no management forms |
| Teacher save | A valid assigned activity accepts a draft | POST /activities 201, POST /grades 201, GET /grades/{id} 200. Correct student, score 8, DRAFT. UI history showed — → 8.00 after reload |

## Visual evidence

Full-page captures of synthetic records, taken after reload with enrollment, assignment and setup visible. The narrow layout wraps navigation and stacks fields. No clipped controls were observed in this fixture. Teacher ID and embedded creation forms remain visible by design in this baseline.

[Desktop · 1366 × 768](evidence/36/desktop.png) · [Narrow · 360 × 768](evidence/36/narrow.png)

## Reproduction

Use a clean, isolated checkout with no custom environment overrides. Requires Bash 4+, Java 21 JDK, Maven wrapper access, Node 22+ and curl. Leave ports 5173 and 8081–8085 free. Do not start the development stack or seed the database. The launcher creates demo identities, starts fresh databases and stops only its own processes.

```bash
(cd frontend && npm ci && npx playwright install chromium)
(cd frontend && npm run lint && npm test && npm run build)
bash scripts/qa-classroom.sh
```

Set `CHROMIUM_PATH` for a compatible installed browser. Set `QA36_SCREENSHOTS=yes` to regenerate the two files in frontend/qa36-{1366,360}.png. The test writes synthetic records. Its explicit disposable flag is set by the launcher and the test checks empty directories before inserting. Never target persistent data. Service logs stay in the temporary directory printed by the launcher.

## Execution notes and limits

- Local lint and production build passed. All 12 API unit tests passed, zero failed or skipped. The final single end-to-end scenario passed twice on fresh databases (one pass, zero failed or skipped per run).
- The initial harness needed demo identity bootstrapping. The first capacity expectation was corrected from 400 to the service's actual 409 conflict. Neither required a production change.
- In this workspace the Java sources were compiled with Eclipse ECJ 3.41.0 for Java 21 and Maven Central dependencies. The launcher was syntax checked and its runtime portion exercised with those prebuilt classes. The Maven wrapper preparation step above was not run locally. The separate repository CI does not run this browser scenario.
- No PostgreSQL, mobile hardware, gateway, RabbitMQ, cross-browser or screen-reader coverage is claimed. This is a targeted role check, not a comprehensive authorization audit.

## Original retest plan

After #34, #33 and #35, replace the teacher fixture and numeric selector with manager registration and namesake selection. Move subject and period steps to the dedicated pages. Preserve the authorization, capacity, cancellation, error and grade assertions. Record the new SHA, repeat both viewports, attach fresh evidence and link reproducible defects in #36 before closure.
