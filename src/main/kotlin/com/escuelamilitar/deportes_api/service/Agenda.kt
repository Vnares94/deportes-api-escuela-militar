package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.PoliticaReservaResponse
import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import java.time.*
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Una escritura de agenda por vez en PostgreSQL. Se libera al terminar la transacción.
 * Evita ciclos de bloqueos al liberar un cupo y asignarlo a otra cuenta. Para el volumen
 * del proyecto es suficiente; el índice único de reservas sigue siendo la garantía final. */
@Service
class Agenda(private val jdbc: JdbcTemplate) {
    fun bloquear() { jdbc.queryForObject("select 1 from pg_advisory_xact_lock(1105, 3)", Int::class.java) }
}

@Service
class ReglasAgenda(
    private val reservas: ReservaRepository, private val eventos: EventoRepository,
    private val politicas: PoliticaService, private val clock: Clock
) {
    val ocupantes = listOf(EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA)
    fun exigir(ok: Boolean, mensaje: String, status: HttpStatus = HttpStatus.BAD_REQUEST) {
        if (!ok) throw ResponseStatusException(status, mensaje)
    }
    fun semana(): LocalDate = LocalDate.now(clock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun bloque(hora: Int): String {
        exigir(hora in 0..23, "Selecciona una hora entera de 0 a 23.")
        return String.format(Locale.ROOT, "%02d:00-%02d:00", hora, hora + 1)
    }
    fun politica(grado: Grado) = politicas.obtenerPorGrado(grado)
    fun futuro(fecha: LocalDate, hora: Int) = fecha.atTime(hora, 0).isAfter(LocalDateTime.now(clock))
    fun validarInstalacion(cancha: Cancha, fecha: LocalDate, hora: Int, exceptoEventoId: Long = 0) {
        bloque(hora)
        exigir(futuro(fecha, hora), "El bloque ya comenzó.")
        exigir(cancha.activa && cancha.estado == "HABILITADA", "La instalación no está habilitada.")
        exigir(cancha.permite(fecha, hora), "La instalación está cerrada en este día o bloque.")
        exigir(eventos.findAllByCanchaId(cancha.id).none {
            it.id != exceptoEventoId && it.fecha == fecha && hora in it.horaInicio until it.horaFin
        }, "Horario reservado para un evento institucional.", HttpStatus.CONFLICT)
    }
    fun validarBloque(usuario: Usuario, cancha: Cancha, fecha: LocalDate, hora: Int,
                     exceptoId: Long = 0, exigirLibre: Boolean = true): PoliticaReservaResponse {
        val bloque = bloque(hora)
        val hoy = LocalDate.now(clock)
        val politica = politica(usuario.grado)
        exigir(usuario.activo && usuario.rol == RolUsuario.CADETE, "La cuenta no está habilitada para reservar.")
        exigir(!fecha.isBefore(hoy) && !fecha.isAfter(hoy.plusDays(politica.anticipacionDias.toLong())),
            "Tu grado permite reservar desde hoy hasta ${politica.anticipacionDias} días antes.")
        validarInstalacion(cancha, fecha, hora)
        exigir(!reservas.existsByUsuarioIdAndFechaAndBloqueHorarioAndEstadoInAndIdNot(usuario.id, fecha, bloque, ocupantes, exceptoId),
            "Ya tienes una reserva o solicitud en este horario.", HttpStatus.CONFLICT)
        if (exigirLibre) exigir(!ocupado(cancha.id, fecha, hora, exceptoId),
            "El horario acaba de ser reservado. Elige otro bloque.", HttpStatus.CONFLICT)
        return politica
    }
    fun ocupado(canchaId: Long, fecha: LocalDate, hora: Int, exceptoId: Long = 0) =
        reservas.existsByCanchaIdAndFechaAndBloqueHorarioAndEstadoInAndIdNot(canchaId, fecha, bloque(hora), listOf(EstadoReserva.CONFIRMADA), exceptoId)

    fun enRevision(canchaId: Long, fecha: LocalDate, hora: Int) =
        reservas.existsByCanchaIdAndFechaAndBloqueHorarioAndEstado(canchaId, fecha, bloque(hora), EstadoReserva.PENDIENTE)

    fun nueva(usuario: Usuario, cancha: Cancha, fecha: LocalDate, hora: Int): Reserva {
        val politica = validarBloque(usuario, cancha, fecha, hora)
        val usados = reservas.findAllByUsuarioId(usuario.id).count {
            it.semanaSolicitud == semana() && (it.estado == EstadoReserva.CONFIRMADA ||
                (it.estado == EstadoReserva.PENDIENTE && futuro(it.fecha, it.bloqueHorario.take(2).toInt())))
        }
        exigir(usados < politica.tokensSemana,
            "No te quedan tokens esta semana.", HttpStatus.CONFLICT)
        return Reserva(cancha = cancha, usuario = usuario, fecha = fecha, bloqueHorario = bloque(hora),
            semanaSolicitud = semana(), creadoEn = clock.instant(),
            estado = if (politica.requiereAprobacion) EstadoReserva.PENDIENTE else EstadoReserva.CONFIRMADA)
    }
}
