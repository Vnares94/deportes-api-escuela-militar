package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.*
import jakarta.persistence.EntityManager

@Configuration
class RelojConfig {
    @Bean fun reloj(): Clock = Clock.system(ZoneId.of("America/Santiago"))
}

@Service
@Transactional(readOnly = true)
class ReservaService(
    private val reservas: ReservaRepository,
    private val canchas: CanchaRepository,
    private val usuarios: UsuarioRepository,
    private val reglas: ReglasAgenda,
    private val agenda: Agenda,
    private val espera: EsperaService,
    private val avisos: NotificacionService,
    private val actorActual: ActorActual,
    private val clock: Clock,
    private val entityManager: EntityManager,
    private val caducidad: CaducidadReservas
) {
    private val ocupantes = listOf(EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA)
    private fun exigir(ok: Boolean, mensaje: String, status: HttpStatus = HttpStatus.BAD_REQUEST) {
        if (!ok) throw ResponseStatusException(status, mensaje)
    }
    fun politica(grado: Grado): PoliticaReservaResponse = reglas.politica(grado)
    fun listar(fecha: LocalDate?, usuarioId: Long?): List<ReservaResponse> {
        val actor = actorActual.obtener()
        exigir(usuarioId == null || actor.rol == RolUsuario.ADMIN || actor.id == usuarioId,
            "Solo puedes consultar tus propias reservas.", HttpStatus.FORBIDDEN)
        val lista = when {
            usuarioId != null -> reservas.findAllByUsuarioId(usuarioId)
            fecha != null -> reservas.findAllByFecha(fecha)
            else -> reservas.findAll()
        }
        return lista.filter { fecha == null || it.fecha == fecha }.map { respuesta(it, actor) }
    }

    @Transactional
    fun crear(request: CrearReservaRequest): ReservaResponse {
        agenda.bloquear()
        val actor = actorActual.obtener()
        exigir(actor.rol == RolUsuario.CADETE, "La administración no realiza reservas personales.", HttpStatus.FORBIDDEN)
        caducidad.actualizar()
        // Serializa tokens por titular. PostgreSQL permite varias pendientes y una sola confirmada.
        val usuario = bloquearUsuario(actor.id)
        exigir(usuario.activo, "La cuenta no está activa.", HttpStatus.FORBIDDEN)
        exigir(request.aceptaNormas, "Debes aceptar las normas de uso.")
        // La instalación también se bloquea al editar o archivar: no se reserva con un horario anterior.
        val cancha = canchas.bloquear(request.canchaId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Selecciona una instalación válida.")
        val nueva = reservas.saveAndFlush(reglas.nueva(usuario, cancha, request.fecha, request.horaInicio))
        if (nueva.estado == EstadoReserva.CONFIRMADA) rechazarCompetidoras(nueva)
        avisos.enviar(usuario, if (nueva.estado == EstadoReserva.PENDIENTE) "Solicitud enviada" else "Reserva confirmada",
            "${cancha.nombre} · ${nueva.fecha} · ${nueva.bloqueHorario}", "SOLICITUDES")
        if (nueva.estado == EstadoReserva.PENDIENTE) avisos.administradores("Nueva solicitud", "${usuario.nombre} · ${cancha.nombre}", "SOLICITUDES")
        return respuesta(nueva, actor)
    }

    private fun bloquearUsuario(id: Long): Usuario {
        val usuario = usuarios.bloquear(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado.")
        entityManager.refresh(usuario)
        return usuario
    }
    private fun obtener(id: Long): Reserva {
        val vista = reservas.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró la reserva.") }
        // El mismo orden se usa al archivar una cuenta: titular antes de sus reservas.
        bloquearUsuario(vista.usuario.id)
        val reserva = reservas.bloquear(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró la reserva.")
        entityManager.refresh(reserva)
        return reserva
    }

    @Transactional
    fun resolver(id: Long, aprobar: Boolean, motivo: String?): ReservaResponse {
        agenda.bloquear()
        val actor = actorActual.admin()
        caducidad.actualizar()
        exigir(motivo == null || (motivo.isNotBlank() && motivo.length <= 200), "El motivo del rechazo no es válido.")
        val reserva = obtener(id)
        validarResolucion(reserva, aprobar)
        resolverValidada(reserva, aprobar, motivo)
        return respuesta(reserva, actor)
    }

    @Transactional
    fun resolverLote(request: ResolverLoteRequest): ResolucionLoteResponse {
        agenda.bloquear()
        val actor = actorActual.admin()
        caducidad.actualizar()
        exigir(request.ids.isNotEmpty() && request.ids.size <= 100 && request.ids.distinct().size == request.ids.size,
            "Selecciona entre 1 y 100 solicitudes distintas.")
        val seleccionadas = request.ids.sorted().map(::obtener)
        if (request.aprobar) {
            exigir(seleccionadas.groupBy { Triple(it.cancha.id, it.fecha, it.bloqueHorario) }.values.none { it.size > 1 },
                "No puedes aprobar dos solicitudes de la misma instalación, fecha y horario. Ajusta la selección.", HttpStatus.CONFLICT)
        }
        // Todo el lote se valida antes de escribir; cualquier fallo revierte la transacción completa.
        seleccionadas.forEach { validarResolucion(it, request.aprobar) }
        val cambios = seleccionadas.flatMap { resolverValidada(it, request.aprobar, null) }.distinctBy { it.id }
        return ResolucionLoteResponse(cambios.map { respuesta(it, actor) }, seleccionadas.size)
    }

    @Transactional
    fun archivarExpiradas(): List<ReservaResponse> {
        agenda.bloquear()
        val actor = actorActual.admin()
        caducidad.actualizar()
        val expiradas = reservas.findAllByEstadoAndArchivadaFalse(EstadoReserva.EXPIRADA)
        expiradas.forEach { it.archivada = true }
        reservas.saveAllAndFlush(expiradas)
        return expiradas.map { respuesta(it, actor) }
    }

    private fun validarResolucion(reserva: Reserva, aprobar: Boolean) {
        exigir(reserva.estado == EstadoReserva.PENDIENTE, "La solicitud ya fue procesada.", HttpStatus.CONFLICT)
        exigir(reglas.futuro(reserva.fecha, reserva.bloqueHorario.take(2).toInt()), "La solicitud expiró. Actualiza la bandeja.", HttpStatus.CONFLICT)
        if (aprobar) {
            exigir(reserva.usuario.activo, "La cuenta no está activa.")
            val cancha = canchas.bloquear(reserva.cancha.id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
            reglas.validarInstalacion(cancha, reserva.fecha, reserva.bloqueHorario.take(2).toInt())
            exigir(!reglas.ocupado(cancha.id, reserva.fecha, reserva.bloqueHorario.take(2).toInt(), reserva.id),
                "Ya existe una reserva confirmada para esa instalación, fecha y horario.", HttpStatus.CONFLICT)
        }
    }

    private fun resolverValidada(reserva: Reserva, aprobar: Boolean, motivo: String?): List<Reserva> {
        reserva.estado = if (aprobar) EstadoReserva.CONFIRMADA else EstadoReserva.RECHAZADA
        reserva.motivoRechazo = if (aprobar) null else motivo?.trim()
        reservas.saveAndFlush(reserva)
        avisos.enviar(reserva.usuario, if (aprobar) "Reserva confirmada" else "Solicitud rechazada",
            if (aprobar) "Tu solicitud fue aprobada." else "Tu solicitud fue rechazada. ${motivo?.trim().orEmpty()} El token se liberó.", "SOLICITUDES")
        val otras = if (aprobar) rechazarCompetidoras(reserva) else emptyList()
        if (!aprobar) espera.promover(reserva.cancha, reserva.fecha, reserva.bloqueHorario.take(2).toInt())
        return listOf(reserva) + otras
    }

    private fun rechazarCompetidoras(confirmada: Reserva): List<Reserva> {
        val otras = reservas.findAllByCanchaIdAndFechaAndBloqueHorarioAndEstado(
            confirmada.cancha.id, confirmada.fecha, confirmada.bloqueHorario, EstadoReserva.PENDIENTE)
            .filter { it.id != confirmada.id }
        otras.forEach {
            it.estado = EstadoReserva.RECHAZADA
            it.motivoRechazo = "Se confirmó otra solicitud para la misma instalación y horario."
            avisos.enviar(it.usuario, "Solicitud rechazada", "${it.motivoRechazo} El token se liberó.", "SOLICITUDES")
        }
        if (otras.isNotEmpty()) reservas.saveAllAndFlush(otras)
        return otras
    }

    @Transactional
    fun cancelar(id: Long): ReservaResponse {
        agenda.bloquear()
        val actor = actorActual.obtener()
        val reserva = obtener(id)
        exigir(actor.rol == RolUsuario.ADMIN || actor.id == reserva.usuario.id,
            "Solo puedes cancelar tus propias reservas.", HttpStatus.FORBIDDEN)
        exigir(reserva.estado in ocupantes &&
            reserva.fecha.atTime(reserva.bloqueHorario.take(2).toInt(), 0).isAfter(LocalDateTime.now(clock)),
            "Solo se cancelan solicitudes pendientes o reservas confirmadas futuras.", HttpStatus.CONFLICT)
        val eraPendiente = reserva.estado == EstadoReserva.PENDIENTE
        reserva.estado = EstadoReserva.CANCELADA
        reservas.saveAndFlush(reserva)
        avisos.enviar(reserva.usuario, if (eraPendiente) "Solicitud cancelada" else "Reserva cancelada",
            "El token se liberó en la semana de solicitud.", if (eraPendiente) "SOLICITUDES" else "RESERVAS")
        if (actor.rol == RolUsuario.CADETE) avisos.administradores(if (eraPendiente) "Solicitud retirada por el titular" else "Reserva cancelada por el titular", "${reserva.fecha} · ${reserva.bloqueHorario}", "RESERVAS")
        espera.promover(reserva.cancha, reserva.fecha, reserva.bloqueHorario.take(2).toInt())
        return respuesta(reserva, actor)
    }

    @Transactional
    fun reprogramar(id: Long, request: ReprogramarReservaRequest): ReservaResponse {
        agenda.bloquear()
        val actor = actorActual.admin()
        val reserva = obtener(id)
        exigir(reserva.estado in ocupantes && reserva.fecha.atTime(reserva.bloqueHorario.take(2).toInt(), 0).isAfter(LocalDateTime.now(clock)),
            "Solo se modifican reservas futuras activas.", HttpStatus.CONFLICT)
        val cancha = canchas.bloquear(reserva.cancha.id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
        reglas.validarBloque(reserva.usuario, cancha, request.fecha, request.horaInicio, reserva.id)
        val fechaAnterior = reserva.fecha
        val horaAnterior = reserva.bloqueHorario.take(2).toInt()
        reserva.fecha = request.fecha
        reserva.bloqueHorario = reglas.bloque(request.horaInicio)
        reservas.saveAndFlush(reserva)
        if (reserva.estado == EstadoReserva.CONFIRMADA) rechazarCompetidoras(reserva)
        if (fechaAnterior != reserva.fecha || horaAnterior != request.horaInicio) espera.promover(cancha, fechaAnterior, horaAnterior)
        avisos.enviar(reserva.usuario, "Reserva modificada", "Nuevo bloque: ${reserva.fecha} · ${reserva.bloqueHorario}", "RESERVAS")
        return respuesta(reserva, actor)
    }

    private fun respuesta(r: Reserva, actor: Usuario): ReservaResponse {
        val propia = actor.rol == RolUsuario.ADMIN || actor.id == r.usuario.id
        return ReservaResponse(r.id, r.cancha.id, r.cancha.nombre,
            if (propia) r.usuario.id else 0, if (propia) r.usuario.nombre else "Bloque ocupado",
            r.fecha, r.bloqueHorario.take(2).toInt(), r.estado, r.creadoEn, r.semanaSolicitud,
            if (propia) r.motivoRechazo else null, r.archivada)
    }
}
