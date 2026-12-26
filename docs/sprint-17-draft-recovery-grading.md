# Sprint 17 — Draft Recovery and Keyboard Grade Entry

**Issue:** [#14](https://github.com/telicoscience/EduTrack-Microservices/issues/14)  
**Status:** Implemented & verified  
**Delivery order reference:** Order 4 (`docs/platform-capabilities.md`)

## Scope Delivered

1. **Class-Wide Keyboard Grading Grid (`frontend/src/components/ClassGradeGrid.jsx`)**:
   - Integrated directly into the **Grades** tab of **Teacher Workspace** (`/workspace/:assignmentId`).
   - Supports keyboard-only grade entry across the entire active roster for the selected assessment: `Enter` and `ArrowDown` advance to the next student; `ArrowUp` moves to the previous student.
   - Preserves the strict semantic distinction between **blank / pending (`—` -> `null`)** and **explicit zero (`0` -> `0.00`)**, supporting both `.` and `,` decimal separators and enforcing `0 <= score <= maxScore`.
   - Displays live provisional class summary (`provisionalMean`, `gradedCount`, `missingCount`, `zeroCount`, `draftCount`, `publishedCount`) without conflating local unsaved drafts with server-confirmed grades.

2. **Scoped Local Draft Persistence & Recovery (`frontend/src/domain/gradeDraftStore.js`)**:
   - Persists unsaved typed scores in `localStorage` under strictly scoped keys: `edutrack_grade_draft:${userId}:${assignmentId}:${activityId}`.
   - Prevents cross-user, cross-class, or cross-assessment draft bleed.
   - Automatically recovers unsaved local drafts after browser reloads or transient outages, displaying an accessible `role="status"` recovery banner with a **Discard local drafts** action.
   - Purges all `edutrack_grade_draft:*` keys automatically on sign-out (`clearAuthSession()` in `frontend/src/api/client.js`) and purges assignment-scoped drafts when a teacher explicitly confirms **Discard edits and switch class**.

3. **Explicit Sync States, Retry Without Duplicates, and HTTP `409` Conflict Reconciliation**:
   - Every student row renders an explicit sync & publication status badge: `Not graded`, `Pending draft`, `Saving…`, `Failed — Retry`, `Version conflict`, `Synced · DRAFT`, or `Synced · PUBLISHED`.
   - Failed saves (`503`, network error, or validation error) preserve the teacher's typed value locally and expose an explicit **Retry** action without creating duplicate records.
   - HTTP `409 Conflict` (optimistic locking mismatch, e.g. simultaneous Web + Boletim+ Mobile edit) fetches the latest server state via `GET /grades/{id}`, preserves the teacher's local input, and renders an inline reconciliation region with **Keep server value** and **Save my value (vN)** (sending refreshed `expectedVersion`).
   - Confirmed grades update `TeacherWorkspacePage` state in-place (`UPSERT_GRADE`) so sibling rows' conflict/error states are never wiped by a full-grid unmount.

4. **Deliberate Publication Confirmation Flow**:
   - Saving drafts persists `DRAFT` grades without notifying students or guardians.
   - Clicking **Publish draft grades (N)** opens an accessible modal (`role="dialog"`, `aria-modal="true"`, `Escape` to cancel) previewing the exact count of saved `DRAFT` grades and pending blank entries before emitting `PUBLISHED` updates (`grade.published` notifications).

## Verification Evidence

- **ESLint**: `(cd frontend && npm run lint)` — **0 errors, 0 warnings** (React 19 `react-hooks/set-state-in-effect` clean via keyed `<ClassGradeGridBody />` remount).
- **Web Unit Tests**: `(cd frontend && npm test)` — **25/25 passing**, including 5 new tests in `frontend/tests/gradeDraft.test.js` covering scoped key isolation, cleanup on sign-out, `null` vs `0.00` parsing, provisional summary math, and in-place `UPSERT_GRADE`.
- **Production Build**: `(cd frontend && npm run build)` — clean Vite bundle.
- **Real Chromium Playwright E2E** (`frontend/tests/sprint15-navigation.e2e.js`, `sprint16-workspace.e2e.js`, `sprint17-grading.e2e.js`): **3/3 passing** (0 `pageerror`), verifying:
  - Keyboard `Enter` / `ArrowDown` entry of `9.5`, explicit `0`, and blank `—`;
  - Full page reload draft recovery banner;
  - Simultaneous simulated `503` outage + Retry and `409` Mobile-edit conflict reconciliation preserving teacher input (`v2 -> v3`);
  - Deliberate `Publish draft grades (2)` preview dialog -> `Confirm publish (2)` keeping blank student ungraded;
  - Sign-out purging `edutrack_grade_draft:*` from `localStorage`;
  - Zero horizontal overflow at `360×768`, `1015×954`, and `1366×768`.
