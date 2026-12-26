# Sprint 16 — Teacher Workspace and Class Switching (#13)

Implementa o **Teacher Workspace** (`/workspace` e `/workspace/:assignmentId`) com barra de contexto persistente, seletor de troca de turma em um passo (**Flow F05**), preservação do módulo ativo, limpeza síncrona contra dados obsoletos (*stale rows*), descarte de respostas atrasadas (`requestToken` + `AbortController`) e diálogo acessível de proteção contra perda de alterações não salvas.

---

## 1. O que foi entregue

### 1.1 Motor puro de estado e higiene de troca de turma
- **`frontend/src/domain/teacherWorkspaceState.js`**:
  - `formatAssignmentContext(assignment, lookups)`: gera rótulos completos e inequívocos (`School · Grade Class (Shift, Year) — Subject (Code) · Period (Code)`), desambiguando duas escolas com a mesma turma `8º A` e duas disciplinas na mesma turma.
  - `teacherWorkspaceReducer(state, action)`:
    - Limpa sincronamente `roster`, `activities`, `grades` e `analytics` (`null`) ao trocar de turma (`REQUEST_SWITCH_CLASS`), impedindo que linhas de uma turma apareçam sob o cabeçalho de outra.
    - Mantém o `activeModule` (`grades`, `roster`, `activities` ou `analytics`) aberto ao trocar de turma (**Flow F05**).
    - Rejeita respostas atrasadas ou fora de ordem comparando `action.requestToken === state.requestToken` e `action.assignmentId === state.activeAssignmentId`.
    - Quando `isDirty === true`, bloqueia a troca direta em `pendingSwitchAssignmentId` até a confirmação explícita (`CANCEL_SWITCH` ou `CONFIRM_DISCARD_AND_SWITCH`).

### 1.2 Interface acessível do Teacher Workspace (`TeacherWorkspacePage.jsx`)
- **Barra de contexto persistente**: exibe Escola, Turma & Turno, Ano, Disciplina, Período e `Assignment #ID`, junto ao seletor `<select aria-label="Switch active class">`.
- **Abas acessíveis (`role="tablist"`, `role="tab"`, `role="tabpanel"`)**: `Grades`, `Roster`, `Activities` e `Analytics` com navegação por setas `ArrowLeft`/`ArrowRight` + `Tab`.
- **Guarda de alterações não salvas**:
  - Edições em andamento em **Quick Grade Entry** ou **Schedule Activity** ativam `isDirty` e exibem aviso `role="status"`.
  - Tentar trocar de turma com rascunho abre diálogo `role="dialog"` (`aria-modal="true"`) com foco inicial no botão seguro **Stay and keep editing**, suporte à tecla **`Escape`** (retornando o foco ao seletor de turmas) e botão explícito **Discard edits and switch class**.
  - Proteção `beforeunload` no navegador enquanto há alterações não salvas.
- **Integração com Gradebook e Home do Professor**:
  - `My Classes` (`/`) abre diretamente `/workspace/:assignmentId?module=grades` ou `?module=roster`.
  - `GradebookPage.jsx` aceita `?classroomId=&subjectId=&academicPeriodId=&assignmentId=` para abrir o boletim já filtrado no contexto da turma, com botão `← Back to Workspace` e `Show all activities`.

---

## 2. Validação · 2026-12-26

- **`frontend`**: `npm run lint` (0 erros), `npm test` (**20/20 aprovados**: `api.test.js` 14 + `navigation.test.js` 3 + `workspace.test.js` 3), `npm run build` aprovado.
- **`mobile`**: `npm test` — **11/11 aprovados**.
- **Playwright E2E em Chromium real (`tests/sprint15-navigation.e2e.js` + `tests/sprint16-workspace.e2e.js`)**:
  - **2/2 cenários aprovados** (`0` `pageerror`):
    - Troca rápida entre duas turmas idênticas em escolas distintas (`NORTH 8th Grade A` vs `SOUTH 8th Grade A`) com resposta atrasada injetada na turma 1 comprovando que a resposta tardia nunca sobrescreve a turma 2 e que a aba `Roster` permanece aberta.
    - Navegação por teclado nas abas (`ArrowLeft` → `Grades`).
    - Guarda de alterações não salvas (`Escape` cancela e preserva o valor digitado; `Discard edits and switch class` limpa o rascunho e carrega a nova turma).
    - **0 overflow horizontal** em `360×768`, `1015×954` e `1366×768`.
