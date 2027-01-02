# Runbook: RabbitMQ DLQ Growth & Transactional Outbox Backlog

**Alerts:** `EduTrackRabbitMqDlqGrowth` (SEV2), `EduTrackNotificationProcessingFailures` (SEV2), `EduTrackOutboxRelayExhausted` (SEV1)  
**Affected Components:** `rabbitmq`, `grade-service` (`outbox_events`), `student-service`, `activity-service`, `notification-service`.

## 1. Symptoms
- Grafana Dashboard **05 RabbitMQ & Outbox Operations** shows `rabbitmq_queue_messages{queue=~".*dlq.*"} > 0`, rising `edutrack_notifications_failed_total`, or `edutrack_outbox_relayed_total{outcome="failed"}`.
- Students and guardians stop receiving timely grade/activity notifications while synchronous writes remain healthy.

## 2. Immediate Triage
1. Verify RabbitMQ health and queue depths:
   ```bash
   docker exec edutrack-full-rabbitmq rabbitmq-diagnostics -q ping
   docker exec edutrack-full-rabbitmq rabbitmqctl list_queues name messages_ready messages_unacknowledged
   ```
2. Check failed/pending outbox rows in `grade_db`:
   ```bash
   docker exec edutrack-full-grade-db psql -U postgres -d grade_db -c \
     "SELECT status, count(*), max(attempts) FROM outbox_events GROUP BY status;"
   ```
3. Inspect `notification-service` JSON logs in Loki (`{service="notification-service", level="ERROR"} | json`) to identify whether failure is transient (DB hiccup) or malformed payload (poison pill).

## 3. Mitigation & Recovery
- **Broker unreachable:** Restart RabbitMQ (`docker compose -f docker-compose.full.yml start rabbitmq`). `OutboxRelayWorker` automatically retries `PENDING` rows with exponential backoff once broker recovers.
- **Exhausted `FAILED` outbox rows (after fixing broker/bug):** Reset eligible rows to `PENDING` with `attempts = 0, next_attempt_at = now()` inside a transaction so the relay worker replays them safely (`event_id` guarantees idempotency in `notification-service`).
- **DLQ messages:** Inspect payload via RabbitMQ Management UI (`http://127.0.0.1:15672`, queue `edutrack.notifications.dlq`). Once root cause is fixed, move valid messages back to `edutrack.notifications.queue` (Shovel plugin or replay); discard verified poison-pill test messages.

## 4. Verification
- `edutrack.notifications.dlq` depth returns to `0`.
- `grade-service` `/actuator/health/readiness` and `notification-service` `/actuator/health/readiness` return `200 {"status":"UP"}`.
- New test grade publication increments `edutrack_outbox_relayed_total{outcome="published"}` and `edutrack_notifications_processed_total{outcome="delivered"}`.
