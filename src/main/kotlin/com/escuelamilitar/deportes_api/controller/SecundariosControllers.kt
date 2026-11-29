package com.escuelamilitar.deportes_api.controller

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.service.EquipoService
import com.escuelamilitar.deportes_api.service.EventoService
import com.escuelamilitar.deportes_api.service.NotificacionService
import com.escuelamilitar.deportes_api.service.PoliticaService
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.LocalDate

@RestController
@RequestMapping("/api/v1/politicas")
class PoliticaController(
    private val politicaService: PoliticaService
) {
    @GetMapping
    fun listar(): ResponseEntity<List<PoliticaResponse>> {
        return ResponseEntity.ok(politicaService.listar())
    }

    @GetMapping("/grados")
    fun porGrado() = ResponseEntity.ok(politicaService.listarPorGrado())

    @PutMapping("/grados")
    fun guardarGrados(@RequestBody request: GuardarPoliticasRequest) =
        ResponseEntity.ok(politicaService.guardarPorGrado(request))

    @GetMapping("/{clave}")
    fun obtenerPorClave(@PathVariable clave: String): ResponseEntity<PoliticaResponse> {
        return ResponseEntity.ok(politicaService.obtenerPorClave(clave))
    }

    @PutMapping
    fun guardarOActualizar(@RequestBody request: PoliticaRequest): ResponseEntity<PoliticaResponse> {
        return ResponseEntity.ok(politicaService.guardarOActualizar(request))
    }
}

@RestController
@RequestMapping("/api/v1/eventos")
class EventoController(
    private val eventoService: EventoService
) {
    @GetMapping
    fun listar(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) desdeFecha: LocalDate?
    ): ResponseEntity<List<EventoResponse>> {
        return ResponseEntity.ok(eventoService.listar(desdeFecha))
    }

    @PostMapping
    fun crear(@RequestBody request: EventoRequest): ResponseEntity<EventoResponse> {
        return ResponseEntity.status(HttpStatus.CREATED).body(eventoService.crear(request))
    }

    @PatchMapping("/{id}/cancelar")
    fun cancelar(@PathVariable id: Long) = ResponseEntity.ok(eventoService.cancelar(id))

    @PutMapping("/{id}")
    fun actualizar(@PathVariable id: Long, @RequestBody request: EventoRequest) = ResponseEntity.ok(eventoService.actualizar(id, request))

    @DeleteMapping("/{id}")
    fun eliminar(@PathVariable id: Long): ResponseEntity<Void> {
        eventoService.eliminar(id)
        return ResponseEntity.noContent().build()
    }
}

@RestController
@RequestMapping("/api/v1/equipos")
class EquipoController(private val equipos: EquipoService) {
    @GetMapping fun listar() = equipos.listar()
    @PostMapping fun crear(@RequestBody request: EquipoRequest) = ResponseEntity.status(HttpStatus.CREATED).body(equipos.crear(request))
    @DeleteMapping("/{id}") fun retirar(@PathVariable id: Long): ResponseEntity<Void> {
        equipos.retirar(id)
        return ResponseEntity.noContent().build()
    }
}

@RestController
@RequestMapping("/api/v1/notificaciones")
class NotificacionController(
    private val notificacionService: NotificacionService
) {
    @GetMapping("/usuario/{usuarioId}")
    fun listarPorUsuario(
        @PathVariable usuarioId: Long,
        @RequestParam(defaultValue = "false") soloNoLeidas: Boolean
    ): ResponseEntity<List<NotificacionResponse>> {
        return ResponseEntity.ok(notificacionService.listarPorUsuario(usuarioId, soloNoLeidas))
    }

    @PatchMapping("/{id}/leer")
    fun marcarComoLeida(@PathVariable id: Long): ResponseEntity<NotificacionResponse> {
        return ResponseEntity.ok(notificacionService.marcarComoLeida(id))
    }

    @PatchMapping("/usuario/{usuarioId}/leer-todas")
    fun marcarTodasLeidas(@PathVariable usuarioId: Long): ResponseEntity<MarcarLeidasResponse> {
        val actualizadas = notificacionService.marcarTodasLeidas(usuarioId)
        return ResponseEntity.ok(MarcarLeidasResponse(actualizadas = actualizadas))
    }
}
