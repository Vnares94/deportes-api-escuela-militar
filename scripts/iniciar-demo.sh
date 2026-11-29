#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
bash "$PROJECT_DIR/scripts/iniciar-postgres-demo.sh"

JAR="$PROJECT_DIR/build/libs/deportes-api-0.0.6-SNAPSHOT.jar"
if [[ ! -f "$JAR" ]]; then
    JAR="$PROJECT_DIR/../../entrega-prueba/deportes-api-render-prueba.jar"
fi
if [[ ! -f "$JAR" ]]; then
    echo "Falta el JAR de la API. Compílalo con JDK 17 y bash gradlew bootJar." >&2
    exit 1
fi

# Copia inmutable: recompilar el proyecto no modifica el JAR de un servidor activo.
jar_hash="$(sha256sum "$JAR" | cut -d ' ' -f 1)"
RUN_JAR="$PROJECT_DIR/.runtime/api-$jar_hash.jar"
if [[ ! -f "$RUN_JAR" ]]; then cp "$JAR" "$RUN_JAR"; fi

export DATABASE_URL=jdbc:postgresql://127.0.0.1:55432/escuela_demo
export DATABASE_USER=escuela_demo DATABASE_PASSWORD=DemoDb123
export DATABASE_SCHEMA=escuela_reservas DEMO_DATA=true PORT=8081
export SPRING_OUTPUT_ANSI_ENABLED=never
JAVA_CMD="${JAVA_HOME:+$JAVA_HOME/bin/}java"
echo "Iniciando API local en 8081. Mantén esta terminal abierta durante la prueba."
exec "$JAVA_CMD" -jar "$RUN_JAR"
