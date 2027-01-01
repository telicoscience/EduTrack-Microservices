# EduTrack — Observability, Monitoring & SRE Roadmap (Sprint 27)

> **Parent Epic:** [#48 — Sprint 27: Observability, Monitoring & SRE](https://github.com/telicoscience/EduTrack-Microservices/issues/48) | **Milestone:** [Milestone 4](https://github.com/telicoscience/EduTrack-Microservices/milestone/4) | **Priority:** `P1`  
> **Status:** Planned work.

---

## 1. Current State (Verified on `main`)

- **What exists today**:
  - `api-gateway` includes `spring-boot-starter-actuator` (`/actuator/health`) and propagates/generates `X-Correlation-Id` across `/api/*` routes.
  - EduTrack Web provides an `/api-status` page performing basic reachability checks.
- **Verified Gaps**:
  - **None** of the 6 domain services (`identity`, `student`, `classroom`, `activity`, `grade`, `notification`) have `spring-boot-starter-actuator`, liveness/readiness probes, or Micrometer registries.
  - No Prometheus scraping config, Grafana dashboards as code, structured JSON logging, Loki aggregation, or OpenTelemetry distributed tracing.
  - No defined SLIs/SLOs, error budgets, alert thresholds, operational runbooks, or blameless post-mortem template.

---

## 2. Planned SRE Workstreams (Sprint 27)

| Task | Issue | Priority | SP | Objective |
| --- | --- | --- | --- | --- |
| **Actuator Probes (All 7 Services)** | [#78](https://github.com/telicoscience/EduTrack-Microservices/issues/78) | P1 | 3 | Enable `/actuator/health/liveness` and `/actuator/health/readiness` across all 7 services, verify DB/RabbitMQ health indicators without exposing sensitive details publicly |
| **Micrometer & Prometheus Metrics** | [#79](https://github.com/telicoscience/EduTrack-Microservices/issues/79) | P1 | 5 | Expose `/actuator/prometheus` (internal-only) with JVM, HTTP latency/status, HikariCP pool, RabbitMQ queue/DLQ, and safe domain counters (e.g., grades saved, attendance recorded — zero PII tags) |
| **Grafana Dashboards as Code** | [#80](https://github.com/telicoscience/EduTrack-Microservices/issues/80) | P1 | 5 | Versioned JSON dashboards provisioned automatically for local/staging observability profile: API Gateway RED metrics, JVM/DB health, RabbitMQ/DLQ lag, and teacher workflow latency |
| **Structured JSON Logs & Loki** | [#81](https://github.com/telicoscience/EduTrack-Microservices/issues/81) | P1 | 5 | Structured JSON logback configuration across all 7 services propagating `X-Correlation-Id` via MDC, automated PII redaction filters (CPF, email, JWT, passwords), and Loki aggregation config |
| **OpenTelemetry Distributed Tracing** | [#82](https://github.com/telicoscience/EduTrack-Microservices/issues/82) | P2 | 5 | Propagate W3C Trace Context (`traceparent`) across `api-gateway` → `RestClient` inter-service calls and RabbitMQ headers, sampling configuration, and trace viewer integration |
| **SLIs, SLOs & Error Budgets** | [#83](https://github.com/telicoscience/EduTrack-Microservices/issues/83) | P1 | 3 | Define initial measurable SLIs/SLOs (e.g., gateway availability, auth/attendance/grade-save p95 latency, notification DLQ rate) and error-budget burn policies |
| **Alerting, Runbooks & Post-Mortems** | [#84](https://github.com/telicoscience/EduTrack-Microservices/issues/84) | P1 | 3 | Actionable alert rules, incident runbooks (service crash, DB exhaustion, RabbitMQ DLQ spike, JWT mismatch), isolated incident drill, blameless post-mortem template, and documented learning case of the historical Maven Central HTTP 429 CI incident |

---

## 3. Design Principles

- **Zero PII in telemetry**: Metric labels and trace attributes must never contain student names, CPFs, emails, scores, or raw authorization tokens (aligned with `#70`).
- **Internal exposure only**: `/actuator/prometheus` and full health details must never be exposed on public internet-facing ingress routes.
- **Reproducible local observability**: An optional Docker Compose observability profile (`--profile observability`) lets the owner inspect Prometheus, Grafana, and Loki locally without weighing down everyday feature development.
- **Measured Performance Baseline (`#95`)**: Isolated local k6 load testing (`perf/edutrack-load.js`, 3,797 requests at 89.7 req/s) recorded `p95 = 102.32 ms` overall HTTP latency, `p95 = 376.97 ms` for BCrypt login, `p95 = 58.20 ms` for grade batch saves, and `~1.48 GB` combined RSS across all 7 JVMs — providing empirical inputs for Sprint 27 SLO definitions (`#83`) (see `docs/quality-engineering-roadmap.md` §8).
