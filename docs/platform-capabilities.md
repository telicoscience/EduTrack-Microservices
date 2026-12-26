# Platform capabilities and delivery order

[Product vision](product-vision.md) · [Validation journeys](user-journeys.md) · [ADR 0001](adr/0001-web-mobile-strategy.md)

## Target experience

The table describes design intent. It grants no API permissions. A dash means there is no planned entry point for this role. Every action is subject to server checks.

| Task | Web · manager | Web · teacher | Boletim+ · teacher | Boletim+ · student | Boletim+ · guardian |
| --- | --- | --- | --- | --- | --- |
| People, classes, periods, assignments and enrollment | Manage within school | Assigned roster only | Assigned roster only | — | — |
| Plan lessons and activities | Review schedule | Create, schedule and reuse | Consult and update quickly | View assigned work | Follow linked learner |
| Attendance and lesson journal | Monitor gaps | Daily entry, grid and corrections | Quick roll call and lesson note | Own released summary | Linked released summary |
| Grades | Monitor completion | Class grid, individual review, drafts and publication | Quick and batch entry, review and publish | Own published grades | Published grades per active link |
| Progress and reports | School indicators and reports | Assigned classes, individual detail and export | Class snapshot | Own progress | One dependent at a time |
| Close a term | Supervise and review exceptions | Resolve pending work and submit | Review reminders | — | — |
| Notifications | School operations | Teaching tasks | Classroom reminders | Personal updates | Linked updates |

## Baseline at 4cfac19

Web already has manager directories, classroom details, individual grade entry and report cards. Mobile has teacher class selection, grading and performance, plus student and guardian views. The teacher web home, keyboard class grid, cross-device recovery checks, attendance and journal workflows below remain delivery work. Existing technical details are in [mobile](boletim-plus-mobile.md), [identity](identity-and-access.md) and [academic domain](academic-domain.md).

## Delivery order

Sprint numbers are stable identifiers. Read the rows in order. The GitHub issues hold live task status.

| Order | Work | Evidence needed to advance |
| --- | --- | --- |
| 1 · Stabilize | [#36 baseline](https://github.com/telicoscience/EduTrack-Microservices/issues/36) → [#34 teacher registration](https://github.com/telicoscience/EduTrack-Microservices/issues/34) → [#33 teacher selection](https://github.com/telicoscience/EduTrack-Microservices/issues/33) → [#35 subjects and periods](https://github.com/telicoscience/EduTrack-Microservices/issues/35) → repeat #36 | Record the current experience first. Verify manager setup, teacher boundaries and the changed flows again. Resolve blocking defects. |
| 2 · S15 | [#12 Role navigation and sign-in](https://github.com/telicoscience/EduTrack-Microservices/issues/12) | Each role reaches its tasks by keyboard. Teachers can locate grading without admin access. |
| 3 · S16 | [#13 Teacher workspace](https://github.com/telicoscience/EduTrack-Microservices/issues/13) | Switch between similar assigned classes without stale rows or lost edits. |
| 4 · S17 | [#14 Class grading](https://github.com/telicoscience/EduTrack-Microservices/issues/14) | Demonstrate a full web-only class entry, interrupted save recovery, web/mobile conflict handling and publication boundaries. |
| 5 · Review S14 | [#11 AI exploration](https://github.com/telicoscience/EduTrack-Microservices/issues/11) | After S17, record a proceed/defer decision with evidence of a remaining educational need, privacy limits, human oversight and evaluation criteria. Exploration does not authorize implementation. |
| 6 · S18–23 | [Existing sprint issues and acceptance checks](teacher-ux-roadmap.md#scope-and-sequence) | Calendar → attendance → journal and assessments → plans → closure → reports. Continue with S18 if AI remains deferred. |

A blocker includes unauthorized access, an edit against the wrong class, a lost confirmed save or an unpublished grade becoming visible. Record the affected build and a reproduction before closing the corresponding issue.
