# Desplegar Escuela Militar en Render

Preparación para Spring 0.0.6. El servicio conserva PostgreSQL de Supabase y las reglas de la app 1.8. Render ejecutará Spring y entregará una URL HTTPS; después se compila Android con esa URL. El despliegue aún debe completarse en la cuenta de Render.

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
| Name | `escuela-militar-api` o un nombre disponible |
| Language / Runtime | `Docker` |
| Branch | Rama que contiene el código subido, normalmente `main` |
| Region | `Oregon` |
| Root Directory | Vacío, con Dockerfile en la raíz |
| Dockerfile Path | `./Dockerfile` |
| Instance Type | **Free** |
| Health Check Path | `/api/v1/salud` |

El archivo `render.yaml` conserva la misma configuración como alternativa para New → Blueprint. El despliegue necesita un solo Web Service; la base continúa en Supabase.

## 3. Completar la conexión a Supabase

En Environment Variables usa Add from .env e importa el contenido de la configuración privada local `.env.render`. Incluye la conexión y los límites del servicio. Si prefieres completar campos individuales, los tres valores de conexión corresponden a:

| Campo de Render | Valor que corresponde |
| --- | --- |
| `DATABASE_URL` | URL completa JDBC, con `jdbc:postgresql://`, host del Session pooler y `sslmode=require` |
| `DATABASE_USER` | Usuario completo del pooler, incluido el identificador del proyecto |
| `DATABASE_PASSWORD` | Contraseña de PostgreSQL; no es una API key de Supabase |

En un campo individual pega solo el valor, sin `DATABASE_...=` ni las comillas exteriores del archivo. La configuración privada permanece en el computador y en las variables de Render; no se sube a GitHub ni al ZIP.

El archivo privado también define `DATABASE_SCHEMA=escuela_reservas_dsy1105`, `DEMO_DATA=false` y `PORT=10000`: utiliza las cuentas y tablas existentes. El Dockerfile limita la JVM; las variables limitan el pool JDBC y los hilos para el servicio pequeño.

## 4. Desplegar y comprobar

Antes de crear confirma que el plan dice **Free**. Render construirá la imagen del Dockerfile. Espera hasta que el servicio indique que está activo y copia su URL HTTPS real.

Abre `https://TU_SERVICIO.onrender.com/api/v1/salud`. Debe responder:

```json
{"estado":"OK"}
```

Esta ruta consulta PostgreSQL sin mostrar información privada. Las reservas y el resto de los datos continúan protegidos por autenticación. Si devuelve 503 o el despliegue falla, se revisa el registro del servicio y las variables antes de cambiar Android.

## 5. Actualizar las apps

Con la URL real comprobada se recompila Android usando `DEPORTES_API_URL=https://TU_SERVICIO.onrender.com/`. El valor queda dentro del APK: el APK LAN anterior sigue apuntando al computador hasta que se instale la actualización.

Después se prueba una solicitud desde A, aprobación desde B y actualización en A, utilizando redes distintas. La misma fila debe cambiar en Supabase. El computador podrá apagarse una vez que ambas apps utilicen la URL de Render y el servicio esté verificado.

El plan Free se suspende después de 15 minutos sin tráfico y suele tardar alrededor de un minuto en despertar. El login Android se preparó para esperar ese arranque; las mutaciones no se reenvían automáticamente. Para la presentación conviene comprobar salud e ingreso unos minutos antes.

## Estado de las comprobaciones

Se compila y prueba el JAR con PostgreSQL local aislado antes de publicarlo. La imagen Docker debe terminar de validarse en el primer build real de Render: este usuario Linux no tiene acceso al socket del motor Docker local. Esa limitación no impide que Render construya la imagen a partir de GitHub.

Preparación comprobada: 45 pruebas de Spring y 27 de HTTP/Android aprobadas. El login esperó una respuesta demorada sin duplicar la petición. El JAR arrancó con heap máximo de 192 MB y completó el recorrido de dos pendientes, conflicto de selección y elección con rechazo automático; el proceso usó aproximadamente 375 MiB de memoria residente en esa prueba local. Esto no sustituye el primer build y arranque real en Render.

Referencias oficiales: [Docker en Render](https://render.com/docs/docker), [Blueprints](https://render.com/docs/blueprint-spec), [comprobaciones de salud](https://render.com/docs/health-checks), [límites del plan gratuito](https://render.com/docs/free).
