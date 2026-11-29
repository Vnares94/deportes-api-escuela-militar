package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.entity.RolUsuario
import com.escuelamilitar.deportes_api.entity.Usuario
import com.escuelamilitar.deportes_api.repository.UsuarioRepository
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException

@Service
class ActorActual(private val usuarios: UsuarioRepository) {
    fun obtener(): Usuario = usuarios.findByCorreo(SecurityContextHolder.getContext().authentication?.name ?: "")
        ?.takeIf { it.activo }
        ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Inicia sesión con una cuenta activa.")

    fun admin(): Usuario = obtener().also {
        if (it.rol != RolUsuario.ADMIN) throw ResponseStatusException(HttpStatus.FORBIDDEN, "Esta acción requiere una cuenta administradora.")
    }
}
