# Teacher registration · issue #34

## Manager workflow

1. Sign in as a manager and open **Teachers → Add Teacher**.
2. Enter full name (150 characters maximum), employee code (32), email (160) and optional specialization (120). The first three fields are required.
3. Select **Save Teacher**. The directory confirms registration and shows the teacher ID. Refresh to verify persistence. If a code or email is already used, correct that field and retry. Cancel returns to the directory.
4. In **Classrooms → View Details**, select the subject, period and active teacher by name. Use the employee code to distinguish namesakes. [Current screens and checks](academic-setup.md)

Historical #34 evidence · [Form at 360 px](evidence/34/form.png) · [Directory at 1366 px](evidence/34/directory.png)

## Boundaries

The manager pages use `/teachers` and `/teachers/new`. The authenticated classroom client calls GET and POST /teachers. The server normalizes employee codes to uppercase and emails to lowercase. The record defaults to active. The form supplies neither an identity link nor credentials and does not provision an account. Existing identity links and service permissions are unchanged. The web directory is manager-only. The existing API also permits teacher reads.

## Validation · 2026-12-26

Tested application d5d6188 with the [extended Playwright scenario](../frontend/tests/classroom36.e2e.js) and synthetic records. See [isolated setup](qa-classroom-36.md#reproduction). Run `bash scripts/qa-classroom.sh` on a clean checkout. With QA36_SCREENSHOTS=yes the scenario also writes qa34-form.png and qa34-directory.png under frontend.

| Scenario | Observed |
| --- | --- |
| Invalid name, employee code and email | Browser blocked whitespace-only name/code and malformed email |
| Create and refresh | 201, active record with null identityUserId. Normalized code and email persisted |
| Duplicate employee code, then duplicate email | Both 409, field-specific messages, name and specialization preserved |
| Assignment | New ID accepted by POST /teaching-assignments (201), visible after reload |
| Access | Signed-out visitor prompted to sign in. Teacher, student and guardian saw no navigation link, were blocked on both direct routes and received 403 on POST /teachers |
| Identity | No credentials submitted. Login attempt with the synthetic address returned 401 |

Lint and production build passed. All 13 frontend API tests and the extended end-to-end scenario passed. Chromium 158 ran against five live Spring services on disposable H2 databases. Local execution used precompiled Java classes, skipping Maven preparation. PostgreSQL and physical mobile devices were outside this run. This is an interim check for #36. Repeat after #33 and #35.
