# Runbook: Database Down & HikariCP Pool Exhaustion

**Alerts:** `EduTrackHikariPoolSaturation` (SEV2), `EduTrackHikariPendingConnections` (SEV1)  
**Affected Services:** `identity-service` (`:5437`), `student-service` (`:5433`), `classroom-service` (`:5434`), `activity-service` (`:5435`), `grade-service` (`:5436`), `notification-service` (`:5438`).

## 1. Symptoms
- `/actuator/health/readiness` returns `503 DOWN` while `/actuator/health/liveness` stays `200 UP`.
- Grafana Dashboard **04 Database Health** shows `hikaricp_connections_pending > 0` or pool utilization `> 85%`.
- API requests time out with `500`/`503` and logs report `HikariPool-1 - Connection is not available` or `PSQLException: Connection refused`.

## 2. Immediate Triage
1. Confirm container status and PostgreSQL readiness:
   ```bash
   docker ps --filter "name=edutrack-"
   docker exec edutrack-full-grade-db pg_isready -U postgres -d grade_db
   ```
2. Check active/blocking PostgreSQL queries inside the affected DB container:
   ```bash
   docker exec edutrack-full-grade-db psql -U postgres -d grade_db -c \
     "SELECT pid, state, wait_event_type, now() - query_start AS duration, left(query, 80) FROM pg_stat_activity WHERE state <> 'idle' ORDER BY duration DESC;"
   ```
3. Inspect Loki logs for the affected service filtered by `level="ERROR"`.

## 3. Mitigation & Recovery
- **If the PostgreSQL container stopped:** Restart only the affected container (`docker compose -f docker-compose.full.yml start <service>-db`). Never run `docker compose down -v`.
- **If a long-running/stuck query is blocking connections:** Terminate the specific backend PID (`SELECT pg_terminate_backend(<pid>);`) after confirming it is not a Flyway schema migration.
- **If corruption or unrecoverable volume failure occurs:** Follow the verified DR restore procedure (`./scripts/restore-drill.sh` / `docs/backup-and-dr.md`).

## 4. Verification
- `curl -fsS http://127.0.0.1:<port>/actuator/health/readiness` returns `200 {"status":"UP"}`.
- Grafana Dashboard **04** shows `hikaricp_connections_pending == 0` and utilization `< 50%`.
- Run `./scripts/reconcile-academic-data.sh` after any DB recovery to verify cross-service referential integrity.
