package com.escuelamilitar.deportes_api.dto

import java.time.Instant
import java.time.LocalDate

// --- POLÍTICAS ---
data class PoliticaReservaResponse(
    val grado: com.escuelamilitar.deportes_api.entity.Grado,
    val tokensSemana: Int, val anticipacionDias: Int, val requiereAprobacion: Boolean
)
data class GuardarPoliticasRequest(val politicas: List<PoliticaReservaResponse>)
data class EstadoUsuarioRequest(val activo: Boolean)
data class EstadoUsuarioResponse(val usuario: UsuarioResponse, val reservas: List<ReservaResponse>)

data class PoliticaRequest(
    val clave: String,
    val valor: String,
    val descripcion: String? = null
)

data class PoliticaResponse(
    val id: Long,
    val clave: String,
    val valor: String,
    val descripcion: String?
)

// --- EVENTOS Y EQUIPOS ---
data class EventoRequest(
    val titulo: String, val descripcion: String = "", val disciplina: String,
    val fecha: LocalDate, val horaInicio: Int, val horaFin: Int,
    val cupoEquipos: Int, val minimoIntegrantes: Int, val canchaIds: Set<Long>
)
data class EventoResponse(
    val id: Long, val titulo: String, val descripcion: String, val disciplina: String,
    val fecha: LocalDate, val horaInicio: Int, val horaFin: Int, val cupoEquipos: Int,
    val minimoIntegrantes: Int, val activo: Boolean, val canchaIds: List<Long>
)
data class EquipoRequest(val eventoId: Long, val nombre: String, val integrantes: Set<Long>)
data class EquipoResponse(
    val id: Long, val eventoId: Long, val capitanId: Long, val nombre: String,
    val compania: String, val integrantes: List<Long>
)

// --- NOTIFICACIONES INTERNAS ---
data class NotificacionResponse(
    val id: Long, val usuarioId: Long, val titulo: String, val detalle: String,
    val tipo: String, val leida: Boolean, val creadoEn: Long
)
data class MarcarLeidasResponse(val actualizadas: Int)
