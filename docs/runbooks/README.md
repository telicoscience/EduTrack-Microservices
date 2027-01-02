# EduTrack Operational Runbooks & Incident Severity Matrix (Sprint 27 — #84)

This directory contains step-by-step operational runbooks for the highest-impact failure modes across EduTrack Web, Boletim+ Mobile, API Gateway, the 6 domain microservices, PostgreSQL, and RabbitMQ.

## 1. Incident Severity Classification

| Severity | Definition | Response Target | Example Scenarios |
| --- | --- | --- | --- |
| **SEV1 — Critical** | Full outage or severe data-loss/security risk affecting teachers/students in active school hours | Immediate triage (`<= 15m`), continuous mitigation until restored | `EduTrackServiceDown`, `EduTrackGateway5xxBurst` (>5% 5xx), PostgreSQL database down, `EduTrackOutboxRelayExhausted`, JWT secret mismatch blocking all logins |
| **SEV2 — High** | Partial degradation, latency breach, or async backlog without total classroom stoppage | Same-day triage (`<= 2h`) | `EduTrackHighApiP95Latency` (>500ms), `EduTrackHikariPoolSaturation` (>85%), `EduTrackRabbitMqDlqGrowth`, `EduTrackAuthLockoutSpike` |
| **SEV3 — Medium** | Non-urgent operational anomaly or single-feature defect with workaround | Next working day | Minor dashboard drift, non-critical CI flake, elevated 4xx client errors |
| **SEV4 — Low** | Cosmetic, documentation, or backlog hygiene improvement | Planned sprint triage | Typo in runbook, optional tuning opportunity |

## 2. Incident Roles (Single-Owner + Pilot Team Scaling)

- **Incident Commander (IC):** Project owner (owns mitigation priority, communication, and declaring resolution).
- **Technical Lead:** Investigates Grafana dashboards, Loki logs (`X-Correlation-Id`), Tempo traces, and executes rollback/recovery commands.
- **Scribe / Post-Mortem Author:** Records UTC timestamps, decisions, and opens a blameless post-mortem (`docs/postmortems/template.md`) for every `SEV1` and recurring `SEV2` incident within 48 hours.

## 3. Runbook Index

| Runbook | Alerts Covered |
| --- | --- |
| [Database Down & HikariCP Pool Exhaustion](database-down-and-pool-exhaustion.md) | `EduTrackHikariPoolSaturation`, `EduTrackHikariPendingConnections` |
| [RabbitMQ DLQ Growth & Outbox Backlog](rabbitmq-dlq-and-outbox-backlog.md) | `EduTrackRabbitMqDlqGrowth`, `EduTrackNotificationProcessingFailures`, `EduTrackOutboxRelayExhausted` |
| [API Gateway 503 Burst & Service Crash](gateway-503-and-service-crash.md) | `EduTrackServiceDown`, `EduTrackGateway5xxBurst`, `EduTrackHighApiP95Latency`, `EduTrackJvmHeapHigh` |
| [JWT Authentication Failure & Lockout Spike](jwt-auth-failure-and-lockout-spike.md) | `EduTrackAuthLockoutSpike`, widespread HTTP 401/403 (Issue `#44` class) |

## 4. Recurring Drill Cadence

- **Quarterly Technical Drill:** Execute `./scripts/sre-incident-drill.sh` in an isolated staging/local environment (never in production) to verify probe detection, Prometheus/Alertmanager rule health, runbook clarity, and recovery time.
- **Post-Drill Action:** Every gap discovered during a drill must be logged as a tracked GitHub issue with an owner and updated directly in the affected runbook.
