# EduTrack — Internationalization & Localization Architecture (Sprint 31)

> **Parent Epic:** [#52 — Sprint 31: Internationalization & Localization](https://github.com/telicoscience/EduTrack-Microservices/issues/52) | **Milestone:** [Milestone 8](https://github.com/telicoscience/EduTrack-Microservices/milestone/8) | **Priority:** `P2`  
> **Status:** Implemented and verified across EduTrack Web, Boletim+ Mobile, and `grade-service`.  
> **Scope Disclaimer:** Language translation and regional formatting **do not by themselves establish international regulatory, curriculum, or commercial readiness**.

---

## 1. Delivered Workstreams (Sprint 31)

| Task | Issue | Status | Delivered Artifacts |
| --- | --- | --- | --- |
| **i18n Architecture & Key Conventions** | [#104](https://github.com/telicoscience/EduTrack-Microservices/issues/104) | Implemented & Verified | [ADR 0008](adr/0008-internationalization-architecture.md), zero-dependency `Intl` i18n core (`frontend/src/i18n/core.js`, `mobile/src/i18n/core.js`), shared namespace conventions, `x-pseudo` expansion mode, and shared-device storage guard |
| **Multi-Language Catalogs** | [#105](https://github.com/telicoscience/EduTrack-Microservices/issues/105) | Implemented & Verified | Complete `pt-BR`, `en-US`, and `es` catalogs for Web (`frontend/src/i18n/locales/*.js`) and Mobile (`mobile/src/i18n/locales/*.js`), `I18nProvider`, live `<html lang>` sync, and accessible language switchers (`LanguageSwitcher.jsx`, `BoletimHeader.js`) |
| **Regional Formatting** | [#106](https://github.com/telicoscience/EduTrack-Microservices/issues/106) | Implemented & Verified | Centralized `Intl` formatters (`frontend/src/i18n/formatters.js`, `mobile/src/i18n/formatters.js`) for UTC-drift-free `LocalDate`, explicit IANA time zones, localized decimals/percents, `Intl.PluralRules`, comma/dot input parsing (`null` vs `0`), and school term/calendar glossaries while preserving ISO-8601 REST payloads |
| **Academic Localization** | [#107](https://github.com/telicoscience/EduTrack-Microservices/issues/107) | Implemented & Verified | Flyway `V3__grading_policy_scale.sql`, `ScaleMode` (`POINTS` / `PERCENTAGE`), configurable `maxScore` in `GradingPolicy`, normalized `0–100%` and `0–15` point calculations in `GradeCalculationEngine`, historical `policyVersion` immutability tests, and removal of hardcoded `6` override in mobile detail screen |
| **Automated Localization Tests** | [#108](https://github.com/telicoscience/EduTrack-Microservices/issues/108) | Implemented & Verified | CI parity gate `scripts/check-i18n-parity.mjs` (100% key & `{{placeholder}}` parity across `pt-BR`/`en-US`/`es`), structured backend error mappers (`errorMapper.js`), unit tests, and Playwright E2E `frontend/tests/sprint31-i18n.e2e.js` verifying live switching, ARIA labels, and 0 horizontal overflow at `360px` including `x-pseudo` |

---

## 2. Shared Translation Key Conventions

Namespaces follow `<domain>.<concept>` across both Web and Mobile:
- `common.*`, `nav.*`, `auth.*`, `workspace.*`, `attendance.*`, `grades.*`, `calendar.*`, `portal.*`, `academic.*`, `offline.*`, `errors.*`.
- Any PR modifying or adding keys is checked automatically by `node scripts/check-i18n-parity.mjs` in CI.
- User-entered pedagogical text (lesson notes, teacher feedback, school names) is never machine-translated.

---

## 3. Verification Commands

```bash
node scripts/check-i18n-parity.mjs
(cd frontend && npm run lint && npm test && npm run build)
(cd mobile && npm run lint && npm test)
(cd grade-service && ./mvnw -B -ntp test -Dtest=GradeCalculationEngineTest)
```
