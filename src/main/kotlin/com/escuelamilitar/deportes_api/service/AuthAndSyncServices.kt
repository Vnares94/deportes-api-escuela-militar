package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.time.LocalDate

@Service
class AuthService(
    private val usuarioRepository: UsuarioRepository,
    private val passwordEncoder: PasswordEncoder
) {
    @Transactional
    fun register(request: RegisterRequest): UsuarioResponse {
        val correoNormalizado = request.correo.trim().lowercase()
        if (usuarioRepository.existsByCorreo(correoNormalizado)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "El correo ya está registrado")
        }

        val usuario = Usuario(
            nombre = request.nombre.trim(),
            correo = correoNormalizado,
            passwordHash = passwordEncoder.encode(request.password)!!,
            rol = request.rol,
            activo = true
        )
        val guardado = usuarioRepository.save(usuario)
        return guardado.toResponse()
    }

    fun login(request: LoginRequest): UsuarioResponse {
        val correoNormalizado = request.correo.trim().lowercase()
        val usuario = usuarioRepository.findByCorreo(correoNormalizado)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas")

        if (!usuario.activo) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Usuario inactivo")
        }

        if (!passwordEncoder.matches(request.password, usuario.passwordHash)) {
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas")
        }

        return usuario.toResponse()
    }

    private fun Usuario.toResponse() = UsuarioResponse(
        id = id,
        nombre = nombre,
        correo = correo,
        rol = rol,
        activo = activo,
        grado = grado,
        compania = compania
    )
}

@Service
class SyncService(
    private val canchaService: CanchaService,
    private val reservaRepository: ReservaRepository,
    private val eventoRepository: EventoRepository,
    private val politicaRepository: PoliticaRepository,
    private val notificacionRepository: NotificacionRepository
) {
    @Transactional(readOnly = true)
    fun obtenerSnapshot(usuarioId: Long?, desdeFecha: LocalDate?): SyncResponse {
        val fechaBase = desdeFecha ?: LocalDate.now()

        val reservas = reservaRepository.findAll()
            .filter { !it.fecha.isBefore(fechaBase) }
            .map {
                ReservaSyncDto(
                    id = it.id,
                    canchaId = it.cancha.id,
                    usuarioId = it.usuario.id,
                    fecha = it.fecha,
                    bloqueHorario = it.bloqueHorario,
                    estado = it.estado
                )
            }

        val eventos = eventoRepository.findAllByFechaGreaterThanEqual(fechaBase).map {
            EventoSyncDto(
                id = it.id,
                titulo = it.titulo,
                descripcion = it.descripcion,
                fecha = it.fecha,
                canchaId = it.canchas.firstOrNull()?.id
            )
        }

        val politicas = politicaRepository.findAll().map {
            PoliticaSyncDto(
                id = it.id,
                clave = it.clave,
                valor = it.valor,
                descripcion = it.descripcion
            )
        }

        val notificaciones = if (usuarioId != null) {
            notificacionRepository.findAllByUsuarioIdOrderByCreadoEnDesc(usuarioId).map {
                NotificacionSyncDto(
                    id = it.id,
                    usuarioId = it.usuario.id,
                    mensaje = it.mensaje,
                    leida = it.leida,
                    creadoEn = it.creadoEn
                )
            }
        } else {
            emptyList()
        }

        return SyncResponse(
            sincronizadoEn = Instant.now(),
            canchas = canchaService.listar(soloActivas = true),
            reservas = reservas,
            eventos = eventos,
            politicas = politicas,
            notificaciones = notificaciones
        )
    }
}