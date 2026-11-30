# Despliegue de Escuela Militar en Render

El servicio utiliza Dockerfile y render.yaml de este repositorio. Render ejecuta Spring Boot; PostgreSQL está alojado en Supabase. El despliegue público utiliza HTTPS y permite utilizar teléfonos en redes distintas.

Servicio: https://escuela-militar-api-vnares94.onrender.com/

Las variables DATABASE_URL, DATABASE_USER, DATABASE_PASSWORD y DATABASE_SCHEMA se configuran de forma privada en el servicio. PORT lo entrega el entorno de Render. Los archivos .env reales no se versionan. Las migraciones Flyway se aplican al iniciar y Hibernate valida el esquema.

GET /api/v1/salud comprueba que Spring responde. Para comprobar también PostgreSQL se realiza una lectura o escritura autenticada. Puede existir una espera de arranque del servicio; el login de Android dispone de un tiempo de espera mayor que las operaciones de escritura.

La publicación de documentación en GitHub no cambia por sí sola el servicio ya desplegado. No se requiere desplegar nuevas reglas para Android 1.12, que utiliza las operaciones de Spring 0.0.7.

[Aplicación, APK firmado y documentación de la entrega](https://github.com/Desarrollo-de-Aplicaciones-Moviles-2026/EscuelaMilitarv2).
