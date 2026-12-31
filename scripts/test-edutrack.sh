#!/usr/bin/env bash
# Regression test suite for scripts/edutrack.sh (Issue #61 — Task 24.3)
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

export EDUTRACK_ROOT_DIR="$TMP_DIR/repo"
export EDUTRACK_LOG_DIR="$TMP_DIR/logs"
export EDUTRACK_PID_DIR="$TMP_DIR/logs/pids"
export EDUTRACK_PORT_POLL_INTERVAL="0.05"
export EDUTRACK_HTTP_POLL_INTERVAL="0.05"
export EDUTRACK_STOP_TIMEOUT="3"

mkdir -p "$EDUTRACK_ROOT_DIR" "$EDUTRACK_LOG_DIR" "$EDUTRACK_PID_DIR"

# shellcheck source=scripts/edutrack.sh
source "$REPO_ROOT/scripts/edutrack.sh"

passed=0
assert_eq() {
  local expected="$1"
  local actual="$2"
  local msg="$3"
  if [[ "$expected" != "$actual" ]]; then
    echo "FAIL: $msg (expected='$expected', actual='$actual')" >&2
    exit 1
  fi
}

# Test 1: wait_for_port succeeds after initial closed-port polls under set -euo pipefail
# (Reproduces the historical ((elapsed++)) exit-code-1 defect when elapsed starts at 0)
poll_count=0
port_open() {
  poll_count=$((poll_count + 1))
  (( poll_count >= 3 ))
}
wait_for_port "test-db" 59999 5
assert_eq "3" "$poll_count" "wait_for_port should survive elapsed=0 under set -euo pipefail"
passed=$((passed + 1))
echo "PASS [1/7]: wait_for_port survives initial failures under set -euo pipefail"

# Test 2: wait_for_port returns 1 cleanly on timeout without crashing shell
port_open() { return 1; }
if wait_for_port "dead-db" 59998 2 >/dev/null 2>&1; then
  echo "FAIL: wait_for_port should fail after timeout" >&2
  exit 1
fi
passed=$((passed + 1))
echo "PASS [2/7]: wait_for_port returns non-zero cleanly on timeout"

# Test 3: stop_service cleans stale (dead) PID file gracefully
printf '%s|%s|%s|%s\n' "999999" "999999" "12345" "grade-service" > "$EDUTRACK_PID_DIR/grade-service.pid"
stop_service "grade-service" >/dev/null
if [[ -f "$EDUTRACK_PID_DIR/grade-service.pid" ]]; then
  echo "FAIL: stale PID file should be removed" >&2
  exit 1
fi
passed=$((passed + 1))
echo "PASS [3/7]: stop_service removes stale PID files cleanly"

# Test 4: stop_service refuses to kill an unrelated process when start_time/PGID do not match
sleep 30 &
unrelated_pid=$!
trap 'kill "$unrelated_pid" >/dev/null 2>&1 || true; rm -rf "$TMP_DIR"' EXIT
printf '%s|%s|%s|%s\n' "$unrelated_pid" "$unrelated_pid" "WRONG_START_TIME" "student-service" > "$EDUTRACK_PID_DIR/student-service.pid"
stop_service "student-service" >/dev/null
if ! kill -0 "$unrelated_pid" >/dev/null 2>&1; then
  echo "FAIL: stop_service killed an unrelated process!" >&2
  exit 1
fi
kill "$unrelated_pid" >/dev/null 2>&1 || true
wait "$unrelated_pid" 2>/dev/null || true
passed=$((passed + 1))
echo "PASS [4/7]: stop_service protects unrelated processes from accidental termination"

# Test 5: stop_service terminates a real setsid-managed process group cleanly
setsid sleep 30 </dev/null >/dev/null 2>&1 &
managed_pid=$!
write_pid_record "classroom-service" "$managed_pid" "classroom-service"
stop_service "classroom-service" >/dev/null
wait "$managed_pid" 2>/dev/null || true
if pid_alive "$managed_pid"; then
  kill -KILL "$managed_pid" >/dev/null 2>&1 || true
  echo "FAIL: stop_service failed to stop managed process group" >&2
  exit 1
fi
passed=$((passed + 1))
echo "PASS [5/7]: stop_service cleanly stops a setsid-managed process group"

# Test 6: sync_npm_deps runs npm ci when lockfile hash is new/changed and skips when unchanged
mkdir -p "$EDUTRACK_ROOT_DIR/mock-app"
printf '{"lockfileVersion":3,"rev":1}\n' > "$EDUTRACK_ROOT_DIR/mock-app/package-lock.json"
NPM_CALL_LOG="$TMP_DIR/npm_calls.log"
: > "$NPM_CALL_LOG"
npm() {
  if [[ "${1:-}" == "ci" ]]; then
    echo "ci" >> "$NPM_CALL_LOG"
    mkdir -p node_modules
  fi
}
sync_npm_deps "mock-app" >/dev/null
assert_eq "1" "$(wc -l < "$NPM_CALL_LOG" | tr -d '[:space:]')" "sync_npm_deps should run npm ci on initial install"
sync_npm_deps "mock-app" >/dev/null
assert_eq "1" "$(wc -l < "$NPM_CALL_LOG" | tr -d '[:space:]')" "sync_npm_deps should skip npm ci when package-lock.json is unchanged"
passed=$((passed + 1))
echo "PASS [6/7]: sync_npm_deps avoids redundant npm ci when package-lock.json is unchanged"

# Test 7: sync_npm_deps re-runs npm ci when package-lock.json changes (e.g. after git pull)
printf '{"lockfileVersion":3,"rev":2}\n' > "$EDUTRACK_ROOT_DIR/mock-app/package-lock.json"
sync_npm_deps "mock-app" >/dev/null
assert_eq "2" "$(wc -l < "$NPM_CALL_LOG" | tr -d '[:space:]')" "sync_npm_deps should run npm ci when package-lock.json changes"
passed=$((passed + 1))
echo "PASS [7/7]: sync_npm_deps triggers npm ci deterministically when package-lock.json changes"

echo "All ${passed}/7 edutrack.sh regression tests passed."
