#!/usr/bin/env bash
# EduTrack Automated Encrypted 6-Database PostgreSQL Backup Pipeline (#86)
#
# Features:
# - Dumps all 6 logical EduTrack databases in PostgreSQL custom format (`pg_dump -Fc`).
# - Encrypts every archive at rest with AES-256-CBC + PBKDF2 (200,000 iterations) via OpenSSL.
# - Generates and verifies SHA-256 checksums for every encrypted archive.
# - Enforces retention pruning (`BACKUP_RETENTION_DAYS`, default 14).
# - Emits a structured JSON `[BACKUP_ALERT]` payload and exits non-zero on any failure.
# - Never writes plaintext passwords or encryption keys into logs or backup directories.
#
# Usage:
#   BACKUP_ENCRYPTION_PASSPHRASE="..." ./scripts/backup-postgres.sh --output-dir /var/backups/edutrack
#   BACKUP_PASSPHRASE_FILE=/run/secrets/backup.key ./scripts/backup-postgres.sh --mode docker --output-dir /tmp/edutrack-backups

set -euo pipefail

OUTPUT_DIR=""
MODE="tcp" # "tcp" (direct pg_dump to host:port) or "docker" (docker exec into containers)
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-14}"
HOST="${BACKUP_PG_HOST:-127.0.0.1}"
PG_USER="${POSTGRES_USER:-postgres}"
PG_PASS="${POSTGRES_PASSWORD:-postgres}"

# Default local ports matching docker-compose.yml (override via env for consolidated/disposable hosts)
PORT_IDENTITY="${BACKUP_PORT_IDENTITY:-5437}"
PORT_STUDENT="${BACKUP_PORT_STUDENT:-5433}"
PORT_CLASSROOM="${BACKUP_PORT_CLASSROOM:-5434}"
PORT_ACTIVITY="${BACKUP_PORT_ACTIVITY:-5435}"
PORT_GRADE="${BACKUP_PORT_GRADE:-5436}"
PORT_NOTIFICATION="${BACKUP_PORT_NOTIFICATION:-5438}"

# Default container names when --mode docker is used
CTR_IDENTITY="${BACKUP_CONTAINER_IDENTITY:-edutrack-identity-db}"
CTR_STUDENT="${BACKUP_CONTAINER_STUDENT:-edutrack-student-db}"
CTR_CLASSROOM="${BACKUP_CONTAINER_CLASSROOM:-edutrack-classroom-db}"
CTR_ACTIVITY="${BACKUP_CONTAINER_ACTIVITY:-edutrack-activity-db}"
CTR_GRADE="${BACKUP_CONTAINER_GRADE:-edutrack-grade-db}"
CTR_NOTIFICATION="${BACKUP_CONTAINER_NOTIFICATION:-edutrack-notification-db}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --output-dir) OUTPUT_DIR="$2"; shift 2 ;;
    --mode) MODE="$2"; shift 2 ;;
    --host) HOST="$2"; shift 2 ;;
    --retention-days) RETENTION_DAYS="$2"; shift 2 ;;
    -h|--help)
      sed -n '2,17p' "$0"
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 2
      ;;
  esac
done

emit_alert() {
  local severity="$1"
  local stage="$2"
  local db="$3"
  local detail="$4"
  local ts
  ts="$(date -u +"%Y-%m-%dT%H:%M:%SZ")"
  printf '{"tag":"BACKUP_ALERT","timestamp":"%s","severity":"%s","stage":"%s","database":"%s","detail":"%s"}\n' \
    "$ts" "$severity" "$stage" "$db" "${detail//\"/\'}" >&2
}

if [[ -z "$OUTPUT_DIR" ]]; then
  emit_alert "ERROR" "config" "all" "Missing required --output-dir argument"
  exit 2
fi

if [[ "$MODE" != "tcp" && "$MODE" != "docker" ]]; then
  emit_alert "ERROR" "config" "all" "Invalid --mode '$MODE' (expected 'tcp' or 'docker')"
  exit 2
fi

if ! command -v openssl >/dev/null 2>&1; then
  emit_alert "ERROR" "dependency" "all" "openssl is required for AES-256 encryption"
  exit 1
fi

USE_DOCKER_PGDUMP="false"
if [[ "$MODE" == "tcp" ]]; then
  host_pg_major=0
  if command -v pg_dump >/dev/null 2>&1; then
    host_pg_major="$(pg_dump --version | sed -nE 's/.* ([0-9]+)\..*/\1/p' | head -n 1)"
    host_pg_major="${host_pg_major:-0}"
  fi
  if [[ "$host_pg_major" -lt 16 ]]; then
    if command -v docker >/dev/null 2>&1; then
      USE_DOCKER_PGDUMP="true"
    else
      emit_alert "ERROR" "dependency" "all" "pg_dump >= 16 or docker (postgres:16 image) is required in tcp mode"
      exit 1
    fi
  fi
fi

PASS_SOURCE_ARG=""
if [[ -n "${BACKUP_PASSPHRASE_FILE:-}" ]]; then
  if [[ ! -r "$BACKUP_PASSPHRASE_FILE" ]]; then
    emit_alert "ERROR" "encryption" "all" "BACKUP_PASSPHRASE_FILE is not readable"
    exit 2
  fi
  # Guardrail: refuse key files stored inside the backup destination directory
  real_out="$(mkdir -p "$OUTPUT_DIR" && cd "$OUTPUT_DIR" && pwd -P)"
  real_key="$(cd "$(dirname "$BACKUP_PASSPHRASE_FILE")" && pwd -P)/$(basename "$BACKUP_PASSPHRASE_FILE")"
  if [[ "$real_key" == "$real_out"* ]]; then
    emit_alert "ERROR" "security" "all" "Refusing encryption key stored inside backup output directory"
    exit 2
  fi
  PASS_SOURCE_ARG="file:${BACKUP_PASSPHRASE_FILE}"
elif [[ -n "${BACKUP_ENCRYPTION_PASSPHRASE:-}" ]]; then
  PASS_SOURCE_ARG="env:BACKUP_ENCRYPTION_PASSPHRASE"
else
  emit_alert "ERROR" "encryption" "all" "Set BACKUP_ENCRYPTION_PASSPHRASE or BACKUP_PASSPHRASE_FILE (plaintext backups prohibited)"
  exit 2
fi

TIMESTAMP="$(date -u +"%Y%m%dT%H%M%SZ")"
RUN_DIR="${OUTPUT_DIR}/${TIMESTAMP}"
mkdir -p "$RUN_DIR"
chmod 700 "$RUN_DIR"

# Canonical restoration/backup inventory order matching docs/disaster-recovery-plan.md
DBS=(
  "identity_db:${PORT_IDENTITY}:${CTR_IDENTITY}"
  "student_db:${PORT_STUDENT}:${CTR_STUDENT}"
  "classroom_db:${PORT_CLASSROOM}:${CTR_CLASSROOM}"
  "activity_db:${PORT_ACTIVITY}:${CTR_ACTIVITY}"
  "grade_db:${PORT_GRADE}:${CTR_GRADE}"
  "notification_db:${PORT_NOTIFICATION}:${CTR_NOTIFICATION}"
)

START_EPOCH="$(date +%s)"
MANIFEST_ENTRIES=()

cleanup_partial() {
  rm -f "${RUN_DIR}"/*.dump.tmp 2>/dev/null || true
}
trap cleanup_partial EXIT

for spec in "${DBS[@]}"; do
  IFS=':' read -r db_name db_port db_ctr <<< "$spec"
  tmp_dump="${RUN_DIR}/${db_name}.dump.tmp"
  enc_file="${RUN_DIR}/${db_name}.dump.enc"

  if [[ "$MODE" == "tcp" ]]; then
    if [[ "$USE_DOCKER_PGDUMP" == "true" ]]; then
      if ! docker run --rm --network host -e "PGPASSWORD=${PG_PASS}" "${BACKUP_POSTGRES_IMAGE:-postgres:16}" \
        pg_dump --host="$HOST" --port="$db_port" --username="$PG_USER" \
        --format=custom --no-owner --no-privileges "$db_name" \
        >"$tmp_dump" 2>"${RUN_DIR}/${db_name}.err"; then
        err_msg="$(tr '\n' ' ' < "${RUN_DIR}/${db_name}.err" | cut -c1-240)"
        rm -f "${RUN_DIR}/${db_name}.err" "$tmp_dump"
        emit_alert "CRITICAL" "pg_dump" "$db_name" "Database dump failed: ${err_msg}"
        exit 1
      fi
    else
      if ! PGPASSWORD="$PG_PASS" pg_dump \
        --host="$HOST" \
        --port="$db_port" \
        --username="$PG_USER" \
        --format=custom \
        --no-owner \
        --no-privileges \
        --file="$tmp_dump" \
        "$db_name" 2>"${RUN_DIR}/${db_name}.err"; then
        err_msg="$(tr '\n' ' ' < "${RUN_DIR}/${db_name}.err" | cut -c1-240)"
        rm -f "${RUN_DIR}/${db_name}.err" "$tmp_dump"
        emit_alert "CRITICAL" "pg_dump" "$db_name" "Database dump failed: ${err_msg}"
        exit 1
      fi
    fi
  else
    if ! docker exec -e "PGPASSWORD=${PG_PASS}" "$db_ctr" \
      pg_dump -U "$PG_USER" --format=custom --no-owner --no-privileges "$db_name" \
      >"$tmp_dump" 2>"${RUN_DIR}/${db_name}.err"; then
      err_msg="$(tr '\n' ' ' < "${RUN_DIR}/${db_name}.err" | cut -c1-240)"
      rm -f "${RUN_DIR}/${db_name}.err" "$tmp_dump"
      emit_alert "CRITICAL" "docker_pg_dump" "$db_name" "Container dump failed: ${err_msg}"
      exit 1
    fi
  fi
  rm -f "${RUN_DIR}/${db_name}.err"

  if [[ ! -s "$tmp_dump" ]]; then
    rm -f "$tmp_dump"
    emit_alert "CRITICAL" "verify_dump" "$db_name" "Produced empty dump archive"
    exit 1
  fi

  if ! openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt \
    -in "$tmp_dump" \
    -out "$enc_file" \
    -pass "$PASS_SOURCE_ARG"; then
    rm -f "$tmp_dump" "$enc_file"
    emit_alert "CRITICAL" "encrypt" "$db_name" "OpenSSL AES-256 encryption failed"
    exit 1
  fi

  # Remove unencrypted intermediate dump immediately
  rm -f "$tmp_dump"
  chmod 600 "$enc_file"

  size_bytes="$(wc -c < "$enc_file" | tr -d ' ')"
  sha_hex="$(sha256sum "$enc_file" | awk '{print $1}')"
  MANIFEST_ENTRIES+=("{\"database\":\"${db_name}\",\"file\":\"${db_name}.dump.enc\",\"bytes\":${size_bytes},\"sha256\":\"${sha_hex}\"}")
done

# Generate and immediately verify SHA256SUMS
(
  cd "$RUN_DIR"
  sha256sum -- *.dump.enc > SHA256SUMS
  sha256sum -c SHA256SUMS >/dev/null
)

END_EPOCH="$(date +%s)"
DURATION_SEC=$((END_EPOCH - START_EPOCH))

# Write machine-readable manifest (contains zero secrets)
{
  printf '{\n'
  printf '  "timestampUtc": "%s",\n' "$TIMESTAMP"
  printf '  "mode": "%s",\n' "$MODE"
  printf '  "cipher": "aes-256-cbc-pbkdf2-200k",\n'
  printf '  "retentionDays": %s,\n' "$RETENTION_DAYS"
  printf '  "durationSeconds": %s,\n' "$DURATION_SEC"
  printf '  "databases": [\n'
  for i in "${!MANIFEST_ENTRIES[@]}"; do
    comma=","
    if [[ "$i" -eq $((${#MANIFEST_ENTRIES[@]} - 1)) ]]; then
      comma=""
    fi
    printf '    %s%s\n' "${MANIFEST_ENTRIES[$i]}" "$comma"
  done
  printf '  ]\n'
  printf '}\n'
} > "${RUN_DIR}/manifest.json"

# Enforce retention pruning on timestamped backup directories only
if [[ "$RETENTION_DAYS" =~ ^[0-9]+$ ]] && [[ "$RETENTION_DAYS" -gt 0 ]]; then
  find "$OUTPUT_DIR" -mindepth 1 -maxdepth 1 -type d -name '20*Z' -mtime "+${RETENTION_DAYS}" -exec rm -rf {} + 2>/dev/null || true
fi

echo "OK: Encrypted 6-database backup completed in ${DURATION_SEC}s -> ${RUN_DIR} (SHA256SUMS verified)"
