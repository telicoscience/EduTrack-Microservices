# ADR 0007 — Cloud Deployment Architecture, Sizing & Monthly Cost Ceiling

- **Status:** Accepted (Awaiting explicit owner budget approval before running `terraform apply`)
- **Date:** 2027-01-01
- **Related Issues:** [#47](https://github.com/telicoscience/EduTrack-Microservices/issues/47), [#72](https://github.com/telicoscience/EduTrack-Microservices/issues/72), [#73](https://github.com/telicoscience/EduTrack-Microservices/issues/73), [#75](https://github.com/telicoscience/EduTrack-Microservices/issues/75), [#77](https://github.com/telicoscience/EduTrack-Microservices/issues/77)

---

## 1. Context & Empirical Resource Baseline

EduTrack comprises **7 Spring Boot 3.5 (Java 21) microservices**, **6 logical PostgreSQL 16 databases**, **RabbitMQ 3**, and an **Nginx-served React SPA**. During Sprint 29 controlled load testing ([`docs/quality-engineering-roadmap.md`](../quality-engineering-roadmap.md) §8), the full 7-JVM stack measured **`~1.48 GB` combined RSS** under `89.74 req/s` synthetic peak traffic.

As a solo-maintained educational and portfolio project, the public demonstration deployment (`demo.edutrack.telicooliveira.com.br`) must stay **financially predictable (≤ USD 35/month ceiling)**, **reproducible via Terraform**, and **tear-downable with one command (`terraform destroy`)**.

---

## 2. Architecture Options Compared

| Dimension | Option A: Single EC2 (`t3.medium` / `t3.large`) + Docker Compose + Consolidated PostgreSQL 16 (6 Logical DBs) | Option B: Managed AWS ECS Fargate (7 services) + RDS PostgreSQL + Amazon MQ + ALB | Option C: Managed Kubernetes (EKS) |
| --- | --- | --- | --- |
| **Compute & RAM** | `t3.medium` (2 vCPU, 4 GiB RAM + 2 GiB swap) for public demo; `t3.large` (2 vCPU, 8 GiB RAM) for controlled pilot | 7 × 0.5 vCPU / 1 GiB Fargate tasks + `db.t4g.small` RDS + `mq.t3.micro` + ALB | EKS control plane + 2 × `t3.medium` nodes + RDS + ALB |
| **Logical DB isolation** | **Preserved** — 6 distinct databases + 6 distinct PostgreSQL roles on 1 PG16 server (`docker-compose.demo.yml`) | Preserved (6 logical DBs on 1 RDS instance) | Preserved |
| **Est. Monthly Cost (24/7, `us-east-1`)** | **~USD 33.40/mo** (~BRL 195/mo at 5.85 BRL/USD) — *or ~USD 18.50/mo (~BRL 108/mo) with 12h/day schedule* | **~USD 195–240/mo** (~BRL 1,140–1,400/mo) | **~USD 260–320/mo** (~BRL 1,520–1,870/mo) |
| **Operational complexity** | **Low** — matches local `docker-compose.full.yml` directly; SSM Session Manager access; zero control-plane tax | High — IAM task roles, target groups, VPC NAT gateways (+$32/mo alone), MQ broker patching | Very high — unjustifiable for 1 developer |
| **Teardown speed** | **Single command** (`terraform destroy`, ~3 min, $0 residual when verified) | Slow & prone to orphaned NAT/ALB/RDS snapshots | Slow & high risk of residual EKS/ELB bills |

### Detailed Monthly Cost Breakdown — Option A (`us-east-1`, Public Demo Ceiling: **USD 35/month**)

| AWS Resource | Specification | 24/7 Monthly (USD) | Scheduled 12h/day (USD) | Notes |
| --- | --- | ---: | ---: | --- |
| EC2 Compute | `t3.medium` (2 vCPU, 4 GiB RAM, Linux) | $30.37 | $15.19 | Fits 7 capped JVMs + consolidated PG16 + RabbitMQ + Nginx |
| EBS Storage | `30 GiB gp3` encrypted (OS + Docker + DB data + local staging) | $2.40 | $2.40 | Always billed even when EC2 is stopped |
| Route 53 / DNS | 1 hosted zone (`telicooliveira.com.br` or external DNS CNAME) | $0.50 | $0.50 | $0.00 if DNS managed externally (Cloudflare/registrar) |
| Encrypted S3 Backups | `< 5 GiB` Standard / IA (14-day rolling encrypted dumps) | $0.13 | $0.13 | Lifecycle expiry after 30 days |
| Elastic IP | Attached to running EC2 | $0.00* | $1.80* | *AWS charges $0.005/hr (~$3.60/mo) for unattached/idle EIPs; release on teardown |
| **Total Estimated** | — | **~$33.40/mo** | **~$20.02/mo** | **Within USD 35/month budget cap** |

---

## 3. Memory & CPU Budget (Containerized Demo Stack on 4 GiB Host)

| Container | JVM / Engine Cap | Docker `mem_limit` | Docker `cpus` |
| --- | --- | ---: | ---: |
| `identity-service` | `-XX:MaxRAMPercentage=65.0` | `384m` | `0.50` |
| `student-service` | `-XX:MaxRAMPercentage=65.0` | `384m` | `0.50` |
| `classroom-service` | `-XX:MaxRAMPercentage=65.0` | `448m` | `0.50` |
| `activity-service` | `-XX:MaxRAMPercentage=65.0` | `384m` | `0.50` |
| `grade-service` | `-XX:MaxRAMPercentage=65.0` | `448m` | `0.50` |
| `notification-service` | `-XX:MaxRAMPercentage=65.0` | `384m` | `0.50` |
| `api-gateway` | `-XX:MaxRAMPercentage=65.0` | `320m` | `0.50` |
| `postgres` (consolidated 6 logical DBs) | `shared_buffers=128MB` | `384m` | `0.50` |
| `rabbitmq` | `vm_memory_high_watermark=0.6` | `256m` | `0.25` |
| `frontend` + `edge-https` (Nginx) | Static SPA + TLS proxy | `128m` | `0.25` |
| **Combined Hard Ceiling** | — | **3,520m (3.44 GiB)** | Shared 2 vCPU |

> **Why single consolidated PostgreSQL 16 in demo only:** Running 6 separate `postgres:16` containers consumes 6× shared buffers and OS page cache overhead. Consolidating into 1 PostgreSQL 16 server hosting 6 distinct databases (`identity_db`, `student_db`, `classroom_db`, `activity_db`, `grade_db`, `notification_db`) with 6 separate credentials preserves strict **database-per-service** isolation while saving ~500 MB RAM.

---

## 4. Network Architecture & Environment Boundaries

```mermaid
flowchart LR
    Internet((Internet<br/>HTTPS 443 / HTTP 80)) --> SG["AWS Security Group<br/>Allow ONLY 80, 443<br/>(Admin via SSM / restricted CIDR)"]
    SG --> Edge["edge-https (Nginx TLS 1.2/1.3)<br/>Rate Limit + HSTS<br/>Blocks /swagger-ui, /rabbitmq, /actuator"]
    Edge --> FE["frontend (React SPA :80)"]
    Edge --> GW["api-gateway (:8080)"]
    subgraph InternalDocker["Private Docker Bridge Network (Zero Public Ports)"]
      GW --> SVC["6 Domain Microservices (:8081..:8086)"]
      SVC --> PG[("PostgreSQL 16 (:5432)<br/>6 Isolated Logical DBs")]
      SVC --> MQ["RabbitMQ (:5672)<br/>Management UI NOT exposed"]
    end
```

- **Environment separation:** `local` (developer laptop), `staging` (pre-release verification, off-hours stop), `demo` (`demo.edutrack.telicooliveira.com.br`, strictly synthetic data + daily reset + demo banner), and `prod` (future controlled pilot, requires `t3.large` or managed RDS + legal/DPO review per `#70`).

---

## 5. Decision & Justification for Deferring Kubernetes

We **select Option A** (single EC2 + hardened Docker Compose + consolidated 6-DB PostgreSQL 16, codified in `infra/terraform/`) for the public demonstration environment and **explicitly defer Kubernetes (EKS)** and managed ECS/RDS until multi-school production scale justifies > $200/month recurring cloud overhead.

## 6. One-Command Teardown Guarantee

Every cloud resource is managed strictly in `infra/terraform/` with `Project = "edutrack"` tags:

```bash
cd infra/terraform
terraform destroy -var-file=demo.tfvars
```

After `terraform destroy`, follow the Idle-Resource Checklist in `infra/terraform/README.md` to confirm **0** unattached EBS volumes, **0** unattached Elastic IPs, **0** forgotten EBS snapshots, and **0** stale GHCR image tags.
