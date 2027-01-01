# EduTrack — Controlled Performance & Load Testing (`perf/`)

> **Safety Rule (#95):** Run k6 scripts **strictly against isolated local or explicitly authorized staging environments populated exclusively with synthetic data**. `perf/edutrack-load.js` aborts automatically if pointed at a non-local URL without `EDUTRACK_LOAD_AUTHORIZED=yes`.

## Prerequisites

1. Start the local stack and seed synthetic data:
   ```bash
   ./scripts/edutrack.sh start --backend-only --seed
   ```
2. Ensure either `k6` is installed locally or Docker is running (`grafana/k6:latest`).

## Scenarios Covered (`perf/edutrack-load.js`)

1. **`concurrent_teacher_auth`**: Concurrent teacher JWT authentication (`POST /api/auth/login`).
2. **`grade_entry`**: Reading class grades and executing idempotent `POST /api/grades/batch` writes.
3. **`attendance_registration`**: Loading term attendance grid and daily roll-call sheet (`GET /api/attendance/assignments/{id}/grid` & `/daily`).
4. **`report_card_consultation`**: Student consulting published report card (`GET /api/report-cards/student/{id}?publishedOnly=true`).
5. **`academic_report_generation`**: Generating class diary report preview (`GET /api/reports/assignments/{id}/diary`).
6. **`end_of_term_burst`**: Ramping burst (up to 12 VUs by default) simulating end-of-term grade & analytics checks simultaneously.

## Run with Docker (No Local k6 Install Required)

```bash
docker run --rm --network host \
  -v "$PWD/perf:/perf:ro" \
  -e EDUTRACK_BASE_URL=http://127.0.0.1:8080/api \
  grafana/k6:latest run /perf/edutrack-load.js
```

## Run with Local k6 Binary

```bash
EDUTRACK_BASE_URL=http://127.0.0.1:8080/api k6 run perf/edutrack-load.js
```

## Capturing PostgreSQL Pool & Container Resource Metrics

During the run, sample container CPU/RAM and PostgreSQL active connections:

```bash
docker stats --no-stream --format "table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}" \
  edutrack-identity-db edutrack-student-db edutrack-classroom-db \
  edutrack-activity-db edutrack-grade-db edutrack-notification-db edutrack-rabbitmq

for db in edutrack-identity-db edutrack-student-db edutrack-classroom-db edutrack-activity-db edutrack-grade-db; do
  echo "=== $db ==="
  docker exec "$db" psql -U postgres -c "SELECT datname, state, count(*) FROM pg_stat_activity WHERE datname IS NOT NULL GROUP BY datname, state;"
done
```
