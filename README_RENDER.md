# Desplegar Escuela Militar en Render

Despliegue verificado el 29 de noviembre de 2026: **Spring 0.0.7 en Render Free y Android 1.10**. Render ejecuta Spring y la base continúa en PostgreSQL de Supabase, con el esquema y los datos existentes.

- API: [escuela-militar-api-vnares94.onrender.com](https://escuela-militar-api-vnares94.onrender.com/).
- Comprobación de conexión a PostgreSQL: [GET /api/v1/salud](https://escuela-militar-api-vnares94.onrender.com/api/v1/salud).
- Código: [Vnares94/deportes-api-escuela-militar](https://github.com/Vnares94/deportes-api-escuela-militar).

Los teléfonos con el APK 1.10 solo necesitan internet; pueden usar redes diferentes o datos móviles. El computador no necesita ejecutar Spring. Los pasos siguientes documentan la configuración aplicada y permiten repetirla.

## 1. Subir el código de la API a GitHub

Se preparó `entrega-prueba/deportes-api-render-fuentes.zip`, con código, pruebas, Gradle, Dockerfile y `render.yaml`. No contiene la configuración privada ni la base local.

1. Extrae el ZIP.
2. En GitHub crea un repositorio llamado `deportes-api-escuela-militar`, en tu cuenta o en la organización del equipo. Para la entrega, el encargo pide acceso público al código.
3. Sube el **contenido** de la carpeta extraída. En la raíz del repositorio deben verse `Dockerfile`, `render.yaml`, `build.gradle.kts`, `gradlew`, `gradle/` y `src/`. No subas solamente el ZIP ni una carpeta adicional que los deje anidados.
4. Confirma la carga y conserva el enlace del repositorio. Los cambios posteriores deben registrarse como aportes reales del equipo.

## 2. Crear el servicio gratuito

En la sesión de Render ya abierta se eligió **New Web Service → Public Git Repository**. Se pega el enlace público del repositorio y se pulsa Connect. Esta opción permite desplegar el código público sin conceder acceso general a otros repositorios.

Completa la configuración así:

| Campo | Valor |
| --- | --- |
| Name | `escuela-militar-api-vnares94` |
| Language / Runtime | `Docker` |
| Branch | Rama que contiene el código subido, normalmente `main` |
| Region | `Oregon` |
| Root Directory | Vacío, con Dockerfile en la raíz |
| Dockerfile Path | `./Dockerfile` |
| Instance Type | **Free** |
| Health Check Path | `/api/v1/salud` |
| Auto-Deploy | Off; los nuevos commits requieren despliegue manual |

El archivo `render.yaml` conserva la misma configuración como alternativa para New → Blueprint. El despliegue necesita un solo Web Service; la base continúa en Supabase.

## 3. Completar la conexión a Supabase

En Environment Variables usa Add from .env e importa el contenido de la configuración privada local `.env.render`. Incluye la conexión y los límites del servicio. Si prefieres completar campos individuales, los tres valores de conexión corresponden a:

| Campo de Render | Valor que corresponde |
| --- | --- |
| `DATABASE_URL` | URL completa JDBC, con `jdbc:postgresql://`, host del Session pooler y `sslmode=require` |
| `DATABASE_USER` | Usuario completo del pooler, incluido el identificador del proyecto |
| `DATABASE_PASSWORD` | Contraseña de PostgreSQL; no es una API key de Supabase |

En un campo individual pega solo el valor, sin `DATABASE_...=` ni las comillas exteriores del archivo. La configuración privada permanece en el computador y en las variables de Render; no se sube a GitHub ni al ZIP.

El archivo privado también define `DATABASE_SCHEMA=escuela_reservas_dsy1105`, `DEMO_DATA=false`, `PORT=10000`, `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=4` y `SERVER_TOMCAT_THREADS_MAX=20`: utiliza las cuentas y tablas existentes. El Dockerfile limita la JVM para el servicio pequeño. Son ocho variables únicas; importar dos veces el archivo puede duplicar claves, por lo que hay que revisarlas antes de guardar.

## 4. Desplegar y comprobar

Antes de crear confirma que el plan dice **Free**. Render construirá la imagen del Dockerfile. Espera hasta que el servicio indique que está activo y copia su URL HTTPS real.

Abre `https://escuela-militar-api-vnares94.onrender.com/api/v1/salud`. Debe responder:

```json
{"estado":"OK"}
```

Esta ruta consulta PostgreSQL sin mostrar información privada. Las reservas y el resto de los datos continúan protegidos por autenticación. Si devuelve 503 o el despliegue falla, se revisa el registro del servicio y las variables antes de cambiar Android.

## 5. Actualizar las apps

Android 1.10 ya se compiló con `DEPORTES_API_URL=https://escuela-militar-api-vnares94.onrender.com/`. El valor queda dentro del APK: los APK LAN anteriores siguen apuntando al computador hasta instalar la actualización. El archivo entregable es `EscuelaMilitar-1.10-debug.apk`; conserva la firma de 1.8 y permite actualizar sin desinstalar.

Queda el ensayo físico del APK 1.10: solicitud desde A, aprobación desde B y actualización en A, utilizando redes distintas. El recorrido público ya pasó con clientes HTTP separados; el flujo Retrofit/Room pasó contra una API y una base de prueba aisladas. No se ha ejecutado este APK en los teléfonos desde Codex.

El plan Free se suspende después de 15 minutos sin tráfico. El primer arranque observado de Spring tomó 125 segundos; puede haber espera de dos o tres minutos al reactivarse. El login Android espera hasta 180 segundos de lectura; `/estado` hasta 30 segundos para la primera carga de Hibernate. Las mutaciones conservan lectura de 10 segundos, límite total de 15 y ningún reenvío automático. Para la presentación conviene comprobar salud e ingreso unos minutos antes.

## Estado de las comprobaciones

La imagen Docker se construyó y arrancó en Render: estado **Live**, conexión al PostgreSQL real, cinco migraciones validadas y esquema existente en V4, sin reinicialización de datos. `/salud` respondió 200 y `/estado` sin credenciales respondió 401.

Pasaron 51 pruebas de Spring y 137 de Android, sin fallos ni omisiones; cobertura de líneas de lógica Android 96,28%. Se compiló el APK y el código de pruebas instrumentadas; lint terminó sin errores. El ingreso y la primera consulta toleraron respuestas demoradas sin repetir solicitudes.

Contra la URL pública se crearon dos solicitudes de cuentas ficticias en un bloque libre: administración vio ambas, la selección conflictiva devolvió 409 sin cambios, el cadete no pudo aprobar (403) y la elección confirmó una y rechazó la otra. Ambos clientes leyeron el cambio. La reserva confirmada de esta prueba se canceló al terminar; los dos tokens quedaron libres y las seis reservas anteriores se conservaron intactas. Falta el ensayo físico de la actualización; el release firmado se aborda después.

Referencias oficiales: [Docker en Render](https://render.com/docs/docker), [Blueprints](https://render.com/docs/blueprint-spec), [comprobaciones de salud](https://render.com/docs/health-checks), [límites del plan gratuito](https://render.com/docs/free).

## Ajustes de presentación 1.10

La configuración privada, la URL y el esquema V4 se mantienen. La actualización agrega edición/eliminación de eventos, cancelación de pendientes y equipos mixtos. Los datos ficticios del 2 de diciembre se cargan una sola vez mediante [el script de presentación](scripts/README_PRESENTACION.md); no se cargan automáticamente al reiniciar o desplegar. Android migra su caché Room 3→4 conservando los datos.
