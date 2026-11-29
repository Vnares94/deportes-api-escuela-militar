package com.escuelamilitar.deportes_api.controller

import com.escuelamilitar.deportes_api.dto.EstadoUsuarioRequest
import com.escuelamilitar.deportes_api.service.UsuarioService
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/v1/usuarios")
class UsuarioController(private val usuarios: UsuarioService) {
    @GetMapping fun listar() = usuarios.listar()
    @PatchMapping("/{id}/estado")
    fun cambiarEstado(@PathVariable id: Long, @RequestBody request: EstadoUsuarioRequest) = usuarios.cambiarEstado(id, request.activo)
}
