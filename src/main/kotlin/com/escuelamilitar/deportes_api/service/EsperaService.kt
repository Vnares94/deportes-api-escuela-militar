package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

@Service
@Transactional(readOnly = true)
class EsperaService(
    private val esperas: EsperaRepository, private val reservas: ReservaRepository,
    private val canchas: CanchaRepository, private val actor: ActorActual,
    private val reglas: ReglasAgenda, private val agenda: Agenda,
    private val avisos: NotificacionService, private val clock: Clock
) {
    fun listar(): List<EsperaResponse> {
        val actual = actor.obtener()
        return esperas.findAll().sortedWith(compareBy({ it.creadoEn }, { it.id })).map { it.respuesta(actual) }
    }
    fun listarPorUsuario(usuarioId: Long): List<EsperaResponse> {
        val actual = actor.obtener()
        reglas.exigir(actual.rol == RolUsuario.ADMIN || actual.id == usuarioId, "Solo puedes consultar tu propia lista de espera.", HttpStatus.FORBIDDEN)
        return listar().filter { it.usuarioId == usuarioId }
    }
    fun listarPorBloque(canchaId: Long, fecha: LocalDate, horaInicio: Int) =
        listar().filter { it.canchaId == canchaId && it.fecha == fecha && it.horaInicio == horaInicio }

    @Transactional
    fun unirse(r: CrearEsperaRequest): EsperaResponse {
        agenda.bloquear()
        val usuario = actor.obtener()
        reglas.exigir(usuario.rol == RolUsuario.CADETE, "La administración no participa en la lista de espera.", HttpStatus.FORBIDDEN)
        val cancha = canchas.bloquear(r.canchaId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Instalación no encontrada.")
        reglas.validarBloque(usuario, cancha, r.fecha, r.horaInicio, exigirLibre = false)
        reglas.exigir(reglas.ocupado(cancha.id, r.fecha, r.horaInicio), "El horario está libre; puedes reservarlo directamente.", HttpStatus.CONFLICT)
        reglas.exigir(esperas.findByCanchaIdAndUsuarioIdAndFechaAndBloqueHorario(cancha.id, usuario.id, r.fecha, reglas.bloque(r.horaInicio)) == null,
            "Ya estás en la lista de espera para este bloque.", HttpStatus.CONFLICT)
        val ultima = esperas.findAllByCanchaIdAndFechaAndBloqueHorarioOrderByCreadoEnAscIdAsc(cancha.id, r.fecha, reglas.bloque(r.horaInicio)).lastOrNull()
        val orden = maxOf(clock.millis(), (ultima?.creadoEn?.toEpochMilli() ?: 0L) + 1L)
        return esperas.saveAndFlush(Espera(cancha = cancha, usuario = usuario, fecha = r.fecha,
            bloqueHorario = reglas.bloque(r.horaInicio), creadoEn = Instant.ofEpochMilli(orden))).respuesta(usuario)
    }
    @Transactional
    fun salir(id: Long) {
        agenda.bloquear()
        val actual = actor.obtener()
        val espera = esperas.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Registro de espera no encontrado.") }
        reglas.exigir(actual.id == espera.usuario.id, "Solo puedes salir de tu propia lista de espera.", HttpStatus.FORBIDDEN)
        esperas.delete(espera)
    }
    @Transactional
    fun quitarUsuario(usuarioId: Long) {
        agenda.bloquear()
        esperas.deleteAll(esperas.findAllByUsuarioIdOrderByCreadoEnDesc(usuarioId))
        esperas.flush()
    }
    /** La cancelación y la asignación se confirman en una sola transacción. */
    @Transactional
    fun promover(cancha: Cancha, fecha: LocalDate, hora: Int) {
        agenda.bloquear()
        if (!reglas.futuro(fecha, hora) || reglas.ocupado(cancha.id, fecha, hora) || reglas.enRevision(cancha.id, fecha, hora)) return
        val lista = esperas.findAllByCanchaIdAndFechaAndBloqueHorarioOrderByCreadoEnAscIdAsc(cancha.id, fecha, reglas.bloque(hora))
        for (espera in lista) {
            // Solo se capturan errores de las reglas, antes de escribir en la base.
            val nueva = try { reglas.nueva(espera.usuario, cancha, fecha, hora) }
                catch (e: ResponseStatusException) {
                    esperas.delete(espera)
                    avisos.enviar(espera.usuario, "Lista de espera procesada", "No fue posible asignarte el cupo: ${e.reason}", "LISTA_ESPERA")
                    continue
                }
            esperas.delete(espera)
            reservas.saveAndFlush(nueva)
            avisos.enviar(espera.usuario, "Cupo asignado desde lista de espera",
                "${cancha.nombre} · $fecha · ${nueva.bloqueHorario}. Se consumió un token.", "LISTA_ESPERA")
            avisos.administradores("Cupo liberado asignado", "${espera.usuario.nombre} recibió el cupo de ${cancha.nombre}.", "LISTA_ESPERA")
            return
        }
    }
    private fun Espera.respuesta(actual: Usuario) = EsperaResponse(id, cancha.id,
        if (actual.rol == RolUsuario.ADMIN || actual.id == usuario.id) usuario.id else 0,
        fecha, bloqueHorario.take(2).toInt(), creadoEn.toEpochMilli())
}
