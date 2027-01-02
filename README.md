# EduTrack Microservices

> **Less paperwork. More teaching.**

[![EduTrack CI](https://github.com/telicoscience/EduTrack-Microservices/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/telicoscience/EduTrack-Microservices/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![RabbitMQ 3](https://img.shields.io/badge/RabbitMQ-3-FF6600?logo=rabbitmq&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![Expo React Native](https://img.shields.io/badge/Expo-React%20Native-000020?logo=expo&logoColor=white)
![Terraform IaC](https://img.shields.io/badge/Terraform-IaC-7B42BC?logo=terraform&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)

EduTrack is an educational management and academic progress platform built with **Java 21, Spring Boot 3.5, Spring Cloud Gateway, PostgreSQL 16, RabbitMQ 3, React 19 (Vite), and React Native (Expo)**. It combines **EduTrack Web** (school administration, teacher workspace, attendance, gradebook, BNCC plans, accessible reports, and network oversight) with **Boletim+ Mobile** (offline-first companion for teachers, students, and guardians) on top of **seven Spring Boot microservices** with strict database-per-service ownership, Flyway migrations, Transactional Outbox messaging, full observability, and end-to-end automated verification.

[Product Vision](docs/product-vision.md) · [Architecture](docs/architecture.md) · [Architecture Case Study](docs/architecture-case-study.md) · [DevOps & SRE Evidence Pack](docs/devops-sre-evidence-pack.md) · [Demo Video Script](docs/demo-video-script.md) · [Portfolio Roadmap](docs/portfolio-roadmap.md) · [Interview Mastery Guide](docs/learning-roadmap.md) · [API Endpoints](docs/endpoints.md) · [Cycle II Roadmap](docs/roadmap-cycle-2.md) · [Changelog](CHANGELOG.md)

---

## Executive Summary

| Dimension | Verified State on `main` | Key Evidence |
| --- | --- | --- |
| **Microservices & Gateway** | 7 Spring Boot 3.5 services (Java 21): `api-gateway`, `identity`, `student`, `classroom`, `activity`, `grade`, `notification` | [docs/architecture.md](docs/architecture.md) · [service-boundaries.mmd](docs/diagrams/service-boundaries.mmd) |
| **Data Reliability** | 6 isolated PostgreSQL 16 databases, **16 Flyway SQL migrations** (`ddl-auto=validate`), AES-256-CBC backups + 6s disposable restore drill, Transactional Outbox (`grade-service`) | [docs/disaster-recovery-plan.md](docs/disaster-recovery-plan.md) · [ADR 0005](docs/adr/0005-database-migrations-flyway.md) · [ADR 0006](docs/adr/0006-transactional-outbox-pattern.md) |
| **Security & LGPD Privacy** | HS256 JWT + rotating refresh sessions + lockout policy, RBAC/ownership enforcement, CPF masking, access audit logs, LGPD export & anonymization | [docs/identity-and-access.md](docs/identity-and-access.md) · [docs/privacy-roadmap.md](docs/privacy-roadmap.md) · [SECURITY.md](SECURITY.md) |
| **Messaging & Events** | RabbitMQ Topic Exchange (`edutrack.events`), durable consumer idempotency (`eventId`), exponential retry + DLQ (`edutrack.notifications.dlq`) | [docs/messaging-and-notifications.md](docs/messaging-and-notifications.md) |
| **Clients & Accessibility** | **EduTrack Web** (`frontend/`, `en-US`/`pt-BR`/`es` i18n, Orbit design system, keyboard spreadsheet gradebook) + **Boletim+ Mobile** (`mobile/`, offline-first sync queue, family alerts) | [docs/orbit.md](docs/orbit.md) · [docs/boletim-plus-mobile.md](docs/boletim-plus-mobile.md) · [docs/offline-first-roadmap.md](docs/offline-first-roadmap.md) |
| **Observability & SRE** | Actuator probes across all 7 services, Micrometer/Prometheus, **7 Grafana dashboards**, Loki/Promtail, OpenTelemetry/Tempo, SLOs/Error Budgets & 4 incident runbooks | [docs/observability-roadmap.md](docs/observability-roadmap.md) · [docs/sre-slos-and-error-budgets.md](docs/sre-slos-and-error-budgets.md) · [docs/runbooks/README.md](docs/runbooks/README.md) |
| **Quality & Performance** | **17-job GitHub Actions CI**: JUnit 5, **6 Testcontainers PG16/RabbitMQ suites**, OpenAPI breaking-change diff (92 paths / 99 schemas), Playwright E2E + axe-core WCAG 2.2 AA, ShellCheck, **k6 load baseline (`102.32 ms` p95 at `89.74 req/s`)** | [.github/workflows/ci.yml](.github/workflows/ci.yml) · [docs/quality-engineering-roadmap.md](docs/quality-engineering-roadmap.md) |
| **Public-Sector & Network** | Multi-school demo dataset (`--profile network`), INEP Educacenso `2026-v1` export/validator, online pre-enrollment & waitlists, PDF/UA-1 official documents + verification code, Early Childhood BNCC/EJA, BNCC diagnostics, transport cross-checks & `< 75%` dropout dashboard | [docs/educacenso-inep-mapping.md](docs/educacenso-inep-mapping.md) · [ADR 0010](docs/adr/0010-accessible-pdf-generation.md) · [ADR 0012](docs/adr/0012-school-transport-attendance-integration.md) |

---

## Architecture

![EduTrack Target Architecture](docs/diagrams/architecture.png)

*Editable Mermaid sources: [service-boundaries.mmd](docs/diagrams/service-boundaries.mmd) · [academic-domain-er.mmd](docs/diagrams/academic-domain-er.mmd).*

### Microservices and Service Boundaries

| Service | Port | Database | Core Responsibility |
| --- | :---: | --- | --- |
| `api-gateway` | `8080` | Stateless | Spring Cloud Gateway WebMVC (`/api/*`), JWT passthrough, CORS, `X-Correlation-Id`, HSTS/security headers, `503` isolation |
| `identity-service` | `8085` | `identity_db` (`:5437`) | User accounts, BCrypt, rotating refresh sessions, lockout policy, HS256 JWT issuance (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN`), multi-school claims |
| `student-service` | `8081` | `student_db` (`:5433`) | Students, guardians, N:M `GuardianStudentRelationship`, CPF masking, CSV import audit, LGPD access audit logs, export & anonymization |
| `classroom-service` | `8082` | `classroom_db` (`:5434`) | Classrooms, subjects, academic periods, teachers, assignments, enrollments, pre-enrollment/waitlist/network transfer, school calendar, attendance, lesson journals, BNCC plans, Early Childhood/EJA, transport cross-check, Educacenso `2026-v1` & network dropout dashboard |
| `activity-service` | `8083` | `activity_db` (`:5435`) | Assessments/activities (`DRAFT`/`PUBLISHED`/`CLOSED`/`CANCELLED`), teacher scope enforcement, `activity.created` events |
| `grade-service` | `8084` | `grade_db` (`:5436`) | Versioned grading policies, `@Version` optimistic locking, `Idempotency-Key`, `207 Multi-Status` batch grades, `GradeHistory` audit, Transactional Outbox, Learning Analytics, explainable early-warning, BNCC diagnostics & PDF/UA-1 official school documents |
| `notification-service` | `8086` | `notification_db` (`:5438`) | Idempotent RabbitMQ consumer (`student.created`, `activity.created`, `grade.*`, `attendance.absent`), retry + DLQ, institutional announcements, user preferences & RBAC feed |

---

## Application Preview & Galleries

<p align="center">
  <img alt="EduTrack Web manager dashboard" src="screenshot/frontend-dashboard.png" width="900">
</p>

### EduTrack Web — Orbit Role Workspaces (Synthetic Fixtures)

| Workspace | Verified Browser Captures | Editable Figma Reference |
| --- | --- | --- |
| **Teacher — My Classes** | [Class List](screenshot/orbit/teacher.png) · [4-Term Spreadsheet Gradebook](screenshot/orbit/sprint30-gradebook-spreadsheet.png) · [School Calendar](screenshot/orbit/sprint30-calendar-month.png) | [Teacher flow](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-3) |
| **Student — My Grades** | [Subjects](screenshot/orbit/student.png) · [Activities](screenshot/orbit/activities.png) · [Printable Report Card](screenshot/orbit/sprint30-report-card.png) | [Student flow](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-184) |
| **Guardian — My Students** | [Web Dependent View](screenshot/orbit/guardian.png) · [A4 Print Preview](screenshot/orbit/sprint30-report-card-print-preview.png) · [Mobile List](screenshot/orbit/guardian-mobile.png) · [Mobile Report](screenshot/orbit/family-mobile.png) | [Guardian flow](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr?node-id=7-286) |
| **Manager — Administration** | [Sign In](screenshot/frontend-login.png) · [Dashboard](screenshot/frontend-dashboard.png) · [Classrooms](screenshot/frontend-classroom-details.png) · [Subjects](screenshot/frontend-subjects.png) · [Periods](screenshot/frontend-periods.png) · [Teachers](screenshot/frontend-teachers.png) · [Students](screenshot/frontend-students.png) · [API Status](screenshot/frontend-api-status.png) | [Full Figma file](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr) |

### Boletim+ Mobile — React Native + Expo (`mobile/`)

<p align="center">
  <img src="screenshot/boletim-plus-app/login.png" alt="Boletim+ Mobile login" width="170">
  <img src="screenshot/boletim-plus-app/teacher-classes.png" alt="Boletim+ teacher classes" width="170">
  <img src="screenshot/boletim-plus-app/teacher-grades.png" alt="Boletim+ teacher grade entry" width="170">
  <img src="screenshot/boletim-plus-app/student-subjects.png" alt="Boletim+ student subjects" width="170">
  <img src="screenshot/boletim-plus-app/guardian-dependents.png" alt="Boletim+ guardian dependents" width="170">
</p>

See [docs/orbit.md](docs/orbit.md), [docs/boletim-plus-mobile.md](docs/boletim-plus-mobile.md), [frontend/README.md](frontend/README.md), and [mobile/README.md](mobile/README.md) for complete screen walkthroughs and capture reproduction steps.

---

## Quick Start & Demonstration Guide

### Prerequisites

- **Java 21** (Temurin / OpenJDK 21), **Docker & Docker Compose**, **Node.js 22**, **Python 3.10+** (for synthetic seeding and contract/link scripts).

### 1. Configure Local Environment

```bash
cp .env.example .env
```

> Always use synthetic data locally over HTTP. Production profile enforcement (`SPRING_PROFILES_ACTIVE=prod`) fails fast if `APP_JWT_SECRET` is weak or demo seeding is left enabled. See [docs/security-roadmap.md](docs/security-roadmap.md).

### 2. Start Everything With One Command (`scripts/edutrack.sh`)

```bash
./scripts/edutrack.sh start --seed      # 6 PostgreSQL DBs + RabbitMQ + 7 Spring Boot services + Web (:5173) + Mobile Web (:8088) + synthetic data
./scripts/edutrack.sh status            # Inspect health across all services and databases
./scripts/edutrack.sh logs grade-service
./scripts/edutrack.sh stop              # Stop local app processes (preserves Docker volumes)
```

### 3. Synthetic Demo Profiles (`scripts/seed-demo-data.py`)

| Command | Scenario Populated (100% Synthetic, Idempotent) |
| --- | --- |
| `python3 scripts/seed-demo-data.py` | Default demo school (manager, teacher, students, guardians, activities, grades, attendance) |
| `python3 scripts/seed-demo-data.py --profile pilot` | Sprint 34 controlled pilot school: **104 students**, 5 teachers, 4 classrooms, 5 subjects, 4 bimesters, 35 guardians (incl. revoked & multi-dependent), `< 75%` alerts |
| `python3 scripts/seed-demo-data.py --profile network` | Epic #138 multi-school municipal network: **3 schools**, 4 secretariat/director accounts, 6 teachers, 6 classrooms, 36 students, 12 guardians |

### 4. Full Dockerized + HTTPS & Observability Stacks

```bash
# Full Dockerized stack with Nginx TLS/HTTPS edge termination (see deploy/README.md)
docker compose -f docker-compose.full.yml --profile https up -d --build

# Full SRE observability stack (Prometheus, Grafana :3000, Alertmanager, Loki, Tempo)
docker compose -f docker-compose.observability.yml up -d
```

### Live Public Demo Status

- **Target domain:** `demo.edutrack.telicooliveira.com.br` (codified in `infra/terraform/` and `docker-compose.demo.yml` under [ADR 0007](docs/adr/0007-cloud-deployment-architecture.md) with a **≤ USD 35/month** cost ceiling).
- **Current status:** **Not yet live.** Provisioning paid AWS compute/DNS resources intentionally waits for explicit repository-owner budget approval (tracked in [#75](https://github.com/telicoscience/EduTrack-Microservices/issues/75) and [#139](https://github.com/telicoscience/EduTrack-Microservices/issues/139)).

---

## Key Engineering Decisions (ADRs)

EduTrack records every major architectural decision with rejected alternatives and explicit trade-offs under [`docs/adr/`](docs/adr/):

- **[ADR 0001](docs/adr/0001-web-mobile-strategy.md):** Shared REST domain contracts across EduTrack Web and Boletim+ Mobile.
- **[ADR 0002](docs/adr/0002-ai-exploration-decision.md) & [ADR 0011](docs/adr/0011-applied-educational-ai-governance.md):** Disciplined deferral of AI in Sprint 14, followed by privacy-first governance (`app.ai.enabled=false` kill-switch, human-in-the-loop grading lock) in Sprint 35.
- **[ADR 0003](docs/adr/0003-session-and-revocation-strategy.md) & [ADR 0004](docs/adr/0004-multi-school-isolation.md):** Rotating refresh sessions with reuse detection + school-level authorization isolation.
- **[ADR 0005](docs/adr/0005-database-migrations-flyway.md) & [ADR 0006](docs/adr/0006-transactional-outbox-pattern.md):** Flyway versioned schemas (`ddl-auto=validate`) and Transactional Outbox in `grade-service` eliminating RabbitMQ dual-write loss.
- **[ADR 0007](docs/adr/0007-cloud-deployment-architecture.md):** Single EC2 `t3.medium` + consolidated 6-DB PostgreSQL 16 (`~$33.40/mo` 24/7) chosen over ECS Fargate (`~$200+/mo`) and EKS (`~$260+/mo`) with one-command `terraform destroy`.
- **[ADR 0008](docs/adr/0008-internationalization-architecture.md), [ADR 0009](docs/adr/0009-boletim-plus-offline-first.md), [ADR 0010](docs/adr/0010-accessible-pdf-generation.md), [ADR 0012](docs/adr/0012-school-transport-attendance-integration.md):** `en-US`/`pt-BR`/`es` i18n, offline-first mobile conflict resolution, tagged PDF/UA-1 institutional documents, and school transport attendance cross-checks.

---

## Automated Verification Commands

```bash
# Backend unit/slice tests + OpenAPI contract export (run per service)
(cd grade-service && ./mvnw -B -ntp test)

# Real PostgreSQL 16 & RabbitMQ 3 Testcontainers suite (requires Docker)
(cd notification-service && ./mvnw -B -ntp verify -Pintegration-tc -Dtest=NONE -Dsurefire.failIfNoSpecifiedTests=false)

# Frontend lint, unit tests, production build & i18n parity
(cd frontend && npm ci && npm run lint && npm test && npm run build && node ../scripts/check-i18n-parity.mjs)

# Boletim+ Mobile lint & unit tests
(cd mobile && npm ci && npm run lint && npm test)

# Disaster Recovery encrypted 6-DB backup + disposable restore drill
./scripts/test-dr-pipeline.sh

# Portfolio markdown link, image & secret audit
python3 scripts/verify-portfolio-links.py
```

---

## Honest Known Limitations & Open Human/Owner Gates

EduTrack deliberately avoids claiming unverified milestones as complete. The following items remain open pending real-world human execution or explicit owner approval:

1. **Public Cloud Hosting ([#75](https://github.com/telicoscience/EduTrack-Microservices/issues/75), [#139](https://github.com/telicoscience/EduTrack-Microservices/issues/139)):** Terraform IaC, FinOps budgets, and hardened Docker Compose are complete, but `terraform apply` awaits explicit owner approval for cloud spend.
2. **Physical Native Mobile Verification ([#97](https://github.com/telicoscience/EduTrack-Microservices/issues/97)):** Automated unit/lint/web-export checks pass on Linux CI, while Android/iOS physical-device testing (TalkBack/VoiceOver, hardware keyboards) requires owner hardware.
3. **Empirical Usability & Controlled Pilot Sessions ([#99](https://github.com/telicoscience/EduTrack-Microservices/issues/99), [#100](https://github.com/telicoscience/EduTrack-Microservices/issues/100), [#103](https://github.com/telicoscience/EduTrack-Microservices/issues/103), [#123](https://github.com/telicoscience/EduTrack-Microservices/issues/123)):** Research protocols, synthetic 104-student school, and zero-PII metric scripts are verified; human participant counts remain honestly recorded as `N = 0` until moderated sessions run.
4. **Release Candidate Tagging ([#124](https://github.com/telicoscience/EduTrack-Microservices/issues/124)):** [v1.0.0-rc.1-readiness.md](docs/releases/v1.0.0-rc.1-readiness.md) is ready; Git tag creation awaits explicit owner sign-off.
5. **Legal Compliance Disclaimer:** LGPD technical controls (masking, audit trails, export, anonymization, retention policies) and WCAG 2.2 AA automated axe-core checks are implemented, but formal legal LGPD compliance and WCAG certification require qualified legal/DPO and assistive-technology human review.

---

## Delivery Roadmap Summary

- **Cycle I — Functional Platform (Sprints 1–23):** **Completed** (Sprints 1–13 core microservices, web, Boletim+ mobile, RabbitMQ, API Gateway, analytics; Sprint 14 formally deferred via ADR 0002; Sprints 15–23 teacher workspace, attendance, lesson journal, BNCC plans, diary closure & accessible reports).
- **Cycle II — Production Readiness & Product Maturity (Sprints 24–35):** **Engineering Complete** across all 12 sprints (Audit/CI, Identity/LGPD, Cloud IaC/FinOps, Observability/SRE, Flyway/DR/Outbox, Testcontainers/Playwright/k6/axe-core, Orbit HCI, i18n, Offline-First Mobile, Accessible Institutional PDFs, Controlled Pilot Pack, Governed Applied AI). See [docs/roadmap-cycle-2.md](docs/roadmap-cycle-2.md).
- **Public-Sector & Education Network Capabilities ([Epic #138](https://github.com/telicoscience/EduTrack-Microservices/issues/138)):** **Implemented & Merged** (`#140`–`#148` closed; `#139` awaiting cloud hosting approval).
- **Developer Portfolio & Engineering Evidence ([Epic #57](https://github.com/telicoscience/EduTrack-Microservices/issues/57)):** Active documentation & verification track ([docs/portfolio-roadmap.md](docs/portfolio-roadmap.md) · [docs/learning-roadmap.md](docs/learning-roadmap.md)).
- **Commercial & ERP Discovery Backlog ([Epic #58](https://github.com/telicoscience/EduTrack-Microservices/issues/58)):** Unscheduled product discovery preserving *"Less paperwork. More teaching."* ([docs/product-strategy.md](docs/product-strategy.md)).

---

## Documentation Index

| Topic | Document |
| --- | --- |
| Full REST API Contracts & HTTP Examples | [docs/endpoints.md](docs/endpoints.md) |
| Academic Domain Model & ER Diagrams | [docs/academic-domain.md](docs/academic-domain.md) |
| Identity, RBAC, Sessions & Guardian Access | [docs/identity-and-access.md](docs/identity-and-access.md) · [docs/guardian-access-policy.md](docs/guardian-access-policy.md) |
| Messaging, RabbitMQ & Notifications | [docs/messaging-and-notifications.md](docs/messaging-and-notifications.md) |
| Cloud IaC, Container Hardening & FinOps | [docs/cloud-deployment-roadmap.md](docs/cloud-deployment-roadmap.md) · [infra/terraform/README.md](infra/terraform/README.md) |
| Observability, SLOs, Runbooks & Post-Mortems | [docs/observability-roadmap.md](docs/observability-roadmap.md) · [docs/sre-slos-and-error-budgets.md](docs/sre-slos-and-error-budgets.md) · [docs/runbooks/README.md](docs/runbooks/README.md) |
| Data Reliability, Flyway & Disaster Recovery | [docs/disaster-recovery-plan.md](docs/disaster-recovery-plan.md) · [docs/persistence.md](docs/persistence.md) |
| Quality, Testcontainers, OpenAPI Diff & k6 | [docs/quality-engineering-roadmap.md](docs/quality-engineering-roadmap.md) |
| Engineering Journal & Release Readiness | [docs/engineering-journal.md](docs/engineering-journal.md) · [docs/releases/v1.0.0-rc.1-readiness.md](docs/releases/v1.0.0-rc.1-readiness.md) |
