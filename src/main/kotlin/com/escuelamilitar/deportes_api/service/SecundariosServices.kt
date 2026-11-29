package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.LocalDate

@Service
@Transactional(readOnly = true)
class EventoService(
    private val eventos: EventoRepository, private val canchas: CanchaRepository,
    private val equipos: EquipoRepository,
    private val usuarios: UsuarioRepository, private val actor: ActorActual,
    private val reglas: ReglasAgenda, private val agenda: Agenda,
    private val avisos: NotificacionService
) {
    fun listar(desdeFecha: LocalDate?): List<EventoResponse> {
        actor.obtener()
        return eventos.findAll().filter { desdeFecha == null || !it.fecha.isBefore(desdeFecha) }.map { it.respuesta() }
    }
    @Transactional
    fun crear(r: EventoRequest): EventoResponse {
        agenda.bloquear()
        actor.admin()
        val seleccionadas = validar(r)
        val evento = eventos.saveAndFlush(Evento(titulo = r.titulo.trim(), descripcion = r.descripcion.trim(),
            disciplina = r.disciplina.trim(), fecha = r.fecha, horaInicio = r.horaInicio, horaFin = r.horaFin,
            cupoEquipos = r.cupoEquipos, minimoIntegrantes = r.minimoIntegrantes, canchas = seleccionadas.toMutableList()))
        usuarios.findAll().filter { it.activo }.forEach {
            avisos.enviar(it, "Nuevo evento", "${evento.titulo} · ${evento.fecha}", "EVENTOS")
        }
        return evento.respuesta()
    }
    @Transactional
    fun actualizar(id: Long, r: EventoRequest): EventoResponse {
        agenda.bloquear()
        actor.admin()
        val evento = obtener(id)
        reglas.exigir(evento.activo && reglas.futuro(evento.fecha, evento.horaInicio), "Solo se editan eventos futuros activos.", HttpStatus.CONFLICT)
        val seleccionadas = validar(r, id)
        val inscritos = equipos.findAllByEventoId(id)
        reglas.exigir(r.cupoEquipos >= inscritos.size, "El cupo no puede ser menor que los equipos ya inscritos.", HttpStatus.CONFLICT)
        reglas.exigir(inscritos.all { it.integrantes.size >= r.minimoIntegrantes },
            "El nuevo mínimo deja equipos inscritos sin suficientes integrantes.", HttpStatus.CONFLICT)
        evento.apply {
            titulo = r.titulo.trim(); descripcion = r.descripcion.trim(); disciplina = r.disciplina.trim()
            fecha = r.fecha; horaInicio = r.horaInicio; horaFin = r.horaFin
            cupoEquipos = r.cupoEquipos; minimoIntegrantes = r.minimoIntegrantes
            canchas.clear(); canchas.addAll(seleccionadas)
        }
        eventos.saveAndFlush(evento)
        inscritos.forEach { avisos.enviar(it.capitan, "Evento actualizado", "${evento.titulo} · ${evento.fecha} · ${evento.horaInicio}:00", "EVENTOS") }
        return evento.respuesta()
    }
    private fun validar(r: EventoRequest, exceptoId: Long = 0): List<Cancha> {
        reglas.exigir(r.titulo.trim().length in 3..255, "Ingresa un nombre de entre 3 y 255 caracteres.")
        reglas.exigir(r.disciplina.trim().length in 1..255 && r.descripcion.length <= 1000, "Revisa la disciplina y la descripción del evento.")
        reglas.exigir(r.horaInicio in 0..23 && r.horaFin in 1..24 && r.horaFin > r.horaInicio, "El inicio y fin deben formar un intervalo válido entre 0 y 24.")
        reglas.exigir(reglas.futuro(r.fecha, r.horaInicio), "El horario de inicio ya pasó.")
        reglas.exigir(r.cupoEquipos in 1..100 && r.minimoIntegrantes in 1..8, "Usa entre 1 y 100 equipos y entre 1 y 8 integrantes por equipo.")
        reglas.exigir(r.canchaIds.isNotEmpty(), "Selecciona al menos una instalación.")
        val seleccionadas = r.canchaIds.sorted().map { id ->
            canchas.bloquear(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Instalación no encontrada.")
        }
        seleccionadas.forEach { cancha ->
            (r.horaInicio until r.horaFin).forEach { hora ->
                reglas.validarInstalacion(cancha, r.fecha, hora, exceptoId)
                reglas.exigir(!reglas.ocupado(cancha.id, r.fecha, hora) && !reglas.enRevision(cancha.id, r.fecha, hora),
                    "Hay reservas en ${cancha.nombre}. Reprográmalas antes de guardar el evento.", HttpStatus.CONFLICT)
            }
        }
        return seleccionadas
    }
    @Transactional
    fun eliminar(id: Long) {
        agenda.bloquear()
        actor.admin()
        val evento = obtener(id)
        val inscritos = equipos.findAllByEventoId(id)
        inscritos.forEach { avisos.enviar(it.capitan, "Evento eliminado", evento.titulo, "EVENTOS") }
        // Retira primero las entidades cargadas; las claves foráneas también protegen las relaciones.
        equipos.deleteAll(inscritos)
        equipos.flush()
        eventos.delete(evento)
        eventos.flush()
    }
    @Transactional
    fun cancelar(id: Long): EventoResponse {
        agenda.bloquear()
        actor.admin()
        val evento = obtener(id)
        reglas.exigir(evento.activo && reglas.futuro(evento.fecha, evento.horaInicio), "Solo se cancelan eventos futuros activos.", HttpStatus.CONFLICT)
        evento.activo = false
        equipos.findAllByEventoId(id).forEach { avisos.enviar(it.capitan, "Evento cancelado", evento.titulo, "EVENTOS") }
        return eventos.saveAndFlush(evento).respuesta()
    }
    private fun obtener(id: Long) = eventos.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Evento no encontrado.") }
    private fun Evento.respuesta() = EventoResponse(id, titulo, descripcion.orEmpty(), disciplina, fecha, horaInicio,
        horaFin, cupoEquipos, minimoIntegrantes, activo, canchas.map { it.id }.sorted())
}

@Service
@Transactional(readOnly = true)
class EquipoService(
    private val eventos: EventoRepository, private val equipos: EquipoRepository,
    private val usuarios: UsuarioRepository, private val actor: ActorActual,
    private val reglas: ReglasAgenda, private val agenda: Agenda, private val avisos: NotificacionService
) {
    fun listar(): List<EquipoResponse> { actor.obtener(); return equipos.findAll().map { it.respuesta() } }
    @Transactional
    fun crear(r: EquipoRequest): EquipoResponse {
        agenda.bloquear()
        val capitan = actor.obtener()
        reglas.exigir(capitan.rol == RolUsuario.CADETE, "Solo los usuarios pueden inscribir un equipo.", HttpStatus.FORBIDDEN)
        val evento = eventos.findById(r.eventoId).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Selecciona un evento.") }
        reglas.exigir(evento.activo && reglas.futuro(evento.fecha, evento.horaInicio), "Las inscripciones están cerradas.", HttpStatus.CONFLICT)
        reglas.exigir(r.nombre.trim().length in 3..255, "El nombre del equipo debe tener entre 3 y 255 caracteres.")
        val ids = r.integrantes + capitan.id
        reglas.exigir(ids.size >= evento.minimoIntegrantes, "El equipo necesita al menos ${evento.minimoIntegrantes} integrantes.")
        val existentes = equipos.findAllByEventoId(evento.id)
        reglas.exigir(existentes.size < evento.cupoEquipos, "El evento ya completó su cupo de equipos.", HttpStatus.CONFLICT)
        reglas.exigir(existentes.none { it.nombre.equals(r.nombre.trim(), ignoreCase = true) }, "Ya existe un equipo con ese nombre en el evento.", HttpStatus.CONFLICT)
        reglas.exigir(existentes.none { e -> e.integrantes.any { it.id in ids } }, "Un integrante ya está inscrito en otro equipo de este evento.", HttpStatus.CONFLICT)
        val miembros = ids.sorted().map { id ->
            usuarios.findById(id).orElseThrow { ResponseStatusException(HttpStatus.BAD_REQUEST, "Integrante no encontrado.") }.also {
                reglas.exigir(it.activo && it.rol == RolUsuario.CADETE,
                    "Todos los integrantes deben ser usuarios activos.")
            }
        }
        val equipo = equipos.saveAndFlush(Equipo(evento = evento, capitan = capitan, nombre = r.nombre.trim(),
            compania = if (miembros.map { it.compania }.distinct().size == 1) capitan.compania else "Mixta", integrantes = miembros.toMutableList()))
        avisos.enviar(capitan, "Equipo inscrito", "${equipo.nombre} · ${evento.titulo}", "EVENTOS")
        return equipo.respuesta()
    }
    @Transactional
    fun retirar(id: Long) {
        agenda.bloquear()
        val actual = actor.obtener()
        val equipo = equipos.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "El equipo ya fue retirado.") }
        reglas.exigir(actual.rol == RolUsuario.ADMIN || equipo.capitan.id == actual.id,
            "Solo el capitán o la administración puede retirar el equipo.", HttpStatus.FORBIDDEN)
        reglas.exigir(reglas.futuro(equipo.evento.fecha, equipo.evento.horaInicio), "La competencia ya comenzó.", HttpStatus.CONFLICT)
        avisos.enviar(equipo.capitan, "Equipo retirado", equipo.nombre, "EVENTOS")
        equipos.delete(equipo)
        equipos.flush()
    }
    private fun Equipo.respuesta() = EquipoResponse(id, evento.id, capitan.id, nombre, compania, integrantes.map { it.id }.sorted())
}

@Service
@Transactional(readOnly = true)
class NotificacionService(
    private val notificaciones: NotificacionRepository, private val usuarios: UsuarioRepository,
    private val actor: ActorActual, private val clock: Clock
) {
    @Transactional
    fun enviar(usuario: Usuario, titulo: String, detalle: String, tipo: String) {
        notificaciones.save(Notificacion(usuario = usuario, titulo = titulo, mensaje = detalle, tipo = tipo, creadoEn = clock.instant()))
    }
    @Transactional
    fun administradores(titulo: String, detalle: String, tipo: String) {
        usuarios.findAll().filter { it.activo && it.rol == RolUsuario.ADMIN }.forEach { enviar(it, titulo, detalle, tipo) }
    }
    private fun propietario(usuarioId: Long) {
        if (actor.obtener().id != usuarioId) throw ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes consultar tus propias notificaciones.")
    }
    fun listarPorUsuario(usuarioId: Long, soloNoLeidas: Boolean = false): List<NotificacionResponse> {
        propietario(usuarioId)
        return notificaciones.findAllByUsuarioIdOrderByCreadoEnDesc(usuarioId).filter { !soloNoLeidas || !it.leida }.map { it.respuesta() }
    }
    @Transactional
    fun marcarComoLeida(id: Long): NotificacionResponse {
        val n = notificaciones.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Notificación no encontrada.") }
        propietario(n.usuario.id)
        n.leida = true
        return notificaciones.save(n).respuesta()
    }
    @Transactional
    fun marcarTodasLeidas(usuarioId: Long): Int {
        propietario(usuarioId)
        val pendientes = notificaciones.findAllByUsuarioIdOrderByCreadoEnDesc(usuarioId).filter { !it.leida }
        pendientes.forEach { it.leida = true }
        notificaciones.saveAll(pendientes)
        return pendientes.size
    }
    private fun Notificacion.respuesta() = NotificacionResponse(id, usuario.id, titulo, mensaje, tipo, leida, creadoEn.toEpochMilli())
}
