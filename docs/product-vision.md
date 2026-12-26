# One school record, two ways to work

**Decision accepted on 2026-12-26** · [Strategy issue](https://github.com/telicoscience/EduTrack-Microservices/issues/37) · [ADR 0001](adr/0001-web-mobile-strategy.md)

EduTrack Web is the full workspace for school managers and teachers. Boletim+ is the mobile companion for quick classroom tasks and published progress. A teacher can finish routine teaching work on the web without installing the app. A student or guardian can check a published result without navigating school administration.

## What prompted the change

During the classroom walkthrough after [PR 32](https://github.com/telicoscience/EduTrack-Microservices/pull/32), a teacher could find class grading on mobile but struggled to find it on the web. At revision `4cfac19`, [GradebookPage](../frontend/src/pages/GradebookPage.jsx) selects one student and one activity. [TeacherGradesScreen](../mobile/src/screens/TeacherGradesScreen.js) starts with an assignment and supports saving several results. The manager's classroom details screen is for enrollment and staffing. A teacher should never need manager rights to reach grading.

This observation raises two separate questions. Can a teacher find the task? Does the API accept a valid submission for that teacher? Test both before diagnosing a permission failure.

## Product rules

1. **Start with the job.** Managers open school operations. Teachers open **Minhas turmas**. Offer a role switch only when the account has multiple authorized roles. Keep service health in operations tooling.
2. **Keep context visible.** A teacher selects school, year, class, subject and period through an assigned class. Keep shift and the active assessment visible while editing. Preserve the useful individual report as a drill-down.
3. **Choose the device by task.** Put bulk entry, planning, review, reporting and closure on the web. Optimize mobile for short interruptions, attendance, quick scoring, class notes and checking results. Retain existing mobile batch grading.
4. **Save once.** A confirmed save must be readable from the other client after refresh within the same permissions. Drafts stay private. Publishing requires a deliberate action. A failed save must remain visible.
5. **Keep responsibilities separate.** Managers supervise missing submissions. Teachers own routine edits. Exceptional corrections require a separately approved policy and audit trail. This decision grants no new permissions.

## How to evaluate the decision

Ask a teacher to find a class, enter two results, correct one on a second device and verify publication. Observe where help was needed, any wrong-context attempts, lost changes and whether the teacher can explain who sees the result. Repeat on a narrow screen and with a keyboard. Report observations and failures separately from planned work.

[Capabilities and delivery order](platform-capabilities.md) · [Walkthroughs](user-journeys.md) · [Teacher UX evidence](teacher-ux-roadmap.md)
