# EduTrack — Internationalization & Localization Roadmap (Sprint 31)

> **Parent Epic:** [#52 — Sprint 31: Internationalization & Localization](https://github.com/telicoscience/EduTrack-Microservices/issues/52) | **Milestone:** [Milestone 8](https://github.com/telicoscience/EduTrack-Microservices/milestone/8) | **Priority:** `P2`  
> **Status:** Planned work.  
> **Scope Disclaimer:** Language translation and regional formatting **do not by themselves establish international regulatory, curriculum, or commercial readiness**.

---

## 1. Current State & Verified Gaps

- **Current implementation**:
  - EduTrack Web primary teacher/manager flows were unified toward `pt-BR` during Boletim+ IHC hardening, while older screens, error messages, API validation strings, and Orbit reader portals still mix `en-US` and `pt-BR`.
  - Grading scales default to `0–10` Brazilian decimal conventions (`BigDecimal`), and academic periods/labels assume Brazilian school calendar vocabulary (*bimestre*, *recuperação*, *chamada*).
- **Verified gaps**:
  - No i18n library (`react-i18next` or `FormatJS`) configured in `frontend/` or `mobile/`.
  - Hardcoded strings inside JSX/JS components and backend `BusinessRuleException` messages.
  - No locale-aware date/time-zone/number formatter abstraction or automated check for missing keys and string-expansion overflow.

---

## 2. Planned Workstreams (Sprint 31)

| Task | Issue | Priority | SP | Key Deliverables |
| --- | --- | --- | --- | --- |
| **i18n Architecture & Key Conventions** | [#104](https://github.com/telicoscience/EduTrack-Microservices/issues/104) | P2 | 5 | Evaluate `i18next`/`react-i18next` across React 19 Web & React Native Expo, define namespaced translation key conventions (`common`, `auth`, `attendance`, `grades`, `reports`), fallback locale (`en-US` or `pt-BR`), and translation review workflow |
| **Multi-Language Catalogs** | [#105](https://github.com/telicoscience/EduTrack-Microservices/issues/105) | P2 | 8 | Externalize UI copy into structured catalogs for **English (`en-US`)**, **Brazilian Portuguese (`pt-BR`)**, and **Spanish (`es`)** across Web and Mobile with persistent user locale selection |
| **Regional Formatting** | [#106](https://github.com/telicoscience/EduTrack-Microservices/issues/106) | P2 | 5 | Locale-aware `Intl.DateTimeFormat` / `Intl.NumberFormat` wrappers handling dates, IANA time zones, decimal separators (`.` vs `,`), pluralization rules, and localized academic/calendar terminology |
| **Academic Localization** | [#107](https://github.com/telicoscience/EduTrack-Microservices/issues/107) | P2 | 5 | Audit hardcoded `0–10` assumptions in `grade-service` and clients; evaluate configurable passing scores, percentage-based grading (`0–100%`), and alternative period structures (semesters, trimesters, quarters) while preserving historical versioned grading policies |
| **Automated Localization Tests** | [#108](https://github.com/telicoscience/EduTrack-Microservices/issues/108) | P2 | 3 | CI tests verifying zero missing/orphan translation keys across `en-US`/`pt-BR`/`es`, live language switching, pseudo-localized long-string layout safety (320px/360px), comma/dot numeric parsing, localized `aria-label`/`accessibilityLabel`, and machine-readable backend error codes mapped to localized UI copy |

---

## 3. Architectural Principle for Backend Errors

Rather than translating prose inside backend microservices based on `Accept-Language` alone, backend APIs should pair human-readable English default messages with stable machine-readable error codes (e.g., `ATTENDANCE_DIARY_CLOSED`, `GRADE_VERSION_CONFLICT`) so Web and Mobile clients render accurate localized messages reliably.
