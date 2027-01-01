#!/usr/bin/env bash
# EduTrack Disposable Backup Restore Drill & Integrity Verifier (#87)
#
# Decrypts and restores an encrypted 6-database backup directory into a brand-new,
# ephemeral postgres:16 Docker container (never touching local dev volumes or ports
# 5433-5438), verifies SHA-256 checksums, confirms restored row counts and cross-service
# referential integrity, measures elapsed recovery seconds, and tears down the
# disposable container cleanly on exit.
#
# Usage:
#   BACKUP_ENCRYPTION_PASSPHRASE="..." ./scripts/restore-drill.sh --disposable --backup-dir /tmp/edutrack-backups/20270101T120000Z

set -euo pipefail

DISPOSABLE="false"
BACKUP_DIR=""
POSTGRES_IMAGE="${DR_POSTGRES_IMAGE:-postgres:16}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --disposable) DISPOSABLE="true"; shift ;;
    --backup-dir) BACKUP_DIR="$2"; shift 2 ;;
    --image) POSTGRES_IMAGE="$2"; shift 2 ;;
    -h|--help)
      sed -n '2,12p' "$0"
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 2
      ;;
  esac
done

if [[ "$DISPOSABLE" != "true" ]]; then
  echo "ERROR: Refusing to run restore drill without explicit --disposable flag (protects active volumes)." >&2
  exit 2
fi

if [[ -z "$BACKUP_DIR" || ! -d "$BACKUP_DIR" ]]; then
  echo "ERROR: --backup-dir must point to an existing encrypted backup directory." >&2
  exit 2
fi

PASS_SOURCE_ARG=""
if [[ -n "${BACKUP_PASSPHRASE_FILE:-}" ]]; then
  PASS_SOURCE_ARG="file:${BACKUP_PASSPHRASE_FILE}"
elif [[ -n "${BACKUP_ENCRYPTION_PASSPHRASE:-}" ]]; then
  PASS_SOURCE_ARG="env:BACKUP_ENCRYPTION_PASSPHRASE"
else
  echo "ERROR: Set BACKUP_ENCRYPTION_PASSPHRASE or BACKUP_PASSPHRASE_FILE." >&2
  exit 2
fi

if [[ ! -f "${BACKUP_DIR}/SHA256SUMS" ]]; then
  echo "ERROR: Missing SHA256SUMS in ${BACKUP_DIR}." >&2
  exit 1
fi

echo "[1/5] Verifying SHA-256 integrity of encrypted archives..."
(cd "$BACKUP_DIR" && sha256sum -c SHA256SUMS)

CONTAINER_NAME="edutrack-dr-drill-$$"
TMP_WORK="$(mktemp -d)"

cleanup() {
  docker rm -f "$CONTAINER_NAME" >/dev/null 2>&1 || true
  rm -rf "$TMP_WORK"
}
trap cleanup EXIT

START_EPOCH="$(date +%s)"

echo "[2/5] Starting isolated disposable ${POSTGRES_IMAGE} container (${CONTAINER_NAME})..."
docker run -d \
  --name "$CONTAINER_NAME" \
  -e POSTGRES_USER=dr_admin \
  -e POSTGRES_PASSWORD=dr_disposable_pw \
  -e POSTGRES_DB=postgres \
  "$POSTGRES_IMAGE" >/dev/null

ready="false"
for _ in $(seq 1 30); do
  if docker exec "$CONTAINER_NAME" pg_isready -U dr_admin -d postgres >/dev/null 2>&1; then
    ready="true"
    break
  fi
  sleep 1
done

if [[ "$ready" != "true" ]]; then
  echo "ERROR: Disposable PostgreSQL container did not become ready within 30s." >&2
  exit 1
fi

# Canonical restoration sequence matching docs/disaster-recovery-plan.md (#88)
RESTORE_ORDER=(
  "identity_db"
  "student_db"
  "classroom_db"
  "activity_db"
  "grade_db"
  "notification_db"
)

echo "[3/5] Decrypting and restoring all 6 databases in canonical dependency order..."
for db_name in "${RESTORE_ORDER[@]}"; do
  enc_file="${BACKUP_DIR}/${db_name}.dump.enc"
  dec_file="${TMP_WORK}/${db_name}.dump"

  if [[ ! -f "$enc_file" ]]; then
    echo "ERROR: Expected encrypted archive missing: ${enc_file}" >&2
    exit 1
  fi

  openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 \
    -in "$enc_file" \
    -out "$dec_file" \
    -pass "$PASS_SOURCE_ARG"

  docker exec "$CONTAINER_NAME" psql -U dr_admin -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE ${db_name};" >/dev/null
  docker cp "$dec_file" "${CONTAINER_NAME}:/tmp/${db_name}.dump"
  docker exec "$CONTAINER_NAME" pg_restore \
    -U dr_admin \
    -d "$db_name" \
    --no-owner \
    --no-privileges \
    --exit-on-error \
    "/tmp/${db_name}.dump"
  docker exec "$CONTAINER_NAME" rm -f "/tmp/${db_name}.dump"
  rm -f "$dec_file"
done

echo "[4/5] Verifying restored table counts and cross-service academic invariants..."
query_scalar() {
  local db="$1"
  local sql="$2"
  docker exec "$CONTAINER_NAME" psql -U dr_admin -d "$db" -tAc "$sql"
}

USER_COUNT="$(query_scalar identity_db "SELECT COUNT(*) FROM user_accounts;")"
STUDENT_COUNT="$(query_scalar student_db "SELECT COUNT(*) FROM students;")"
GUARDIAN_REL_COUNT="$(query_scalar student_db "SELECT COUNT(*) FROM guardian_student_relationships;")"
CLASSROOM_COUNT="$(query_scalar classroom_db "SELECT COUNT(*) FROM classrooms;")"
ENROLLMENT_COUNT="$(query_scalar classroom_db "SELECT COUNT(*) FROM enrollments;")"
ATTENDANCE_SESSION_COUNT="$(query_scalar classroom_db "SELECT COUNT(*) FROM attendance_sessions;")"
ATTENDANCE_RECORD_COUNT="$(query_scalar classroom_db "SELECT COUNT(*) FROM attendance_records;")"
ACTIVITY_COUNT="$(query_scalar activity_db "SELECT COUNT(*) FROM activities;")"
GRADE_COUNT="$(query_scalar grade_db "SELECT COUNT(*) FROM grades;")"
GRADE_HISTORY_COUNT="$(query_scalar grade_db "SELECT COUNT(*) FROM grade_history;")"
NOTIFICATION_COUNT="$(query_scalar notification_db "SELECT COUNT(*) FROM notifications;")"

# Cross-service referential integrity checks (export IDs from owning DBs and check orphans)
query_scalar student_db "SELECT id FROM students ORDER BY id;" > "${TMP_WORK}/student_ids.txt"
query_scalar classroom_db "SELECT id FROM classrooms ORDER BY id;" > "${TMP_WORK}/classroom_ids.txt"
query_scalar activity_db "SELECT id FROM activities ORDER BY id;" > "${TMP_WORK}/activity_ids.txt"

ORPHAN_ENROLLMENTS=0
while IFS= read -r sid; do
  [[ -z "$sid" ]] && continue
  if ! grep -qx "$sid" "${TMP_WORK}/student_ids.txt"; then
    ORPHAN_ENROLLMENTS=$((ORPHAN_ENROLLMENTS + 1))
  fi
done < <(query_scalar classroom_db "SELECT DISTINCT student_id FROM enrollments;")

ORPHAN_GRADES_STUDENT=0
while IFS= read -r sid; do
  [[ -z "$sid" ]] && continue
  if ! grep -qx "$sid" "${TMP_WORK}/student_ids.txt"; then
    ORPHAN_GRADES_STUDENT=$((ORPHAN_GRADES_STUDENT + 1))
  fi
done < <(query_scalar grade_db "SELECT DISTINCT student_id FROM grades;")

ORPHAN_GRADES_ACTIVITY=0
while IFS= read -r aid; do
  [[ -z "$aid" ]] && continue
  if ! grep -qx "$aid" "${TMP_WORK}/activity_ids.txt"; then
    ORPHAN_GRADES_ACTIVITY=$((ORPHAN_GRADES_ACTIVITY + 1))
  fi
done < <(query_scalar grade_db "SELECT DISTINCT activity_id FROM grades;")

ORPHAN_ACTIVITIES_CLASSROOM=0
while IFS= read -r cid; do
  [[ -z "$cid" ]] && continue
  if ! grep -qx "$cid" "${TMP_WORK}/classroom_ids.txt"; then
    ORPHAN_ACTIVITIES_CLASSROOM=$((ORPHAN_ACTIVITIES_CLASSROOM + 1))
  fi
done < <(query_scalar activity_db "SELECT DISTINCT classroom_id FROM activities;")

END_EPOCH="$(date +%s)"
ELAPSED_SEC=$((END_EPOCH - START_EPOCH))

echo "[5/5] Restore drill summary:"
cat <<EOF
{
  "status": "VERIFIED",
  "backupDir": "${BACKUP_DIR}",
  "postgresImage": "${POSTGRES_IMAGE}",
  "elapsedSeconds": ${ELAPSED_SEC},
  "restoredCounts": {
    "user_accounts": ${USER_COUNT},
    "students": ${STUDENT_COUNT},
    "guardian_student_relationships": ${GUARDIAN_REL_COUNT},
    "classrooms": ${CLASSROOM_COUNT},
    "enrollments": ${ENROLLMENT_COUNT},
    "attendance_sessions": ${ATTENDANCE_SESSION_COUNT},
    "attendance_records": ${ATTENDANCE_RECORD_COUNT},
    "activities": ${ACTIVITY_COUNT},
    "grades": ${GRADE_COUNT},
    "grade_history": ${GRADE_HISTORY_COUNT},
    "notifications": ${NOTIFICATION_COUNT}
  },
  "crossServiceOrphans": {
    "enrollmentsMissingStudent": ${ORPHAN_ENROLLMENTS},
    "gradesMissingStudent": ${ORPHAN_GRADES_STUDENT},
    "gradesMissingActivity": ${ORPHAN_GRADES_ACTIVITY},
    "activitiesMissingClassroom": ${ORPHAN_ACTIVITIES_CLASSROOM}
  }
}
EOF

TOTAL_ORPHANS=$((ORPHAN_ENROLLMENTS + ORPHAN_GRADES_STUDENT + ORPHAN_GRADES_ACTIVITY + ORPHAN_ACTIVITIES_CLASSROOM))
if [[ "$TOTAL_ORPHANS" -gt 0 ]]; then
  echo "ERROR: Detected ${TOTAL_ORPHANS} cross-service referential integrity orphan(s) after restore." >&2
  exit 1
fi

echo "OK: Disposable 6-database restore drill passed in ${ELAPSED_SEC}s with 0 cross-service orphans."
