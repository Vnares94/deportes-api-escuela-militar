package com.escuelamilitar.deportes_api.repository

import com.escuelamilitar.deportes_api.entity.*
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDate
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface UsuarioRepository : JpaRepository<Usuario, Long> {
    fun findByCorreo(correo: String): Usuario?
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    fun bloquear(@Param("id") id: Long): Usuario?
    fun existsByCorreo(correo: String): Boolean
}

interface CanchaRepository : JpaRepository<Cancha, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cancha c where c.id = :id")
    fun bloquear(@Param("id") id: Long): Cancha?
    fun findAllByActivaTrue(): List<Cancha>
}

interface ReservaRepository : JpaRepository<Reserva, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reserva r where r.id = :id")
    fun bloquear(@Param("id") id: Long): Reserva?
    fun countByUsuarioIdAndSemanaSolicitudAndEstadoIn(usuarioId: Long, semanaSolicitud: LocalDate, estados: Collection<EstadoReserva>): Long
    fun existsByUsuarioIdAndFechaAndBloqueHorarioAndEstadoInAndIdNot(usuarioId: Long, fecha: LocalDate, bloqueHorario: String, estados: Collection<EstadoReserva>, id: Long): Boolean
    fun existsByCanchaIdAndFechaAndBloqueHorarioAndEstadoInAndIdNot(canchaId: Long, fecha: LocalDate, bloqueHorario: String, estados: Collection<EstadoReserva>, id: Long): Boolean
    fun findAllByCanchaId(canchaId: Long): List<Reserva>
    fun findAllByFecha(fecha: LocalDate): List<Reserva>
    fun findAllByUsuarioId(usuarioId: Long): List<Reserva>
    fun findAllByEstadoAndFechaLessThanEqual(estado: EstadoReserva, fecha: LocalDate): List<Reserva>
    fun findAllByEstadoAndArchivadaFalse(estado: EstadoReserva): List<Reserva>
    fun findAllByCanchaIdAndFechaAndBloqueHorarioAndEstado(canchaId: Long, fecha: LocalDate, bloqueHorario: String, estado: EstadoReserva): List<Reserva>
    fun existsByCanchaIdAndFechaAndBloqueHorarioAndEstado(
        canchaId: Long,
        fecha: LocalDate,
        bloqueHorario: String,
        estado: EstadoReserva
    ): Boolean
}

interface EsperaRepository : JpaRepository<Espera, Long> {
    fun findByCanchaIdAndUsuarioIdAndFechaAndBloqueHorario(
        canchaId: Long,
        usuarioId: Long,
        fecha: LocalDate,
        bloqueHorario: String
    ): Espera?

    fun findAllByCanchaIdAndFechaAndBloqueHorarioOrderByCreadoEnAscIdAsc(
        canchaId: Long,
        fecha: LocalDate,
        bloqueHorario: String
    ): List<Espera>

    fun findAllByUsuarioIdOrderByCreadoEnDesc(usuarioId: Long): List<Espera>
}

interface PoliticaRepository : JpaRepository<Politica, Long> {
    fun findByClave(clave: String): Politica?
}

interface EventoRepository : JpaRepository<Evento, Long> {
    @Query("select distinct e from Evento e join e.canchas c where c.id = :canchaId and e.activo = true")
    fun findAllByCanchaId(@Param("canchaId") canchaId: Long): List<Evento>
    fun findAllByFechaGreaterThanEqual(fecha: LocalDate): List<Evento>
}

interface NotificacionRepository : JpaRepository<Notificacion, Long> {
    fun findAllByUsuarioIdOrderByCreadoEnDesc(usuarioId: Long): List<Notificacion>
}

interface EquipoRepository : JpaRepository<Equipo, Long> {
    fun findAllByEventoId(eventoId: Long): List<Equipo>
}
