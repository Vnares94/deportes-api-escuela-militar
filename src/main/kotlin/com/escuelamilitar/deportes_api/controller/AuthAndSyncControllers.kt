package com.escuelamilitar.deportes_api.controller

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.service.AuthService
import com.escuelamilitar.deportes_api.service.CanchaService
import com.escuelamilitar.deportes_api.service.SyncService
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.LocalDate

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
    private val authService: AuthService
) {
    @PostMapping("/register")
    fun register(@RequestBody request: RegisterRequest): ResponseEntity<UsuarioResponse> {
        val creado = authService.register(request)
        return ResponseEntity.status(HttpStatus.CREATED).body(creado)
    }

    @PostMapping("/login")
    fun login(@RequestBody request: LoginRequest): ResponseEntity<UsuarioResponse> {
        return ResponseEntity.ok(authService.login(request))
    }
}

@RestController
@RequestMapping("/api/v1/canchas")
class CanchaController(
    private val canchaService: CanchaService
) {
    @GetMapping
    fun listar(@RequestParam(defaultValue = "false") soloActivas: Boolean): ResponseEntity<List<CanchaResponse>> {
        return ResponseEntity.ok(canchaService.listar(soloActivas))
    }

    @GetMapping("/{id}")
    fun obtenerPorId(@PathVariable id: Long): ResponseEntity<CanchaResponse> {
        return ResponseEntity.ok(canchaService.obtenerPorId(id))
    }

    @PostMapping
    fun crear(@RequestBody request: CanchaRequest): ResponseEntity<CanchaResponse> {
        return ResponseEntity.status(HttpStatus.CREATED).body(canchaService.crear(request))
    }

    @PatchMapping("/{id}/archivo")
    fun archivar(@PathVariable id: Long, @RequestBody request: ArchivarCanchaRequest): ResponseEntity<CanchaResponse> =
        ResponseEntity.ok(canchaService.archivar(id, request.archivar))

    @PutMapping("/{id}")
    fun actualizar(@PathVariable id: Long, @RequestBody request: CanchaRequest): ResponseEntity<CanchaResponse> {
        return ResponseEntity.ok(canchaService.actualizar(id, request))
    }
}

@RestController
@RequestMapping("/api/v1/sync")
class SyncController(
    private val syncService: SyncService
) {
    @GetMapping
    fun sincronizar(
        @RequestParam(required = false) usuarioId: Long?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) desdeFecha: LocalDate?
    ): ResponseEntity<SyncResponse> {
        return ResponseEntity.ok(syncService.obtenerSnapshot(usuarioId, desdeFecha))
    }
}