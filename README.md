# deportes-api · reservas compartidas

Versión actual: **Spring 0.0.7 y Android 1.10**, desplegada en Render Free y conectada al PostgreSQL de Supabase. [Configuración y comprobaciones del despliegue](README_RENDER.md). [Salud pública](https://escuela-militar-api-vnares94.onrender.com/api/v1/salud): debe responder `{"estado":"OK"}`. Los teléfonos con el APK 1.10 pueden usar cualquier conexión a internet; el computador no necesita ejecutar Spring.

Antecedente 0.0.5-SNAPSHOT (Android 1.8). Admite varias solicitudes pendientes por bloque y una sola confirmada. Aprobar rechaza automáticamente las competidoras y libera sus tokens. Los lotes se procesan en una transacción, sin aprobaciones parciales ante conflictos. Incluye expiración y archivo sin borrar historial mediante Flyway V4. [Reglas y comprobaciones 1.8](../../EscuelaMilitarv2/EscuelaMilitarCorregida/documentacion/VERIFICACION_AJUSTES_1_8.md).


La conexión real a Supabase quedó verificada el 29 de noviembre de 2026. El arranque habitual, desde esta carpeta y con Java 17 o superior, es:

```bash
bash scripts/iniciar-supabase.sh
```

Carga `.env.supabase` (privado, ignorado por Git), usa el esquema `escuela_reservas_dsy1105` y sirve la API en 8081. El archivo local ya está preparado; `.env.supabase.example` es la plantilla sin credenciales. [Resultados y recorrido final](../../EscuelaMilitarv2/EscuelaMilitarCorregida/documentacion/VERIFICACION_SUPABASE.md).

Microservicio Spring Boot/Kotlin para Escuela Militar, DSY1105, Duoc UC. JDK 17, PostgreSQL y migraciones Flyway. La configuración de conexión se recibe mediante variables de entorno; consulta `.env.example`.

```bash
docker compose up -d --wait
cp .env.example .env
set -a
source .env
set +a
bash gradlew test bootJar
bash gradlew bootRun
```

Las pruebas usan `escuela_test` y el esquema `escuela_reservas_test`; el arranque usa `escuela_demo` y `escuela_reservas`. Si no utilizas Docker, prepara esas dos bases aisladas en PostgreSQL y ajusta las variables. La API no utiliza la base local antigua `gestion_deportiva` por defecto.

El esquema de aplicación debe estar vacío al aplicar V1. No modifica las tablas Supabase REST de `public`, no migra registros `ACTIVA`/`COMPLETADA` de la API anterior ni borra datos previos. `DEMO_DATA=true` carga usuarios ficticios y veinte instalaciones solo cuando sus tablas están vacías. La contraseña de demostración es `Clave123`.

[Arranque, configuración Supabase, endpoints y único recorrido entre teléfonos](../../EscuelaMilitarv2/EscuelaMilitarCorregida/documentacion/FLUJO_COMPARTIDO.md).

[Comprobaciones de políticas y usuarios 1.5](../../EscuelaMilitarv2/EscuelaMilitarCorregida/documentacion/VERIFICACION_POLITICAS_USUARIOS.md).

## Arranque local en este computador

Con PostgreSQL 16 instalado y Java disponible:

```bash
bash scripts/iniciar-demo.sh
```

El script crea la base ficticia una vez, guarda sus datos en `.runtime/postgres`, inicia PostgreSQL local en 55432 y ejecuta el JAR en 8081. Mantén esa terminal abierta durante las pruebas. Las siguientes ejecuciones conservan los datos. `.runtime` está ignorada por Git y no forma parte del código que se entrega. La opción Docker Compose anterior continúa disponible para otro entorno; ambas usan 55432 y se ejecutan de forma alternativa.

La demostración temporal anterior de `/tmp` dejó de estar disponible durante esta etapa. La nueva demostración persistente comienza con las cuentas e instalaciones ficticias; no recupera sus reservas anteriores. Las pruebas automáticas siguen utilizando otra base, `escuela_test`.

## Eventos, equipos, espera y notificaciones (1.6)

La migración V3 conserva los eventos anteriores y relaciona cada evento con una o varias instalaciones. Crear/cancelar un evento exige administración; se comprueban disponibilidad y horarios. Los equipos se inscriben con el capitán de la sesión, integrantes activos de distintas compañías, mínimo exigido y cupo del evento. Solo capitán o administración retiran un equipo antes del inicio.

La espera deriva el titular de la sesión y permite unirse a un bloque Confirmado. Si hay pendientes para un bloque libre, administración puede revisarlas antes de promover desde espera. Al rechazar, cancelar, reprogramar o archivar al titular se revisa por orden de llegada: se omiten cuentas sin acceso, sin tokens o que ya no cumplen las reglas, y se asigna a la primera elegible según su política vigente. La liberación y la asignación se guardan en una sola transacción. PostgreSQL serializa las escrituras de agenda con un bloqueo de transacción; se mantienen los índices únicos de reserva. Es una solución sencilla para el volumen del proyecto, sin procesos ni colas externas.

`GET /api/v1/estado` incluye eventos, equipos con integrantes, espera y avisos propios, manteniendo una lectura consistente. El directorio de compañeros omite correos ajenos. Los destinatarios pueden consultar y marcar sus avisos como leídos mediante las rutas existentes; la pantalla Android mantiene su lista y filtros locales actuales. No se incorporó mensajería push.

[Resultados y recorrido entre teléfonos 1.6](../../EscuelaMilitarv2/EscuelaMilitarCorregida/documentacion/VERIFICACION_EVENTOS_ESPERA.md).

## Preparar la conexión Supabase

Completa `.env.supabase` con los datos de **Connect → Session pooler**. El archivo real queda ignorado por Git; `.env.supabase.example` contiene solo marcadores. `scripts/iniciar-supabase.sh` prepara el arranque con esas variables y el puerto inicial 8082. [Pasos y comprobación pendiente](../../EscuelaMilitarv2/EscuelaMilitarCorregida/documentacion/CONFIGURAR_SUPABASE.md).

## Actualización 1.10

Permite editar eventos futuros activos (`PUT /api/v1/eventos/{id}`) conservando sus equipos y validando horarios, cupos y mínimos. Administración también puede eliminarlos (`DELETE /api/v1/eventos/{id}`), retirando sus inscripciones en una transacción. El titular puede cancelar una solicitud Pendiente futura y recuperar el token. Los equipos admiten integrantes de distintas compañías; el directorio compartido sigue ocultando los correos ajenos.

Verificación: 51 pruebas Spring y 137 Android aprobadas, sin omisiones. Android usa Room 4 con migración que conserva los datos y permite varios correos ocultos vacíos. [Carga ficticia para la presentación del 2 de diciembre](scripts/README_PRESENTACION.md): cuatro usuarios nuevos, diez eventos y diez solicitudes; se ejecuta manualmente y no reemplaza registros.
