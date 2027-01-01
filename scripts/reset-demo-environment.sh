#!/usr/bin/env bash
# Idempotent Scheduled Synthetic Demo Reset Script (Issue #75)
#
# Resets ONLY the isolated public demo stack (docker-compose.demo.yml) back to a clean,
# reproducible synthetic dataset on schedule (e.g. nightly cron at 04:00 UTC).
#
# Guardrails:
# - Requires BOTH `--confirm-demo-reset` AND `EDUTRACK_ENVIRONMENT=demo`.
# - Never runs against local dev volumes (docker-compose.yml) or production environments.

set -euo pipefail

CONFIRM="false"
COMPOSE_FILE="${DEMO_COMPOSE_FILE:-docker-compose.demo.yml}"
SEED_BASE_URL="${DEMO_GATEWAY_URL:-http://127.0.0.1:8080/api}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --confirm-demo-reset) CONFIRM="true"; shift ;;
    --compose-file) COMPOSE_FILE="$2"; shift 2 ;;
    --gateway-url) SEED_BASE_URL="$2"; shift 2 ;;
    -h|--help)
      sed -n '2,11p' "$0"
      exit 0
      ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
done

if [[ "$CONFIRM" != "true" || "${EDUTRACK_ENVIRONMENT:-}" != "demo" ]]; then
  echo "ERROR: Refusing reset. Both --confirm-demo-reset and EDUTRACK_ENVIRONMENT=demo are required." >&2
  exit 2
fi

if [[ ! -f "$COMPOSE_FILE" ]]; then
  echo "ERROR: Compose file not found: $COMPOSE_FILE" >&2
  exit 1
fi

echo "[1/4] Stopping application services before synthetic schema reset..."
docker compose -f "$COMPOSE_FILE" stop \
  edge-https frontend api-gateway notification-service grade-service activity-service classroom-service student-service identity-service

echo "[2/4] Recreating the 6 synthetic demo logical databases cleanly..."
for db in notification_db grade_db activity_db classroom_db student_db identity_db; do
  docker compose -f "$COMPOSE_FILE" exec -T postgres \
    psql -U "${POSTGRES_USER}" -d postgres -v ON_ERROR_STOP=1 \
    -c "DROP DATABASE IF EXISTS ${db} WITH (FORCE);" \
    -c "CREATE DATABASE ${db};" >/dev/null
done

echo "[3/4] Restarting services (Flyway automatically migrates all 6 schemas)..."
docker compose -f "$COMPOSE_FILE" up -d

echo "[4/4] Waiting for API Gateway health and seeding fresh synthetic dataset..."
for _ in $(seq 1 60); do
  if docker compose -f "$COMPOSE_FILE" exec -T api-gateway wget -qO- http://127.0.0.1:8080/gateway/health >/dev/null 2>&1; then
    break
  fi
  sleep 2
done

EDUTRACK_API_GATEWAY_URL="$SEED_BASE_URL" python3 scripts/seed-demo-data.py
echo "OK: Public demo environment reset cleanly with synthetic data at $(date -u +"%Y-%m-%dT%H:%M:%SZ")."
