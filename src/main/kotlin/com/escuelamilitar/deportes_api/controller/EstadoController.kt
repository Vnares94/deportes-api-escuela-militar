package com.escuelamilitar.deportes_api.controller

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import com.escuelamilitar.deportes_api.service.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

data class EstadoResponse(
    val usuario: UsuarioResponse, val usuarios: List<UsuarioResponse>,
    val canchas: List<CanchaResponse>, val reservas: List<ReservaResponse>,
    val politicas: List<PoliticaReservaResponse>, val eventos: List<EventoResponse>,
    val equipos: List<EquipoResponse>, val esperas: List<EsperaResponse>, val notificaciones: List<NotificacionResponse>
)

@Service
class EstadoService(
    private val actor: ActorActual, private val usuarios: UsuarioRepository,
    private val canchas: CanchaService, private val reservas: ReservaService, private val eventos: EventoService,
    private val equipos: EquipoService, private val esperas: EsperaService, private val avisos: NotificacionService
) {
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun leer(): EstadoResponse {
        val actual = actor.obtener()
        val inscritos = equipos.listar()
        // La pantalla de equipos necesita compañeros seleccionables y nombres de quienes ya están inscritos.
        // El correo de otra cuenta no forma parte de este directorio compartido.
        val miembros = inscritos.flatMap { it.integrantes }.toSet()
        val directorio = usuarios.findAll().filter {
            actual.rol == RolUsuario.ADMIN || it.id == actual.id ||
                (it.activo && it.rol == RolUsuario.CADETE && it.compania == actual.compania) || it.id in miembros
        }.map { u -> u.usuarioDto().let { if (actual.rol != RolUsuario.ADMIN && u.id != actual.id) it.copy(correo = "") else it } }
        return EstadoResponse(actual.usuarioDto(), directorio, canchas.listar(), reservas.listar(null, null),
            Grado.entries.map { reservas.politica(it) }, eventos.listar(null), inscritos, esperas.listar(), avisos.listarPorUsuario(actual.id))
    }
}

@RestController
class EstadoController(private val estado: EstadoService, private val caducidad: CaducidadReservas) {
    @GetMapping("/api/v1/estado") fun leer(): EstadoResponse {
        caducidad.actualizar()
        return estado.leer()
    }
}
