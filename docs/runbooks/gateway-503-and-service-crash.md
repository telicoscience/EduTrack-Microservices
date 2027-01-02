# Runbook: API Gateway 503 Burst, High Latency & Service Crash

**Alerts:** `EduTrackServiceDown` (SEV1), `EduTrackGateway5xxBurst` (SEV1), `EduTrackHighApiP95Latency` (SEV2), `EduTrackJvmHeapHigh` (SEV2)  
**Affected Components:** `api-gateway` (`:8080`) and all 6 downstream domain services.

## 1. Symptoms
- Teachers or students receive HTTP `503 Service Unavailable` with JSON body `Downstream service '<name>' is temporarily unavailable`.
- Grafana Dashboard **01 Platform Overview** shows `< 7` services `UP` or 5xx error ratio `> 5%`.
- Grafana Dashboard **02 Microservice Health** shows JVM heap `> 85%` or repeated container restarts (OOMKilled).

## 2. Immediate Triage
1. Identify which service failed readiness:
   ```bash
   for pair in api-gateway:8080 identity-service:8085 student-service:8081 classroom-service:8082 activity-service:8083 grade-service:8084 notification-service:8086; do
     name="${pair%%:*}"; port="${pair##*:}"
     code="$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:${port}/actuator/health/readiness || echo 000)"
     echo "${name}: HTTP ${code}"
   done
   ```
2. Capture a failing request's `X-Correlation-Id` and trace it in Loki:
   ```logql
   {service=~".+"} | json | correlationId = "<correlation-id>"
   ```
3. Check Docker container exit status / OOM flag:
   ```bash
   docker inspect --format='{{.Name}} status={{.State.Status}} oom={{.State.OOMKilled}} restarts={{.RestartCount}}' $(docker ps -aq --filter "name=edutrack-")
   ```

## 3. Mitigation & Recovery
- **Single crashed service:** Restart via `./scripts/edutrack.sh restart <service>` (local) or `docker compose -f docker-compose.full.yml restart <service>` (containerized).
- **Bad release regression:** Roll back to the previous known-good image tag (`IMAGE_TAG=<previous-sha> docker compose ... up -d`) — never hot-edit containers manually.
- **OOMKill / Heap saturation:** Review recent payload size or sampling rate (`OTEL_TRACES_SAMPLER_ARG=0.1`) and verify container `mem_limit` headroom (`docker-compose.full.yml`).

## 4. Verification
- All 7 services return `200 {"status":"UP"}` on `/actuator/health/readiness`.
- API Gateway 5xx ratio returns below `0.5%` and p95 latency returns below `500 ms` on Grafana Dashboard **03**.
