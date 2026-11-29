#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${1:-$PROJECT_DIR/.env.supabase}"
if [[ ! -f "$ENV_FILE" ]]; then
    echo "Completa .env.supabase a partir de .env.supabase.example antes de iniciar." >&2
    exit 1
fi
set -a
source "$ENV_FILE"
set +a
for variable in DATABASE_URL DATABASE_USER DATABASE_PASSWORD DATABASE_SCHEMA; do
    valor="${!variable:-}"
    if [[ -z "$valor" || "$valor" == *HOST_DEL_POOLER* || "$valor" == *ID_DEL_PROYECTO* || "$valor" == CONTRASENA_DE_LA_BASE ]]; then
        echo "Falta completar $variable en .env.supabase." >&2
        exit 1
    fi
done
if [[ "$DATABASE_URL" != jdbc:postgresql://* || "$DATABASE_URL" != *sslmode=require* || "$DATABASE_URL" == *password=* || "$DATABASE_URL" == *user=* ]]; then
    echo "Usa una URL JDBC con sslmode=require y deja usuario/contraseña en sus variables separadas." >&2
    exit 1
fi
if [[ "$DATABASE_SCHEMA" == public || ! "$DATABASE_SCHEMA" =~ ^[a-z][a-z0-9_]*$ ]]; then
    echo "Utiliza el esquema separado escuela_reservas_dsy1105, con letras minúsculas y guiones bajos." >&2
    exit 1
fi
export PORT="${PORT:-8081}" DEMO_DATA="${DEMO_DATA:-true}"
JAR="$PROJECT_DIR/build/libs/deportes-api-0.0.6-SNAPSHOT.jar"
if [[ ! -f "$JAR" ]]; then JAR="$PROJECT_DIR/../../entrega-prueba/deportes-api-render-prueba.jar"; fi
if [[ ! -f "$JAR" ]]; then
    echo "Falta el JAR de deportes-api. Compila con bash gradlew bootJar." >&2
    exit 1
fi
mkdir -p "$PROJECT_DIR/.runtime"
jar_hash="$(sha256sum "$JAR" | cut -d ' ' -f 1)"
RUN_JAR="$PROJECT_DIR/.runtime/api-$jar_hash.jar"
if [[ ! -f "$RUN_JAR" ]]; then cp "$JAR" "$RUN_JAR"; fi
JAVA_CMD="${JAVA_HOME:+$JAVA_HOME/bin/}java"
echo "Iniciando Spring con PostgreSQL de Supabase en el puerto $PORT."
exec "$JAVA_CMD" -jar "$RUN_JAR"
