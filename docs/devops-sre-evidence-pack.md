# EduTrack — DevOps & SRE Operational Evidence Pack

> **Tracked Issue:** [#133 — Portfolio 04: DevOps and SRE evidence pack](https://github.com/telicoscience/EduTrack-Microservices/issues/133) | **Parent Epic:** [#57 — Developer Portfolio & Engineering Evidence](https://github.com/telicoscience/EduTrack-Microservices/issues/57)  
> **Scope:** Curated, verifiable index of Infrastructure as Code, CI/CD pipelines, observability dashboards, SLOs/runbooks, real incident post-mortems, timed disaster-recovery drills, and controlled k6 load-test baselines generated across Sprints 24–29 and Epic `#138`.  
> **Security Hygiene Guarantee:** Zero production secrets, zero credentials, zero internal host IPs, and zero real student PII appear in any linked artifact.

---

## 1. Deployment Topology & Container Architecture

EduTrack maintains four cleanly separated Docker Compose topologies plus Terraform IaC:

| Topology / Artifact | Path | Purpose & Hardening Highlights |
| --- | --- | --- |
| Local DB + Broker | [`docker-compose.yml`](../docker-compose.yml) | 6 isolated `postgres:16` instances (`:5433`–`:5438`) + `rabbitmq:3-management` (`:5672`, `:15672`) |
| Full Local + HTTPS Edge | [`docker-compose.full.yml`](../docker-compose.full.yml) | All 7 Spring Boot services + React SPA + optional `--profile https` Nginx TLS termination ([`deploy/nginx/edutrack-https.conf`](../deploy/nginx/edutrack-https.conf)) |
| Cloud Public Demo Stack | [`docker-compose.demo.yml`](../docker-compose.demo.yml) | Hardened memory-capped containers (`3,520m` combined ceiling on 4 GiB EC2), 1 consolidated PostgreSQL 16 hosting 6 isolated logical DBs, non-root runtime, blocks `/swagger-ui`, `/actuator`, `/rabbitmq` at edge ([`deploy/nginx/edutrack-demo-https.conf`](../deploy/nginx/edutrack-demo-https.conf)) |
| SRE Observability Stack | [`docker-compose.observability.yml`](../docker-compose.observability.yml) | Prometheus, Grafana (`:3000`), Alertmanager, Loki, Promtail, Tempo (OpenTelemetry traces) |
| Edge Deployment Guide | [`deploy/README.md`](../deploy/README.md) | TLS/HTTPS setup, environment profile guardrails, and daily demo reset procedure ([`scripts/reset-demo-environment.sh`](../scripts/reset-demo-environment.sh)) |

---

## 2. Infrastructure as Code (Terraform & FinOps — Sprint 26)

Codified under [`infra/terraform/`](../infra/terraform/) per [ADR 0007](adr/0007-cloud-deployment-architecture.md) (targeting **≤ USD 35/month** for `demo.edutrack.telicooliveira.com.br` with one-command `terraform destroy`):

- **Root & State Blueprint:** [`infra/terraform/main.tf`](../infra/terraform/main.tf), [`variables.tf`](../infra/terraform/variables.tf), [`outputs.tf`](../infra/terraform/outputs.tf), [`versions.tf`](../infra/terraform/versions.tf), [`backend.tf.example`](../infra/terraform/backend.tf.example), [`infra/terraform/README.md`](../infra/terraform/README.md)
- **Network Module:** [`infra/terraform/modules/network/main.tf`](../infra/terraform/modules/network/main.tf) — VPC, subnet, Security Group allowing strictly ports `80`/`443` publicly while keeping DB/broker/service ports private.
- **Compute Module:** [`infra/terraform/modules/compute/main.tf`](../infra/terraform/modules/compute/main.tf) — `t3.medium` EC2 + encrypted `gp3` EBS + least-privilege IAM instance profile (SSM Session Manager + encrypted S3 backup prefix only).
- **FinOps Guardrails Module:** [`infra/terraform/modules/finops/main.tf`](../infra/terraform/modules/finops/main.tf) — AWS Budgets alerts (`50%`, `80%`, `100%` of USD 35/mo ceiling) and teardown verification checklist.
- **Honest Deployment Status:** IaC is formatted, validated, and documented; `terraform apply` intentionally awaits explicit owner cloud-budget approval ([#75](https://github.com/telicoscience/EduTrack-Microservices/issues/75), [#139](https://github.com/telicoscience/EduTrack-Microservices/issues/139)).

---

## 3. CI/CD Pipelines & Verified GitHub Actions Evidence

### Continuous Integration — [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) (17 Parallel Jobs)
- **7 Backend Matrix Jobs (`backend-tests`):** Java 21 Temurin, Maven dependency cache, bounded 3-attempt exponential retry strictly on `dependency:go-offline` for HTTP 429, deterministic `./mvnw test` (no retry), and automated OpenAPI 3.x breaking-change diff (`scripts/check-openapi-contracts.py` against `docs/contracts/openapi/` — 92 paths, 99 schemas).
- **6 Real-Infrastructure Integration Jobs (`testcontainers-integration`):** Real PostgreSQL 16 + RabbitMQ 3 containers validating all 16 Flyway SQL migrations under `ddl-auto=validate`, concurrent locking, `503` rollbacks, and DLQ routing.
- **Web, Mobile, Browser & Scripts Gates:** ESLint + unit tests + Vite build + i18n parity (`frontend-web`), Expo lint + tests (`boletim-mobile`), Playwright Chromium journeys + `@axe-core/playwright` WCAG 2.2 AA reflow (`web-e2e-and-a11y`), ShellCheck + `scripts/test-edutrack.sh` + `scripts/test-openapi-contracts.py` (`docker-and-scripts`).

### Continuous Delivery — [`.github/workflows/cd.yml`](../.github/workflows/cd.yml)
- Multi-stage GHCR container publishing pinned by immutable SHA digest, manual staging/demo promotion gate, and documented rollback by image digest.

### Verified Recent `main` CI Runs (17/17 Green)

| Milestone / Merge | Merge Commit | Verified GitHub Actions Run | Result |
| --- | :---: | --- | :---: |
| Sprint 34 — Controlled Educational Pilot | `8307e26` | [Run 53290149652](https://github.com/telicoscience/EduTrack-Microservices/actions/runs/53290149652) | **17/17 passed** |
| Sprint 35 — Applied Educational AI Governance | `48423b6` | [Run 53290495667](https://github.com/telicoscience/EduTrack-Microservices/actions/runs/53290495667) | **17/17 passed** |
| Epic `#138` — Education Network Capabilities | `c6f8148` | [Run 53292869179](https://github.com/telicoscience/EduTrack-Microservices/actions/runs/53292869179) | **17/17 passed** |

---

## 4. Observability Dashboards, Alerts & SLOs (Sprint 27)

All observability assets are versioned as code and validated automatically by [`scripts/validate-observability.py`](../scripts/validate-observability.py):

| Layer | Versioned Artifacts | Notes |
| --- | --- | --- |
| **Grafana Dashboards (7 as code)** | [`01-platform-overview.json`](../observability/grafana/dashboards/01-platform-overview.json) · [`02-microservice-health.json`](../observability/grafana/dashboards/02-microservice-health.json) · [`03-api-performance.json`](../observability/grafana/dashboards/03-api-performance.json) · [`04-database-health.json`](../observability/grafana/dashboards/04-database-health.json) · [`05-rabbitmq-operations.json`](../observability/grafana/dashboards/05-rabbitmq-operations.json) · [`06-infrastructure-utilization.json`](../observability/grafana/dashboards/06-infrastructure-utilization.json) · [`07-academic-workflow-performance.json`](../observability/grafana/dashboards/07-academic-workflow-performance.json) | Covers RED metrics, HikariCP pools, RabbitMQ queue/DLQ depth, zero-PII custom counters (`edutrack_grades_submitted_total`, `edutrack_attendance_saved_total`, `edutrack_outbox_relayed_total`) |
| **Prometheus & Alertmanager** | [`prometheus.yml`](../observability/prometheus/prometheus.yml) · [`alerts.yml`](../observability/prometheus/alerts.yml) · [`alertmanager.yml`](../observability/alertmanager/alertmanager.yml) | Scrapes `/actuator/prometheus` across all 7 services with high-error-rate, latency, DLQ, and outbox-backlog rules |
| **Structured Logs & Traces** | [`loki-config.yml`](../observability/loki/loki-config.yml) · [`promtail-config.yml`](../observability/promtail/promtail-config.yml) · [`tempo-config.yml`](../observability/tempo/tempo-config.yml) | JSON logs with `X-Correlation-Id` / MDC trace propagation; zero CPF or raw tokens logged |
| **SLOs & Error Budgets** | [`docs/sre-slos-and-error-budgets.md`](sre-slos-and-error-budgets.md) | Separates measured local k6 baseline, proposed pilot SLOs (`>= 99.5%`, `p95 <= 500 ms`), and post-pilot production targets (`>= 99.9%`) |
| **Observability Guide** | [`docs/observability-roadmap.md`](observability-roadmap.md) | Startup commands, PromQL queries, and local verification guide (`http://localhost:3000`) |

> **Monitoring Capture Note:** Live Grafana UI screenshots are captured against the running local stack (`docker compose -f docker-compose.observability.yml up -d`) or once public demo hosting (`#75`) is approved; all 7 JSON dashboard definitions and alert rules are live and schema-validated in this repository today.

---

## 5. Incident Post-Mortems & Operational Runbooks

- **Blameless Post-Mortem (Real CI Incident):** [`docs/postmortems/2026-12-maven-central-http-429.md`](postmortems/2026-12-maven-central-http-429.md) (plus reusable [`template.md`](postmortems/template.md)).
- **Operational Runbooks ([`docs/runbooks/README.md`](runbooks/README.md)):**
  1. [`gateway-503-and-service-crash.md`](runbooks/gateway-503-and-service-crash.md)
  2. [`database-down-and-pool-exhaustion.md`](runbooks/database-down-and-pool-exhaustion.md)
  3. [`rabbitmq-dlq-and-outbox-backlog.md`](runbooks/rabbitmq-dlq-and-outbox-backlog.md)
  4. [`jwt-auth-failure-and-lockout-spike.md`](runbooks/jwt-auth-failure-and-lockout-spike.md)
- **Automated Incident Drill Script:** [`scripts/sre-incident-drill.sh`](../scripts/sre-incident-drill.sh).

---

## 6. Disaster Recovery & Timed Restore Drill Evidence (Sprint 28)

Full plan and measured run logs live in [`docs/disaster-recovery-plan.md`](disaster-recovery-plan.md):

| Verification Item | Script / Artifact | Verified Result (2027-01-01, PostgreSQL 16) |
| --- | --- | --- |
| Encrypted 6-DB Backup | [`scripts/backup-postgres.sh`](../scripts/backup-postgres.sh) | **2 seconds** — OpenSSL AES-256-CBC + PBKDF2 (`200,000` iters), `SHA256SUMS` + `manifest.json`, refuses plaintext/in-dir keys |
| Disposable 6-DB Restore Drill | [`scripts/restore-drill.sh`](../scripts/restore-drill.sh) | **6 seconds** — ephemeral `postgres:16` container (`--disposable` required), 11 core/audit tables restored, **0 orphans** |
| End-to-End DR Pipeline Test | [`scripts/test-dr-pipeline.sh`](../scripts/test-dr-pipeline.sh) | Passed positive restore, negative unreachable-DB `BACKUP_ALERT` JSON emission, and negative orphan detection |
| Read-Only Data Reconciliation | [`scripts/reconcile-academic-data.sh`](../scripts/reconcile-academic-data.sh) | Enforces `default_transaction_read_only=on`; detects orphaned cross-service IDs, overbooking, and missing `grade_history` |
| RPO / RTO Targets | [`docs/disaster-recovery-plan.md`](disaster-recovery-plan.md) §4 | **RPO ≤ 24h** (≤ 6h term-closure peak) · **RTO ≤ 30 min** (single-VM Docker Compose recovery) |

---

## 7. Controlled Performance & Load Baseline (k6 — Sprint 29 `#95`)

Reproducible load suite: [`perf/edutrack-load.js`](../perf/edutrack-load.js) & [`perf/README.md`](../perf/README.md) (localhost safety guard enforced unless `EDUTRACK_LOAD_AUTHORIZED=yes`).

| Measured Metric (Isolated 4-Core / 7.5 GiB Host, 42.3s) | Observed Result | Source |
| --- | ---: | --- |
| Total HTTP Requests & Throughput | **3,797 reqs** (`89.74 req/s`) | [`docs/quality-engineering-roadmap.md`](quality-engineering-roadmap.md) §8 |
| Overall Latency (`p50` / `p95` / `p99`) | **`16.49 ms` / `102.32 ms` / `252.92 ms`** | 0/3,797 HTTP 5xx (`100%` gateway non-5xx) |
| Teacher Login (`POST /api/auth/login`, BCrypt 10) | `p95 = 376.97 ms` (`p99 = 611.77 ms`) | 100% `200 OK` |
| Grade Entry (`GET /grades` + `POST /grades/batch`) | `p95 = 58.20 ms` | 100% `200`/`207` |
| Daily Attendance (`PUT /daily` + `GET /grid`) | `p95 = 63.11 ms` | Identified 1.08% first-insert race (2/185) for follow-up upsert |
| Report Card Read (`GET /report-cards/student/{id}`) | `p95 = 95.18 ms` | 100% `200 OK`, `publishedOnly=true` |
| Combined 7-JVM Memory Footprint | **`~1.48 GB` RSS** | Informed [ADR 0007](adr/0007-cloud-deployment-architecture.md) container memory limits |

---

## 8. Reproducible Verification Command

Run the automated link and secret-hygiene verifier across the entire portfolio evidence pack:

```bash
python3 scripts/verify-portfolio-links.py
```
