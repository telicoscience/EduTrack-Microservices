# Teacher experience guidelines and backlog

A teacher should be able to identify **which school, class, subject and period** will change, check the result of a save and recover an interrupted task. Use these checks when designing new teacher workflows. Each sprint below owns a specific implementation and links to its acceptance tests.

## Evidence and limits

The project reviewed a read-only HCI inspection dated 15 December 2026. It covered 20 screens in another school platform, eight teacher workflows and five cognitive walkthroughs. The report classified 39 of its 47 findings as serious or critical. Those observations describe the inspected system. EduTrack needs its own baseline.

The inspection covered one teacher profile. It stopped before final closure and could not inspect the full special-grade form or the blocked PDF. It did not establish teacher task times, satisfaction, screen reader compatibility or full WCAG conformance. Treat redesigns and proposed click counts as hypotheses. The original report and screenshots stay outside this public repository.

## Scope and sequence

Follow the [delivery order](platform-capabilities.md#delivery-order) and [cross-device journeys](user-journeys.md). Validate classroom setup (#36), complete #34, #33 and #35, then repeat #36. Prioritize S15–17. S14 remains AI exploration, deferred for a decision after S17. Keep the original identifiers for traceability.

S15 separates manager and teacher navigation. S16 makes assigned classes the teacher home. S17 verifies web-only grading and cross-device consistency. Retain the individual report for drill-down.

Use the existing enrollment and teaching assignment model, grading policy, identity service, notification delivery and analytics. The new issues cover how teachers operate those features and the missing calendar, attendance, lesson, planning, closure and reporting workflows.

| Sprint | Backlog scope | Design proposals | Walkthroughs and flows | Primary finding IDs |
| --- | --- | --- | --- | --- |
| [S15](https://github.com/telicoscience/EduTrack-Microservices/issues/12) | Accessible Web Navigation and Sign-In | R01, R02 | CW01 | P01, P02, P03, P04, P05, P06, P07, P09, P10, P41, P42, P43, P45, P46 |
| [S16](https://github.com/telicoscience/EduTrack-Microservices/issues/13) | Teacher Workspace and Class Switching | R02, R03, R05 | CW01, F05 | P08, P11, P12, P13, P14, P38, P44 |
| [S17](https://github.com/telicoscience/EduTrack-Microservices/issues/14) | Draft Recovery and Keyboard Grade Entry | R05 | CW03, F03, F06 | P19, P20, P21, P39 |
| [S18](https://github.com/telicoscience/EduTrack-Microservices/issues/15) | School Calendar and Batch Make-Up Classes | R08 | CW04, F07 | P32, P33, P36, P47 |
| [S19](https://github.com/telicoscience/EduTrack-Microservices/issues/16) | Daily Attendance and Term Grid | R04 | CW02, F01, F02 | P15, P16, P17, P18, P25, P26, P27 |
| [S20](https://github.com/telicoscience/EduTrack-Microservices/issues/17) | Lesson Journal and Assessment Scheduling | R06 | CW04, F04 | P22, P23, P24, P28, P29 |
| [S21](https://github.com/telicoscience/EduTrack-Microservices/issues/18) | Reusable Teaching Plans and BNCC Skills | R08 | CW04 extension | P34, P35 |
| [S22](https://github.com/telicoscience/EduTrack-Microservices/issues/19) | Class Diary Closure and Actionable Reminders | R07 | CW05 | P30, P31, P40 |
| [S23](https://github.com/telicoscience/EduTrack-Microservices/issues/20) | Accessible Attendance and Diary Reports | R08 | F08 | P37 |

The report uses P01–P47 for individual observations (pp. 7–12), CW01–CW05 for cognitive walkthroughs (pp. 13–14), F01–F08 for workflows (p. 15) and R01–R08 for redesign concepts (pp. 24–31). Each observation has one primary owner above. S21 extends the planning context of CW04. The eight flow measures below cover only the scenarios for which the report proposed counts.

### How to prioritize work within a sprint

| Priority | When to address it | Examples |
| --- | --- | --- |
| P0 | Before relying on the affected workflow | Keyboard blockers, wrong target class, lost work, inconsistent calculations, unreadable exports or inaccessible sign-in |
| P1 | In the first usable version of a recurring task | Direct class actions, labeled bulk controls, persistent headers, visible save state and actionable errors |
| P2 | After the underlying records and permissions exist | Cross-class reuse, calendar inheritance, curriculum search and reminders |
| P3 | Maintain across releases | Shared components, help, automated regression checks and teacher evaluations |

These priorities adapt the inspection matrix on p. 32 to EduTrack. They do not set delivery dates. Apply foundational accessibility and data-integrity checks as soon as the relevant UI is built.

## Design and review checklist

### Preserve the teaching context

- Display human-readable school, year, class, subject, shift and period before any write. Use the assignment identifier in the request. Verify permissions and the target again on the server.
- Open assigned classes directly. Keep the active task when switching classes. Clear stale results, warn about unsaved changes and provide a way to stay. Test two different subjects in the same class and two schools with different calendars.
- Present only useful actions for the active role. Keep personal identifiers and sensitive educational information out of shared views, screenshots, reminders and exports unless specifically authorized and necessary.

### Make changes explicit and recoverable

- Separate a draft, a saved entry, a published grade and a closed diary. Show pending, synchronized, failed and conflicting edits with text. Announce status changes without moving focus unnecessarily.
- Preserve drafts through interruptions within the authenticated user's scope. Test loss of connection, retry, concurrent edits, expiry and account changes. Never show a success state until the appropriate operation is acknowledged.
- Preview destinations, affected counts and exceptions for batch work. Keep destructive controls apart from save. Offer cancel, undo where permitted and an explicit explanation for irreversible actions.
- Calendar events do not imply attendance, assessed work or lesson content. Copying a plan does not record a taught lesson. Preserve zero, missing data and unavailable results separately.
- Use the school's configured grading and attendance rules. Explain rounding, decimal formats and whether the denominator counts days or teaching periods. Check displayed values against the server. Never hard-code a sample passing score or attendance threshold.

### Make the web client usable without a mouse

Use [WCAG 2.2 AA](https://www.w3.org/TR/WCAG22/) as the evaluation target. The following product checks cover risks highlighted on pp. 17–18. They form a partial test plan.

- Match the page language to the UI, including `pt-BR` for Brazilian Portuguese. Give each route a descriptive title, one primary heading, meaningful landmarks, a skip link and a logical focus order. Use accessible names for all controls and text alternatives for meaningful images.
- Exercise menus, dialogs, calendars, filters and grids with the keyboard. Keep focus visible, return it after dialogs, label cells by student and date or assessment, and provide a list alternative for wide grids.
- Use text alongside color. Target at least 4.5:1 for ordinary text, 36 × 36 CSS pixels for frequent actions and calendar cells, and 48 × 34 for grade inputs. These dimensions are project design targets.
- Check narrow layouts at 320 CSS pixels, 200% zoom and a 1015 × 954 notebook viewport. Keep every weekday reachable. Contain scrolling inside genuinely two-dimensional grids and keep the student and date headers visible.
- Connect errors to their fields, give useful correction steps and distinguish no results from service failure. Preserve input on failure. Avoid unexpected submissions, orphan pop-ups and ambiguous link labels.

## Workflow validation

The comparison below follows the source scenarios on p. 15. The first counts belong to the inspected platform. The second counts are design hypotheses. **EduTrack measurements are pending.** Record navigation actions separately from typing and row-level corrections. Report test setup, start and finish points, data volume and input method so that comparisons are reproducible.

| Flow | Scenario | Screens observed → proposed | Clicks observed → proposed | Required outcome |
| --- | --- | --- | --- | --- |
| F01 | Daily attendance | 5 → 2 | 5 → 2 | Teacher verifies the date and saves exceptions in the correct period. |
| F02 | Term attendance grid | 4 → 2 | 35 → 4 | A day can be marked in bulk and corrected by keyboard without changing another day. |
| F03 | Term grades and averages | 3 → 2 | 35 → 3 | A draft survives interruption and the displayed result matches the grading policy. |
| F04 | Lesson content | 4 → 2 | 6 → 3 | Only chosen dates and classes receive the reviewed content. |
| F05 | Switch classes | 3 → 1 | 4 → 2 | The module stays open and no data crosses teaching assignments. |
| F06 | Recovery review | 3 → 1 | 5 → 2 | Each flag has a reason and missing values remain distinguishable. |
| F07 | Instructional Saturdays | 5 → 2 | 25 → 4 | Each selected class receives one valid event with the correct teaching periods. |
| F08 | Attendance report | 2 → 2 | 2 → 3 | The teacher verifies the preview before export. The extra action is intentional. |

Preserve confirmation and review steps when they prevent mistakes. A lower click count alone cannot demonstrate success. Include the separate CW05 closure scenario even though the source has no comparable click count for it.

## Evidence at each sprint review

1. Demonstrate the affected task with fictional data and include the exact branch or commit. Show a normal path, a failure and recovery. Check for browser errors and missing resources.
2. Run automated tests plus a keyboard walkthrough. Record actual browser, screen reader, zoom and viewport checks. Mark anything untested explicitly. Include teachers and assistive technology users in usability sessions when available.
3. Record completion, wrong-context attempts, data loss, recovery, clicks, elapsed time and teacher feedback separately. Capture participant measures only when observed. Keep identifying records out of public issues.
4. Link defects and unresolved barriers to the sprint issue. Show the result, request feedback, commit the reviewed scope and wait for the project owner's direction before the next sprint.

## After Sprint 23

[Orbit](orbit.md) extends F05 with direct Grades and Attendance entry and retains F08 reports. Follow-up priorities are role walkthroughs, accessibility review and future localization.
