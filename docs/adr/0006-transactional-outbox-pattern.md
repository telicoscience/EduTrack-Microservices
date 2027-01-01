# ADR 0006 — Transactional Outbox Pattern for Reliable Domain Event Delivery

- **Status:** Accepted (Implemented in `grade-service`; pattern blueprint for `student-service` and `activity-service`)
- **Date:** 2027-01-01
- **Related Issues:** [#49](https://github.com/telicoscience/EduTrack-Microservices/issues/49), [#89](https://github.com/telicoscience/EduTrack-Microservices/issues/89)

---

## 1. Context & Verified Dual-Write Failure Modes

In Development Cycle I (Sprint 11), `GradeEventPublisher`, `StudentEventPublisher`, and `ActivityEventPublisher` invoked `rabbitTemplate.convertAndSend(...)` directly inside service methods, catching AMQP exceptions and logging warnings.

This direct-publish approach suffers from three classic **dual-write failure modes** across PostgreSQL and RabbitMQ:

1. **Broker unavailable during DB commit:** PostgreSQL commits a newly published grade (`grades` + `grade_history`), RabbitMQ is transiently unreachable, `convertAndSend` throws `AmqpConnectException`, the exception is caught and logged, and the `grade.published` notification event is **permanently lost**.
2. **Process crash between DB commit and AMQP publish:** The JVM terminates (OOMKill, rolling deploy, host restart) after PostgreSQL commits but before the broker frame is transmitted; the event is silently dropped.
3. **Database rollback after AMQP publish (phantom event):** If publishing happens *before* transaction commit and the transaction later rolls back (e.g., optimistic lock conflict or constraint violation), consumers receive a notification for a grade that does not exist in PostgreSQL.

## 2. Options Evaluated

| Option | Reliability | Operational Complexity | Infrastructure Added | Suitability for EduTrack |
| --- | --- | --- | --- | --- |
| **1. Direct `RabbitTemplate` publish (previous)** | At-most-once (loses events on broker outage/crash) | Very low | None | Insufficient for grade-publication notifications |
| **2. Polling Transactional Outbox (`outbox_events` + Spring `@Scheduled` relay)** | **At-least-once** (atomic DB commit + durable retry until broker confirms) | **Low** (1 table + 1 JPA repo + 1 scheduled relay in existing Spring Boot service) | **Zero new infrastructure** (reuses owning PostgreSQL DB + existing RabbitMQ) | **Selected** — ideal balance for solo-maintained microservices |
| **3. Log-based CDC (Debezium + Kafka Connect)** | At-least-once, sub-second latency | High (logical replication slots, Kafka/Connect cluster, schema registry) | Heavy new distributed cluster | Rejected — violates architectural restraint for EduTrack's scale |

## 3. Decision

Adopt the **Polling Transactional Outbox Pattern**, piloted first in **`grade-service`** (the highest-value event producer for student/guardian `grade.published` notifications) with an explicit feature flag (`app.messaging.outbox.enabled=true` by default):

1. **Schema (`grade-service/src/main/resources/db/migration/V2__outbox_events.sql`):**
   - Table `outbox_events` inside `grade_db` storing `id`, `event_id` (unique UUID matching `GradeEvent.eventId`), `aggregate_type`, `aggregate_id`, `routing_key` (`grade.created` / `grade.published`), `payload_json`, `status` (`PENDING` / `PUBLISHED` / `FAILED`), `attempts`, `next_attempt_at`, `last_error`, `created_at`, `published_at`.
2. **Atomic persistence:** `GradeEventPublisher` persists an `OutboxEvent` inside the **same PostgreSQL `@Transactional` boundary** as `GradeRepository.save(...)` and `GradeHistoryRepository.save(...)`. Either both domain state and outbox row commit, or both roll back.
3. **Relay worker (`OutboxRelayWorker`):**
   - Polls eligible `PENDING` rows (`next_attempt_at <= now`, ordered by `id ASC`, bounded batch size) and publishes the exact original `eventId` and JSON payload to RabbitMQ `edutrack.events`.
   - On broker success: marks row `PUBLISHED` with `published_at = now`.
   - On broker failure: increments `attempts`, schedules exponential backoff (`next_attempt_at = now + min(300s, 2^attempts seconds)`), records truncated error text, and leaves row `PENDING` (or marks `FAILED` after `maxAttempts` for operator inspection/replay).
   - **Retention pruning:** A scheduled cleanup deletes `PUBLISHED` rows older than `app.messaging.outbox.retention-days` (default `7` days) to prevent unbounded table growth.
4. **End-to-end delivery guarantee & consumer idempotency:**
   - Outbox guarantees **at-least-once** delivery; therefore consumers MUST remain idempotent.
   - `notification-service` enforces `UNIQUE (event_id)` (`uk_notifications_event_id`) and catches duplicate redeliveries cleanly, producing **exactly one** persisted notification even if a relay retries after a network timeout.
   - Poison messages that fail deserialization or processing route deterministically to `edutrack.notifications.dlq` after exponential retry (verified in `NotificationPostgresAndRabbitMqTCIT`).

## 4. Eventual Consistency Trade-offs & Rollback

- **Trade-off:** Notifications become eventually consistent with a relay polling latency of `~1–2 seconds` under normal operation (configurable via `app.messaging.outbox.poll-delay-ms`) rather than synchronous inline delivery.
- **Rollback:** Setting `app.messaging.outbox.enabled=false` immediately reverts `GradeEventPublisher` to direct best-effort publishing without reverting the `V2__outbox_events.sql` table.
