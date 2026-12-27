# Orbit · English role portals

## Delivery after Sprint 23

The Sprints 15–23 sequence is already integrated at 115caf3. This change extends role navigation after that sequence. It preserves the manager dashboard, native Boletim+ app, REST contracts, class switcher and nine teacher modules, including Reports.

| Role | Starting frame | Action and acceptance check |
| --- | --- | --- |
| Teacher | [My Classes](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-3) | Select Attendance or Grades. Check the assignment in the URL and active tab. Switch classes with unsaved edits and verify the prompt. |
| Student | [My Grades](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-184) | Open a subject and period. Check the published scores, weights, feedback when present and return link. A student query parameter cannot change the signed-in profile. |
| Guardian | [My Students](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-286) | Choose a linked student. Return to the list and select another while the first report is loading. Only the second report should appear. |

The ten editable frames and 30 prototype interactions use illustrative data. Follow the first class or subject and either linked student. In React, all returned rows work. Guardian rows show registration because the relationship response does not expose a class. The existing workspace retains its real switcher, keyboard grid, save and publication controls. Figma illustrates task entry and does not simulate persistence.

## Interaction references

- [Satchel One](https://help.satchelone.com/en/articles/11524385-attendance-class-register) connects attendance to a class. Each assignment has a direct link to the register.
- [Schoology](https://uc.powerschool-docs.com/en/schoology/latest/courses-grades-students) exposes graded items inside courses. Select a subject to see the individual activities.
- [Seesaw](https://help.seesaw.me/hc/en-gb/articles/206514685-How-can-a-family-member-add-another-student) supports multiple children on one account. Keep the student's name visible on the report and provide a route back to the list.

Space Grotesk sets headings and DM Sans sets reading text. Both are self-hosted. Cobalt #214CDB marks the selected task. Mint #65E4BF and amber #FFBE50 distinguish illustration elements on a light #F6F8FC canvas. The geometric motif is decorative. Labels and numeric scores remain readable without it.

## Data boundaries

The teacher list uses GET /teachers/me/assignments. Students resolve GET /students/me. Guardians use GET /guardians/me/students and only active links. Readers use GET /report-cards/student/{id}?publishedOnly=true. Server authorization remains mandatory. Remounting by student ID clears the previous report and aborts outstanding requests. Only matching published grades are displayed. Show zero separately from Pending. Render a meter only for a common known maximum. Subject and period IDs provide a fallback if catalog calls fail.

## Verification

From frontend, run `npm ci && npm run lint && npm test && npm run build`. With isolated test services on ports 8081–8085, demo sign-in enabled, Vite on localhost:5173 using direct service URLs and Playwright Chromium installed, run:

```sh
EDUTRACK_DISPOSABLE=yes ORBIT_CAPTURE=../screenshot/orbit node --test --test-concurrency=1 tests/portal.e2e.js tests/sprint*.e2e.js
```

Remove ORBIT_CAPTURE to leave captures untouched. The Orbit scenario uses real test sign-in and mocked academic responses. The local run used precompiled Java test services with in-memory H2 and synthetic fixtures. Sprint 23 report requests were mocked. This verifies browser behavior, not a live PostgreSQL or production rollout.

## School management and Boletim+

The next four editable [Orbit frames](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=23-2) cover sign-in, the manager dashboard, Boletim+ login and My Classes. The sign-in hotspots illustrate a sample role. Only the applications perform authentication.

- **School access.** Sign in with the school account. In local development, the demo roles fill the form without submitting it. Email validation, password visibility and return navigation remain available.
- **Manager.** Dashboard opens three live directories and five shortcuts. Menu exposes all eleven destinations at widths up to 1100 px. The mobile manager notice directs administrative work to the web.
- **Boletim+.** Space Grotesk and DM Sans load from packaged assets. The app uses cobalt, mint and amber, English UI and dot-decimal display. Both comma and period remain valid grade input. School records and server messages retain their source language.

After pulling, run `npm ci` inside both frontend and mobile before restarting the clients. With synthetic test services and Vite running, use `EDUTRACK_DISPOSABLE=yes node --test tests/school.e2e.js` from frontend. To regenerate mobile captures:

1. From mobile run `npm run export:web` then `python3 -m http.server 8088 --bind 127.0.0.1 --directory dist`.
2. In a second terminal, from frontend with Playwright Chromium installed, run `EDUTRACK_DISPOSABLE=yes ORBIT_CAPTURE=../screenshot/boletim-plus-app node --test tests/boletim-orbit.e2e.js`.

Local validation passed 31 React tests, 11 mobile tests, 14 web browser scenarios and one Expo Web journey covering the three mobile roles. The Chromium runs used isolated H2 services and synthetic fixtures. Physical Android and iOS verification remains open. The JavaScript mobile project has no TypeScript configuration.

## Backlog after this delivery

1. **Next review** — Observe one teacher entering grades, one student finding feedback and one guardian switching children. Record wrong turns, keyboard barriers and narrow-screen issues before expanding the theme.
2. **Subsequent iteration** — Review detailed staff forms for consistency and audit accessible names, zoom, screen-reader announcements and keyboard focus.
3. **Future localization** — Extract message keys, add locale-aware dates, numbers and plurals, choose fallback rules and test long translations. English is the only interface language in this delivery. No language picker or translation module is included.
