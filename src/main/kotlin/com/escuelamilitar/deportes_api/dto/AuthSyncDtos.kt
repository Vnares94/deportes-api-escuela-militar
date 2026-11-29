package com.escuelamilitar.deportes_api.dto

import com.escuelamilitar.deportes_api.entity.EstadoReserva
import com.escuelamilitar.deportes_api.entity.RolUsuario
import java.time.Instant
import java.time.LocalDate

// --- AUTH ---
data class RegisterRequest(
    val nombre: String,
    val correo: String,
    val password: String,
    val rol: RolUsuario = RolUsuario.CADETE
)

data class LoginRequest(
    val correo: String,
    val password: String
)

data class UsuarioResponse(
    val id: Long,
    val nombre: String,
    val correo: String,
    val rol: RolUsuario,
    val activo: Boolean,
    val grado: com.escuelamilitar.deportes_api.entity.Grado,
    val compania: String
)

// --- CANCHAS ---
data class CanchaRequest(
    val nombre: String,
    val tipo: String,
    val ubicacion: String? = null,
    val activa: Boolean? = null,
    val capacidad: Int = 30,
    val estado: String = "HABILITADA",
    val horaApertura: Int = 8,
    val horaCierre: Int = 18,
    val diasActivos: Int = 127,
    val bloquesDisponibles: Int = 261888,
    val observaciones: String = ""
)

data class ArchivarCanchaRequest(val archivar: Boolean)

data class CanchaResponse(
    val id: Long,
    val nombre: String,
    val tipo: String,
    val ubicacion: String,
    val activa: Boolean,
    val capacidad: Int, val estado: String, val horaApertura: Int, val horaCierre: Int,
    val diasActivos: Int, val bloquesDisponibles: Int, val observaciones: String
)

// --- SINCRONIZACIÓN ---
data class ReservaSyncDto(
    val id: Long,
    val canchaId: Long,
    val usuarioId: Long,
    val fecha: LocalDate,
    val bloqueHorario: String,
    val estado: EstadoReserva
)

data class EventoSyncDto(
    val id: Long,
    val titulo: String,
    val descripcion: String?,
    val fecha: LocalDate,
    val canchaId: Long?
)

data class PoliticaSyncDto(
    val id: Long,
    val clave: String,
    val valor: String,
    val descripcion: String?
)

data class NotificacionSyncDto(
    val id: Long,
    val usuarioId: Long,
    val mensaje: String,
    val leida: Boolean,
    val creadoEn: Instant
)

data class SyncResponse(
    val sincronizadoEn: Instant,
    val canchas: List<CanchaResponse>,
    val reservas: List<ReservaSyncDto>,
    val eventos: List<EventoSyncDto>,
    val politicas: List<PoliticaSyncDto>,
    val notificaciones: List<NotificacionSyncDto>
)
fun com.escuelamilitar.deportes_api.entity.Usuario.usuarioDto() =
    UsuarioResponse(id, nombre, correo, rol, activo, grado, compania)
