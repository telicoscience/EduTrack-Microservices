# Boletim+ Mobile — IHC Prototype Validation, Architecture and Accessibility Guide (Sprint 10)

See the [platform responsibilities](platform-capabilities.md) and [web/mobile grading walkthrough](user-journeys.md) for the current product direction. Existing mobile grading remains available as the web workspace evolves.

> [!NOTE]
> **Boletim+ Mobile** (`mobile/`) is the React Native + Expo companion app for **EduTrack Microservices**. It shares the exact same Spring Boot microservices, JWT authentication (`identity-service`), and server-side role/resource authorization implemented in Sprints 1–9.

---

## 1. IHC Prototype Review and Journey Mapping

The Figma prototype exported in `screenshot/boletim-plus/` defines three primary mobile personas (**Estudante**, **Responsável**, and **Professor**). Below is how each prototype screen maps to real authenticated backend endpoints and how prototype simplifications were upgraded for real security and domain accuracy:

| Prototype Screen | Mobile Screen (`mobile/src/screens/`) | Real Backend Endpoints Used | IHC / Domain Upgrade vs. Figma Prototype |
| --- | --- | --- | --- |
| `login.png` (*Entrar no Boletim+*) | `LoginScreen.js` | `POST :8085/auth/login` | Prototype skipped passwords ("Não é necessário digitar senha"). Real app requires BCrypt password authentication against `identity-service`; synthetic dev cards only pre-fill credentials for local testing. |
| `student-subjects.png` (*Minhas disciplinas*) | `StudentSubjectsScreen.js` | `GET :8081/students/me`, `GET :8082/subjects`, `GET :8082/academic-periods`, `GET :8084/report-cards/student/{id}?publishedOnly=true` | Displays live `PROVISIONAL` vs `FINAL` status, graded/missing counts, and active student identity resolved server-side (never trusting client IDs). |
| `student-report.png` (*Matemática / Detalhes*) | `SubjectReportDetailScreen.js` | Same report card payload (grouped by subject/period) | Replaces hardcoded "24/40" cutoff with the active `GradingPolicy` (`passingScore`, `averageStrategy`, `recoveryStrategy`), separates regular vs recovery grades, and clearly distinguishes **`0,0` (nota zero)** from **`—` (pendente)**. |
| `guardian-dependents.png` (*Meus dependentes*) | `GuardianDependentsScreen.js` | `GET :8081/guardians/me/students`, `GET :8081/students` | Only displays actively linked dependents (`ACTIVE`). Keeps the IHC warning *"Confira o nome do estudante — Verifique sempre de quem são as notas antes de consultar"*. Revoked links disappear immediately or return `403`. |
| `guardian-report.png` (*Boletim do dependente*) | `GuardianReportScreen.js` | `GET :8084/report-cards/student/{dependentId}?publishedOnly=true`, `GET :8082/subjects`, `GET :8082/academic-periods` | Includes prominent active-student badge + `Trocar aluno` button. **Clears cached report card state synchronously before fetching a newly selected dependent** (`docs/guardian-access-policy.md` §4.5) so sibling grades can never flash under the wrong name. |
| `teacher-classes.png` (*Minhas turmas*) | `TeacherClassesScreen.js` | `GET :8082/teachers/me/assignments` | Shows only the authenticated teacher's `ACTIVE` teaching assignments with classroom, subject, and period badges to prevent selecting the wrong class. |
| `teacher-grades.png` (*Lançar notas*) | `TeacherGradesScreen.js` | `GET :8082/classrooms/{id}/enrollments`, `GET :8081/students`, `GET :8083/activities/classroom/{id}`, `GET/POST/PUT :8084/grades` | Enforces `0.0` to `maxScore` validation, explicitly preserves empty input (`null` = pending) vs `0,0`, highlights unsaved changes, sends `expectedVersion` for optimistic concurrency (`409`), and surfaces clear recovery guidance on network/server failure. |
| `teacher-performance.png` (*Desempenho da turma*) | `TeacherPerformanceScreen.js` | `GET :8082/classrooms/{id}/enrollments`, `GET :8081/students`, `GET :8084/grades` | Computes class partial/final average, missing-grade counts, and highlights students with pending grades (*Faltam notas • Resultado parcial*). |

> **School Manager note:** School managers primarily use **EduTrack Web** (`frontend/`). If a `MANAGER` signs into Boletim+ Mobile, the app authenticates cleanly and displays an informative notice pointing to EduTrack Web rather than showing an error or exposing broken role screens.

---

## 2. Mobile Network & Platform Configuration

Because React Native runs across **Expo Web**, **Android Emulator**, **iOS Simulator**, and **physical phones (Expo Go)**, API base URLs are centralized in `mobile/src/api/config.js`:

- **Default (Expo Web & iOS Simulator):** `http://localhost:8081..8085`
- **Expo Web Port:** configured on **`http://localhost:8088`** (`npm run web`) to avoid colliding with `student-service` on port `8081`.
- **Android Emulator:** configure `EXPO_PUBLIC_API_HOST=10.0.2.2` (or change the host in the login screen's *Configurar endereço da API* panel).
- **Physical device on LAN (Expo Go):** configure `EXPO_PUBLIC_API_HOST=<LAN_IP>` (e.g., `192.168.1.50`) or override per-service via `EXPO_PUBLIC_IDENTITY_API_URL`, `EXPO_PUBLIC_STUDENT_API_URL`, `EXPO_PUBLIC_CLASSROOM_API_URL`, `EXPO_PUBLIC_ACTIVITY_API_URL`, and `EXPO_PUBLIC_GRADE_API_URL`.

---

## 3. Accessibility & Usability Evaluation (Synthetic Data)

### Built-in Accessibility Guarantees (Verified Automatically)
1. **WCAG 2.1 AA Color Contrast (`>= 4.5:1` for normal text, `>= 3:1` for large text):**
   - Primary ink `#13293D` on `#FFFFFF` (`14.9:1`) and `#F3F6FA` (`13.8:1`)
   - Muted text `#4B5E71` on `#FFFFFF` (`6.6:1`) and `#F3F6FA` (`6.1:1`)
   - Primary teal action `#006B68` on `#FFFFFF` (`6.3:1`) and white `#FFFFFF` on `#006B68` (`6.3:1`)
   - Warning ink `#713F12` on `#FEF0C7` (`7.5:1`)
   - Danger ink `#9F1239` on `#FFF1F2` (`7.3:1`)
2. **Minimum Touch Target Size (`>= 44×44 pt`):** All interactive buttons, cards, pills, and navigation controls declare `minHeight: 44` (or `48` for primary actions).
3. **Screen Reader & Keyboard Semantics:** Interactive elements define `accessibilityRole` (`button`, `header`, `alert`, `summary`, `text`), descriptive `accessibilityLabel` / `accessibilityHint`, `accessibilityState={{ disabled, busy, selected }}`, and `accessibilityLiveRegion="polite"` / `"assertive"` on loading and error alerts.
4. **Error Prevention & Clarity:**
   - Blank input (`""`) is never coerced to `0.00` (prevents accidental failing zeros).
   - Dependent switches immediately reset cached report data so sibling records never mix.
   - `401`, `403`, `409`, and `503` responses map to clear, actionable Portuguese messages.

### Synthetic-Data Manual Usability Checklist
Use **only synthetic development accounts and records** (never real student data). With the 5 microservices running locally, populate the synthetic demo dataset once (idempotent) using:

```bash
python3 scripts/seed-demo-data.py
```

1. **Student journey:** Sign in as `student@edutrack.local` (`Student123!`) → verify own name & masked context → open Mathematics → check `PROVISIONAL` vs `FINAL` badge, `0,0` vs `—` (pending), and recovery alert.
2. **Guardian journey:** Sign in as `guardian@edutrack.local` → verify two linked dependents appear → open Dependent 1 → tap **Trocar aluno** → switch to Dependent 2 → verify Dependent 1's grades are immediately cleared before Dependent 2 loads → verify revoking a link blocks access with a clear `403` message.
3. **Teacher journey:** Sign in as `teacher@edutrack.local` → verify class/subject/period pills before opening **Lançar notas** → leave one student blank and set another to `0,0` → save → verify blank stays pending (`—`) while `0,0` saves explicitly → open **Desempenho da turma** and verify partial average reflects the pending student.
4. **Narrow viewport & screen reader check:** Verify at `360px` width (no horizontal overflow, readable font scaling, clear focus outlines on Expo Web).

> **Honest evaluation boundary:** Automated tests in `mobile/tests/` validate API contracts, state hygiene, score parsing, contrast math, and accessibility metadata. Live human usability sessions with teachers, students, and guardians remain a planned user-research activity and are not claimed as completed here.
