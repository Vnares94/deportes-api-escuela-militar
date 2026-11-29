package com.escuelamilitar.deportes_api.controller

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.service.EsperaService
import com.escuelamilitar.deportes_api.service.ReservaService
import com.escuelamilitar.deportes_api.service.CaducidadReservas
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.LocalDate

@RestController
@RequestMapping("/api/v1/reservas")
class ReservaController(
    private val reservaService: ReservaService,
    private val caducidad: CaducidadReservas
) {
    @GetMapping
    fun listar(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) fecha: LocalDate?,
        @RequestParam(required = false) usuarioId: Long?
    ): ResponseEntity<List<ReservaResponse>> {
        caducidad.actualizar()
        return ResponseEntity.ok(reservaService.listar(fecha, usuarioId))
    }

    @PostMapping
    fun crear(@RequestBody request: CrearReservaRequest): ResponseEntity<ReservaResponse> {
        return ResponseEntity.status(HttpStatus.CREATED).body(reservaService.crear(request))
    }

    @PostMapping("/resolver-lote")
    fun resolverLote(@RequestBody request: ResolverLoteRequest) = ResponseEntity.ok(reservaService.resolverLote(request))

    @PostMapping("/expiradas/archivar")
    fun archivarExpiradas() = ResponseEntity.ok(reservaService.archivarExpiradas())

    @PatchMapping("/{id}/aprobar")
    fun aprobar(@PathVariable id: Long) = ResponseEntity.ok(reservaService.resolver(id, true, null))

    @PatchMapping("/{id}/rechazar")
    fun rechazar(@PathVariable id: Long, @RequestBody(required = false) request: RechazarReservaRequest?) =
        ResponseEntity.ok(reservaService.resolver(id, false, request?.motivo))

    @PatchMapping("/{id}/reprogramar")
    fun reprogramar(@PathVariable id: Long, @RequestBody request: ReprogramarReservaRequest) =
        ResponseEntity.ok(reservaService.reprogramar(id, request))

    @PatchMapping("/{id}/cancelar")
    fun cancelar(@PathVariable id: Long): ResponseEntity<ReservaResponse> {
        return ResponseEntity.ok(reservaService.cancelar(id))
    }
}

@RestController
@RequestMapping("/api/v1/esperas")
class EsperaController(
    private val esperaService: EsperaService
) {
    @GetMapping("/usuario/{usuarioId}")
    fun listarPorUsuario(@PathVariable usuarioId: Long): ResponseEntity<List<EsperaResponse>> {
        return ResponseEntity.ok(esperaService.listarPorUsuario(usuarioId))
    }

    @GetMapping("/bloque")
    fun listarPorBloque(
        @RequestParam canchaId: Long,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) fecha: LocalDate,
        @RequestParam horaInicio: Int
    ): ResponseEntity<List<EsperaResponse>> {
        return ResponseEntity.ok(esperaService.listarPorBloque(canchaId, fecha, horaInicio))
    }

    @PostMapping
    fun unirse(@RequestBody request: CrearEsperaRequest): ResponseEntity<EsperaResponse> {
        return ResponseEntity.status(HttpStatus.CREATED).body(esperaService.unirse(request))
    }

    @DeleteMapping("/{id}")
    fun salir(@PathVariable id: Long): ResponseEntity<Void> {
        esperaService.salir(id)
        return ResponseEntity.noContent().build()
    }
}
