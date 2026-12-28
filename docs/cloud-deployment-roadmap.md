# EduTrack — Cloud Deployment & Infrastructure as Code Roadmap (Sprint 26)

> **Parent Epic:** [#47 — Sprint 26: Cloud Deployment & Infrastructure as Code](https://github.com/telicoscience/EduTrack-Microservices/issues/47) | **Milestone:** [Milestone 3](https://github.com/telicoscience/EduTrack-Microservices/milestone/3) | **Priority:** `P1`  
> **Financial & Provisioning Guardrail:** **No cloud resources, domains, managed databases, or paid services have been provisioned during this planning phase.** Every cloud deployment decision requires explicit owner cost review and budget guardrails (`#77`) prior to provisioning.

---

## 1. Current Implementation (Verified on `main`)

- **Local & Full Dockerization (Sprint 12)**:
  - `docker-compose.yml`: 6 PostgreSQL 16 databases (`5433`–`5438`) + RabbitMQ 3 (`5672`/`15672`).
  - `docker-compose.full.yml`: Full containerized stack including multi-stage non-root Dockerfiles for all 7 Java services (`identity`, `student`, `classroom`, `activity`, `grade`, `notification`, `api-gateway`) and Nginx-served `frontend`, plus an optional `--profile https` TLS reverse proxy (`deploy/nginx/edutrack-https.conf`).
- **Verified Limitations**:
  - No cloud architecture ADR or monthly cost comparison.
  - No Terraform (`infra/`) definitions, state management, IAM least-privilege policies, or teardown automation.
  - Containers lack standardized health checks across all 7 services (dependent on Sprint 27 `#78`), explicit CPU/memory limits, and image-size optimization checks.
  - No public demonstration environment, automated demo data reset, or staging CD workflow with rollback.

---

## 2. Planned Workstreams (Sprint 26)

| Task | Issue | Priority | SP | Focus & Key Guardrails |
| --- | --- | --- | --- | --- |
| **Cloud Architecture Decision (ADR)** | [#72](https://github.com/telicoscience/EduTrack-Microservices/issues/72) | P1 | 3 | Compare single-instance EC2 + Docker Compose vs ECS/Fargate + RDS; quantify RAM/CPU footprint of 7 JVMs + 6 Postgres DBs + RabbitMQ; evaluate demo consolidation (e.g., 1 PostgreSQL instance hosting 6 logical isolated databases to control cost while preserving logical DB-per-service isolation); document teardown procedure |
| **Terraform IaC Baseline** | [#73](https://github.com/telicoscience/EduTrack-Microservices/issues/73) | P1 | 8 | Structured `infra/` modules (provider, VPC/subnet/security groups, compute, storage, least-privilege IAM, remote state backend strategy); `terraform fmt -check` and `terraform validate` in CI; reproducible `apply` and `destroy` guide |
| **Container Deployment Hardening** | [#74](https://github.com/telicoscience/EduTrack-Microservices/issues/74) | P1 | 5 | Audit all 8 Dockerfiles, measure image sizes, add `HEALTHCHECK` definitions, set JVM `-XX:MaxRAMPercentage` and container CPU/memory limits, verify startup dependency ordering, externalize runtime configuration |
| **Public Demo Environment** | [#75](https://github.com/telicoscience/EduTrack-Microservices/issues/75) | P1 | 5 | Evaluate `demo.edutrack.telicooliveira.com.br` (DNS, TLS/Let's Encrypt via reverse proxy, isolated demo accounts, realistic synthetic data, scheduled demo reset, blocked public access to RabbitMQ UI/DB ports, outbound notification/email disabled) |
| **Continuous Deployment Pipeline** | [#76](https://github.com/telicoscience/EduTrack-Microservices/issues/76) | P1 | 5 | Staging deploy workflow triggered only after CI passes, container image tagging & registry strategy, post-deploy smoke checks, documented manual approval gate, tested rollback procedure |
| **FinOps & Cost Controls** | [#77](https://github.com/telicoscience/EduTrack-Microservices/issues/77) | P1 | 2 | Hard monthly budget ceiling, AWS/cloud billing alerts at 50%/80%/100%, scheduled night/weekend stop for non-demo environments, zero-cost teardown verification |

---

## 3. Mandatory Dependencies & Pending Decisions

- **Blocked by Security Profile Separation (`#69`)**: Public demo (`#75`) and staging CD (`#76`) cannot launch until `staging`/`prod` profiles strip development fallbacks and enforce externalized secrets.
- **Pending Owner Decisions**:
  1. Preferred cloud region and monthly budget ceiling for the portfolio demonstration environment (`#72`, `#77`).
  2. Whether the public demo consolidates the 6 PostgreSQL containers into 6 logical databases on a single managed/containerized PostgreSQL server to stay within solo-developer memory/cost budgets while preserving schema and credential isolation per service.
  3. Domain ownership and DNS provider workflow for `demo.edutrack.telicooliveira.com.br` (`#75`).
