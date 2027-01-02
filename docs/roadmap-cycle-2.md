# EduTrack — Development Cycle II Roadmap (Production Readiness, Reliability & Product Maturity)

> **Planning Status:** Planning baseline established on **2026-12-27** and reconciled on **2027-01-02** against `main` (`c6f8148`).  
> **Important:** Sprints 24–35 and Epic `#138` engineering deliverables are now **implemented and verified on `main`**; items requiring paid cloud hosting (`#75`, `#139`), physical mobile hardware (`#97`), real human usability/pilot sessions (`#99`, `#100`, `#103`, `#123`), or owner release sign-off (`#124`) remain explicitly open.

---

## 1. Executive Purpose & Positioning

Development Cycle I (Sprints 1–23, plus Boletim+ HCI hardening and Issue #44 stabilization) established the functional foundation of **EduTrack Web**, **Boletim+ Mobile**, and the **EduTrack Orbit** design language across seven Spring Boot microservices, six PostgreSQL 16 databases, and RabbitMQ.

Development Cycle II shifts focus from feature breadth to **engineering maturity, operational reliability, security/privacy readiness, empirical UX validation, and controlled pilot readiness**, while preserving our core product positioning:

> **"EduTrack — Less paperwork. More teaching."**

### Current Implementation vs. Cycle II Objectives

| Category | Current Implementation (Verified on `main`) | Cycle II Target State (Planned, Sprints 24–35) |
| --- | --- | --- |
| **Core Platform** | 7 Spring Boot 3.5 services (Java 21), 6 PostgreSQL 16 DBs, RabbitMQ, React 19 Web, Expo Mobile | Hardened baseline, versioned migrations, repeatable cloud demo, full observability |
| **Security & Privacy** | Stateless HS256 JWT, RBAC/ownership checks, LGPD CPF masking, grade audit history | Profile-separated production config, account lifecycle, session revocation, LGPD governance & legal-review readiness |
| **Reliability & Data** | Hibernate `ddl-auto=update`, direct RabbitMQ publishing, H2-backed automated tests | Flyway/Liquibase migrations, encrypted backups + tested restores, RPO/RTO runbooks, Transactional Outbox evaluation, Testcontainers |
| **Observability** | Actuator only in `api-gateway`; plain text logs; no Prometheus/Grafana/Loki/OTel | Actuator probes across all 7 services, Micrometer/Prometheus, Grafana dashboards as code, Loki JSON logs, OTel tracing, SLOs |
| **Product Maturity** | Synthetic local testing, mixed `pt-BR`/`en-US` copy, online-only mobile, HTML/CSV reports | Empirical usability studies, consolidated Orbit design system, `en-US`/`pt-BR`/`es` i18n, offline-first mobile sync, accessible institutional PDFs & controlled synthetic pilot |

---

## 2. Sprint 14 Reconciliation (Historical Preservation)

During Cycle I, **Sprint 14 — AI Exploration** ([Issue #11](https://github.com/telicoscience/EduTrack-Microservices/issues/11)) was formally reviewed and **DEFERRED** in [ADR 0002](adr/0002-ai-exploration-decision.md) and [docs/sprint-14-ai-exploration.md](sprint-14-ai-exploration.md) until Sprints 18–23 were completed and deterministic teacher workflows matured.

In Cycle II, historical Issue #11 and ADR 0002 are preserved unchanged. Future AI exploration is formally scheduled as **Sprint 35 — Applied Artificial Intelligence for Education** ([Milestone 12](https://github.com/telicoscience/EduTrack-Microservices/milestone/12), Epic [#56](https://github.com/telicoscience/EduTrack-Microservices/issues/56), `P3`), strictly gated behind privacy governance (#70), data reliability (#49), and pilot readiness (#55).

---

## 3. Master Cycle II GitHub Inventory

All 12 milestones, 14 Epics, 78 child issues (linked via native GitHub Sub-Issues), and 36 standardized labels are tracked live on GitHub.

| Track / Sprint | Milestone | Parent Epic | Child Issues | Checklist Tasks | Priority | Story Points | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **Sprint 24** — Engineering Audit & Technical Debt | [Milestone 1](https://github.com/telicoscience/EduTrack-Microservices/milestone/1) | [#45](https://github.com/telicoscience/EduTrack-Microservices/issues/45) | 7 (#59–#65) | 66 | P0 | 21 | Completed (Closed) |
| **Sprint 25** — Identity, Security & Privacy | [Milestone 2](https://github.com/telicoscience/EduTrack-Microservices/milestone/2) | [#46](https://github.com/telicoscience/EduTrack-Microservices/issues/46) | 6 (#66–#71) | 46 | P0 | 34 | Completed (Closed) |
| **Sprint 26** — Cloud Deployment & IaC | [Milestone 3](https://github.com/telicoscience/EduTrack-Microservices/milestone/3) | [#47](https://github.com/telicoscience/EduTrack-Microservices/issues/47) | 6 (#72–#77) | 47 | P1 | 28 | IaC, Hardening, CD & FinOps Complete — live AWS/DNS provisioning (`#75`) awaiting owner budget approval |
| **Sprint 27** — Observability, Monitoring & SRE | [Milestone 4](https://github.com/telicoscience/EduTrack-Microservices/milestone/4) | [#48](https://github.com/telicoscience/EduTrack-Microservices/issues/48) | 7 (#78–#84) | 47 | P1 | 29 | Completed (Closed) |
| **Sprint 28** — Data Reliability & Disaster Recovery | [Milestone 5](https://github.com/telicoscience/EduTrack-Microservices/milestone/5) | [#49](https://github.com/telicoscience/EduTrack-Microservices/issues/49) | 6 (#85–#90) | 43 | P0 | 34 | Completed (Closed) |
| **Sprint 29** — Quality Engineering & Performance | [Milestone 6](https://github.com/telicoscience/EduTrack-Microservices/milestone/6) | [#50](https://github.com/telicoscience/EduTrack-Microservices/issues/50) | 7 (#91–#97) | 47 | P1 | 36 | Engineering Complete — `#97` awaiting owner physical Android QA |
| **Sprint 30** — HCI & User Research | [Milestone 7](https://github.com/telicoscience/EduTrack-Microservices/milestone/7) | [#51](https://github.com/telicoscience/EduTrack-Microservices/issues/51) | 9 (#98–#103, #182–#184) | 46 | P1 | 27+ | Engineering & Orbit Complete (`#98`, `#101`, `#102`, `#182`–`#184`) — `#99`/`#100`/`#103` awaiting human sessions (`N = 0`) |
| **Sprint 31** — Internationalization & Localization | [Milestone 8](https://github.com/telicoscience/EduTrack-Microservices/milestone/8) | [#52](https://github.com/telicoscience/EduTrack-Microservices/issues/52) | 5 (#104–#108) | 28 | P2 | 26 | Completed (Closed) |
| **Sprint 32** — Boletim+ Offline-First Experience | [Milestone 9](https://github.com/telicoscience/EduTrack-Microservices/milestone/9) | [#53](https://github.com/telicoscience/EduTrack-Microservices/issues/53) | 6 (#109–#114) | 38 | P1 | 39 | Completed (Closed; physical device QA tracked with `#97`) |
| **Sprint 33** — Academic Documents & Operations | [Milestone 10](https://github.com/telicoscience/EduTrack-Microservices/milestone/10) | [#54](https://github.com/telicoscience/EduTrack-Microservices/issues/54) | 5 (#115–#119) | 33 | P2 | 34 | Completed (Closed) |
| **Sprint 34** — Controlled Educational Pilot | [Milestone 11](https://github.com/telicoscience/EduTrack-Microservices/milestone/11) | [#55](https://github.com/telicoscience/EduTrack-Microservices/issues/55) | 5 (#120–#124) | 33 | P1 | 19 | Engineering & Synthetic Pack Complete (`#120`–`#122` closed) — `#123` (human pilot `N = 0`) & `#124` (`v1.0.0-rc.1` tag approval) open |
| **Sprint 35** — Applied AI for Education (reconciles S14) | [Milestone 12](https://github.com/telicoscience/EduTrack-Microservices/milestone/12) | [#56](https://github.com/telicoscience/EduTrack-Microservices/issues/56) | 5 (#125–#129) | 32 | P3 | 23 | Completed (Closed) |
| **Network Epic** — Education Network & Public-Sector Capabilities | Cross-cycle | [#138](https://github.com/telicoscience/EduTrack-Microservices/issues/138) | 10 (#139–#148) | — | P2 | — | `#140`–`#148` Closed — `#139` awaiting live HTTPS cloud hosting approval |
| **Parallel Track** — Developer Portfolio & Evidence | Cross-cycle | [#57](https://github.com/telicoscience/EduTrack-Microservices/issues/57) | 5 (#130–#134) | 40 | P1 | 19 | Delivered (`#130`, `#132`–`#134` Closed; `#131` script ready awaiting owner video recording) |
| **Discovery Backlog** — Product Strategy & Commercial | Unscheduled | [#58](https://github.com/telicoscience/EduTrack-Microservices/issues/58) | 2 (#135–#136) | 8 | P3 | 10 | Discovery (Open, unscheduled) |
| **Total** | **12 Milestones** | **15 Epics** | **88 Issues** | **542+ Tasks** | — | **379+ SP** | **Engineering Complete; Human/Cloud Gates Open** |

> **Capacity Note:** Story Points follow the Fibonacci scale (`1, 2, 3, 5, 8, 13`) as relative effort estimates for a solo maintainer with part-time availability supported by AI engineering assistants. No Story Point value is automatically converted into hours or calendar dates.

---

## 4. Critical Path & Dependency Graph

The dependency graph enforces non-negotiable engineering gates:

1. **Production security depends on environment separation** (`#69` → `#66`, `#67`, `#71`).
2. **Public deployment depends on security and cost review** (`#69`, `#72`, `#77` → `#73`, `#75`).
3. **Real-data deployment depends on privacy and recovery readiness** (`#70`, `#86`, `#87`, `#88` → `#120`).
4. **Observability depends on service instrumentation** (`#78` → `#79` → `#80`, `#83`, `#84`).
5. **Performance testing depends on reproducible environments** (`#74`, `#79`, `#91` → `#95`).
6. **Offline synchronization depends on conflict resolution** (`#109`, `#113` → `#111`, `#112`, `#114`).
7. **AI features depend on governance and data quality** (`#70`, `#90`, `#123` → `#125` → `#126`–`#129`).
8. **Educational pilot depends on production readiness** (`#45`, `#46`, `#47`, `#48`, `#49`, `#50`, `#51` → `#55`).

```mermaid
flowchart TD
    S24["Sprint 24 (#45)<br/>Audit, Launcher, CI & Baseline<br/>P0 · 21 SP"]
    S25["Sprint 25 (#46)<br/>Identity, Security & LGPD<br/>P0 · 34 SP"]
    S28["Sprint 28 (#49)<br/>Migrations, Backups, DR & Outbox<br/>P0 · 34 SP"]
    S26["Sprint 26 (#47)<br/>Cloud IaC, Demo & FinOps<br/>P1 · 28 SP"]
    S27["Sprint 27 (#48)<br/>Observability, SLOs & Runbooks<br/>P1 · 29 SP"]
    S29["Sprint 29 (#50)<br/>Testcontainers, E2E CI, k6 & a11y<br/>P1 · 36 SP"]
    S30["Sprint 30 (#51)<br/>HCI Research & Orbit System<br/>P1 · 27 SP"]
    S31["Sprint 31 (#52)<br/>i18n & Academic Localization<br/>P2 · 26 SP"]
    S32["Sprint 32 (#53)<br/>Boletim+ Offline-First Sync<br/>P1 · 39 SP"]
    S33["Sprint 33 (#54)<br/>Documents, PDF & Imports<br/>P2 · 34 SP"]
    S34["Sprint 34 (#55)<br/>Controlled Pilot & v1.0.0-rc.1<br/>P1 · 19 SP"]
    S35["Sprint 35 (#56)<br/>Applied AI (Reconciles S14)<br/>P3 · 23 SP"]
    PORT["Portfolio Track (#57)<br/>README, Video, Case Study & Prep<br/>P1 · 19 SP"]
    DISC["Discovery Backlog (#58)<br/>Commercial Validation Only<br/>P3 · 10 SP"]

    S24 --> S25
    S24 --> S28
    S25 --> S26
    S25 --> S28
    S26 --> S27
    S28 --> S29
    S26 --> S29
    S27 --> S29
    S24 --> S30
    S30 --> S31
    S25 --> S32
    S28 --> S32
    S28 --> S33
    S30 --> S33
    S26 --> S34
    S27 --> S34
    S28 --> S34
    S29 --> S34
    S30 --> S34
    S34 --> S35
    S25 --> S35
    S28 --> S35
    S24 -.-> PORT
    S26 -.-> PORT
    S27 -.-> PORT
    S34 -.-> DISC
```

---

## 5. Governance: Definition of Ready, Definition of Done & Branching

### Definition of Ready (DoR)
An issue may enter **Ready** only when:
- The problem is clearly identified with verifiable evidence.
- Scope and out-of-scope boundaries are explicit.
- Upstream/downstream dependencies are linked with real `#number` references.
- Acceptance criteria are objectively testable.
- Target source files are listed.
- Effort (Fibonacci Story Points), priority, and risk are estimated.
- Required Architectural Decision Records (ADRs) are identified.

### Definition of Done (DoD)
An implementation issue may enter **Done** only when:
- All acceptance criteria are objectively verified.
- Relevant automated tests (unit, integration, regression, E2E, a11y where applicable) pass.
- Regression and security/privacy implications have been reviewed.
- UI changes include updated synthetic-data screenshots.
- Relevant documentation and `docs/engineering-journal.md` are updated.
- CI passes on the Pull Request.
- The Pull Request is reviewed and merged into `main`.
- Validation evidence is attached to the issue or PR.

> **Strict Rule:** Merging this Cycle II planning Pull Request does **not** close any implementation issue (`#45`–`#136`).

### Branching & Commit Conventions (Future Implementation)
- `feature/<issue-number>-<short-description>`
- `fix/<issue-number>-<short-description>`
- `chore/<issue-number>-<short-description>`
- `docs/<issue-number>-<short-description>`
- `test/<issue-number>-<short-description>`
- `infra/<issue-number>-<short-description>`

All commit messages follow **Conventional Commits** in English (`feat(...)`, `fix(...)`, `chore(...)`, `docs(...)`, `test(...)`, `infra(...)`).

---

## 6. GitHub Project v2 Setup & Reproducible Fallback

### Verified Limitation
During automated Cycle II provisioning, the connected GitHub CLI OAuth token carried scopes `gist, read:org, repo, workflow` and **lacked the `project` / `read:project` scope** required by GitHub Projects v2 GraphQL APIs. Per repository governance rules, this limitation is reported transparently rather than worked around.

### Reproducible Fallback Commands
Once the repository owner refreshes local `gh` authentication with the `project` scope (`gh auth refresh -s project,read:project`), run the following idempotent commands to create the **"EduTrack — Production Readiness & Product Maturity"** board, configure all 7 workflow columns and 8 tracking fields, and attach all 92 Cycle II issues (`#45`–`#136`):

```bash
# 1. Authenticate with GitHub Projects v2 scope (interactive, run locally by owner)
gh auth refresh -h github.com -s project,read:project

# 2. Create the Project v2 board
PROJECT_NUM=$(gh project create \
  --owner telicoscience \
  --title "EduTrack — Production Readiness & Product Maturity" \
  --format json --jq '.number')

echo "Created Project #$PROJECT_NUM"

# 3. Create custom tracking fields (Status columns: Backlog, Ready, In Progress,
#    In Review, Testing, Blocked, Done — configure the 7 Status options in Project Settings UI)
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Sprint" --data-type TEXT
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Priority" --data-type SINGLE_SELECT --single-select-options "P0 — Critical,P1 — High,P2 — Medium,P3 — Low"
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Component" --data-type SINGLE_SELECT --single-select-options "backend,frontend,mobile,database,messaging,gateway,identity,devops,sre,ux,accessibility,analytics,documentation,product"
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Story Points" --data-type NUMBER
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Risk" --data-type SINGLE_SELECT --single-select-options "Low,Medium,High,Critical"
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Work Type" --data-type SINGLE_SELECT --single-select-options "feature,bug,technical-debt,refactoring,documentation,infrastructure,research,testing,security"
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Dependencies" --data-type TEXT
gh project field-create "$PROJECT_NUM" --owner telicoscience --name "Acceptance Status" --data-type SINGLE_SELECT --single-select-options "Not Started,Drafted,In Verification,Verified,Blocked"

# 4. Link repository and add all 92 Cycle II issues (#45..#136)
gh project link "$PROJECT_NUM" --owner telicoscience --repo telicoscience/EduTrack-Microservices
for num in $(seq 45 136); do
  gh project item-add "$PROJECT_NUM" --owner telicoscience \
    --url "https://github.com/telicoscience/EduTrack-Microservices/issues/${num}"
done
```

Configure the built-in `Status` field options in the GitHub Project UI to: `Backlog`, `Ready`, `In Progress`, `In Review`, `Testing`, `Blocked`, `Done`.

---

## 7. Related Planning Documents

- [Production Readiness Assessment](production-readiness.md)
- [Technical Debt Register](technical-debt-register.md)
- [Security Roadmap (Sprint 25)](security-roadmap.md)
- [Privacy & LGPD Readiness Roadmap (Sprint 25)](privacy-roadmap.md)
- [Cloud Deployment & IaC Roadmap (Sprint 26)](cloud-deployment-roadmap.md)
- [Observability & SRE Roadmap (Sprint 27)](observability-roadmap.md)
- [Disaster Recovery & Data Reliability Plan (Sprint 28)](disaster-recovery-plan.md)
- [Quality Engineering & Performance Roadmap (Sprint 29)](quality-engineering-roadmap.md)
- [HCI & Usability Research Plan (Sprint 30)](usability-research-plan.md)
- [Internationalization & Localization Roadmap (Sprint 31)](internationalization-roadmap.md)
- [Boletim+ Offline-First Roadmap (Sprint 32)](offline-first-roadmap.md)
- [Product Strategy & Commercial Discovery](product-strategy.md)
- [Developer Portfolio Roadmap](portfolio-roadmap.md)
- [Technical Interview & Learning Roadmap](learning-roadmap.md)
- [Dependency Health & Audit Baseline](dependency-health.md)
- [Education Network Management & Public-Sector Capabilities Epic (#138, Issues #139–#148)](https://github.com/telicoscience/EduTrack-Microservices/issues/138)
- [Engineering Journal](engineering-journal.md)
