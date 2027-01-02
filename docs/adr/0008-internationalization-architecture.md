# ADR 0008 — Shared Internationalization (i18n) Architecture Across EduTrack Web and Boletim+ Mobile

- **Status:** Accepted
- **Date:** 2027-01-02
- **Related Issues:** [#104](https://github.com/telicoscience/EduTrack-Microservices/issues/104), [#52](https://github.com/telicoscience/EduTrack-Microservices/issues/52)

---

## 1. Context

EduTrack ships two JavaScript clients sharing the Orbit design language:
- **EduTrack Web** (`frontend/`): React 19.2 + Vite 8 + Node native test runner (`node --test`).
- **Boletim+ Mobile** (`mobile/`): Expo 58 + React 19.3 + React Native 0.88 + Node native test runner (`node --test`).

Prior to Sprint 31, primary teacher/manager flows in Web used hardcoded `pt-BR` strings while older admin views and Boletim+ Mobile mixed `en-US` and `pt-BR`. Both apps require clean multi-language support (`pt-BR`, `en-US`, `es`), regional `Intl` formatting, pseudo-localization overflow testing, and shared-device privacy hygiene without bloating bundle size or breaking React 19 / React Native 0.88 compatibility.

## 2. Options Considered

### Option A — `i18next` + `react-i18next`
- **Pros:** Industry standard, rich plugin ecosystem, ICU plugins available.
- **Cons:** Adds runtime bundle weight (~45–60 kB minified), peer-dependency churn across React 19.3 / RN 0.88, and requires extra mock plumbing for pure Node ESM unit tests (`node --test`).

### Option B — `@formatjs/react-intl`
- **Pros:** Full ICU MessageFormat compilation.
- **Cons:** Requires Babel/Vite AST extraction plugins for optimal size, heavier setup across Expo Metro + Vite, and adds polyfill complexity on React Native.

### Option C — Lightweight Shared `Intl` Catalog + React Context Engine (Chosen)
- **Pros:**
  - **Zero external runtime dependencies** (zero peer-dependency risk across React 19.2, React 19.3, Vite 8, and Expo 58 / RN 0.88).
  - Relies exclusively on standard ECMAScript `Intl.DateTimeFormat`, `Intl.NumberFormat`, and `Intl.PluralRules` supported natively in modern browsers, Hermes/JSC, and Node 22.
  - Pure ESM modules run directly in `node --test` with zero mocks or bundler transforms.
  - Supports flat namespaced keys (`common.*`, `nav.*`, `auth.*`, `workspace.*`, `attendance.*`, `grades.*`, `calendar.*`, `portal.*`, `errors.*`, `academic.*`), `{{param}}` interpolation, deterministic fallback chain (`requested -> base-language -> en-US -> key`), and built-in `x-pseudo` pseudo-localization (~35% string expansion) for 360px layout resilience tests.
  - Respects shared-device mode: locale preference persists to storage only outside shared-device sessions.
- **Cons:** Complex ICU gender/select syntax is not built in; if future markets require complex grammatical gender agreements, the flat catalog format migrates 1-to-1 to `i18next` JSON resources with zero key renames.

## 3. Decision

Adopt **Option C**: a shared, zero-dependency `Intl`-backed i18n core + React Context provider (`I18nProvider` / `useI18n`) mirrored with identical key conventions across `frontend/src/i18n/` and `mobile/src/i18n/`, enforced by automated CI key-parity checks (`scripts/check-i18n-parity.mjs`).

### Shared Namespace Convention
- `common.*` — reusable buttons, statuses, loading/empty states, language switcher
- `nav.*` — top-level routes, navigation landmarks, skip links, page titles
- `auth.*` — login, sign-out, roles, shared-device safety notice, demo banner
- `workspace.*` — teacher workspace tabs, quick actions, assignment headers
- `attendance.*` — daily call states (`UNRECORDED`, `PRESENT`, `ABSENT`, `JUSTIFIED`)
- `grades.*` — spreadsheet grid, draft/publish states, recovery, formula explanation
- `calendar.*` — month/list toggle, school-day vs holiday legend, Saturday make-up labels
- `portal.*` — student/guardian report card headers, dependent switcher, print disclaimer
- `academic.*` — term abbreviations (bimester/trimester/semester/quarter), grading scales
- `errors.*` — machine-readable backend error code & HTTP status mappings

### Fallback & Review Policy
1. Fallback order: exact locale (`pt-BR`, `en-US`, `es`) -> language prefix (`pt` -> `pt-BR`, `en` -> `en-US`, `es` -> `es`) -> `en-US` -> raw key.
2. Any pull request adding or modifying a translation key must update all three catalogs (`pt-BR`, `en-US`, `es`); CI blocks merges with missing, orphan, or mismatched `{{placeholder}}` keys.
3. User-entered academic text (lesson notes, teacher feedback, school names) is **never** machine-translated.

## 4. Consequences & Scope Disclaimer

- Web defaults to `pt-BR` (matching Brazilian classroom primary flows) and Mobile defaults to `en-US` (preserving existing mobile copy baseline), while both expose an accessible live switcher across `pt-BR`, `en-US`, and `es`.
- Language translation and regional formatting **do not by themselves** establish legal, curricular, or regulatory readiness in other countries.
