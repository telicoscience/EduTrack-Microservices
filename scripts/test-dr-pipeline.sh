#!/usr/bin/env bash
# End-to-End Disposable Verification Drill for EduTrack DR Pipeline (#86, #87, #88, #90)
#
# Creates an isolated ephemeral PostgreSQL 16 source container loaded with the real
# Flyway V1__baseline.sql schemas for all 6 EduTrack databases + synthetic academic data,
# executes backup-postgres.sh (positive + negative failure alert), runs restore-drill.sh
# into a second disposable PostgreSQL 16 container, verifies reconcile-academic-data.sh
# (both 0-anomaly and orphan-detection cases), and cleans up all temporary containers.

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC_CTR="edutrack-dr-src-$$"
TMP_ROOT="$(mktemp -d)"
PASS_FILE="${TMP_ROOT}/external-key.txt"
BACKUP_OUT="${TMP_ROOT}/backups"
SRC_PORT=0

cleanup() {
  docker rm -f "$SRC_CTR" >/dev/null 2>&1 || true
  rm -rf "$TMP_ROOT"
}
trap cleanup EXIT

echo "edutrack-synthetic-dr-test-passphrase-2027" > "$PASS_FILE"
chmod 600 "$PASS_FILE"

echo "=== [DR TEST 1/5] Starting ephemeral source PostgreSQL 16 container (${SRC_CTR}) ==="
docker run -d \
  --name "$SRC_CTR" \
  -p 127.0.0.1:0:5432 \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=synthetic_pg_pass \
  -e POSTGRES_DB=postgres \
  postgres:16 >/dev/null

SRC_PORT="$(docker port "$SRC_CTR" 5432/tcp | head -n 1 | awk -F: '{print $NF}')"
for _ in $(seq 1 30); do
  if docker exec "$SRC_CTR" pg_isready -U postgres -d postgres >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

# Apply real Flyway V1__baseline.sql across all 6 logical databases
declare -A DB_MIGRATIONS=(
  ["identity_db"]="identity-service/src/main/resources/db/migration/V1__baseline.sql"
  ["student_db"]="student-service/src/main/resources/db/migration/V1__baseline.sql"
  ["classroom_db"]="classroom-service/src/main/resources/db/migration/V1__baseline.sql"
  ["activity_db"]="activity-service/src/main/resources/db/migration/V1__baseline.sql"
  ["grade_db"]="grade-service/src/main/resources/db/migration/V1__baseline.sql"
  ["notification_db"]="notification-service/src/main/resources/db/migration/V1__baseline.sql"
)

for db in identity_db student_db classroom_db activity_db grade_db notification_db; do
  docker exec "$SRC_CTR" psql -U postgres -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE ${db};" >/dev/null
  docker exec -i "$SRC_CTR" psql -U postgres -d "$db" -v ON_ERROR_STOP=1 < "${REPO_ROOT}/${DB_MIGRATIONS[$db]}" >/dev/null
done

# Seed strictly synthetic cross-service academic dataset
docker exec -i "$SRC_CTR" psql -U postgres -d identity_db -v ON_ERROR_STOP=1 <<'SQL' >/dev/null
INSERT INTO user_accounts (id, email, full_name, password_hash, role, active, activated, failed_login_attempts, created_at, updated_at)
VALUES (1, 'manager@example.invalid', 'Direção DR', '$2a$10$syntheticHashOnlyForDrill', 'MANAGER', TRUE, TRUE, 0, NOW(), NOW());
SQL

docker exec -i "$SRC_CTR" psql -U postgres -d student_db -v ON_ERROR_STOP=1 <<'SQL' >/dev/null
INSERT INTO students (id, name, registration, grade, class_group, shift, status)
VALUES (101, 'Estudante Sintético Um', '2026-DR-01', '8º Ano', 'A', 'Manhã', 'ACTIVE');
INSERT INTO guardians (id, name, email, active, created_at)
VALUES (201, 'Responsável Sintético', 'guardian-dr@example.invalid', TRUE, NOW());
INSERT INTO guardian_student_relationships (id, student_id, guardian_id, relationship_type, primary_guardian, access_scope, status, started_at, created_at, active_relationship_key)
VALUES (301, 101, 201, 'MOTHER', TRUE, 'READ_ONLY_REPORT_CARD', 'ACTIVE', '2026-02-01', NOW(), '201:101');
SQL

docker exec -i "$SRC_CTR" psql -U postgres -d classroom_db -v ON_ERROR_STOP=1 <<'SQL' >/dev/null
INSERT INTO academic_periods (id, code, name, school_year, period_type, start_date, end_date, status, school_code)
VALUES (10, '2026-B1', '1º Bimestre', 2026, 'BIMESTER', '2026-02-01', '2026-04-30', 'ACTIVE', 'HORIZONTE');
INSERT INTO subjects (id, code, name, active)
VALUES (20, 'MAT', 'Matemática', TRUE);
INSERT INTO teachers (id, employee_code, name, email, active)
VALUES (30, 'PROF-DR-01', 'Docente Sintético', 'teacher-dr@example.invalid', TRUE);
INSERT INTO classrooms (id, name, grade, school_year, shift, capacity, school_code)
VALUES (40, 'A', '8º Ano', 2026, 'Manhã', 30, 'HORIZONTE');
INSERT INTO teaching_assignments (id, teacher_id, classroom_id, subject_id, academic_period_id, status, active_assignment_key)
VALUES (50, 30, 40, 20, 10, 'ACTIVE', '30:40:20:10');
INSERT INTO enrollments (id, student_id, classroom_id, academic_period_id, enrollment_date, status, status_changed_at, active_student_period_key)
VALUES (60, 101, 40, 10, '2026-02-02', 'ACTIVE', NOW(), '101:10');
INSERT INTO attendance_sessions (id, teaching_assignment_id, attendance_date, teaching_periods, session_scope_key, created_at, updated_at)
VALUES (70, 50, '2026-03-10', 2, '50:2026-03-10', NOW(), NOW());
INSERT INTO attendance_records (id, session_id, student_id, status, updated_at)
VALUES (80, 70, 101, 'PRESENT', NOW());
SQL

docker exec -i "$SRC_CTR" psql -U postgres -d activity_db -v ON_ERROR_STOP=1 <<'SQL' >/dev/null
INSERT INTO activities (id, title, type, status, classroom_id, subject_id, academic_period_id, teaching_assignment_id, max_score, weight, due_date, active_activity_key, created_at, updated_at)
VALUES (90, 'Avaliação DR 1', 'EXAM', 'PUBLISHED', 40, 20, 10, 50, 10.00, 1.00, '2026-03-20', '40:20:10:2026-03-20:avaliacao dr 1', NOW(), NOW());
SQL

docker exec -i "$SRC_CTR" psql -U postgres -d grade_db -v ON_ERROR_STOP=1 <<'SQL' >/dev/null
INSERT INTO grading_policies (id, code, name, passing_score, average_strategy, recovery_strategy, rounding_scale, rounding_strategy, missing_grade_as_zero, active, active_scope_key, policy_version, updated_at)
VALUES (1, 'DR-STD', 'Política DR', 6.00, 'WEIGHTED_AVERAGE', 'REPLACE_IF_HIGHER', 2, 'HALF_UP', FALSE, TRUE, 'DEFAULT', 1, NOW());
INSERT INTO grades (id, student_id, activity_id, classroom_id, subject_id, academic_period_id, activity_title, activity_type, activity_max_score, activity_weight, score, excused, status, version, recorded_at, updated_at)
VALUES (100, 101, 90, 40, 20, 10, 'Avaliação DR 1', 'EXAM', 10.00, 1.00, 8.50, FALSE, 'PUBLISHED', 0, NOW(), NOW());
INSERT INTO grade_history (id, grade_id, student_id, activity_id, previous_score, new_score, previous_status, new_status, change_reason, actor_role, changed_at)
VALUES (110, 100, 101, 90, NULL, 8.50, NULL, 'PUBLISHED', 'Synthetic drill seed', 'TEACHER', NOW());
SQL

docker exec -i "$SRC_CTR" psql -U postgres -d notification_db -v ON_ERROR_STOP=1 <<'SQL' >/dev/null
INSERT INTO notifications (id, event_id, event_type, audience, student_id, classroom_id, subject_id, academic_period_id, reference_id, title, message, delivery_status, is_read, created_at)
VALUES (120, 'evt-dr-001', 'grade.published', 'STUDENT', 101, 40, 20, 10, 100, 'Nova nota publicada', 'Nota 8,5 publicada em Matemática', 'DELIVERED', FALSE, NOW());
SQL

echo "=== [DR TEST 2/5] Running encrypted 6-DB backup + negative alert test ==="
BACKUP_LOG="${TMP_ROOT}/backup.log"
POSTGRES_USER=postgres \
POSTGRES_PASSWORD=synthetic_pg_pass \
BACKUP_PASSPHRASE_FILE="$PASS_FILE" \
BACKUP_PORT_IDENTITY="$SRC_PORT" \
BACKUP_PORT_STUDENT="$SRC_PORT" \
BACKUP_PORT_CLASSROOM="$SRC_PORT" \
BACKUP_PORT_ACTIVITY="$SRC_PORT" \
BACKUP_PORT_GRADE="$SRC_PORT" \
BACKUP_PORT_NOTIFICATION="$SRC_PORT" \
  "${REPO_ROOT}/scripts/backup-postgres.sh" --mode tcp --host 127.0.0.1 --output-dir "$BACKUP_OUT" | tee "$BACKUP_LOG"

# Verify zero plaintext secrets leaked into logs or manifest
if grep -qiE "synthetic_pg_pass|edutrack-synthetic-dr-test-passphrase" "$BACKUP_LOG" "${BACKUP_OUT}"/*/manifest.json; then
  echo "FAIL: Secret leaked into backup log or manifest!" >&2
  exit 1
fi

# Verify failure alerting on unreachable port
BAD_ERR="${TMP_ROOT}/bad-backup.err"
if POSTGRES_PASSWORD=synthetic_pg_pass BACKUP_PASSPHRASE_FILE="$PASS_FILE" BACKUP_PORT_IDENTITY=1 \
  "${REPO_ROOT}/scripts/backup-postgres.sh" --mode tcp --host 127.0.0.1 --output-dir "${TMP_ROOT}/bad-out" 2>"$BAD_ERR"; then
  echo "FAIL: Expected backup-postgres.sh to fail on unreachable port" >&2
  exit 1
fi
grep -q '"tag":"BACKUP_ALERT"' "$BAD_ERR"
echo "OK: Failure signaling verified ($(cat "$BAD_ERR"))"

LATEST_BACKUP="$(find "$BACKUP_OUT" -mindepth 1 -maxdepth 1 -type d | head -n 1)"

echo "=== [DR TEST 3/5] Running disposable restore drill + safety flag check ==="
# Safety guardrail: must refuse without --disposable
if BACKUP_PASSPHRASE_FILE="$PASS_FILE" "${REPO_ROOT}/scripts/restore-drill.sh" --backup-dir "$LATEST_BACKUP" 2>/dev/null; then
  echo "FAIL: restore-drill.sh must refuse to run without --disposable" >&2
  exit 1
fi

BACKUP_PASSPHRASE_FILE="$PASS_FILE" \
  "${REPO_ROOT}/scripts/restore-drill.sh" --disposable --backup-dir "$LATEST_BACKUP"

echo "=== [DR TEST 4/5] Running read-only cross-service reconciliation (0 anomalies expected) ==="
POSTGRES_USER=postgres \
POSTGRES_PASSWORD=synthetic_pg_pass \
  "${REPO_ROOT}/scripts/reconcile-academic-data.sh" \
  --host 127.0.0.1 \
  --port-identity "$SRC_PORT" \
  --port-student "$SRC_PORT" \
  --port-classroom "$SRC_PORT" \
  --port-activity "$SRC_PORT" \
  --port-grade "$SRC_PORT" \
  --port-notification "$SRC_PORT"

echo "=== [DR TEST 5/5] Negative reconciliation check: orphan enrollment must be detected ==="
docker exec -i "$SRC_CTR" psql -U postgres -d classroom_db -v ON_ERROR_STOP=1 <<'SQL' >/dev/null
INSERT INTO enrollments (id, student_id, classroom_id, academic_period_id, enrollment_date, status, status_changed_at, active_student_period_key)
VALUES (61, 99999, 40, 10, '2026-02-02', 'ACTIVE', NOW(), '99999:10');
SQL

if POSTGRES_USER=postgres POSTGRES_PASSWORD=synthetic_pg_pass \
  "${REPO_ROOT}/scripts/reconcile-academic-data.sh" \
  --host 127.0.0.1 \
  --port-identity "$SRC_PORT" \
  --port-student "$SRC_PORT" \
  --port-classroom "$SRC_PORT" \
  --port-activity "$SRC_PORT" \
  --port-grade "$SRC_PORT" \
  --port-notification "$SRC_PORT" >/dev/null 2>&1; then
  echo "FAIL: Expected reconcile-academic-data.sh to detect orphan student_id=99999" >&2
  exit 1
fi
echo "OK: Orphan enrollment detection verified!"
echo "ALL DR PIPELINE TESTS PASSED!"
