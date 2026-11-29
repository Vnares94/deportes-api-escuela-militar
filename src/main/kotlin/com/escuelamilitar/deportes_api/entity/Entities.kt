package com.escuelamilitar.deportes_api.entity

import jakarta.persistence.*
import java.time.Instant
import java.time.LocalDate

enum class RolUsuario {
    CADETE, ADMIN
}

enum class Grado { CADETE, CABO, TENIENTE }

enum class EstadoReserva {
    PENDIENTE, CONFIRMADA, RECHAZADA, CANCELADA, EXPIRADA
}

@Entity
@Table(name = "usuarios")
class Usuario(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false)
    var nombre: String = "",

    @Column(nullable = false, unique = true)
    var correo: String = "",

    @Column(nullable = false)
    var passwordHash: String = "",

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var rol: RolUsuario = RolUsuario.CADETE,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var grado: Grado = Grado.CADETE,

    @Column(nullable = false)
    var compania: String = "Bravo",

    @Column(nullable = false)
    var activo: Boolean = true,

    @Column(nullable = false, updatable = false)
    val creadoEn: Instant = Instant.now()
)

@Entity
@Table(name = "canchas")
class Cancha(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false)
    var nombre: String = "",

    @Column(nullable = false)
    var tipo: String = "", // Ej: Futbolito, Basquetbol, Tenis, Multicancha

    @Column(nullable = false)
    var ubicacion: String = "",

    @Column(nullable = false)
    var activa: Boolean = true,
    @Column(nullable = false) var capacidad: Int = 30,
    @Column(nullable = false) var estado: String = "HABILITADA",
    @Column(nullable = false) var horaApertura: Int = 8,
    @Column(nullable = false) var horaCierre: Int = 18,
    @Column(nullable = false) var diasActivos: Int = 127,
    @Column(nullable = false) var bloquesDisponibles: Int = 261888,
    @Column(nullable = false, length = 1000) var observaciones: String = ""
) {
    fun permite(fecha: LocalDate, hora: Int): Boolean =
        hora in horaApertura until horaCierre &&
            (diasActivos and (1 shl (fecha.dayOfWeek.value - 1))) != 0 &&
            (bloquesDisponibles and (1 shl hora)) != 0
}

@Entity
@Table(
    name = "reservas",
    indexes = [
        Index(name = "idx_reserva_cancha_fecha_bloque", columnList = "cancha_id,fecha,bloque_horario")
    ]
)
class Reserva(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cancha_id", nullable = false)
    var cancha: Cancha,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    var usuario: Usuario,

    @Column(nullable = false)
    var fecha: LocalDate,

    @Column(name = "bloque_horario", nullable = false)
    var bloqueHorario: String = "", // Ej: "08:00-09:00"

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var estado: EstadoReserva = EstadoReserva.PENDIENTE,

    @Column(nullable = false, updatable = false)
    val creadoEn: Instant = Instant.now(),
    @Column(nullable = false) var semanaSolicitud: LocalDate,
    @Column(length = 200) var motivoRechazo: String? = null,
    @Column(nullable = false) var archivada: Boolean = false
)

@Entity
@Table(
    name = "esperas",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_espera_unica",
            columnNames = ["cancha_id", "usuario_id", "fecha", "bloque_horario"]
        )
    ]
)
class Espera(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cancha_id", nullable = false)
    var cancha: Cancha,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    var usuario: Usuario,

    @Column(nullable = false)
    var fecha: LocalDate,

    @Column(name = "bloque_horario", nullable = false)
    var bloqueHorario: String = "",

    @Column(nullable = false, updatable = false)
    val creadoEn: Instant = Instant.now()
)

@Entity
@Table(name = "politicas")
class Politica(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false, unique = true)
    var clave: String = "",

    @Column(nullable = false)
    var valor: String = "",

    var descripcion: String? = null
)

@Entity
@Table(name = "eventos")
class Evento(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false)
    var titulo: String = "",

    @Column(length = 1000)
    var descripcion: String? = null,

    @Column(nullable = false)
    var fecha: LocalDate,

    @ManyToMany
    @JoinTable(name = "evento_canchas", joinColumns = [JoinColumn(name = "evento_id")],
        inverseJoinColumns = [JoinColumn(name = "cancha_id")])
    var canchas: MutableList<Cancha> = mutableListOf(),
    @Column(nullable = false) var horaInicio: Int = 9,
    @Column(nullable = false) var horaFin: Int = 18,
    @Column(nullable = false) var disciplina: String = "Institucional",
    @Column(nullable = false) var cupoEquipos: Int = 8,
    @Column(nullable = false) var minimoIntegrantes: Int = 1,
    @Column(nullable = false) var activo: Boolean = true
)

@Entity
@Table(name = "equipos", uniqueConstraints = [UniqueConstraint(name = "uk_equipo_capitan", columnNames = ["evento_id", "capitan_id"])])
class Equipo(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Long = 0,
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "evento_id") var evento: Evento,
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "capitan_id") var capitan: Usuario,
    @Column(nullable = false) var nombre: String,
    @Column(nullable = false) var compania: String,
    @ManyToMany
    @JoinTable(name = "equipo_integrantes", joinColumns = [JoinColumn(name = "equipo_id")],
        inverseJoinColumns = [JoinColumn(name = "usuario_id")])
    var integrantes: MutableList<Usuario> = mutableListOf()
)

@Entity
@Table(name = "notificaciones")
class Notificacion(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    var usuario: Usuario,

    @Column(nullable = false, length = 1000)
    var mensaje: String = "",
    @Column(nullable = false) var titulo: String = "Aviso",
    @Column(nullable = false) var tipo: String = "CUENTA",

    @Column(nullable = false)
    var leida: Boolean = false,

    @Column(nullable = false, updatable = false)
    val creadoEn: Instant = Instant.now()
)
