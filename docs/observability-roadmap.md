# EduTrack — Observability, Monitoring & SRE Architecture (Sprint 27)

> **Parent Epic:** [#48 — Sprint 27: Observability, Monitoring & SRE](https://github.com/telicoscience/EduTrack-Microservices/issues/48) | **Milestone:** [Milestone 4](https://github.com/telicoscience/EduTrack-Microservices/milestone/4) | **Priority:** `P1`  
> **Status:** Implemented and verified across all 7 microservices (Actuator probes, Micrometer/Prometheus metrics, 7 Grafana dashboards as code, structured JSON logging with PII redaction + Loki/Promtail, OpenTelemetry W3C `traceparent` tracing + Tempo, PromQL SLIs/SLOs/Error Budgets, Alertmanager rules, operational runbooks, and Maven 429 blameless post-mortem).

---

## 1. Delivered SRE Capabilities (Sprint 27)

| Task | Issue | Status | Delivered Artifacts |
| --- | --- | --- | --- |
| **Actuator Probes (All 7 Services)** | [#78](https://github.com/telicoscience/EduTrack-Microservices/issues/78) | Implemented & Verified | `spring-boot-starter-actuator`, `/actuator/health/liveness`, `/actuator/health/readiness` (`db` + `rabbit` indicators), `show-details=never`, locked-down `SecurityConfig`, Dockerfile `HEALTHCHECK`, `scripts/edutrack.sh` readiness polling, 21 probe tests |
| **Micrometer & Prometheus Metrics** | [#79](https://github.com/telicoscience/EduTrack-Microservices/issues/79) | Implemented & Verified | `micrometer-registry-prometheus` across all 7 services, HTTP latency histograms, zero-PII counters (`edutrack_auth_logins_total`, `edutrack_grades_submitted_total`, `edutrack_attendance_saved_total`, `edutrack_outbox_relayed_total`, `edutrack_notifications_processed_total`, `edutrack_notifications_failed_total`), `observability/prometheus/prometheus.yml`, Nginx `403` block on `/actuator`, automated zero-PII scrape tests |
| **Grafana Dashboards as Code** | [#80](https://github.com/telicoscience/EduTrack-Microservices/issues/80) | Implemented & Verified | 7 provisioned Grafana JSON dashboards (`observability/grafana/dashboards/01-*.json` through `07-*.json`), datasource/dashboard provisioning, `docker-compose.observability.yml`, `scripts/validate-observability.py` |
| **Structured JSON Logs & Loki** | [#81](https://github.com/telicoscience/EduTrack-Microservices/issues/81) | Implemented & Verified | `StructuredJsonLogLayout` (PII/secret redaction for CPF, JWT, Bearer tokens, emails, passwords), `logback-spring.xml` (with `plain-logs` rollback profile), `CorrelationIdFilter` + `RestClientCustomizer` + Gateway `X-Correlation-Id` MDC forwarding, `observability/loki/loki-config.yml` (14-day retention), `observability/promtail/promtail-config.yml`, 14 automated tests |
| **OpenTelemetry Distributed Tracing** | [#82](https://github.com/telicoscience/EduTrack-Microservices/issues/82) | Implemented & Verified | `micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp` across all 7 services, W3C `traceparent` propagation (Gateway -> `RestClient` -> RabbitMQ `observation-enabled`), `OTEL_TRACES_SAMPLER_ARG` (`1.0` local / `0.1` prod), `observability/tempo/tempo-config.yml`, automated propagation tests |
| **SLIs, SLOs & Error Budgets** | [#83](https://github.com/telicoscience/EduTrack-Microservices/issues/83) | Implemented & Verified | `docs/sre-slos-and-error-budgets.md` with PromQL SLIs mapped to Task 27.2 metrics, k6 empirical baseline (`#95`) vs proposed pilot/prod SLOs, error budget burn-rate policy, and ratification protocol |
| **Alerting, Runbooks & Post-Mortems** | [#84](https://github.com/telicoscience/EduTrack-Microservices/issues/84) | Implemented & Verified | `observability/prometheus/alerts.yml`, `observability/alertmanager/alertmanager.yml`, 4 incident runbooks + severity matrix (`docs/runbooks/`), blameless post-mortem template + Maven 429 learning case (`docs/postmortems/`), `scripts/sre-incident-drill.sh` |

---

## 2. Telemetry Security & Privacy Guardrails

- **Zero PII in telemetry**: Metric labels are strictly bounded enumerations (`application`, `env`, `operation`, `status`, `outcome`, `event_type`). Automated tests in every service assert `studentId=`, `student_id=`, `email=`, `cpf=`, and `password=` never appear in `/actuator/prometheus`.
- **Log-time PII redaction**: `StructuredJsonLogLayout` strips CPFs (`000.000.000-00` and 11-digit strings), Bearer tokens, raw JWTs (`eyJ...`), emails, and `password`/`secret`/`token` key-value pairs before output reaches stdout/Loki.
- **Internal exposure only**: `api-gateway` does not route `/api/actuator/**`, and both `deploy/nginx/edutrack-https.conf` and `deploy/nginx/edutrack-demo-https.conf` return `403` on `/actuator`. All observability UIs in `docker-compose.observability.yml` bind strictly to `127.0.0.1`.
- **Safe rollbacks**:
  - Plain-text logs: activate Spring profile `plain-logs` (`SPRING_PROFILES_ACTIVE=default,plain-logs`).
  - Tracing export toggle: `OTEL_TRACING_EXPORT_ENABLED=false` (default) or `OTEL_TRACING_ENABLED=false`.
  - Sampling adjustment: `OTEL_TRACES_SAMPLER_ARG=0.1` (production default).

---

## 3. Local Usage & Investigation Examples

### Start the Full Stack + Observability Overlay
```bash
OTEL_TRACING_EXPORT_ENABLED=true \
  docker compose -f docker-compose.full.yml -f docker-compose.observability.yml up -d
```

- **Grafana**: `http://127.0.0.1:3000` (default local creds: `admin` / `edutrack-local-obs`, override via `GRAFANA_ADMIN_PASSWORD`) — 7 dashboards preloaded in folder **EduTrack**.
- **Prometheus**: `http://127.0.0.1:9090`
- **Alertmanager**: `http://127.0.0.1:9093`
- **Loki API**: `http://127.0.0.1:3100`
- **Tempo API**: `http://127.0.0.1:3200` (OTLP HTTP `:4318`, gRPC `:4317`)

### LogQL Investigation Examples (Grafana Explore -> Loki)
```logql
# Follow a single teacher error across all 7 services using X-Correlation-Id
{service=~".+"} | json | correlationId = "<correlation-id>"

# Find all ERROR/WARN events in grade-service or notification-service
{service=~"grade-service|notification-service", level=~"ERROR|WARN"} | json

# Jump from structured log to Tempo distributed trace via traceId
{service="api-gateway"} | json | traceId != ""
```

### Offline Validation (CI & Local)
```bash
python3 scripts/validate-observability.py
docker compose -f docker-compose.observability.yml config --quiet
docker compose -f docker-compose.full.yml -f docker-compose.observability.yml config --quiet
./scripts/sre-incident-drill.sh --dry-run
```
