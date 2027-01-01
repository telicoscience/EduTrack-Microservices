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

---

## Consolidated EduTrack Orbit Design System Specification (Sprint 30 / #101)

All brand and semantic tokens are synchronized 1-to-1 between **EduTrack Web** (`frontend/src/Orbit.css`) and **Boletim+ Mobile** (`mobile/src/theme/tokens.js` + `mobile/src/components/UiPrimitives.js`), verified automatically by `mobile/tests/accessibility.test.mjs`.

### 1. Color Tokens & Verified WCAG 2.2 AA Contrast (≥ 4.5:1)

| Token Role | Web CSS Variable | Mobile Token | Hex Value | Contrast Pair Check |
| --- | --- | --- | --- | --- |
| Primary Cobalt | `--orbit-cobalt` | `COLORS.primary` / `headerBg` | `#214CDB` | `#FFFFFF` on `#214CDB` ≥ 6.6:1 |
| Cobalt Dark (Hover/Ink) | `--orbit-cobalt-dark` | `COLORS.primaryDark` / `primarySoftText` | `#1536A4` | `#1536A4` on `#EDF2FF` ≥ 8.8:1 |
| Cobalt Soft Surface | `--orbit-cobalt-soft` | `COLORS.primarySoftBg` | `#EDF2FF` | Used with `#1536A4` ink |
| Decorative Mint Accent | `--orbit-mint` | `COLORS.mint` | `#65E4BF` | Decorative motif only; never used for body text |
| Decorative Amber Accent | `--orbit-amber` | `COLORS.amber` | `#FFBE50` | Decorative motif only; never used for body text |
| Canvas Background | `--orbit-canvas` | `COLORS.canvasBg` | `#F6F8FC` | `#14234A` on `#F6F8FC` ≥ 14.3:1 |
| Elevated Surface | `--orbit-surface` | `COLORS.cardBg` | `#FFFFFF` | `#14234A` on `#FFFFFF` ≥ 15.2:1 |
| Structural Divider | `--orbit-line` | `COLORS.cardBorder` / `divider` | `#E3E8F2` | Subtle structural rule |
| Primary Ink | `--orbit-ink` | `COLORS.textPrimary` | `#14234A` | Body & heading text |
| Muted Ink | `--orbit-muted` | `COLORS.textMuted` | `#536488` | `#536488` on `#FFFFFF` ≥ 5.9:1 |
| Input Border | `--orbit-input-border` | `COLORS.inputBorder` | `#9FB1C2` | Form controls (3:1+ UI component contrast) |
| Focus Ring | `--orbit-focus-ring` | Native focus/pressed state | `#1646AD` | 3px solid outline + 3px offset (`:focus-visible`) |
| Success Surface / Ink | `--orbit-success-bg` / `-text` | `COLORS.successBg` / `successText` | `#DCFCE7` / `#065F46` | ≥ 7.3:1 |
| Warning Surface / Ink | `--orbit-warning-bg` / `-text` | `COLORS.warningBg` / `warningText` | `#FEF0C7` / `#713F12` | ≥ 7.5:1 |
| Danger Surface / Ink | `--orbit-danger-bg` / `-text` | `COLORS.dangerBg` / `dangerText` | `#FFF1F2` / `#9F1239` | ≥ 7.3:1 |

### 2. Typography, Spacing & Breakpoint Tokens

- **Typography (`--orbit-font-display`, `--orbit-font-body`, `TYPOGRAPHY`):** Self-hosted **Space Grotesk** for display/headings (`h1`, `h2`, hero titles, brand wordmark) and **DM Sans** for body, forms, tables, and numerical copy (`font-variant-numeric: tabular-nums` on grade/report tables).
- **Spacing Scale (`--orbit-space-*`, `SPACING`):** `xs = 6px`, `sm = 10px`, `md = 16px`, `lg = 22px`, `xl = 28px`.
- **Corner Radii (`--orbit-radius-*`, `RADII`):** `sm = 12px` (inputs/chips), `md = 20px` (cards/banners), `lg = 24px` (lists/panels), `pill = 999px` (primary CTAs/badges).
- **Breakpoints (`BREAKPOINTS`):** `320px` (narrow phone), `360px` (standard phone), `700px` (portal compact), `820px` (two-column collapse), `1100px` (manager modal drawer vs persistent rail), `1440px` (wide desktop), plus `720×480` CSS viewport representing 200% zoom reflow.

### 3. Standardized 15 Component & Interactive State Categories

| # | Category | Web Implementation (`frontend/src/`) | Mobile Implementation (`mobile/src/`) | Accessibility & State Guarantee |
| --- | --- | --- | --- | --- |
| 1 | **Color tokens** | `.orbit` CSS custom properties (`Orbit.css`) | `COLORS` (`tokens.js`) | Verified 1-to-1 sync + WCAG AA ≥ 4.5:1 |
| 2 | **Typography tokens** | `@fontsource-variable/space-grotesk` & `dm-sans` | `@expo-google-fonts/*` + `TYPOGRAPHY` | Packaged locally; no third-party CDN runtime dependency |
| 3 | **Spacing & radii** | `--orbit-space-*`, `--orbit-radius-*` | `SPACING`, `RADII`, `TOUCH_TARGET` | All interactive hit targets ≥ 44×44 px/pt |
| 4 | **Breakpoints** | Responsive media queries (`700/820/1100px`) | `BREAKPOINTS` + centered `maxWidth: 520–560` | Zero horizontal page overflow at `320px`–`1440px` |
| 5 | **Buttons** | `.button`, `.secondary`, `.orbit-cta`, `.orbit-actions a` | `PrimaryButton`, `Pill` | Min height 44–48px, clear hover/pressed/focus styles |
| 6 | **Forms & inputs** | `.form-grid`, `.field-group`, `.grade-grid-input`, `aria-invalid` | `TextInput` + `KeyboardAvoidingView` | Visible editable borders before hover; explicit comma/dot decimal support |
| 7 | **Tables** | `.table-container`, `.students-table`, sticky name/header | Roster cards & summary tables | Local horizontal scroll on phones; tabular numerals; never relies on color alone |
| 8 | **Navigation** | `Navbar.jsx`, `ManagerNav.jsx` (rail + `<dialog>`), `.skip-link` | `BoletimHeader.js` + `SafeAreaView` (4 edges) | Visible skip link, `aria-current="page"`, Escape dismissal |
| 9 | **Loading states** | `.orbit-state-loading`, `role="status"` | `LoadingBlock` (`accessibilityLiveRegion="polite"`) | Announced non-intrusively to assistive tech |
| 10 | **Empty states** | `.orbit-state-empty` | `EmptyState` / `Banner` | Explains *why* empty and next safe action |
| 11 | **Error states** | `.orbit-alert-danger`, `.load-error`, GOV.UK error summary | `Banner` (`tone="danger"`, `role="alert"`) | Focusable summary with anchor links to invalid fields |
| 12 | **Disabled states** | `:disabled` (`opacity: 0.65`, `cursor: not-allowed`) | `disabled` + `accessibilityState={{ disabled }}` | Distinct from editable inputs; read-only cells explain why locked |
| 13 | **Notifications & badges** | `.badge`, `.badge-good/warn/danger/muted`, `.orbit-alert-*` | `Banner`, `Pill` | Always pairs status color with explicit text/symbol |
| 14 | **Confirmation dialogs** | `.workspace-dialog-backdrop`, `role="dialog"`, `aria-modal` | Inline preview / explicit confirm buttons | Focus moves to safe action on open; `Escape` cancels & returns focus |
| 15 | **Accessibility focus & motion** | `:focus-visible` (`3px solid #1646AD`), `prefers-reduced-motion` | `accessibilityRole`, `accessibilityLabel`, `accessibilityHint` | Checked by automated `axe-core` WCAG 2.2 AA CI job (`#96`) |

---

## Figma-to-Implementation Consistency Audit & Drift Matrix (Sprint 30 / #102)

Audit against Figma design file `efHN7QRm0pOxsoJZnoC5vr` (Orbit frames + legacy Cycle I setup frames) and live React Web (`frontend/`) / React Native (`mobile/`) implementations as of Sprint 30.

| Figma Frame (`efHN7QRm0pOxsoJZnoC5vr`) | Live Route / Screen | Status | Resolved in Sprint 30 | Remaining / Deferred Deltas |
| --- | --- | --- | --- | --- |
| `node-id=23-2` Sign in | `/login` (`LoginPage.jsx`) | **Aligned** | Orbit tokens, shared-computer memory mode, `pt-BR` validation, production demo-credential gating (`#66`) | Multi-locale `en-US`/`es` switcher deferred to Sprint 31 (`#104`–`#108`) |
| `node-id=23-14` Manager Dashboard | `/` (`Dashboard.jsx` — Manager) | **Aligned** | Read-only supervision queue (`meter` + search + stale banner), 5 keyboard shortcuts, `<dialog>` nav on `<= 1100px` | None blocking |
| `node-id=7-3` Teacher — My Classes | `/` (`Portal.jsx` — Teacher) | **Aligned** | Direct `Frequência` and `Notas →` links, school/shift/period disambiguation | None blocking |
| *(New post-Figma)* Teacher 4-Term Gradebook | `/workspace/:id?module=grades` (`ClassGradeGrid.jsx`) | **Implemented (`#182`)** | 4-term annual spreadsheet, sticky student + registration, visible pre-hover edit affordances, Escape cancel, honest `Pendente` annual state; synthetic capture: `screenshot/orbit/sprint30-gradebook-spreadsheet.png` | Authoritative backend annual closure calculation tracked in `#115`; Figma frame update optional follow-up |
| *(New post-Figma)* School Calendar Month Table | `/calendar` (`CalendarPage.jsx`) | **Implemented (`#183`)** | Semantic month `<table>`, 6-row grid, words+symbols legend, make-up Saturday timetable (`Sábado letivo · horário de segunda-feira`), `Mês/Lista` filter parity, `Escape` focus return; synthetic capture: `screenshot/orbit/sprint30-calendar-month.png` | Figma frame update optional follow-up |
| `node-id=7-184` Student — My Grades | `/` (`Portal.jsx` — Student) | **Upgraded (`#184`)** | Unified on-screen & A4 printable `SchoolReportCard` with 4-term columns, attendance, grayscale-safe status symbols, secondary *"Como minha média foi calculada?"* drilldown, and non-official disclaimer; synthetic captures: `screenshot/orbit/sprint30-report-card.png` & `sprint30-report-card-print-preview.png` | Official signed PDF issuance tracked in `#117`/`#143` |
| `node-id=7-286` Guardian — My Students | `/` (`Portal.jsx` — Guardian) | **Upgraded (`#184`)** | Dependent list + shared `SchoolReportCard`, synchronous stale-state clear on switch, link revocation check, zero draft leakage | Empirical family wording validation tracked in `#100` |
| `node-id=1-935` Individual Gradebook | `/gradebook` (`GradebookPage.jsx`) | **Upgraded (`#184`)** | Reuses shared `SchoolReportCard` with A4 print preview/printout; operational edit form and audit history strictly excluded via `.no-print` | Legacy Figma frame predates shared printable sheet |
| `node-id=1-136`, `1-220`, `1-339`, `1-445`, `1-509`, `1-594`, `1-759`, `1-852`, `1-1116`, `1-1235` | Manager CRUD & Status routes | **Aligned (Legacy Frame Reference)** | Shared Orbit CSS tokens (`--orbit-*`), `>= 44px` hit targets, focus rings, responsive tables | Some manager CRUD labels remain mixed `en-US`/`pt-BR` pending Sprint 31 i18n (`#105`) |
| `node-id=25-2`, `25-34` Boletim+ Mobile | `mobile/` (`LoginScreen`, `TeacherClassesScreen`, `TeacherGradesScreen`, `StudentReportScreen`, `GuardianReportScreen`) | **Aligned (Expo Web Verified)** | 1-to-1 Orbit tokens (`tokens.js` + `EmptyState`), `KeyboardAvoidingView`, 4-edge `SafeAreaView`, `15/15` automated tests | Physical Android/iOS native verification remains open in `#97`; offline sync in Sprint 32 (`#53`) |

### Reproducible Synthetic Screenshot Capture Command (Sprint 30)

All PNGs in `screenshot/orbit/sprint30-*.png` are generated deterministically from synthetic in-browser Playwright fixtures (zero real PII):

```bash
cd frontend
npx vite --host 127.0.0.1 --port 5182 --strictPort &
EDUTRACK_DISPOSABLE=yes EDUTRACK_WEB_URL=http://127.0.0.1:5182 SPRINT30_CAPTURE=../screenshot/orbit \
  node --test tests/sprint30-gradebook-spreadsheet.e2e.js tests/sprint30-calendar-month.e2e.js tests/sprint30-report-card-print.e2e.js
```
