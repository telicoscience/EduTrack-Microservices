# EduTrack and Boletim+ product discovery

This document preserves the Sprint 5 discovery context. See the [accepted product vision](product-vision.md) and [current acceptance journeys](user-journeys.md) for delivery decisions.

## Original product hypothesis

A teacher records an assessment once. The student can see the published result, a guardian can follow the right dependent and a school manager can check whether the class has received its results. EduTrack Web supports school administration and bulk entry. Boletim+ is the planned mobile companion for quick updates and personal progress.

Sprint 5 provides the web student and classroom directories. A student's class group and guardian name are text fields. They do not establish enrollment, an account link or permission to see a record. All examples and walkthroughs use synthetic data.

## Personas and interaction journeys

These are design hypotheses for usability sessions. The [Boletim+ prototype](https://www.figma.com/design/MLTzBnX2hQAwLdYAk0jAas) covers the first three roles. The manager experience is a web proposal.

| Persona | Goal and context | Journey | What to observe |
| --- | --- | --- | --- |
| Teacher | Enter grades for two similar classes between lessons. | Choose an assigned class, subject and period. Enter results, review missing grades, save and check publication status. | Can the teacher spot a wrong class, distinguish a blank from zero and recover from a sync failure? |
| Student | Understand a result on a phone. | Open own subjects, select mathematics, compare periods and inspect the recovery result. | Can the student distinguish provisional and final results and identify a pending grade? |
| Guardian | Check two dependents who attend the same school. | Select a linked dependent, inspect the report, switch dependents and reopen a subject. | Does the guardian notice the active name, and does switching clear the previous report? |
| School manager | Find missing grade submissions before a deadline. | Filter authorized classes by period and subject, review publication counts and open a pending assignment. | Can the manager distinguish a missing submission from a low score without opening individual records? |

## Sprint 5 walkthrough

1. Open **Classrooms**, add a demo class, then change its capacity. Refresh to verify the value.
2. Open **Students**, register a fictional student and leave the average blank. Search for part of the name, open the details and edit the average to zero.
3. Compare the saved zero with the earlier empty value. Cancel a deletion and verify that the record remains. Confirm deletion only for the demo records.
4. Open **API Status** with one local service stopped. Check that the other remains available and retry after restart.

## Future evaluation

Use fictional records and include duplicate names, slow connections and an interrupted save. Ask each participant to complete a role-specific task without hints. Record completion, misdirected actions, recovery steps and the participant's interpretation of the final screen. Repeat with keyboard navigation and a narrow viewport. No user study results are claimed here.

Before using real records, enforce access on the server for the assigned teacher, the student, linked guardians and managers within their school. Keep grade edits auditable. The prototype simulates login and offline sync. The prototype is historical. See [identity and access](identity-and-access.md) for implemented authentication. Offline synchronization is not guaranteed.
