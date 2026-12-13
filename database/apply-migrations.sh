#!/usr/bin/env bash
# Idempotently applies all SQL Server migrations (V002..V007+) to the local Docker CareerPath database.
# Usage: ./database/apply-migrations.sh [container_name] [db_name]

set -euo pipefail

CONTAINER="${1:-${SQL_CONTAINER:-sql-server}}"
DB_NAME="${2:-${DB_NAME:-CareerPath}}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MIGRATIONS_DIR="${SCRIPT_DIR}/migrations"

if ! docker inspect "$CONTAINER" >/dev/null 2>&1; then
    echo "Error: Docker container '$CONTAINER' not found." >&2
    exit 1
fi

if [ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER")" != "true" ]; then
    echo "Starting Docker container '$CONTAINER'..."
    docker start "$CONTAINER" >/dev/null
fi

SQLCMD_BIN="$(docker exec "$CONTAINER" bash -lc 'command -v sqlcmd || find /opt/mssql-tools* -name sqlcmd 2>/dev/null | head -n 1')"
if [ -z "$SQLCMD_BIN" ]; then
    echo "Error: sqlcmd not found inside container '$CONTAINER'." >&2
    exit 1
fi

echo "Waiting for SQL Server in '$CONTAINER'..."
for _ in $(seq 1 30); do
    if docker exec "$CONTAINER" bash -lc "$SQLCMD_BIN -I -S localhost -U sa -P \"\$MSSQL_SA_PASSWORD\" -C -b -Q 'SELECT 1'" >/dev/null 2>&1; then
        break
    fi
    sleep 1
done

shopt -s nullglob
MIGRATIONS=("${MIGRATIONS_DIR}"/V*.sql)
if [ "${#MIGRATIONS[@]}" -eq 0 ]; then
    echo "No migration files found in ${MIGRATIONS_DIR}."
    exit 0
fi

for file in "${MIGRATIONS[@]}"; do
    echo "Applying $(basename "$file") -> ${DB_NAME}..."
    docker exec -i "$CONTAINER" bash -lc \
        "$SQLCMD_BIN -I -S localhost -U sa -P \"\$MSSQL_SA_PASSWORD\" -C -b -d '${DB_NAME}'" < "$file"
done

echo "All ${#MIGRATIONS[@]} migrations applied successfully to '${DB_NAME}'."
