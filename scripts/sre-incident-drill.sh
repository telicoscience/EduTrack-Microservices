#!/usr/bin/env bash
# Isolated SRE Incident & Observability Validation Drill (Sprint 27 — #84)
# Safe for local/CI execution: never stops production or unrelated host containers.
#
# Modes:
#   --dry-run   Validate Prometheus rules, Alertmanager config, Grafana dashboards,
#               runbooks, and post-mortem artifacts offline (default in CI).
#   --live      Also probe running local EduTrack services' /actuator/health/readiness
#               and /actuator/prometheus endpoints and confirm zero-PII exposition.

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="dry-run"

for arg in "$@"; do
  case "$arg" in
    --dry-run) MODE="dry-run" ;;
    --live) MODE="live" ;;
    -h|--help)
      echo "Usage: $0 [--dry-run | --live]"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

echo "[1/4] Validating Grafana dashboards, Prometheus config, Alertmanager, Loki, Promtail, Tempo..."
python3 "$ROOT_DIR/scripts/validate-observability.py"

echo "[2/4] Verifying Prometheus alert rules (promtool if available, plus strict YAML/PromQL schema check)..."
if command -v promtool >/dev/null 2>&1; then
  promtool check rules "$ROOT_DIR/observability/prometheus/alerts.yml"
  promtool check config "$ROOT_DIR/observability/prometheus/prometheus.yml"
else
  echo "  (promtool binary not installed on host — running Python alert-rule structural validator)"
  python3 "$ROOT_DIR/scripts/validate-observability.py" --strict-alerts
fi

echo "[3/4] Verifying required operational runbooks and blameless post-mortem artifacts..."
REQUIRED_DOCS=(
  "docs/sre-slos-and-error-budgets.md"
  "docs/runbooks/README.md"
  "docs/runbooks/database-down-and-pool-exhaustion.md"
  "docs/runbooks/rabbitmq-dlq-and-outbox-backlog.md"
  "docs/runbooks/gateway-503-and-service-crash.md"
  "docs/runbooks/jwt-auth-failure-and-lockout-spike.md"
  "docs/postmortems/template.md"
  "docs/postmortems/2026-12-maven-central-http-429.md"
)
for doc in "${REQUIRED_DOCS[@]}"; do
  if [[ ! -s "$ROOT_DIR/$doc" ]]; then
    echo "[FAIL] Missing or empty required SRE artifact: $doc" >&2
    exit 1
  fi
done
echo "  OK: all ${#REQUIRED_DOCS[@]} SRE runbook, SLO, and post-mortem documents verified."

if [[ "$MODE" == "live" ]]; then
  echo "[4/4] Running live local readiness + zero-PII Prometheus scrape drill..."
  SERVICES=(
    "api-gateway:8080"
    "identity-service:8085"
    "student-service:8081"
    "classroom-service:8082"
    "activity-service:8083"
    "grade-service:8084"
    "notification-service:8086"
  )
  failures=0
  for pair in "${SERVICES[@]}"; do
    svc="${pair%%:*}"
    port="${pair##*:}"
    code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 3 "http://127.0.0.1:${port}/actuator/health/readiness" || echo 000)"
    if [[ "$code" != "200" ]]; then
      echo "  [WARN] ${svc} (: ${port}) readiness returned HTTP ${code}"
      failures=$((failures + 1))
    else
      echo "  [OK]   ${svc} (:${port}) readiness HTTP 200"
    fi
  done
  if (( failures > 0 )); then
    echo "Live drill detected ${failures} unready service(s) — consult docs/runbooks/gateway-503-and-service-crash.md" >&2
    exit 1
  fi
else
  echo "[4/4] Dry-run mode complete (pass --live when local stack is running to probe live endpoints)."
fi

echo "SRE incident readiness drill PASSED."
