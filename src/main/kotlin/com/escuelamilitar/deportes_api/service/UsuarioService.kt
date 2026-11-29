package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class UsuarioService(
    private val usuarios: UsuarioRepository,
    private val reservas: ReservaRepository,
    private val reservaService: ReservaService,
    private val avisos: NotificacionService,
    private val espera: EsperaService,
    private val agenda: Agenda,
    private val actor: ActorActual,
    private val clock: Clock
) {
    fun listar(): List<UsuarioResponse> { actor.admin(); return usuarios.findAll().map { it.usuarioDto() } }

    @Transactional
    fun cambiarEstado(id: Long, activo: Boolean): EstadoUsuarioResponse {
        agenda.bloquear()
        actor.admin()
        val usuario = usuarios.bloquear(id) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado.")
        if (usuario.rol == RolUsuario.ADMIN) throw ResponseStatusException(HttpStatus.FORBIDDEN, "Esta pantalla solo administra cuentas de usuarios.")
        val cambio = usuario.activo != activo
        usuario.activo = activo
        if (!activo) {
            val ahora = LocalDateTime.now(clock)
            val futuras = reservas.findAllByUsuarioId(id).filter {
                it.estado in listOf(EstadoReserva.PENDIENTE, EstadoReserva.CONFIRMADA) &&
                    it.fecha.atTime(it.bloqueHorario.take(2).toInt(), 0).isAfter(ahora)
            }
            futuras.forEach { it.estado = EstadoReserva.CANCELADA }
            reservas.saveAllAndFlush(futuras)
            espera.quitarUsuario(id)
            futuras.forEach { espera.promover(it.cancha, it.fecha, it.bloqueHorario.take(2).toInt()) }
        }
        usuarios.saveAndFlush(usuario)
        if (cambio) avisos.enviar(usuario, if (activo) "Cuenta restaurada" else "Cuenta archivada",
            if (activo) "La administración restauró tu cuenta." else "La administración archivó tu cuenta y canceló tus reservas futuras.", "CUENTA")
        return EstadoUsuarioResponse(usuario.usuarioDto(), reservaService.listar(null, usuario.id))
    }
}
