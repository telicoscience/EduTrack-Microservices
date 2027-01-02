# Learning Analytics — Indicadores Descritivos, Tendências e Qualidade de Dados (Sprint 13)

Este documento descreve os indicadores descritivos de desempenho, a análise de tendências por período letivo, os controles de qualidade de dados e as fronteiras de autorização do módulo de **Learning Analytics** no `grade-service` (`/analytics/**`, exposto via `api-gateway` em `/api/analytics/**`) e no painel Web (`/analytics`).

---

## 1. Princípios Pedagógicos e de Qualidade de Dados

- **Análise descritiva, não punitiva nem preditiva**: os indicadores ajudam gestores, professores, estudantes e responsáveis a enxergar médias, medianas, faixas da política de avaliação vigente (`GradingPolicy`) e evolução entre períodos, sem rótulos estigmatizantes ou pontuação automatizada de "risco" sem supervisão humana.
- **Separação estrita entre ausente (`null`) e zero explícito (`0.00`)**: lançamentos com nota `null` são excluídos da média, da mediana e da taxa de aprovação, e contabilizados separadamente em `missingCount` / `missingScoreCount`. Notas explicitamente lançadas como `0.00` entram no cálculo e são sinalizadas separadamente em `zeroCount` / `zeroScoreCount`.
- **Proteção contra interpretação distorcida de amostras pequenas**: quando `gradedCount < 5`, o relatório ativa `smallSampleWarning = true` e exibe um aviso explícito para interpretação cautelosa.

---

## 2. Endpoints REST (`grade-service` `:8084` / `api-gateway` `:8080/api`)

| Método e Rota | Papéis autorizados | Descrição |
| --- | --- | --- |
| `GET /analytics/overview` | `MANAGER`, `TEACHER` (`403` para `STUDENT`/`GUARDIAN`) | Indicadores descritivos (média, mediana, mín/máx, faixas da política, taxa de aprovação), tendências por período, quebra por disciplina e relatório de qualidade de dados. Filtros opcionais: `classroomId`, `subjectId`, `academicPeriodId`, `publishedOnly`. |
| `GET /analytics/data-quality` | `MANAGER`, `TEACHER` (`403` para `STUDENT`/`GUARDIAN`) | Relatório dedicado de qualidade de dados (`completenessRatePercent`, `publicationRatePercent`, `missingScoreCount`, `unpublishedDraftCount`, `zeroScoreCount`, `smallSampleWarning`, `qualityStatus`, `warnings`). |
| `GET /analytics/students/{studentId}/trends` | `MANAGER`, `TEACHER` (turmas atribuídas), `STUDENT` (próprio ID), `GUARDIAN` (dependentes ativos) | Tendência de progresso individual por período (`IMPROVING`, `STABLE`, `DECLINING`, `BASELINE`) e desempenho por disciplina. Força `publishedOnly=true` para `STUDENT` e `GUARDIAN`. |

---

## 3. Regras de Cálculo (`LearningAnalyticsEngine`)

- **Faixas de desempenho**:
  - `abovePassingCount`: `score >= passingScore` (ex.: `>= 6.00`)
  - `recoveryRangeCount`: `recoveryThreshold <= score < passingScore` (onde `recoveryThreshold = max(0, passingScore - 2.00)`)
  - `belowRecoveryCount`: `score < recoveryThreshold`
- **Classificação de tendência entre períodos (`delta = mediaPeriodoAtual - mediaPeriodoAnterior`)**:
  - `BASELINE`: primeiro período com dados
  - `IMPROVING`: `delta >= +0.20`
  - `DECLINING`: `delta <= -0.20`
  - `STABLE`: `-0.20 < delta < +0.20`
- **Status de qualidade de dados (`qualityStatus`)**:
  - `INSUFFICIENT_DATA`: `gradedCount == 0`
  - `NEEDS_ATTENTION`: `missingScoreCount > 0` ou `unpublishedDraftCount > 0` ou `smallSampleWarning == true`
  - `GOOD`: `gradedCount >= 5`, sem notas ausentes (`null`) e sem rascunhos (`DRAFT`) pendentes

---

## 4. Painel Web Autorizado (`/analytics`)

Implementado em [AnalyticsPage.jsx](../frontend/src/pages/AnalyticsPage.jsx):
- **`MANAGER` / `TEACHER`**: filtros por turma, período letivo, disciplina e `publishedOnly`; cards de KPIs; barras acessíveis de distribuição (`role="progressbar"` com texto e percentual explícitos); tabela de tendência por período; tabela por disciplina; painel de qualidade de dados com avisos acionáveis.
- **`STUDENT` / `GUARDIAN`**: visualização de tendência individual via `/analytics/students/{studentId}/trends` (somente notas publicadas), respeitando o isolamento server-side (`403` para outros estudantes ou vínculos revogados).

---

## Explainable Early-Warning Indicators & False-Positive Guards (Sprint 35 — `#127`)

To support timely pedagogical intervention without stigmatizing students through opaque ML scores, `grade-service` defines `ExplainableEarlyWarningEvaluator` governed by strict transparency rules:
- **100% Verifiable DB Factors Only:** Every emitted factor (`MISSING_ASSIGNMENTS`, `ATTENDANCE_BELOW_75`, `DECLINING_TREND`, `RECOVERY_TRIGGER`) cites exact database evidence (`evidenceSource`), exact values, and thresholds — never black-box probabilities.
- **False-Positive Guards:** Unpublished `DRAFT` grades and `excused=true` evaluations are explicitly excluded and counted (`draftGradesIgnored`, `excusedGradesIgnored`) so incomplete teacher drafts or excused medical absences never label a student at risk.
- **Ban on Automated High-Impact Decisions:** `automatedDecisionAllowed` is unconditionally `false`. Early-warning signals are advisory prompts for educators only and never trigger automatic retention, failure, or external guardian notifications.
- **False-Positive Audit Protocol:** Pedagogical coordinators review triggered factors quarterly against resolved cases, tracking precision/false-alarm rates across school shifts and modalities (`ELEMENTARY`, `HIGH_SCHOOL`, `EJA`).
