# Datos ficticios de presentación · 2 de diciembre de 2026

Esta carga manual agrega **4 usuarios, 10 eventos, 10 solicitudes y 2 equipos** al esquema de la app. Con las nueve cuentas anteriores quedan trece cuentas, suficientes para probar filtros sin llenar las pantallas de datos.

```bash
python3 scripts/poblar-presentacion.py --env-file .env.supabase --fecha 2026-12-02
```

Requiere Python 3, el cliente `psql` y conexión PostgreSQL. Las credenciales se leen desde el archivo privado o las variables del entorno y se pasan a `psql` mediante su entorno, sin agregarlas a los argumentos. La carga solo admite esquemas `escuela_...`; nunca `public`. No se ejecuta automáticamente al iniciar Spring ni al desplegar Render.

El SQL usa una transacción y el mismo bloqueo de agenda que Spring. Busca horarios libres, conserva las filas anteriores y no cambia políticas. Al repetir la orden reconoce los datos ya cargados: no los duplica ni restaura los eventos que el administrador haya editado. Un error revierte la carga completa.

Las cuentas nuevas son ficticias y usan la contraseña de demostración que ya tiene m.leiva (`Clave123` en esta entrega):

| Cuenta | Compañía | Grado |
| --- | --- | --- |
| p.silva.demo@escuelamilitar.cl | Alfa | Cabo |
| f.torres.demo@escuelamilitar.cl | Bravo | Cabo |
| j.molina.demo@escuelamilitar.cl | Charlie | Teniente |
| s.rojas.demo@escuelamilitar.cl | Delta | Cabo |

Los diez eventos comienzan después del día de referencia y llevan el prefijo **Demo ·**. Las solicitudes nuevas incluyen tres Pendientes, tres Confirmadas, dos Rechazadas, una Cancelada y una Expirada. Dos pendientes comparten instalación, fecha y hora para demostrar la elección de un titular. Los estados cerrados no consumen tokens; las activas respetan los cupos de las nuevas cuentas. No se consumen los tokens de m.leiva ni de Tomás.

La fecha sirve para esta presentación; la orden no adelanta automáticamente datos existentes en futuras ejecuciones.
