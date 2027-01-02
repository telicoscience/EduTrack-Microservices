# EduTrack — Service Level Indicators, SLOs & Error Budgets (Sprint 27 — #83)

> **Related Issues:** [#83](https://github.com/telicoscience/EduTrack-Microservices/issues/83), [#48](https://github.com/telicoscience/EduTrack-Microservices/issues/48), [#79](https://github.com/telicoscience/EduTrack-Microservices/issues/79), [#95](https://github.com/telicoscience/EduTrack-Microservices/issues/95)  
> **Scope:** Operational reliability framework for EduTrack Web, Boletim+ Mobile, API Gateway, 6 domain microservices, and RabbitMQ asynchronous notifications.

---

## 1. Empirical Baseline vs Proposed Targets

Per Sprint 27 discipline, EduTrack **explicitly separates**:
1. **Measured Local Load Baseline** — observed empirically during Sprint 29 k6 load testing (`perf/edutrack-load.js`, 3,797 requests at 89.7 req/s across all 7 JVMs; see `docs/quality-engineering-roadmap.md` §8).
2. **Proposed Initial Pilot SLO Targets** — realistic targets for a single-VM demo / controlled school pilot (`t3.medium`/`t3.large`) that prevent permanent alert fatigue while protecting classroom workflows.
3. **Production-Target SLOs** — stricter multi-AZ targets to be ratified only after 30 days of live pilot telemetry.

| Workflow | Measured k6 Baseline (`#95`, local isolated) | Proposed Pilot SLO (30-day rolling) | Target Production SLO (post-pilot ratification) |
| --- | --- | --- | --- |
| **Platform Availability (API Gateway non-5xx)** | `100.00%` (0/3,797 5xx) | `>= 99.5%` | `>= 99.9%` |
| **Overall API Latency (`p95`)** | `102.32 ms` (`p99 = 252.92 ms`) | `<= 500 ms` | `<= 300 ms` |
| **Teacher / Student Login (`POST /auth/login`, BCrypt)** | `p95 = 376.97 ms` | `<= 1,000 ms` | `<= 750 ms` |
| **Grade Submission (`POST/PUT /grades`)** | `p95 = 58.20 ms` | `>= 99.5%` non-5xx, `p95 <= 400 ms` | `>= 99.9%` non-5xx, `p95 <= 250 ms` |
| **Daily Attendance Registration (`POST/PUT /attendance`)** | `p95 = 63.11 ms` | `>= 99.5%` non-5xx, `p95 <= 400 ms` | `>= 99.9%` non-5xx, `p95 <= 250 ms` |
| **Report Card Read (`GET /report-cards/*`)** | `p95 = 95.18 ms` | `>= 99.5%` non-5xx, `p95 <= 500 ms` | `>= 99.9%` non-5xx, `p95 <= 300 ms` |
| **Notification Delivery Reliability** | Verified in TCIT (`0` DLQ under healthy broker) | `>= 99.0%` delivered without DLQ | `>= 99.9%` delivered without DLQ |

> **Important Honesty Note:** No external customer SLA is claimed prior to a 30-day live pilot baseline measurement under real school network conditions.

---

## 2. Service Level Indicators (PromQL Formulas)

Every SLI below maps directly to real Prometheus metrics instrumented in Task 27.2 (`#79`).

### 2.1 Platform Availability SLI (Gateway Non-5xx Ratio)
```promql
1 - (
  sum(rate(http_server_requests_seconds_count{application="api-gateway",status=~"5..",uri!~"/actuator.*"}[30d]))
  /
  clamp_min(sum(rate(http_server_requests_seconds_count{application="api-gateway",uri!~"/actuator.*"}[30d])), 0.0001)
)
```

### 2.2 API Request Latency SLI (`p95` across API Gateway)
```promql
histogram_quantile(
  0.95,
  sum by (le) (rate(http_server_requests_seconds_bucket{application="api-gateway",uri!~"/actuator.*"}[5m]))
)
```

### 2.3 Grade Submission Success SLI (Zero-PII Business Metric + HTTP Status)
```promql
# Grade submission non-5xx ratio:
1 - (
  sum(rate(http_server_requests_seconds_count{application="grade-service",uri=~"/grades.*",status=~"5.."}[30d]))
  /
  clamp_min(sum(rate(http_server_requests_seconds_count{application="grade-service",uri=~"/grades.*"}[30d])), 0.0001)
)

# Throughput by operation/status (zero PII labels):
sum by (operation, status) (rate(edutrack_grades_submitted_total[5m]))
```

### 2.4 Daily Attendance Registration SLI
```promql
# Attendance endpoint non-5xx ratio:
1 - (
  sum(rate(http_server_requests_seconds_count{application="classroom-service",uri=~"/attendance.*",status=~"5.."}[30d]))
  /
  clamp_min(sum(rate(http_server_requests_seconds_count{application="classroom-service",uri=~"/attendance.*"}[30d])), 0.0001)
)

# Saved attendance sessions throughput (zero PII labels):
sum(rate(edutrack_attendance_saved_total{outcome="saved"}[5m]))
```

### 2.5 Asynchronous Notification Delivery & Outbox Reliability SLI
```promql
# Notification consumer success ratio (excludes duplicate skips as safe idempotent hits):
sum(rate(edutrack_notifications_processed_total[30d]))
/
clamp_min(
  sum(rate(edutrack_notifications_processed_total[30d])) + sum(rate(edutrack_notifications_failed_total[30d])),
  0.0001
)

# Grade transactional outbox relay success ratio:
sum(rate(edutrack_outbox_relayed_total{outcome="published"}[30d]))
/
clamp_min(
  sum(rate(edutrack_outbox_relayed_total{outcome=~"published|failed"}[30d])),
  0.0001
)
```

---

## 3. Error Budget Policy (30-Day Rolling Window)

| Tier | Availability SLO | Monthly Error Budget (30d = 43,200 min) | Permitted 5xx Share |
| --- | --- | --- | --- |
| **Pilot / Single-VM Demo** | `99.5%` | `216 minutes` (`3h 36m`) | `0.5%` of total requests |
| **Production Target** | `99.9%` | `43.2 minutes` | `0.1%` of total requests |

### Burn-Rate Governance
- **Fast Burn (`14.4x` budget burn over 1h -> ~2% of monthly budget consumed in 1h):** Triggers `SEV1` alert (`docs/runbooks/gateway-503-and-service-crash.md`). Immediate triage; pause non-critical releases.
- **Slow Burn (`6x` budget burn over 6h -> ~5% of monthly budget consumed in 6h):** Triggers `SEV2` alert. Investigate root cause during same working day and open a corrective issue.
- **Budget Exhausted (`>= 100%` of 30-day budget consumed):** Automatic **feature freeze** on new domain work until reliability fixes restore error budget headroom; only P0 security patches and reliability fixes may deploy.

---

## 4. Baseline Measurement & Ratification Protocol

Before locking production SLO numbers or publishing an external availability commitment:
1. Run the observability stack (`docker compose -f docker-compose.full.yml -f docker-compose.observability.yml up -d`) for at least **14 days** during staging/pilot exercises (or 30 days during a live school pilot).
2. Capture `p50`, `p95`, `p99`, 5xx ratios, HikariCP saturation, and RabbitMQ DLQ counts from Grafana Dashboards `01`–`07`.
3. Re-run `perf/edutrack-load.js` against the target VM tier to confirm latency headroom under expected peak class-change concurrency.
4. Review and ratify final targets in a dedicated ADR / Sprint review before promoting proposed targets to formal pilot commitments.
