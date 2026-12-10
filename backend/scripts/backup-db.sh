#!/usr/bin/env bash
set -euo pipefail

# DisasterConnect PostgreSQL + PostGIS backup script.
# Works either against a running Docker Compose db service (default) or DATABASE_URL.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-${BACKEND_DIR}/backups}"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
KEEP_DAYS="${KEEP_DAYS:-14}"

DB_NAME="${POSTGRES_DB:-disasterconnect}"
DB_USER="${POSTGRES_USER:-postgres}"
COMPOSE_FILE="${COMPOSE_FILE:-${BACKEND_DIR}/docker-compose.yml}"

mkdir -p "${BACKUP_DIR}"
OUT_FILE="${BACKUP_DIR}/disasterconnect_${TIMESTAMP}.sql.gz"

echo "Creating PostgreSQL backup -> ${OUT_FILE}"

if [[ -n "${DATABASE_URL:-}" ]]; then
  pg_dump --no-owner --no-privileges --clean --if-exists "${DATABASE_URL}" | gzip > "${OUT_FILE}"
else
  docker compose -f "${COMPOSE_FILE}" exec -T db \
    pg_dump -U "${DB_USER}" -d "${DB_NAME}" --no-owner --no-privileges --clean --if-exists \
    | gzip > "${OUT_FILE}"
fi

# Prune old backups beyond KEEP_DAYS
find "${BACKUP_DIR}" -type f -name "disasterconnect_*.sql.gz" -mtime +"${KEEP_DAYS}" -delete || true

echo "Backup completed: ${OUT_FILE} ($(du -h "${OUT_FILE}" | cut -f1))"
