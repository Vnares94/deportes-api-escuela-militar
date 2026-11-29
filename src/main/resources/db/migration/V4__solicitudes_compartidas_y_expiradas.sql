-- Una solicitud pendiente participa en la revisión; solo una confirmada ocupa la cancha.
DROP INDEX uk_reserva_bloque_ocupado;
CREATE UNIQUE INDEX uk_reserva_bloque_ocupado ON reservas(cancha_id, fecha, bloque_horario)
    WHERE estado = 'CONFIRMADA';

ALTER TABLE reservas DROP CONSTRAINT reservas_estado_check;
ALTER TABLE reservas ADD CONSTRAINT reservas_estado_check
    CHECK (estado IN ('PENDIENTE', 'CONFIRMADA', 'RECHAZADA', 'CANCELADA', 'EXPIRADA'));
ALTER TABLE reservas ADD COLUMN archivada BOOLEAN NOT NULL DEFAULT FALSE;
-- El índice por titular se conserva: una persona no solicita dos instalaciones a la misma hora.
