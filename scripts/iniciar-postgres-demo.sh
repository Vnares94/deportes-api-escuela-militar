#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
RUNTIME_DIR="$PROJECT_DIR/.runtime"
PGDATA_DIR="$RUNTIME_DIR/postgres"
PG_BIN="${POSTGRES_BIN:-/usr/lib/postgresql/16/bin}"

if [[ ! -x "$PG_BIN/initdb" ]]; then
    echo "No se encontró PostgreSQL 16. Configura POSTGRES_BIN o usa Docker Compose según el README." >&2
    exit 1
fi

mkdir -p "$RUNTIME_DIR"
if [[ ! -f "$PGDATA_DIR/PG_VERSION" ]]; then
    # Credencial ficticia de la demostración local; no se usa para Supabase.
    printf '%s\n' 'DemoDb123' | "$PG_BIN/initdb" -D "$PGDATA_DIR" -U escuela_demo \
        --auth-local=trust --auth-host=scram-sha-256 --pwfile=/dev/stdin
fi

if ! "$PG_BIN/pg_ctl" -D "$PGDATA_DIR" status >/dev/null 2>&1; then
    "$PG_BIN/pg_ctl" -D "$PGDATA_DIR" -l "$RUNTIME_DIR/postgres.log" \
        -o '-p 55432 -h 127.0.0.1 -k /tmp' start
fi

export PGPASSWORD=DemoDb123
for database in escuela_demo escuela_test; do
    exists="$("$PG_BIN/psql" -h 127.0.0.1 -p 55432 -U escuela_demo -d postgres -Atc "select 1 from pg_database where datname = '$database'")"
    if [[ "$exists" != "1" ]]; then
        "$PG_BIN/createdb" -h 127.0.0.1 -p 55432 -U escuela_demo "$database"
    fi
done
echo "PostgreSQL de demostración disponible en 127.0.0.1:55432. Datos en $PGDATA_DIR"
