package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.CanchaRequest
import com.escuelamilitar.deportes_api.dto.CanchaResponse
import com.escuelamilitar.deportes_api.entity.Cancha
import com.escuelamilitar.deportes_api.entity.EstadoReserva
import com.escuelamilitar.deportes_api.repository.CanchaRepository
import com.escuelamilitar.deportes_api.repository.EventoRepository
import com.escuelamilitar.deportes_api.repository.ReservaRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class CanchaService(
    private val canchas: CanchaRepository,
    private val reservas: ReservaRepository,
    private val eventos: EventoRepository,
    private val actor: ActorActual,
    private val clock: Clock,
    private val agenda: Agenda
) {
    fun listar(soloActivas: Boolean = false): List<CanchaResponse> =
        (if (soloActivas) canchas.findAllByActivaTrue() else canchas.findAll()).map { it.toResponse() }

    fun obtenerPorId(id: Long): CanchaResponse = canchas.findById(id).orElseThrow {
        ResponseStatusException(HttpStatus.NOT_FOUND, "Instalación no encontrada.")
    }.toResponse()

    @Transactional
    fun crear(request: CanchaRequest): CanchaResponse {
        agenda.bloquear()
        actor.admin()
        validar(request)
        return canchas.saveAndFlush(request.propuesta(null)).toResponse()
    }

    @Transactional
    fun actualizar(id: Long, request: CanchaRequest): CanchaResponse {
        agenda.bloquear()
        actor.admin()
        validar(request)
        val actual = bloquear(id)
        val propuesta = request.propuesta(actual)
        validarCompromisos(propuesta)
        actual.apply {
            nombre = propuesta.nombre; tipo = propuesta.tipo; ubicacion = propuesta.ubicacion
            activa = propuesta.activa; capacidad = propuesta.capacidad; estado = propuesta.estado
            horaApertura = propuesta.horaApertura; horaCierre = propuesta.horaCierre
            diasActivos = propuesta.diasActivos; bloquesDisponibles = propuesta.bloquesDisponibles
            observaciones = propuesta.observaciones
        }
        return canchas.saveAndFlush(actual).toResponse()
    }

    @Transactional
    fun archivar(id: Long, archivar: Boolean): CanchaResponse {
        agenda.bloquear()
        actor.admin()
        val cancha = bloquear(id)
        if (archivar) {
            val propuesta = Cancha(id = cancha.id, activa = false)
            validarCompromisos(propuesta)
        }
        cancha.activa = !archivar
        return canchas.saveAndFlush(cancha).toResponse()
    }

    private fun bloquear(id: Long) = canchas.bloquear(id)
        ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Instalación no encontrada.")

    private fun exigir(ok: Boolean, mensaje: String, status: HttpStatus = HttpStatus.BAD_REQUEST) {
        if (!ok) throw ResponseStatusException(status, mensaje)
    }

    private fun validar(r: CanchaRequest) {
        exigir(r.nombre.trim().length in 3..255, "Ingresa un nombre de entre 3 y 255 caracteres.")
        exigir(r.tipo.trim().length in 1..255, "Selecciona un tipo de instalación válido.")
        exigir((r.ubicacion?.length ?: 0) <= 255, "La ubicación no puede superar los 255 caracteres.")
        exigir(r.capacidad in 1..10000, "La capacidad debe estar entre 1 y 10000.")
        exigir(r.estado in listOf("HABILITADA", "MANTENIMIENTO", "NO_DISPONIBLE"), "Selecciona un estado válido.")
        exigir(r.horaApertura in 0..23 && r.horaCierre in 1..24 && r.horaCierre > r.horaApertura,
            "La apertura y el cierre deben formar una jornada válida entre 0 y 24.")
        exigir(r.diasActivos in 1..127, "Selecciona al menos un día válido de la semana.")
        val jornada = (r.horaApertura until r.horaCierre).fold(0) { mascara, hora -> mascara or (1 shl hora) }
        exigir(r.bloquesDisponibles > 0 && (r.bloquesDisponibles and jornada.inv()) == 0,
            "Selecciona bloques dentro de la jornada de apertura.")
        exigir(r.observaciones.length <= 1000, "Las indicaciones no pueden superar los 1000 caracteres.")
    }

    /** Mismas reglas del repositorio local: conservar las reservas y eventos futuros. */
    private fun validarCompromisos(propuesta: Cancha) {
        val ahora = LocalDateTime.now(clock)
        val futuras = reservas.findAllByCanchaId(propuesta.id).filter {
            it.estado in listOf(EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA) &&
                it.fecha.atTime(it.bloqueHorario.take(2).toInt(), 0).isAfter(ahora)
        }
        val futuros = eventos.findAllByCanchaId(propuesta.id).filter { it.fecha.atTime(it.horaInicio, 0).isAfter(ahora) }
        exigir((propuesta.activa && propuesta.estado == "HABILITADA") || (futuras.isEmpty() && futuros.isEmpty()),
            "Resuelve o reprograma primero las reservas y eventos futuros de esta instalación.", HttpStatus.CONFLICT)
        exigir(futuras.all { propuesta.permite(it.fecha, it.bloqueHorario.take(2).toInt()) },
            "El nuevo horario deja reservas fuera de los bloques permitidos.", HttpStatus.CONFLICT)
        exigir(futuros.all { e -> (e.horaInicio until e.horaFin).all { propuesta.permite(e.fecha, it) } },
            "El nuevo horario interfiere con un evento futuro.", HttpStatus.CONFLICT)
    }

    private fun CanchaRequest.propuesta(actual: Cancha?) = Cancha(
        id = actual?.id ?: 0, nombre = nombre.trim(), tipo = tipo.trim(),
        ubicacion = ubicacion?.trim() ?: actual?.ubicacion.orEmpty(),
        activa = activa ?: actual?.activa ?: true, capacidad = capacidad, estado = estado,
        horaApertura = horaApertura, horaCierre = horaCierre, diasActivos = diasActivos,
        bloquesDisponibles = bloquesDisponibles, observaciones = observaciones.trim()
    )

    fun Cancha.toResponse() = CanchaResponse(id, nombre, tipo, ubicacion, activa, capacidad, estado,
        horaApertura, horaCierre, diasActivos, bloquesDisponibles, observaciones)
}
