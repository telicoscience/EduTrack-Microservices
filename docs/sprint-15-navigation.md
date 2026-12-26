# Sprint 15 — Accessible Web Navigation and Sign-In (#12)

Implementa a separação de navegação por papel, os marcos semânticos de acessibilidade (WCAG 2.2 AA), a experiência acessível de login e as telas iniciais orientadas à tarefa em `frontend/`, seguindo [docs/product-vision.md](product-vision.md), [docs/platform-capabilities.md](platform-capabilities.md) e [docs/teacher-ux-roadmap.md](teacher-ux-roadmap.md).

---

## 1. O que foi entregue

### 1.1 Navegação separada por papel e marcos semânticos
- **`frontend/src/navigation/roleNavigation.js`**: matriz pura de navegação (`getNavigationItems`), títulos descritivos por rota e papel (`getRouteTitle`) e redirecionamento seguro pós-login (`getSafeReturnPath`, impedindo redirecionar não-gestores para rotas de `MANAGER`).
- **Marcos HTML e Skip Link (`Navbar.jsx` + `App.jsx` + `App.css`)**:
  - `<header>` contendo link `Skip to main content` (`.skip-link`) focado no primeiro `Tab` e levando o foco diretamente para `<main id="main-content" tabIndex={-1}>`.
  - `<nav aria-label="Main navigation">` com foco visível de alto contraste (`3px solid #56d6c6` sobre `#1f2937`) e área de toque mínima (`>= 36px` na barra de navegação e `>= 44px` nos botões primários).
  - Atualização dinâmica de `document.title` (`"<Rota> — EduTrack"`) + região `aria-live="polite"` para leitores de tela.
  - `<footer>` com o link operacional `Operations: API Status`, mantendo a saúde dos serviços fora da navegação principal de professores, estudantes e responsáveis.
- **Navegação por papel**:
  - **Deslogado**: apenas `Sign in` (zero ruído de erros `401` na entrada).
  - **`MANAGER`**: `Dashboard`, `Students`, `Classrooms`, `Teachers`, `Subjects`, `Academic Periods`, `Gradebook`, `Analytics`, `Search`, `API Status`.
  - **`TEACHER`**: `My Classes`, `Gradebook`, `Analytics`.
  - **`STUDENT`**: `My Progress`, `Gradebook`, `Analytics`.
  - **`GUARDIAN`**: `My Dependents`, `Gradebook`, `Analytics`.

### 1.2 Login acessível (`LoginPage.jsx` + `RequireManager.jsx`)
- Validação acessível por campo com `aria-invalid`, `aria-describedby` (`#login-email-error`, `#login-password-error`) e foco automático no primeiro campo inválido.
- Botão `Show` / `Hide` para visibilidade da senha com `aria-pressed` e `aria-controls="login-password"` (`min-height: 44px`).
- Preservação do e-mail digitado em caso de credencial inválida + alerta `role="alert"`.
- Retorno automático ao destino solicitado (`location.state.from`) após autenticação autorizada.
- Botão único e inequívoco de `Sign out` na navegação (sessão ativa no card do `/login` usa `Sign out of current session`).

### 1.3 Tela inicial orientada à tarefa (`Dashboard.jsx`)
- **Deslogado**: página de boas-vindas com chamada direta para `Sign in to EduTrack` (sem disparar requisições `401`).
- **`MANAGER`**: painel operacional de `Students` e `Classrooms` + ações rápidas.
- **`TEACHER`**: **`My Classes`** carregando atribuições ativas (`GET /teachers/me/assignments`) enriquecidas com turma/disciplina/período, tratamento de estado vazio/erro com `Retry` e atalhos diretos para `Record Grades` (`/gradebook`) e `View Analytics` (`/analytics`).
- **`STUDENT`**: **`My Progress`** com atalhos diretos para boletim publicado e tendências.
- **`GUARDIAN`**: **`My Dependents`** com atalhos diretos para boletins e tendências dos dependentes ativos.

---

## 2. Validação · 2026-12-26

- **Lint, testes unitários e build (`frontend`)**:
  - `npm run lint`: 0 erros, 0 warnings.
  - `npm test` (`tests/api.test.js` + `tests/navigation.test.js`): **17/17 aprovados** (`0` falhas).
  - `npm run build`: build Vite concluído (`295.69 kB`).
- **Mobile (`mobile`)**: `npm test` — **11/11 aprovados**.
- **E2E Playwright em navegador real (`frontend/tests/sprint15-navigation.e2e.js`)**:
  - Executado em Chromium real contra a stack local (`http://localhost:5173` + serviços locais, operação 100% somente leitura): **1/1 cenário completo aprovado** (`0` erros de página).
  - Cenários verificados: marcos semânticos, skip link por teclado (`Tab` + `Enter` → `#main-content`), validação de campos no login + `aria-invalid`, toggle `Show`/`Hide` da senha, preservação do e-mail após falha de login, navegação de `TEACHER` até `/gradebook` usando apenas `Tab` + `Enter` com outline visível, separação de navegação para `STUDENT` e `GUARDIAN`, retorno ao destino `/teachers/new` após login de `MANAGER`, e **0 overflow horizontal** em `320×768`, `360×768`, `1015×954` e `1366×768`.
- **Limitações explicitamente registradas**:
  - Testes com leitor de tela real (NVDA/VoiceOver/Orca) e zoom nativo de 200% em dispositivo físico permanecem para validação manual complementar.
  - O cenário completo de mutações `classroom36.e2e.js` pode ser reexecutado com `bash scripts/qa-classroom.sh` em portas `5173`/`8081–8085` livres (neste run o ambiente local do proprietário já ocupava essas portas e foi preservado intacto).
