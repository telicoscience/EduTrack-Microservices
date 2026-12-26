# Academic setup · #33, #35 and #36

## Manager walkthrough

1. Register a teacher from **Teachers → Add Teacher**. An academic record alone grants no credentials.
2. Open **Subjects** to register a shared subject. Open **Academic Periods** to enter the name, code, year, optional school code, type and dates. The service assigns PLANNED by default.
3. From **Classrooms → View Details**, use **Manage subjects** or **Manage academic periods**. The classroom link carries its ID. The period form reloads the class and locks its school and year. The main navigation opens the full directory without that constraint. Use the return link to reload the classroom selectors.
4. Choose an enrollment period. For staffing, choose a subject, period and active teacher. Check the employee code for namesakes. The assignment stores the existing numeric ID. Inactive teachers cannot be selected. A failed directory request disables assignment and offers a retry.

The period selectors exclude closed periods, other years and school-specific periods outside the classroom school. Periods without a school code are shared. The directory displays closed records without reopening or editing controls. These UI rules do not change service authorization.

## Validation · 2026-12-26

[Scenario](../frontend/tests/classroom36.e2e.js) at 8363be6, application at 2f438dd. Chromium 158 ran on five Spring Boot services with synthetic H2 databases. Local execution used precompiled services. The Maven preparation step, PostgreSQL, physical devices and mobile app were outside this run. Lint, 14 API tests, production build and the integrated browser scenario passed. The browser test now waits for the dashboard after login because two sign-out buttons could briefly appear during navigation.

| Scenario | Expected and observed |
| --- | --- |
| Directory availability | Empty, delayed and interrupted teacher queries kept submission disabled. Retry loaded active teachers. A blank selection was invalid. |
| Namesakes | Two Synthetic Lee records, QA36-T and QA34-T, received different subjects. Both assignments persisted. GET /teachers/me/assignments returned only the signed-in teacher’s assignment. |
| Shared catalogs | Empty states rendered. Subject and period creation returned 201. Case-insensitive duplicate codes returned 409. Reversed dates returned 400. Returning from each page refreshed the corresponding selector. |
| Context | DEMO and 2026 carried through creation. The scoped directory displayed the closed record. Neither selector offered the closed, other-school or other-year record. |
| Regression | Four roles and signed-out access checked. Registration, enrollment, duplicate and capacity rejection, cancellation history, simulated outage, keyboard focus and grading reran. Score 8 persisted as DRAFT. |
| Layout | [Desktop](../screenshot/frontend-classroom-details.png) and [360 px](../screenshot/frontend-classroom-narrow.png) show name and employee code, with links replacing embedded setup. Labels and keyboard focus checked at both widths. |

## Refresh the gallery

Use an isolated checkout with empty local test ports. Follow the [prerequisites](qa-classroom-36.md#reproduction). From the repository root run

```bash
EDUTRACK_GALLERY=yes bash scripts/qa-classroom.sh
git diff --stat -- screenshot/
git status --short -- screenshot/
```

Use CHROMIUM_PATH if supplying your own browser. The opt-in flag writes the 13 frontend PNGs during the test. Only publish after a passing run and visual review. The service status screen shows the two intentionally absent services. Timestamps and synthetic IDs can vary. The [Figma document](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr) is an editable snapshot. Update its frames separately when layouts change. This command does not publish to Figma.
