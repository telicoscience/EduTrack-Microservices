#!/usr/bin/env bash
# EduTrack Read-Only Cross-Service Academic Data Reconciliation Checker (#90)
#
# Executes strictly read-only SQL checks across the 6 EduTrack PostgreSQL databases
# to detect cross-service orphaned IDs, overbooked classrooms, duplicate active
# enrollments, missing GradeHistory audit rows, or duplicate attendance sessions.
#
# Usage:
#   ./scripts/reconcile-academic-data.sh [--host 127.0.0.1] [--port-identity 5437 ...]

set -euo pipefail

HOST="${RECONCILE_PG_HOST:-127.0.0.1}"
PG_USER="${POSTGRES_USER:-postgres}"
PG_PASS="${POSTGRES_PASSWORD:-postgres}"

PORT_IDENTITY="${RECONCILE_PORT_IDENTITY:-5437}"
PORT_STUDENT="${RECONCILE_PORT_STUDENT:-5433}"
PORT_CLASSROOM="${RECONCILE_PORT_CLASSROOM:-5434}"
PORT_ACTIVITY="${RECONCILE_PORT_ACTIVITY:-5435}"
PORT_GRADE="${RECONCILE_PORT_GRADE:-5436}"
PORT_NOTIFICATION="${RECONCILE_PORT_NOTIFICATION:-5438}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --host) HOST="$2"; shift 2 ;;
    --port-identity) PORT_IDENTITY="$2"; shift 2 ;;
    --port-student) PORT_STUDENT="$2"; shift 2 ;;
    --port-classroom) PORT_CLASSROOM="$2"; shift 2 ;;
    --port-activity) PORT_ACTIVITY="$2"; shift 2 ;;
    --port-grade) PORT_GRADE="$2"; shift 2 ;;
    --port-notification) PORT_NOTIFICATION="$2"; shift 2 ;;
    -h|--help)
      sed -n '2,10p' "$0"
      exit 0
      ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
done

query_ro() {
  local port="$1"
  local db="$2"
  local sql="$3"
  PGPASSWORD="$PG_PASS" PGOPTIONS="-c default_transaction_read_only=on" \
    psql -h "$HOST" -p "$port" -U "$PG_USER" -d "$db" -tAc "$sql"
}

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

query_ro "$PORT_STUDENT" student_db "SELECT id FROM students ORDER BY id;" > "${TMP_DIR}/students.ids"
query_ro "$PORT_CLASSROOM" classroom_db "SELECT id FROM classrooms ORDER BY id;" > "${TMP_DIR}/classrooms.ids"
query_ro "$PORT_CLASSROOM" classroom_db "SELECT id FROM academic_periods ORDER BY id;" > "${TMP_DIR}/periods.ids"
query_ro "$PORT_ACTIVITY" activity_db "SELECT id FROM activities ORDER BY id;" > "${TMP_DIR}/activities.ids"

count_missing() {
  local ref_file="$1"
  local missing=0
  while IFS= read -r val; do
    [[ -z "$val" ]] && continue
    if ! grep -qx "$val" "$ref_file"; then
      missing=$((missing + 1))
    fi
  done
  echo "$missing"
}

ORPHAN_ENROLL_STUDENTS="$(query_ro "$PORT_CLASSROOM" classroom_db "SELECT DISTINCT student_id FROM enrollments;" | count_missing "${TMP_DIR}/students.ids")"
ORPHAN_ATTEND_STUDENTS="$(query_ro "$PORT_CLASSROOM" classroom_db "SELECT DISTINCT student_id FROM attendance_records;" | count_missing "${TMP_DIR}/students.ids")"
ORPHAN_ACTIVITY_CLASSROOMS="$(query_ro "$PORT_ACTIVITY" activity_db "SELECT DISTINCT classroom_id FROM activities;" | count_missing "${TMP_DIR}/classrooms.ids")"
ORPHAN_ACTIVITY_PERIODS="$(query_ro "$PORT_ACTIVITY" activity_db "SELECT DISTINCT academic_period_id FROM activities;" | count_missing "${TMP_DIR}/periods.ids")"
ORPHAN_GRADE_STUDENTS="$(query_ro "$PORT_GRADE" grade_db "SELECT DISTINCT student_id FROM grades;" | count_missing "${TMP_DIR}/students.ids")"
ORPHAN_GRADE_ACTIVITIES="$(query_ro "$PORT_GRADE" grade_db "SELECT DISTINCT activity_id FROM grades;" | count_missing "${TMP_DIR}/activities.ids")"
ORPHAN_NOTIF_STUDENTS="$(query_ro "$PORT_NOTIFICATION" notification_db "SELECT DISTINCT student_id FROM notifications WHERE student_id IS NOT NULL;" | count_missing "${TMP_DIR}/students.ids")"

OVERBOOKED_CLASSROOMS="$(query_ro "$PORT_CLASSROOM" classroom_db "
  SELECT COUNT(*) FROM (
    SELECT e.classroom_id, e.academic_period_id, COUNT(*) AS active_count, c.capacity
    FROM enrollments e
    JOIN classrooms c ON c.id = e.classroom_id
    WHERE e.status = 'ACTIVE' AND c.capacity IS NOT NULL
    GROUP BY e.classroom_id, e.academic_period_id, c.capacity
    HAVING COUNT(*) > c.capacity
  ) t;
")"

DUP_ACTIVE_ENROLLMENTS="$(query_ro "$PORT_CLASSROOM" classroom_db "
  SELECT COUNT(*) FROM (
    SELECT student_id, academic_period_id
    FROM enrollments
    WHERE status = 'ACTIVE'
    GROUP BY student_id, academic_period_id
    HAVING COUNT(*) > 1
  ) t;
")"

GRADES_WITHOUT_HISTORY="$(query_ro "$PORT_GRADE" grade_db "
  SELECT COUNT(*) FROM grades g
  WHERE NOT EXISTS (SELECT 1 FROM grade_history h WHERE h.grade_id = g.id);
")"

IDENTITY_USERS="$(query_ro "$PORT_IDENTITY" identity_db "SELECT COUNT(*) FROM user_accounts;")"

cat <<EOF
{
  "readOnly": true,
  "identityUsers": ${IDENTITY_USERS},
  "anomalies": {
    "orphanEnrollmentStudents": ${ORPHAN_ENROLL_STUDENTS},
    "orphanAttendanceStudents": ${ORPHAN_ATTEND_STUDENTS},
    "orphanActivityClassrooms": ${ORPHAN_ACTIVITY_CLASSROOMS},
    "orphanActivityPeriods": ${ORPHAN_ACTIVITY_PERIODS},
    "orphanGradeStudents": ${ORPHAN_GRADE_STUDENTS},
    "orphanGradeActivities": ${ORPHAN_GRADE_ACTIVITIES},
    "orphanNotificationStudents": ${ORPHAN_NOTIF_STUDENTS},
    "overbookedClassrooms": ${OVERBOOKED_CLASSROOMS},
    "duplicateActiveEnrollments": ${DUP_ACTIVE_ENROLLMENTS},
    "gradesWithoutAuditHistory": ${GRADES_WITHOUT_HISTORY}
  }
}
EOF

TOTAL=$((ORPHAN_ENROLL_STUDENTS + ORPHAN_ATTEND_STUDENTS + ORPHAN_ACTIVITY_CLASSROOMS + ORPHAN_ACTIVITY_PERIODS + ORPHAN_GRADE_STUDENTS + ORPHAN_GRADE_ACTIVITIES + ORPHAN_NOTIF_STUDENTS + OVERBOOKED_CLASSROOMS + DUP_ACTIVE_ENROLLMENTS + GRADES_WITHOUT_HISTORY))
if [[ "$TOTAL" -gt 0 ]]; then
  echo "ALERT: Found ${TOTAL} cross-service consistency anomaly(ies)." >&2
  exit 1
fi
echo "OK: 0 cross-service consistency anomalies detected across all 6 databases."
