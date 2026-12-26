# Role-based acceptance journeys

Use isolated synthetic records. These are repeatable scenarios for the [target experience](platform-capabilities.md), not a report of completed testing. Mark a missing planned feature as pending. Record an observed failure against an existing feature separately.

## Fixture

Use a manager, two teachers with the same display name, two schools with an 8º A, Mathematics and Science, two periods, a student with an active enrollment, an unrelated student and a guardian linked to only one of them. Assign one teacher to two similar classes and reserve a third class for the other teacher. Use separate browser profiles for each role.

## 1. Manager prepares a class · #34, #33, #35, #36

1. Register the teacher and open Subjects and Academic Periods from manager navigation. Create a subject and a valid period. Repeat with a duplicate code and reversed dates.
2. In classroom details, enroll the student, select the correct namesake by a secondary label and assign the subject and period. Reload and verify the saved assignment.
3. Confirm that the teacher sees the assigned class without access to administrative mutations. Verify the other teacher cannot change its grades. Capture rejected responses without tokens.

## 2. Teacher finds the gradebook · #36, S15 and S16

For the baseline, sign in as a teacher and attempt grading from the home page unaided. Then try `/gradebook` directly. Record menu visibility, available students and activities, save result and persisted value separately. A hidden link, an empty list and a rejected request need different fixes.

For the target, open **Minhas turmas → 8º A → Matemática → Notas**. Verify school, year, shift, period and assessment. Change schools while a request is pending. No late result may replace the new class. Offer save, discard or stay before leaving unsaved work.

## 3. Teacher grades a class entirely on the web · S17

Enter zero for one learner and leave another blank. Move by keyboard. Interrupt a save, reconnect, resume and verify no duplicate entry. Review calculated results under the active policy. Confirm drafts remain hidden from learners and families. Publish intentionally and verify the released results after reload.

## 4. Teacher continues on a phone · S17

Open the same assessment on both clients. Save a correction on Boletim+. Attempt a change from the stale web view. Show the conflict and the current value, preserve the unsaved input and require reconciliation. Refresh both clients and compare the saved grade, status and authorized history. Repeat in reverse. A local pending edit must never be presented as synchronized.

## 5. Student and guardian check results · S17 regression

Verify that the learner sees only their own published result. The guardian can open the linked learner, cannot open an unrelated record and loses access after revocation. Switch accounts and check that cached names and grades disappear.

## 6. Daily work · S18–23

From a scheduled lesson, record attendance and a short lesson note on the phone. Review the term grid and journal on the web, reuse a plan, address missing entries, close the diary and compare the exported report with the saved records. Test the same context after a class switch.

## Evidence for every run

Record revision, role, device and viewport, starting route, synthetic context, expected and observed outcome, pass/fail/pending, sanitized screenshot or response status, linked defect and retest. Repeat navigation with keyboard and a narrow viewport. Never attach tokens or real school records.
