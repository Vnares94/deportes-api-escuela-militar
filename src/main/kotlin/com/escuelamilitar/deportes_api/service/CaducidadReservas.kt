package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.entity.EstadoReserva
import com.escuelamilitar.deportes_api.repository.ReservaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

/** Se ejecuta antes de consultar la bandeja y al reservar. No requiere tareas programadas. */
@Service
class CaducidadReservas(private val reservas: ReservaRepository, private val agenda: Agenda, private val clock: Clock) {
    @Transactional
    fun actualizar() {
        agenda.bloquear()
        val ahora = LocalDateTime.now(clock)
        val vencidas = reservas.findAllByEstadoAndFechaLessThanEqual(EstadoReserva.PENDIENTE, LocalDate.now(clock))
            .filter { !it.fecha.atTime(it.bloqueHorario.take(2).toInt(), 0).isAfter(ahora) }
        vencidas.forEach { it.estado = EstadoReserva.EXPIRADA }
        if (vencidas.isNotEmpty()) reservas.saveAllAndFlush(vencidas)
    }
}
