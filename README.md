# Escuela Militar API Spring Boot

Backend Kotlin y Spring Boot para Gestión Deportiva de Escuela Militar, Evaluación Parcial 4 DSY1105, Duoc UC. **Integrantes:** Libertad Gallardo, Vicente Menares, Santiago Villarroel y Duval Ramos.

Versión Spring **0.0.7-SNAPSHOT**, compatible con Android **1.13**. [Código, APK firmado y documentación de la entrega](https://github.com/Desarrollo-de-Aplicaciones-Moviles-2026/EscuelaMilitarv2). [Servicio HTTPS](https://escuela-militar-api-vnares94.onrender.com/api/v1/salud).

## Qué hace

Gestiona cuentas activas, instalaciones y horarios, políticas, reservas, eventos, equipos, lista de espera y avisos internos. Obtiene rol y titular de la autenticación HTTP Basic; verifica contraseñas con BCrypt. Los servicios aplican las reglas y JPA accede a PostgreSQL. Flyway mantiene el esquema.

Varias solicitudes pueden quedar Pendientes para un mismo bloque. Aprobar una rechaza las competidoras. El índice único parcial de PostgreSQL permite una sola Confirmada por cancha, fecha y horario. Las operaciones de agenda usan transacciones y bloqueos. Los lotes con conflictos se rechazan íntegramente.

## Arranque local con datos ficticios

Requiere JDK 17 y PostgreSQL 16. Se puede levantar PostgreSQL con Docker Compose:

```bash
docker compose up -d --wait
cp .env.example .env
set -a
source .env
set +a
bash gradlew test bootJar
bash gradlew bootRun
```

También se incluye `bash scripts/iniciar-demo.sh` para PostgreSQL 16 instalado en Linux. El script utiliza 127.0.0.1:55432 y datos locales dentro de `.runtime`, excluida de Git. Ambas alternativas usan los mismos puertos y no deben ejecutarse simultáneamente.

`.env.example` contiene credenciales ficticias. `escuela_demo` es la base local de demostración y `escuela_test`, la base aislada de pruebas. No configurar las pruebas para que usen la base compartida de Supabase. `DEMO_DATA=true` inicializa cuentas y catálogo cuando sus tablas están vacías. Clave de las cuentas ficticias: Clave123.

## Variables

| Variable | Uso |
| --- | --- |
| DATABASE_URL | URL JDBC de PostgreSQL |
| DATABASE_USER | Usuario PostgreSQL |
| DATABASE_PASSWORD | Contraseña privada |
| DATABASE_SCHEMA | Esquema de la aplicación |
| DEMO_DATA | Inicialización de datos ficticios |
| PORT | Puerto HTTP del servicio |
| TEST_DATABASE_URL, TEST_DATABASE_USER, TEST_DATABASE_PASSWORD | Conexión aislada para pruebas |

En el despliegue real, Render ejecuta Spring y Supabase aloja PostgreSQL. Las variables privadas se cargan en el servicio; no se publican `.env` reales. El APK usa la URL pública de Render. No necesita la contraseña de PostgreSQL ni estar en la misma Wi-Fi que el computador.

## Contrato utilizado por Android

- `POST /api/v1/auth/login`, `GET /api/v1/estado`.
- Instalaciones: `POST /api/v1/canchas`, `PUT /api/v1/canchas/{id}`, `PATCH /api/v1/canchas/{id}/archivo`.
- Políticas y usuarios: `PUT /api/v1/politicas/grados`, `PATCH /api/v1/usuarios/{id}/estado`.
- Reservas: `POST /api/v1/reservas`, `PATCH /api/v1/reservas/{id}/aprobar`, `/rechazar`, `/cancelar`, `/reprogramar`.
- Lotes y expiradas: `POST /api/v1/reservas/resolver-lote`, `POST /api/v1/reservas/expiradas/archivar`.
- Eventos: `POST /api/v1/eventos`, `PUT` o `DELETE /api/v1/eventos/{id}`, `PATCH /api/v1/eventos/{id}/cancelar`.
- Equipos: `POST /api/v1/equipos`, `DELETE /api/v1/equipos/{id}`.
- Espera: `POST /api/v1/esperas`, `DELETE /api/v1/esperas/{id}`.

Las respuestas del contrato móvil utilizan IDs numéricos, fecha AAAA-MM-DD, horaInicio numérica y estados PENDIENTE, CONFIRMADA, RECHAZADA, CANCELADA y EXPIRADA. Los servicios comprueban permisos y titularidad. `GET /api/v1/salud` es público y solo comprueba que Spring responde.

## Pruebas y documentación

`bash gradlew test` ejecuta las pruebas del backend; el perfil test usa su propia base y esquema. [Resultados y recorrido de entrega](https://github.com/Desarrollo-de-Aplicaciones-Moviles-2026/EscuelaMilitarv2/blob/main/EscuelaMilitarCorregida/documentacion/PRUEBAS.md). [Arquitectura, endpoints y reglas completas](https://github.com/Desarrollo-de-Aplicaciones-Moviles-2026/EscuelaMilitarv2/blob/main/EscuelaMilitarCorregida/documentacion/MANUAL_TECNICO.md).

La API externa de clima se consume desde Android mediante un cliente Retrofit independiente hacia Open-Meteo. No se comparten con ese proveedor las credenciales de este backend.

El historial técnico de GitHub se conserva. La evidencia de Trello queda pendiente de incorporar. Los materiales personales de estudio y la clave privada de firma no forman parte del código publicado.
