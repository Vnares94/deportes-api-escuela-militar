package com.escuelamilitar.deportes_api.dto

import com.escuelamilitar.deportes_api.entity.EstadoReserva
import java.time.Instant
import java.time.LocalDate

// El titular y el estado se obtienen en Spring. No los decide el cuerpo de la petición.
data class CrearReservaRequest(val canchaId: Long, val fecha: LocalDate, val horaInicio: Int, val aceptaNormas: Boolean = false)
data class RechazarReservaRequest(val motivo: String? = null)
data class ReprogramarReservaRequest(val fecha: LocalDate, val horaInicio: Int)
data class ResolverLoteRequest(val ids: List<Long>, val aprobar: Boolean)
data class ResolucionLoteResponse(val reservas: List<ReservaResponse>, val procesadas: Int)

data class ReservaResponse(
    val id: Long, val canchaId: Long, val canchaNombre: String,
    val usuarioId: Long, val usuarioNombre: String, val fecha: LocalDate,
    val horaInicio: Int, val estado: EstadoReserva, val creadoEn: Instant,
    val semanaSolicitud: LocalDate, val motivoRechazo: String?, val archivada: Boolean = false
)

// El titular de la espera también se obtiene de la sesión.
data class CrearEsperaRequest(val canchaId: Long, val fecha: LocalDate, val horaInicio: Int)
data class EsperaResponse(
    val id: Long, val canchaId: Long, val usuarioId: Long,
    val fecha: LocalDate, val horaInicio: Int, val creadaEn: Long
)
