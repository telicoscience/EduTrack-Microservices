# EduTrack — Cloud Deployment, Infrastructure as Code & FinOps (Sprint 26)

> **Parent Epic:** [#47 — Sprint 26: Cloud Deployment & Infrastructure as Code](https://github.com/telicoscience/EduTrack-Microservices/issues/47) | **Milestone:** [Milestone 3](https://github.com/telicoscience/EduTrack-Microservices/milestone/3) | **Priority:** `P1`  
> **Financial & Provisioning Guardrail:** **Zero paid cloud resources, domains, or AWS instances have been provisioned automatically.** All Terraform modules (`infra/terraform/`), hardened container manifests, HTTPS demo configs, FinOps budget templates, and CD workflows are validated offline and in CI, ready for explicit owner approval before running `terraform apply`.

---

## 1. Delivered Sprint 26 Architecture & Artifacts

| Task | Issue | Status | Key Deliverables |
| --- | --- | --- | --- |
| **Cloud Architecture ADR** | [#72](https://github.com/telicoscience/EduTrack-Microservices/issues/72) | **Implemented** | [ADR 0007](adr/0007-cloud-deployment-architecture.md) comparing single-VM EC2 + Docker Compose (consolidated 6-DB PostgreSQL 16) vs managed ECS/RDS vs EKS; RAM/CPU budget grounded in Sprint 29's measured `~1.48 GB` 7-JVM RSS; USD/BRL cost ceiling (**≤ USD 35/month**); one-command teardown |
| **Terraform IaC Baseline** | [#73](https://github.com/telicoscience/EduTrack-Microservices/issues/73) | **Implemented (Offline Validated)** | Modular `infra/terraform/` (`network`, `compute`, `finops`), least-privilege SG (80/443 only; SSH rejected for `0.0.0.0/0`; DB/RabbitMQ strictly private), IMDSv2 + encrypted `gp3` EBS + least-privilege SSM/S3 IAM, S3+DynamoDB remote state template (`backend.tf.example`), CI gate running `terraform fmt -check -recursive` + `terraform validate` |
| **Container Hardening** | [#74](https://github.com/telicoscience/EduTrack-Microservices/issues/74) | **Implemented** | All 7 Java Dockerfiles hardened with `-XX:MaxRAMPercentage=65.0 -XX:InitialRAMPercentage=30.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError` and `HEALTHCHECK`; `frontend/Dockerfile` hardened with `HEALTHCHECK` + `VITE_DEMO_BANNER` build arg; `docker-compose.full.yml` hardened with `mem_limit`, `cpus`, `condition: service_healthy`, `restart: unless-stopped`, and bounded `json-file` log rotation (`10m × 3`) |
| **Public Demo Environment** | [#75](https://github.com/telicoscience/EduTrack-Microservices/issues/75) | **Spec & Artifacts Ready (Live DNS/VM Pending Owner Approval)** | Consolidated `docker-compose.demo.yml` + `deploy/postgres/init-six-databases.sql` (zero public DB/RabbitMQ/service ports), hardened `deploy/nginx/edutrack-demo-https.conf` (TLS 1.2/1.3, HSTS, per-IP rate limiting, `403` on `/swagger-ui`, `/v3/api-docs`, `/rabbitmq`, `/actuator`, verified via `nginx -t`), idempotent `scripts/reset-demo-environment.sh`, and opt-in `VITE_DEMO_BANNER` in EduTrack Web |
| **Continuous Deployment** | [#76](https://github.com/telicoscience/EduTrack-Microservices/issues/76) | **Workflow Codified** | `.github/workflows/cd.yml` building immutable `sha-<shortsha>` / SemVer GHCR images, staging deploy with `/gateway/health` post-deploy probe & automatic rollback to `PREV_TAG`, and production promotion behind GitHub Environment `production` manual reviewer approval |
| **Cloud FinOps Guardrails** | [#77](https://github.com/telicoscience/EduTrack-Microservices/issues/77) | **Implemented** | Per-environment monthly cost table below, Terraform `aws_budgets_budget` alerting at **50% actual**, **80% forecasted**, and **100% forecasted** spend, optional EventBridge off-hours EC2 stop/start scheduler, and post-teardown idle-resource checklist in `infra/terraform/README.md` |

---

## 2. Container Image Footprint & Boot Profile (`#74`)

All 7 Spring Boot services use multi-stage builds (`eclipse-temurin:21-jdk-alpine` builder → non-root `eclipse-temurin:21-jre-alpine` runtime `USER edutrack`) and `frontend` builds with `node:22-alpine` → `nginx:1.27-alpine`:

| Container | Runtime Base Image | Typical Built Image Estimate | `mem_limit` | `cpus` | Healthcheck Endpoint |
| --- | --- | --- | ---: | ---: | --- |
| `identity-service` | `eclipse-temurin:21-jre-alpine` | ~235 MB (base ~170 MB + Spring Boot fat JAR ~65 MB) | `384m` | `0.50` | `http://127.0.0.1:8085/v3/api-docs` |
| `student-service` | `eclipse-temurin:21-jre-alpine` | ~235 MB | `384m` | `0.50` | `http://127.0.0.1:8081/v3/api-docs` |
| `classroom-service` | `eclipse-temurin:21-jre-alpine` | ~240 MB | `448m` | `0.50` | `http://127.0.0.1:8082/v3/api-docs` |
| `activity-service` | `eclipse-temurin:21-jre-alpine` | ~235 MB | `384m` | `0.50` | `http://127.0.0.1:8083/v3/api-docs` |
| `grade-service` | `eclipse-temurin:21-jre-alpine` | ~240 MB | `448m` | `0.50` | `http://127.0.0.1:8084/v3/api-docs` |
| `notification-service` | `eclipse-temurin:21-jre-alpine` | ~235 MB | `384m` | `0.50` | `http://127.0.0.1:8086/v3/api-docs` |
| `api-gateway` | `eclipse-temurin:21-jre-alpine` | ~225 MB | `320m` | `0.50` | `http://127.0.0.1:8080/gateway/health` |
| `frontend` | `nginx:1.27-alpine` | ~49 MB (base ~48 MB + Vite `dist/` ~0.64 MB) | `64m` | `0.25` | `http://127.0.0.1:80/` |
| `edge-https` | `nginx:1.27-alpine` | ~48 MB | `64m` | `0.25` | `nginx -t` |

> **Note on local runtime smoke measurement:** Full 8-image Docker build was skipped on the developer workstation (`98%` root disk utilization, `4.9 GiB` free) to preserve local volumes; container manifests (`docker-compose.full.yml`, `--profile https`, `docker-compose.demo.yml`) and Nginx TLS configs (`nginx -t`) are validated automatically, and full multi-image builds execute cleanly in GitHub Actions (`.github/workflows/cd.yml`).

---

## 3. FinOps Per-Environment Monthly Cost Sheet (`#77`)

| Environment | Compute Profile | Schedule | Est. Monthly Cost (USD) | Hard Ceiling (USD) | Notes |
| --- | --- | --- | ---: | ---: | --- |
| `local` | Developer workstation (`./scripts/edutrack.sh`) | On demand | **$0.00** | $0 | Zero cloud spend |
| `demo` (`demo.edutrack.telicooliveira.com.br`) | 1 × EC2 `t3.medium` + 30 GiB `gp3` + S3 backups | 12h/day Mon–Fri (`enable_off_hours_schedule=true`) | **~$20.02** | **$35.00** | Synthetic data only; nightly reset via `scripts/reset-demo-environment.sh` |
| `demo` (24/7 mode) | 1 × EC2 `t3.medium` + 30 GiB `gp3` + S3 backups | 24/7 | **~$33.40** | **$35.00** | Alerts fire at 50% ($17.50), 80% ($28.00), 100% ($35.00) |
| `staging` | 1 × EC2 `t3.medium` | Ephemeral / on-demand (`terraform apply` → test → `destroy`) | **~$3.00–$8.00** | **$15.00** | Destroy immediately after release verification |
| `prod` (future controlled pilot) | 1 × EC2 `t3.large` (8 GiB RAM) + encrypted off-host backups | 24/7 (pending Sprint 34 pilot charter & legal review) | **~$65.00** | **$80.00** | Not yet approved or provisioned |

---

## 4. Public Demo Go-Live Checklist (`demo.edutrack.telicooliveira.com.br`) — Owner Action Required

When the owner approves the monthly ceiling and decides to launch the live public demo:

1. **Provision host with Terraform:** Run `terraform plan` / `terraform apply` inside `infra/terraform/` with private `demo.tfvars` (configuring `budget_alert_emails` and `enable_off_hours_schedule`).
2. **Configure DNS:** Create an `A` record for `demo.edutrack.telicooliveira.com.br` pointing to Terraform output `public_ip`.
3. **Issue Let's Encrypt TLS certificate:** Obtain `fullchain.pem` and `privkey.pem` via Certbot (`/.well-known/acme-challenge/` is pre-wired on port 80) into `/opt/edutrack/deploy/certs/`.
4. **Configure GitHub Environments:** Create `staging` and `production` environments in GitHub repo settings, add `production` Required Reviewers, and set `STAGING_SSH_HOST`, `STAGING_SSH_USER`, `STAGING_SSH_PRIVATE_KEY` secrets.
5. **Schedule nightly synthetic reset:** Install a cron job on the demo host running `EDUTRACK_ENVIRONMENT=demo ./scripts/reset-demo-environment.sh --confirm-demo-reset` at `04:00 UTC`.
