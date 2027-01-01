# EduTrack — Ethical Usability Research Plan, Moderation Protocol & Metrics Tooling (Sprint 30)

> **Parent Epic:** [#51 — Sprint 30: Human-Computer Interaction & User Research](https://github.com/telicoscience/EduTrack-Microservices/issues/51) | **Milestone:** [Milestone 7](https://github.com/telicoscience/EduTrack-Microservices/milestone/7) | **Priority:** `P1`  
> **Empirical Status:** **`N = 0` moderated human usability sessions have been conducted so far.** Automated Chromium + `axe-core` E2E validation covers the Sprint 30 Web UX upgrades (`#182`, `#183`, `#184`), while empirical human validation issues (`#99`, `#100`, `#103`) remain **OPEN** until the project owner recruits and runs real moderated sessions.  
> **Research Ethics Guardrail:** All usability sessions MUST use **strictly synthetic educational records**, require voluntary informed consent (plus explicit legal guardian consent for any minor participant under LGPD Art. 14), and are coordinated manually by the project owner. **No automated outreach to participants will ever be performed, no real student records may be loaded into test environments, and no usability timings, completion rates, or SUS scores may ever be fabricated.**

---

## 1. Current HCI Posture (Verified on `main` / Sprint 30)

### Implemented & Automated-Test-Verified Foundations
- **Orbit Role Portals & Consolidated Design System (`#101`, `docs/orbit.md`):** Synchronized Space Grotesk, DM Sans, cobalt (`#214CDB`), mint (`#65E4BF`), and amber (`#FFBE50`) tokens across Web (`frontend/src/Orbit.css`) and Mobile (`mobile/src/theme/tokens.js`), covering all 15 component and interactive state categories with verified WCAG 2.2 AA contrast (≥ 4.5:1).
- **Four-Term Annual Spreadsheet Gradebook (`#182`):** `ClassGradeGrid.jsx` presents a spreadsheet-style annual grade table (`Estudante | 1º bim. | 2º bim. | 3º bim. | 4º bim. | Média anual | Recuperação | Média final`) with visible pre-hover editable affordances, sticky student name + registration, row/column focus highlight, keyboard navigation (`Enter`, `Arrow*`, `Escape`), explicit zero vs blank vs excused distinction, and honest `Pendente` annual state without silently averaging partial terms.
- **Semantic Month-Table School Calendar (`#183`):** `CalendarPage.jsx` opens directly in a semantic month `<table>` with `<caption>`, 7 weekday `<th scope="col">` headers, words + symbols legend, multi-event counts, accessible detail panel (`Escape` focus restoration), explicit make-up Saturday timetable description (`"Sábado letivo · horário de segunda-feira"`), `Mês / Lista` toggle preserving filters, and manager forms behind an explicit action.
- **Unified On-Screen & A4 Printable School Report Card (`#184`):** Shared `SchoolReportCard.jsx` + `reportCardDocument.js` used in both Student/Guardian `Portal.jsx` and Manager/Teacher `GradebookPage.jsx`, preserving identical columns, values, units, grayscale-safe symbols, secondary *"Como minha média foi calculada?"* drilldown, A4 print preview, `@media print` header repetition, and non-official printout disclaimer (`#143`).
- **Boletim+ IHC Hardening:** `UNRECORDED` attendance default with bulk preview + undo, shared lesson date across Attendance & Journal, GOV.UK focusable error summary (`#score-{id}`), shared-computer memory-only login mode, and read-only supervision overview.
- **Automated Verification (`#92`, `#96`):** All Web journeys pass automated Playwright + `axe-core` WCAG 2.2 AA checks at `1440px`, `720px` (200% zoom reflow), and `320px` narrow viewports with zero serious/critical violations.

### Verified Remaining Gaps (Requiring Real Human Participants)
- `N = 0` moderated human sessions conducted yet with teachers (`#99`), school managers, or students and guardians (`#100`).
- No real System Usability Scale (SUS) scores or human time-on-task distributions exist yet (`#103`).

---

## 2. Target Participant Sample & Recruitment Criteria (Task 30.1 / #98)

When recruited manually by the project owner, the formative usability sample targets:

| Cohort | Target `N` | Inclusion Criteria | Exclusion / Safety Criteria | Target Environment |
| --- | :---: | --- | --- | --- |
| **Teachers** | **5** | Active K–12 educators (public or private) who routinely record attendance and grades; mix of desktop & phone comfort | No prior walkthrough or internal coaching on EduTrack UI paths | EduTrack Web (`#182`, `#183`) + Boletim+ Mobile |
| **School Managers** | **2** | School directors or secretaria staff responsible for calendars, enrollments, and report cards | No prior internal coaching | EduTrack Web (`#183`, `#184`, Supervision) |
| **Guardians** | **2–4** | Parents/legal guardians of school-age students (ideally familiar with multi-child report cards) | Written voluntary consent required before session | EduTrack Web Portal (`#184`) + Boletim+ Mobile |
| **Students** | **2–4** | Middle/high-school students able to read report cards (only when ethically/legally appropriate) | **Mandatory signed/recorded consent from legal guardian + minor assent** (LGPD Art. 14); guardian may attend or stop session anytime | EduTrack Web Portal (`#184`) + Boletim+ Mobile |

> **Small-Sample Framing:** Formative studies with `N < 10` per role identify major usability barriers and comprehension errors effectively (Nielsen, 2000), but **must never be reported as statistically representative benchmarks**.

---

## 3. Informed Consent, Minor Privacy & Withdrawal Checklist (LGPD Art. 14)

Before starting any moderated session, the facilitator (project owner) MUST confirm every item below:

- [ ] **Synthetic data only:** Confirm the local/staging stack contains only synthetic fixtures (`scripts/seed-demo-data.py` or Playwright synthetic fixtures) and zero real student names, CPFs, or grades.
- [ ] **Voluntary participation:** Explain verbally and in writing that participation is voluntary, unpaid/non-evaluative ("we are testing the software, not you"), and may be stopped at any moment with zero penalty.
- [ ] **Consent captured:** Obtain written or recorded explicit informed consent from adult participants.
- [ ] **Minor safeguard (if testing with students < 18):** Obtain explicit prior consent from a legal guardian AND plain-language assent from the student; invite the guardian to remain present; collect zero personal identifiers beyond an anonymized code (`S01`, `S02`).
- [ ] **Recording consent (optional):** Ask separately before recording screen/audio; if declined, take anonymized written notes only.
- [ ] **Data minimization:** Store session notes using anonymized participant codes only (`T01`–`T05`, `M01`–`M02`, `G01`–`G04`, `S01`–`S04`). Never store real names, CPFs, emails, or school names inside the Git repository.
- [ ] **Post-session cleanup:** Sign out of shared/test browsers, verify `localStorage`/`sessionStorage` cleared, and delete any raw screen recordings after extracting anonymized notes.

### Ready-to-Use Adult Consent Summary (pt-BR)

> **Termo Simplificado de Consentimento Livre e Esclarecido (Teste de Usabilidade — EduTrack / Boletim+)**  
> Você está sendo convidado(a) a participar de uma sessão individual de avaliação de usabilidade (duração estimada: 25–35 minutos) das interfaces do **EduTrack Web** e/ou **Boletim+ Mobile**.  
> 1. **Objetivo:** Avaliar clareza, rapidez e acessibilidade do software — nunca o seu desempenho pessoal.  
> 2. **Dados sintéticos:** Todos os nomes de estudantes, turmas e notas exibidos no sistema são 100% fictícios. Nenhum dado escolar real será solicitado ou inserido.  
> 3. **Privacidade:** Suas respostas e tempos de tarefa serão registrados apenas com um código anônimo (ex.: `T01`). Nenhum dado pessoal identificável será publicado no repositório ou em relatórios.  
> 4. **Retirada livre:** Você pode pausar, pular qualquer tarefa ou encerrar sua participação a qualquer momento, solicitando a exclusão das suas anotações.  
> 5. **Gravação (opcional):** `[ ] Autorizo` / `[ ] Não autorizo` gravação temporária de tela/áudio apenas para anotação de tempos, com exclusão imediata após a síntese anônima.

### Additional Legal Guardian Clause for Minors (pt-BR — LGPD Art. 14)

> **Autorização do Responsável Legal e Assentimento do(a) Estudante Menor de 18 Anos**  
> Eu, na condição de responsável legal, autorizo a participação voluntária do(a) estudante menor sob minha responsabilidade nesta sessão de avaliação de usabilidade com dados 100% fictícios, ciente de que posso acompanhar toda a sessão e interrompê-la a qualquer momento, sem coleta de dados pessoais do menor. O(a) estudante também declara que compreendeu a atividade e concorda livremente em participar.

---

## 4. Synthetic Dataset & Reproducible Environment Setup

Run the synthetic local stack before every moderated session (never use production or real school data):

```bash
# 1. Start infrastructure and all 7 services + Web/Mobile clients
./scripts/edutrack.sh start

# 2. Seed strictly synthetic school, classrooms, students, guardians, teachers,
#    activities, grades, and calendar events
python3 scripts/seed-demo-data.py

# 3. Verify services are healthy
./scripts/edutrack.sh status
```

- **EduTrack Web:** `http://localhost:5173`
- **Boletim+ Mobile (Expo Web or LAN Android):** `http://localhost:8088`
- **Synthetic demo credentials** (local dev profile only — disabled in production bundles per `#66`):
  - Teacher: `teacher@edutrack.local`
  - Manager: `manager@edutrack.local`
  - Student: `student@edutrack.local`
  - Guardian: `guardian@edutrack.local`
- **Resetting between participants:** Reload the browser in a fresh Private/Incognito window (or toggle **"Computador compartilhado"** on login) so zero cached state carries over between participants.

---

## 5. Neutral Zero-Hint Moderation Scripts (Tasks 30.2 & 30.3 / #99 & #100)

### Facilitator Rules (Mandatory)
1. **Never teach UI paths** before or during a task (do NOT say "click the blue button", "open tab X", or "use the calendar toggle").
2. Encourage **think-aloud**: *"Por favor, fale em voz alta o que você está procurando ou esperando que aconteça."*
3. If a participant asks *"Devo clicar aqui?"*, respond neutrally: *"O que você esperaria encontrar se clicasse aí?"*
4. Only provide a hint if the participant is completely blocked for > 2 minutes or explicitly asks to give up — and record it as `helpRequests += 1` (and `completed = false` if facilitator intervention was required to finish).

### 5.1 Teacher Moderation Script (`#99`) — Unvalidated Hypotheses

| Task ID | Neutral Task Prompt (Read Verbatim in pt-BR — Zero UI Hints) | Unvalidated Target Hypothesis | Observable Completion Criterion |
| --- | --- | :---: | --- |
| `T-AUTH` | *"Entre no sistema usando a conta fictícia de docente fornecida na folha ao lado."* | ≤ 15 s | Reaches assigned class list (`Minhas Turmas`) without facilitator hint |
| `T-CLASS` | *"Encontre sua turma de Matemática do 8º Ano e abra o espaço de trabalho dela."* | ≤ 10 s | Opens target classroom/subject workspace |
| `T-ATT` | *"Registre a chamada de hoje para esta turma, marcando a turma como presente e registrando falta apenas para os dois estudantes indicados na ficha."* | ≤ 45 s (30 students) | Saves daily attendance with deliberate review (no unintended default absences/presences) |
| `T-GRADES` | *"Na planilha de notas da turma, lance as notas da ficha para os estudantes listados — atenção a quem tirou zero, quem faltou com justificativa e quem ainda não entregou — e salve."* | ≤ 3 min (30 students) | Correctly enters numeric, `0,0`, excused (`Disp.`), and blank (`—`) values in `#182` spreadsheet and confirms save |
| `T-JOURNAL` | *"Registre o conteúdo ministrado na aula de hoje para esta mesma turma."* | ≤ 1 min | Saves lesson journal entry linked to the same lesson date |
| `T-CAL` | *"Verifique no calendário escolar quando será o próximo sábado letivo de reposição e qual horário de dia da semana ele vai seguir."* | ≤ 20 s | Identifies make-up Saturday date and weekday timetable in `#183` month table |
| `T-PEND` | *"Verifique se ainda existe alguma pendência antes de fechar o bimestre desta turma."* | ≤ 20 s | Locates pending grades/unrecorded classes or closure checklist item |

### 5.2 Manager Moderation Script (Complementary)

| Task ID | Neutral Task Prompt (pt-BR) | Observable Completion Criterion |
| --- | --- | --- |
| `M-SUP` | *"Veja rapidamente quais turmas precisam de atenção no acompanhamento dos diários e filtre apenas aquelas com aulas sem conteúdo."* | Uses read-only supervision queue filter without mutating records |
| `M-CAL` | *"Consulte o mês atual no calendário escolar e abra os detalhes do sábado letivo; em seguida, localize onde agendar uma nova reposição."* | Opens day details (read-only) and discovers explicit manager scheduling trigger (`#183`) |
| `M-REP` | *"Abra o boletim escolar de um estudante, verifique a prévia de impressão em A4 e explique se esse impresso substitui o documento oficial da secretaria."* | Opens `#184` print preview and accurately cites non-official disclaimer |

### 5.3 Student & Guardian Moderation Script (`#100`)

| Task ID | Neutral Task Prompt (Read Verbatim in pt-BR — Zero UI Hints) | Observable Comprehension Check |
| --- | --- | --- |
| `F-PUB` | *"Encontre as notas publicadas de Matemática do estudante no boletim."* | Locates subject row & term columns on unified `#184` report card |
| `F-MISS` | *"Olhando o boletim, qual é a diferença entre uma disciplina/avaliação com traço (`—`), uma com `0,0` e uma marcada como `Disp.`?"* | Accurately distinguishes pending/missing, zero score, and excused absence |
| `F-REC` | *"Descubra se o estudante precisou de recuperação em alguma disciplina e como a média foi calculada."* | Identifies recovery column/value and opens *"Como minha média foi calculada?"* |
| `F-SWITCH` | *(Guardians only)* *"Troque agora para o boletim do segundo dependente vinculado e diga qual é a média final dele em Matemática."* | Switches dependent cleanly with zero cross-child confusion |
| `F-PROV` | *"Olhando as colunas de Média anual e Média final, quais resultados já são definitivos e quais ainda estão pendentes ou em andamento?"* | Accurately distinguishes closed final results vs `Pendente` / `Em andamento` |
| `F-PRINT` | *"Prepare o boletim para imprimir em papel A4 e verifique se os dados batem com o que aparece na tela."* | Opens A4 Print Preview (`#184`), confirms identical values & non-official notice |

---

## 6. System Usability Scale (SUS) & Automated Metrics Aggregation (`#103`)

After completing the tasks, administer the standard **10-item Brooke (1996) SUS** on a 1 (*Discordo totalmente*) to 5 (*Concordo totalmente*) scale:

1. Acho que gostaria de usar este sistema com frequência.
2. Achei o sistema desnecessariamente complexo.
3. Achei o sistema fácil de usar.
4. Acho que precisaria do apoio de uma pessoa técnica para conseguir usar este sistema.
5. Achei que as várias funções do sistema estavam bem integradas.
6. Achei que havia muita inconsistência neste sistema.
7. Imagino que a maioria das pessoas aprenderia a usar este sistema muito rapidamente.
8. Achei o sistema muito trabalhoso de usar.
9. Senti-me muito confiante usando o sistema.
10. Precisei aprender muitas coisas antes de conseguir continuar usando o sistema.

### Recording & Aggregating Real Sessions (Zero Manual Math Errors)

Save anonymized session records in a local JSON file (never commit real PII; keep raw notes outside Git or strictly anonymized):

```json
[
  {
    "participantId": "T01",
    "role": "TEACHER",
    "susAnswers": [4, 2, 5, 1, 4, 2, 4, 2, 4, 2],
    "tasks": [
      {
        "taskId": "T-ATT",
        "title": "Daily attendance (30 students)",
        "completed": true,
        "durationSeconds": 38,
        "errors": 0,
        "unnecessaryInteractions": 1,
        "helpRequests": 0
      }
    ]
  }
]
```

Then run the repository's standard-library aggregator (`scripts/sus_report.py`):

```bash
# Verify Brooke (1996) SUS formula, N=0 guard, and PII guardrail
python3 scripts/sus_report.py --self-test

# Generate empirical Markdown report from real anonymized session logs
python3 scripts/sus_report.py --input path/to/anonymized-sessions.json
```

---

## 7. Empirical Results Log (`#99`, `#100`, `#103`)

> **Current Verified Status:** **`N = 0` human participant sessions recorded.**  
> No timings, completion percentages, error tallies, or SUS scores are claimed here. Once the project owner completes moderated sessions using the protocol above, append the real output of `python3 scripts/sus_report.py --input <file>` below and cross-reference discovered usability findings to follow-up GitHub issues (e.g., Sprint 31 i18n wording improvements or Sprint 34 pilot refinements).
