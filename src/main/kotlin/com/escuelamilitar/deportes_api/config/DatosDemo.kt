package com.escuelamilitar.deportes_api.config

import com.escuelamilitar.deportes_api.entity.*
import com.escuelamilitar.deportes_api.repository.*
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/** Datos ficticios, únicamente con DEMO_DATA=true y tablas vacías. Nunca crea reservas. */
@Component
@ConditionalOnProperty(name = ["app.demo-data"], havingValue = "true")
class DatosDemo(private val usuarios: UsuarioRepository, private val canchas: CanchaRepository, private val encoder: PasswordEncoder) : ApplicationRunner {
    @Transactional
    override fun run(args: ApplicationArguments) {
        if (usuarios.count() == 0L) {
            val cuentas = listOf(
                Usuario(nombre="Administración", correo="admin@escuelamilitar.cl", rol=RolUsuario.ADMIN, compania="Administración"),
                Usuario(nombre="Martín Leiva", correo="m.leiva@escuelamilitar.cl"),
                Usuario(nombre="Tomás Riquelme", correo="t.riquelme@escuelamilitar.cl", compania="Charlie"),
                Usuario(nombre="Valentina Soto", correo="v.soto@escuelamilitar.cl", grado=Grado.TENIENTE, compania="Alfa"),
                Usuario(nombre="Camila Pérez", correo="c.perez@escuelamilitar.cl", grado=Grado.TENIENTE, compania="Alfa"),
                Usuario(nombre="Diego Morales", correo="d.morales@escuelamilitar.cl", grado=Grado.CABO),
                Usuario(nombre="Nicolás Vidal", correo="n.vidal@escuelamilitar.cl", grado=Grado.CABO, compania="Charlie"),
                Usuario(nombre="Andrés Rojas", correo="a.rojas@escuelamilitar.cl", grado=Grado.CABO, compania="Delta"),
                Usuario(nombre="Ignacio Fuentes", correo="i.fuentes@escuelamilitar.cl", activo=false)
            )
            cuentas.forEach { it.passwordHash = encoder.encode("Clave123")!! }
            usuarios.saveAll(cuentas)
        }
        if (canchas.count() == 0L) {
            val espacios = listOf(
            Triple("Pista Atlética", "Pista de atletismo", 60),
            Triple("Sala de Musculación", "Sala de musculación", 25),
            Triple("Gimnasio de Básquetbol", "Gimnasio de básquetbol", 40),
            Triple("Gimnasio de Vóleibol", "Gimnasio de vóleibol", 24),
            Triple("Estadio", "Estadio multiuso", 300),
            Triple("Cancha de Rugby N.° 2", "Cancha de rugby", 45),
            Triple("Cancha de Fútbol N.° 2", "Cancha de fútbol", 50),
            Triple("Cancha de Tenis N.° 1", "Cancha de tenis", 8),
            Triple("Cancha de Tenis N.° 2", "Cancha de tenis", 8),
            Triple("Cancha de Tenis N.° 3", "Cancha de tenis", 8),
            Triple("Cancha de Tenis N.° 4", "Cancha de tenis", 8),
            Triple("Cancha de Tenis N.° 5", "Cancha de tenis", 8),
            Triple("Cancha de Tenis N.° 6", "Cancha de tenis", 8),
            Triple("Cancha de Baby Fútbol", "Cancha de baby fútbol", 14),
            Triple("Cancha de Futbolito", "Cancha de futbolito", 14),
            Triple("Multicancha N.° 1", "Multicancha techada", 30),
            Triple("Multicancha N.° 2", "Multicancha techada", 30),
            Triple("Tatami para disciplinas de combate", "Tatami", 20),
            Triple("Aula Magna", "Auditorio institucional", 300),
            Triple("Cancha de Obstáculos de Pentatlón Militar", "Pentatlón militar", 30)
            )
            canchas.saveAll(espacios.map { (nombre, tipo, capacidad) ->
                Cancha(nombre=nombre, tipo=tipo, ubicacion="Escuela Militar (demostración)", capacidad=capacidad)
            })
        }
    }
}
