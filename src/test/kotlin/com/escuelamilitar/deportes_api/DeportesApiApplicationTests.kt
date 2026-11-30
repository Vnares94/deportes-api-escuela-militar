package com.escuelamilitar.deportes_api

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.dao.DataIntegrityViolationException
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.sql.SQLException
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class DeportesApiApplicationTests {
    @LocalServerPort private var port: Int = 0
    @Autowired private lateinit var jdbc: JdbcTemplate
    @Autowired private lateinit var datasource: DataSource
    @Autowired private lateinit var json: ObjectMapper
    private val http = HttpClient.newHttpClient()
    private val schema = "escuela_reservas_test"
    private val cadete = "m.leiva@escuelamilitar.cl"
    private val otro = "t.riquelme@escuelamilitar.cl"
    private val admin = "admin@escuelamilitar.cl"
    private val fecha get() = LocalDate.now(ZoneId.of("America/Santiago")).plusDays(1).toString()
    private fun usuario(correo: String) = jdbc.queryForObject("select id from $schema.usuarios where correo = ?", Long::class.java, correo)!!
    private fun cancha(numero: Int = 0) = jdbc.queryForList("select id from $schema.canchas order by id", Long::class.java).filterNotNull()[numero]
    private fun solicitud(cancha: Long = cancha(), hora: Int = 11, fecha: String = this.fecha, acepta: Boolean = true) =
        """{"canchaId":$cancha,"fecha":"$fecha","horaInicio":$hora,"aceptaNormas":$acepta}"""
    private fun call(metodo: String, ruta: String, correo: String? = cadete, body: String? = null, clave: String = "Clave123"): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/v1$ruta"))
        if (correo != null) builder.header("Authorization", "Basic " + Base64.getEncoder().encodeToString("$correo:$clave".toByteArray()))
        builder.header("Content-Type", "application/json")
        return http.send(builder.method(metodo, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString())
    }
    private fun id(response: HttpResponse<String>): Long {
        assertEquals(201, response.statusCode(), response.body())
        return json.readTree(response.body())["id"].asLong()
    }
    private fun estado(id: Long, correo: String = cadete): String {
        val response = call("GET", "/estado", correo)
        assertEquals(200, response.statusCode(), response.body())
        return json.readTree(response.body())["reservas"].first { it["id"].asLong() == id }["estado"].asText()
    }
    @BeforeEach fun limpiarSoloBaseDePruebas() {
        jdbc.update("delete from $schema.reservas")
        jdbc.update("delete from $schema.esperas")
        jdbc.update("delete from $schema.notificaciones")
        jdbc.update("update $schema.usuarios set activo = (correo <> 'i.fuentes@escuelamilitar.cl')")
        jdbc.update("update $schema.politicas set valor = case clave when 'CADETE_TOKENS' then '1' when 'CADETE_ANTICIPACION' then '3' when 'CADETE_APROBACION' then 'true' when 'CABO_TOKENS' then '2' when 'CABO_ANTICIPACION' then '7' when 'CABO_APROBACION' then 'true' when 'TENIENTE_TOKENS' then '3' when 'TENIENTE_ANTICIPACION' then '14' when 'TENIENTE_APROBACION' then 'true' else valor end")
        jdbc.update("delete from $schema.eventos")
        jdbc.update("delete from $schema.canchas where ubicacion = 'TEST_INSTALACIONES'")
    }

    @Test fun `dos clientes ven pendiente y confirmada en la misma fila`() {
        val login = call("POST", "/auth/login", null, """{"correo":"$cadete","password":"Clave123"}""")
        assertEquals(200, login.statusCode())
        val response = call("POST", "/reservas", cadete, solicitud())
        val id = id(response)
        assertEquals("PENDIENTE", json.readTree(response.body())["estado"].asText())
        assertEquals(usuario(cadete), json.readTree(response.body())["usuarioId"].asLong())
        assertEquals("PENDIENTE", estado(id, admin))
        assertEquals(200, call("PATCH", "/reservas/$id/aprobar", admin).statusCode())
        assertEquals("CONFIRMADA", estado(id))
        assertEquals(1, jdbc.queryForObject("select count(*) from $schema.reservas", Int::class.java))
    }

    @Test fun `Render consulta salud sin credenciales y las reservas siguen protegidas`() {
        val salud = call("GET", "/salud", null)
        assertEquals(200, salud.statusCode(), salud.body())
        assertEquals("OK", json.readTree(salud.body())["estado"].asText())
        assertEquals(1, json.readTree(salud.body()).size())
        assertEquals(401, call("GET", "/estado", null).statusCode())
        assertEquals(401, call("GET", "/reservas", null).statusCode())
    }

    @Test fun `servidor protege cuenta rol titular y rutas de configuracion`() {
        assertEquals(401, call("GET", "/estado", null).statusCode())
        assertEquals(401, call("GET", "/estado", cadete, clave = "Incorrecta").statusCode())
        assertEquals(401, call("GET", "/estado", "i.fuentes@escuelamilitar.cl").statusCode())
        val id = id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(403, call("PATCH", "/reservas/$id/aprobar", cadete).statusCode())
        assertEquals(403, call("PATCH", "/reservas/$id/rechazar", cadete, "{}").statusCode())
        assertEquals(403, call("POST", "/reservas", admin, solicitud(cancha(1))).statusCode())
        assertEquals(403, call("POST", "/auth/register", cadete, """{"nombre":"Falso","correo":"falso@escuelamilitar.cl","password":"Clave123","rol":"ADMIN"}""").statusCode())
        assertEquals(403, call("POST", "/canchas", cadete, "{}").statusCode())
        assertEquals(200, call("PATCH", "/reservas/$id/aprobar", admin).statusCode())
        assertEquals(403, call("PATCH", "/reservas/$id/cancelar", otro).statusCode())
        assertEquals("CONFIRMADA", estado(id))
        val ajeno = json.readTree(call("GET", "/estado", otro).body())
        assertTrue(ajeno["usuarios"].any { it["id"].asLong() == usuario(otro) })
        assertTrue(ajeno["usuarios"].filter { it["id"].asLong() != usuario(otro) }.all { it["correo"].asText().isEmpty() })
        assertEquals(0, ajeno["reservas"][0]["usuarioId"].asLong())
    }

    @Test fun `no permite falsificar titular estado ni hora decimal`() {
        val falso = solicitud().dropLast(1) + ",\"usuarioId\":${usuario(admin)},\"estado\":\"CONFIRMADA\"}"
        assertEquals(400, call("POST", "/reservas", cadete, falso).statusCode())
        val decimal = solicitud().replace("\"horaInicio\":11", "\"horaInicio\":11.5")
        assertEquals(400, call("POST", "/reservas", cadete, decimal).statusCode())
        assertEquals(0, jdbc.queryForObject("select count(*) from $schema.reservas", Int::class.java))
    }

    @Test fun `valida normas anticipacion jornada y tokens en Spring`() {
        assertEquals(400, call("POST", "/reservas", cadete, solicitud(acepta = false)).statusCode())
        assertEquals(400, call("POST", "/reservas", cadete, solicitud(hora = 24)).statusCode())
        assertEquals(400, call("POST", "/reservas", cadete, solicitud(hora = 7)).statusCode())
        assertEquals(400, call("POST", "/reservas", cadete, solicitud(fecha = LocalDate.parse(fecha).plusDays(10).toString())).statusCode())
        id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(409, call("POST", "/reservas", cadete, solicitud(cancha(1), 12)).statusCode())
    }

    @Test fun `rechazar y cancelar liberan bloque sin perder historial`() {
        val primera = id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(403, call("PATCH", "/reservas/$primera/cancelar", otro).statusCode())
        assertEquals(200, call("PATCH", "/reservas/$primera/rechazar", admin, """{"motivo":"Mantenimiento"}""").statusCode())
        assertEquals("RECHAZADA", estado(primera))
        val segunda = id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(200, call("PATCH", "/reservas/$segunda/aprobar", admin).statusCode())
        assertEquals(200, call("PATCH", "/reservas/$segunda/cancelar", cadete).statusCode())
        val tercera = id(call("POST", "/reservas", otro, solicitud()))
        assertEquals("PENDIENTE", estado(tercera, otro))
        assertEquals("CANCELADA", estado(segunda))
        assertEquals(3, jdbc.queryForObject("select count(*) from $schema.reservas", Int::class.java))
    }

    private fun <T> simultaneas(a: Callable<T>, b: Callable<T>): List<T> {
        val pool = Executors.newFixedThreadPool(2)
        val inicio = CountDownLatch(1)
        try {
            val futures = listOf(a, b).map { tarea -> pool.submit(Callable { inicio.await(); tarea.call() }) }
            inicio.countDown()
            return futures.map { it.get(30, TimeUnit.SECONDS) }
        } finally { pool.shutdownNow() }
    }
    @Test fun `titular cancela su pendiente libera token y conserva la otra solicitud del bloque`() {
        val primera = id(call("POST", "/reservas", cadete, solicitud()))
        val segunda = id(call("POST", "/reservas", otro, solicitud()))
        assertEquals(403, call("PATCH", "/reservas/$primera/cancelar", otro).statusCode())
        assertEquals(200, call("PATCH", "/reservas/$primera/cancelar", cadete).statusCode())
        assertEquals("CANCELADA", estado(primera))
        assertEquals("PENDIENTE", estado(segunda, otro))
        assertEquals(409, call("PATCH", "/reservas/$primera/aprobar", admin).statusCode())
        assertEquals(409, call("PATCH", "/reservas/$primera/cancelar", cadete).statusCode())
        assertTrue(snapshot()["notificaciones"].any { it["titulo"].asText() == "Solicitud cancelada" })
        id(call("POST", "/reservas", cadete, solicitud(hora = 12)))
    }
    @Test fun `cancelar pendiente al mismo tiempo que aprobar siempre termina cancelada sin duplicados`() {
        val rid = id(call("POST", "/reservas", cadete, solicitud()))
        val codigos = simultaneas(Callable { call("PATCH", "/reservas/$rid/cancelar", cadete).statusCode() },
            Callable { call("PATCH", "/reservas/$rid/aprobar", admin).statusCode() })
        assertEquals(200, codigos[0])
        assertTrue(codigos[1] in listOf(200, 409), codigos.toString())
        assertEquals("CANCELADA", estado(rid))
        assertEquals(1, snapshot()["reservas"].size())
        id(call("POST", "/reservas", cadete, solicitud(hora = 12)))
    }
    @Test fun `dos solicitudes comparten bloque y dos aprobaciones simultaneas dejan una confirmada`() {
        val statuses = simultaneas(Callable { call("POST", "/reservas", cadete, solicitud()).statusCode() },
            Callable { call("POST", "/reservas", otro, solicitud()).statusCode() })
        assertEquals(listOf(201, 201), statuses.sorted())
        val ids = jdbc.queryForList("select id from $schema.reservas order by id", Long::class.java)
        val aprobaciones = simultaneas(Callable { call("PATCH", "/reservas/${ids[0]}/aprobar", admin).statusCode() },
            Callable { call("PATCH", "/reservas/${ids[1]}/aprobar", admin).statusCode() })
        assertEquals(listOf(200, 409), aprobaciones.sorted())
        assertEquals(1, jdbc.queryForObject("select count(*) from $schema.reservas where estado = 'CONFIRMADA'", Int::class.java))
        assertEquals(1, jdbc.queryForObject("select count(*) from $schema.reservas where estado = 'RECHAZADA'", Int::class.java))
    }
    @Test fun `dos solicitudes del mismo titular no sobrepasan su token`() {
        val statuses = simultaneas(Callable { call("POST", "/reservas", cadete, solicitud()).statusCode() },
            Callable { call("POST", "/reservas", cadete, solicitud(cancha(1), 12)).statusCode() })
        assertEquals(listOf(201, 409), statuses.sorted())
    }
    @Test fun `aprobar y rechazar simultaneamente solo procesan una vez`() {
        val id = id(call("POST", "/reservas", cadete, solicitud()))
        val statuses = simultaneas(Callable { call("PATCH", "/reservas/$id/aprobar", admin).statusCode() },
            Callable { call("PATCH", "/reservas/$id/rechazar", admin, "{}").statusCode() })
        assertEquals(listOf(200, 409), statuses.sorted())
    }
    @Test fun `reprogramar exige admin y mantiene estado y semana de solicitud`() {
        val id = id(call("POST", "/reservas", cadete, solicitud()))
        val body = """{"fecha":"$fecha","horaInicio":12}"""
        assertEquals(403, call("PATCH", "/reservas/$id/reprogramar", cadete, body).statusCode())
        assertEquals(200, call("PATCH", "/reservas/$id/reprogramar", admin, body).statusCode())
        assertEquals("PENDIENTE", estado(id))
        id(call("POST", "/reservas", otro, solicitud()))
    }
    @Test fun `PostgreSQL resuelve la carrera aunque ambas transacciones lean libre`() {
        val leidas = CountDownLatch(2)
        val court = cancha()
        fun insertar(titular: Long) = Callable {
            datasource.connection.use { connection ->
                connection.autoCommit = false
                try {
                    connection.createStatement().use { stmt ->
                        stmt.executeQuery("select count(*) from $schema.reservas").use { rs -> rs.next(); assertEquals(0, rs.getInt(1)) }
                    }
                    leidas.countDown()
                    assertTrue(leidas.await(10, TimeUnit.SECONDS))
                    connection.prepareStatement("insert into $schema.reservas(cancha_id,usuario_id,fecha,bloque_horario,estado,creado_en,semana_solicitud) values(?,?,?,'11:00-12:00','CONFIRMADA',now(),?)").use { stmt ->
                        stmt.setLong(1, court); stmt.setLong(2, titular); stmt.setObject(3, LocalDate.parse(fecha)); stmt.setObject(4, LocalDate.parse(fecha))
                        stmt.executeUpdate()
                    }
                    connection.commit(); true
                } catch (e: SQLException) {
                    connection.rollback()
                    if (e.sqlState != "23505") throw e
                    false
                }
            }
        }
        val resultados = simultaneas(insertar(usuario(cadete)), insertar(usuario(otro)))
        assertEquals(1, resultados.count { it })
        assertEquals(1, jdbc.queryForObject("select count(*) from $schema.reservas", Int::class.java))
    }
    @Test fun `base rechaza representaciones alternativas del mismo horario`() {
        assertThrows(DataIntegrityViolationException::class.java) {
            jdbc.update("insert into $schema.reservas(cancha_id,usuario_id,fecha,bloque_horario,estado,creado_en,semana_solicitud) values(?,?,?,'8:00-9:00','PENDIENTE',now(),?)",
                cancha(), usuario(cadete), LocalDate.parse(fecha), LocalDate.parse(fecha))
        }
    }
    private fun datosCancha(cambios: Map<String, Any?> = emptyMap()): String = json.writeValueAsString(mapOf(
        "nombre" to "Multicancha de prueba", "tipo" to "Multicancha techada", "ubicacion" to "TEST_INSTALACIONES",
        "capacidad" to 30, "estado" to "HABILITADA", "horaApertura" to 8, "horaCierre" to 18,
        "diasActivos" to 127, "bloquesDisponibles" to 261888, "observaciones" to " Respetar los horarios. "
    ) + cambios)
    private fun crearCancha() = id(call("POST", "/canchas", admin, datosCancha()))

    @Test fun `instalaciones permiten crear consultar editar archivar y restaurar con sus horarios`() {
        val id = crearCancha()
        val datos = json.readTree(call("GET", "/canchas/$id", cadete).body())
        assertEquals("Multicancha de prueba", datos["nombre"].asText())
        assertEquals("Respetar los horarios.", datos["observaciones"].asText())
        val bloques = (1 shl 10) or (1 shl 12)
        val editada = call("PUT", "/canchas/$id", admin, datosCancha(mapOf(
            "nombre" to "Multicancha renovada", "capacidad" to 45, "horaApertura" to 10,
            "horaCierre" to 13, "diasActivos" to 31, "bloquesDisponibles" to bloques, "observaciones" to "Normas nuevas."
        )))
        assertEquals(200, editada.statusCode(), editada.body())
        val nueva = json.readTree(editada.body())
        assertEquals(id, nueva["id"].asLong())
        assertEquals(45, nueva["capacidad"].asInt())
        assertEquals(31, nueva["diasActivos"].asInt())
        assertEquals(bloques, nueva["bloquesDisponibles"].asInt())
        assertEquals("Normas nuevas.", nueva["observaciones"].asText())
        assertEquals(200, call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":true}""").statusCode())
        assertFalse(json.readTree(call("GET", "/canchas/$id").body())["activa"].asBoolean())
        assertTrue(json.readTree(call("GET", "/canchas?soloActivas=true").body()).none { it["id"].asLong() == id })
        assertEquals(200, call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":false}""").statusCode())
        assertTrue(json.readTree(call("GET", "/canchas?soloActivas=true").body()).any { it["id"].asLong() == id })
    }

    @Test fun `solo administracion modifica instalaciones y un id inexistente devuelve 404`() {
        assertEquals(401, call("POST", "/canchas", null, datosCancha()).statusCode())
        assertEquals(403, call("POST", "/canchas", cadete, datosCancha()).statusCode())
        val id = crearCancha()
        assertEquals(403, call("PUT", "/canchas/$id", cadete, datosCancha()).statusCode())
        assertEquals(403, call("PATCH", "/canchas/$id/archivo", cadete, """{"archivar":true}""").statusCode())
        assertEquals(404, call("GET", "/canchas/999999").statusCode())
        assertEquals(404, call("PUT", "/canchas/999999", admin, datosCancha()).statusCode())
        assertEquals(404, call("PATCH", "/canchas/999999/archivo", admin, """{"archivar":true}""").statusCode())
    }

    @Test fun `Spring valida capacidad dias jornada bloques y textos de las instalaciones`() {
        val casos = listOf(
            mapOf("nombre" to "ab"), mapOf("tipo" to ""), mapOf("capacidad" to 0), mapOf("capacidad" to 10001),
            mapOf("estado" to "INEXISTENTE"), mapOf("horaApertura" to 24), mapOf("horaCierre" to 8),
            mapOf("diasActivos" to 0), mapOf("diasActivos" to 128), mapOf("bloquesDisponibles" to 0),
            mapOf("bloquesDisponibles" to (1 shl 7)), mapOf("observaciones" to "x".repeat(1001))
        )
        casos.forEach { cambios ->
            val response = call("POST", "/canchas", admin, datosCancha(cambios))
            assertEquals(400, response.statusCode(), response.body())
            assertTrue(json.readTree(response.body())["mensaje"].asText().isNotBlank())
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from $schema.canchas where ubicacion = 'TEST_INSTALACIONES'", Int::class.java))
    }

    @Test fun `editar o archivar conserva los compromisos futuros y el historial de reservas`() {
        val id = crearCancha()
        val reserva = id(call("POST", "/reservas", cadete, solicitud(id)))
        assertEquals(409, call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":true}""").statusCode())
        assertEquals(409, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("estado" to "MANTENIMIENTO"))).statusCode())
        assertEquals(409, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("activa" to false))).statusCode())
        assertEquals(409, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("bloquesDisponibles" to (1 shl 12)))).statusCode())
        val dia = LocalDate.parse(fecha).dayOfWeek.value - 1
        assertEquals(409, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("diasActivos" to (127 xor (1 shl dia))))).statusCode())
        assertEquals(200, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("capacidad" to 40))).statusCode())
        assertEquals(200, call("PATCH", "/reservas/$reserva/aprobar", admin).statusCode())
        assertEquals(409, call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":true}""").statusCode())
        assertEquals(200, call("PATCH", "/reservas/$reserva/cancelar", cadete).statusCode())
        assertEquals(200, call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":true}""").statusCode())
        assertEquals("CANCELADA", estado(reserva))
        assertEquals(1, jdbc.queryForObject("select count(*) from $schema.reservas where id = ?", Int::class.java, reserva))
    }

    @Test fun `un evento futuro impide archivar o recortar sus bloques`() {
        val id = crearCancha()
        id(call("POST", "/eventos", admin, evento(setOf(id), inicio = 10, fin = 13)))
        assertEquals(409, call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":true}""").statusCode())
        assertEquals(409, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("estado" to "NO_DISPONIBLE"))).statusCode())
        assertEquals(409, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("bloquesDisponibles" to (1 shl 10)))).statusCode())
        assertEquals(200, call("PUT", "/canchas/$id", admin, datosCancha(mapOf("capacidad" to 40))).statusCode())
    }

    @Test fun `restaurar una instalacion mantiene sus datos y su estado de mantenimiento`() {
        val response = call("POST", "/canchas", admin, datosCancha(mapOf("estado" to "MANTENIMIENTO")))
        val id = id(response)
        assertEquals(200, call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":true}""").statusCode())
        val restored = call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":false}""")
        assertEquals(200, restored.statusCode())
        assertEquals("MANTENIMIENTO", json.readTree(restored.body())["estado"].asText())
        assertEquals("Respetar los horarios.", json.readTree(restored.body())["observaciones"].asText())
        assertEquals(400, call("POST", "/reservas", cadete, solicitud(id)).statusCode())
    }

    @Test fun `archivar y reservar simultaneamente dejan una instalacion coherente`() {
        val id = crearCancha()
        val statuses = simultaneas(Callable { call("POST", "/reservas", cadete, solicitud(id)).statusCode() },
            Callable { call("PATCH", "/canchas/$id/archivo", admin, """{"archivar":true}""").statusCode() })
        assertTrue(statuses == listOf(201, 409) || statuses == listOf(400, 200), statuses.toString())
        val activa = json.readTree(call("GET", "/canchas/$id").body())["activa"].asBoolean()
        val n = jdbc.queryForObject("select count(*) from $schema.reservas where cancha_id = ? and estado in ('PENDIENTE','CONFIRMADA')", Int::class.java, id)
        assertEquals(if (activa) 1 else 0, n)
    }

    private fun politicas(tokens: Int = 1, dias: Int = 3, aprobacion: Boolean = true): String = json.writeValueAsString(mapOf("politicas" to listOf(
        mapOf("grado" to "CADETE", "tokensSemana" to tokens, "anticipacionDias" to dias, "requiereAprobacion" to aprobacion),
        mapOf("grado" to "CABO", "tokensSemana" to 2, "anticipacionDias" to 7, "requiereAprobacion" to true),
        mapOf("grado" to "TENIENTE", "tokensSemana" to 3, "anticipacionDias" to 14, "requiereAprobacion" to true)
    )))

    @Test fun `cupos iniciales permiten tres cuatro y cinco solicitudes segun grado y cancelar libera un token`() {
        // Fuerza los valores de respaldo; el resto de las pruebas configura sus propios cupos.
        jdbc.update("update $schema.politicas set valor = 'sin_configurar' where clave like '%_TOKENS'")
        listOf(Triple(cadete, "CADETE", 3), Triple("d.morales@escuelamilitar.cl", "CABO", 4),
            Triple("v.soto@escuelamilitar.cl", "TENIENTE", 5)).forEach { (correo, grado, cupo) ->
            val politica = json.readTree(call("GET", "/estado", correo).body())["politicas"].first { it["grado"].asText() == grado }
            assertEquals(cupo, politica["tokensSemana"].asInt())
            val creadas = (0 until cupo).map { id(call("POST", "/reservas", correo, solicitud(hora = 8 + it))) }
            assertEquals(409, call("POST", "/reservas", correo, solicitud(hora = 8 + cupo)).statusCode())
            assertEquals(200, call("PATCH", "/reservas/${creadas.first()}/cancelar", correo).statusCode())
            id(call("POST", "/reservas", correo, solicitud(hora = 8 + cupo)))
        }
    }

    @Test fun `administracion guarda politicas y Spring las aplica a nuevas reservas`() {
        assertEquals(3, json.readTree(call("GET", "/politicas/grados", admin).body()).size())
        val respuesta = call("PUT", "/politicas/grados", admin, politicas(2, 7, false))
        assertEquals(200, respuesta.statusCode(), respuesta.body())
        val politica = json.readTree(call("GET", "/estado", cadete).body())["politicas"].first { it["grado"].asText() == "CADETE" }
        assertEquals(2, politica["tokensSemana"].asInt())
        assertEquals(7, politica["anticipacionDias"].asInt())
        assertFalse(politica["requiereAprobacion"].asBoolean())
        val fechaLarga = LocalDate.parse(fecha).plusDays(3).toString()
        val primera = call("POST", "/reservas", cadete, solicitud(fecha = fechaLarga))
        val id = id(primera)
        assertEquals("CONFIRMADA", json.readTree(primera.body())["estado"].asText())
        id(call("POST", "/reservas", cadete, solicitud(cancha(1), 12, fechaLarga)))
        assertEquals(409, call("POST", "/reservas", cadete, solicitud(cancha(2), 13, fechaLarga)).statusCode())
        assertEquals(200, call("PUT", "/politicas/grados", admin, politicas()).statusCode())
        assertEquals("CONFIRMADA", estado(id))
        val semana = jdbc.queryForObject("select semana_solicitud from $schema.reservas where id = ?", LocalDate::class.java, id)
        assertEquals(json.readTree(primera.body())["semanaSolicitud"].asText(), semana.toString())
    }

    @Test fun `politicas requieren admin y se validan todas antes de guardar`() {
        assertEquals(401, call("PUT", "/politicas/grados", null, politicas()).statusCode())
        assertEquals(403, call("PUT", "/politicas/grados", cadete, politicas()).statusCode())
        val anterior = call("GET", "/politicas/grados", admin).body()
        val casos = listOf(politicas(0), politicas(21), politicas(dias = 0), politicas(dias = 31),
            politicas().replace("\"CABO\"", "\"CADETE\""), politicas().replace("\"requiereAprobacion\":true", "\"requiereAprobacion\":null"), """{"politicas":[]}""")
        casos.forEach { body ->
            assertEquals(400, call("PUT", "/politicas/grados", admin, body).statusCode())
            assertEquals(anterior, call("GET", "/politicas/grados", admin).body())
        }
    }

    @Test fun `la ruta antigua de politicas respeta los mismos limites`() {
        listOf("""{"clave":"CADETE_TOKENS","valor":"99"}""", """{"clave":"CADETE_APROBACION","valor":"quizas"}""",
            """{"clave":"OTRA_CLAVE","valor":"1"}""").forEach { body ->
            assertEquals(400, call("PUT", "/politicas", admin, body).statusCode())
        }
        assertEquals(200, call("PUT", "/politicas", admin, """{"clave":"CADETE_TOKENS","valor":"2"}""").statusCode())
        val politica = json.readTree(call("GET", "/politicas/grados", admin).body()).first { it["grado"].asText() == "CADETE" }
        assertEquals(2, politica["tokensSemana"].asInt())
    }

    @Test fun `solo administracion consulta y cambia el estado de cuentas de usuarios`() {
        val id = usuario(cadete)
        val lista = call("GET", "/usuarios", admin)
        assertEquals(200, lista.statusCode())
        assertFalse(lista.body().contains("passwordHash"))
        assertEquals(403, call("GET", "/usuarios", cadete).statusCode())
        assertEquals(403, call("PATCH", "/usuarios/$id/estado", cadete, """{"activo":false}""").statusCode())
        assertEquals(403, call("PATCH", "/usuarios/${usuario(admin)}/estado", admin, """{"activo":false}""").statusCode())
        assertEquals(404, call("PATCH", "/usuarios/999999/estado", admin, """{"activo":false}""").statusCode())
        assertEquals(400, call("PATCH", "/usuarios/$id/estado", admin, """{"activo":true,"rol":"ADMIN"}""").statusCode())
        assertEquals(400, call("PATCH", "/usuarios/$id/estado", admin, """{"activo":null}""").statusCode())
    }

    @Test fun `archivar cancela solo reservas futuras conserva historial y restaurar habilita el acceso`() {
        val correo = "v.soto@escuelamilitar.cl"
        val titular = usuario(correo)
        val pendiente = id(call("POST", "/reservas", correo, solicitud()))
        val confirmada = id(call("POST", "/reservas", correo, solicitud(cancha(1), 12)))
        assertEquals(200, call("PATCH", "/reservas/$confirmada/aprobar", admin).statusCode())
        val pasada = LocalDate.parse(fecha).minusDays(2)
        jdbc.update("insert into $schema.reservas(cancha_id,usuario_id,fecha,bloque_horario,estado,creado_en,semana_solicitud) values(?,?,?,'08:00-09:00','CONFIRMADA',now(),?)", cancha(), titular, pasada, pasada)
        val antes = jdbc.queryForList("select id,semana_solicitud from $schema.reservas where usuario_id = ? order by id", titular)
        val resultado = call("PATCH", "/usuarios/$titular/estado", admin, """{"activo":false}""")
        assertEquals(200, resultado.statusCode(), resultado.body())
        assertFalse(json.readTree(resultado.body())["usuario"]["activo"].asBoolean())
        assertEquals("CANCELADA", estado(pendiente, admin))
        assertEquals("CANCELADA", estado(confirmada, admin))
        assertEquals(antes, jdbc.queryForList("select id,semana_solicitud from $schema.reservas where usuario_id = ? order by id", titular))
        assertEquals("CONFIRMADA", jdbc.queryForObject("select estado from $schema.reservas where usuario_id = ? and fecha = ?", String::class.java, titular, pasada))
        assertEquals(401, call("GET", "/estado", correo).statusCode())
        assertEquals(403, call("POST", "/auth/login", null, """{"correo":"$correo","password":"Clave123"}""").statusCode())
        assertEquals(200, call("PATCH", "/usuarios/$titular/estado", admin, """{"activo":true}""").statusCode())
        assertEquals(200, call("GET", "/estado", correo).statusCode())
        assertEquals("CANCELADA", estado(confirmada, admin))
        id(call("POST", "/reservas", cadete, solicitud()))
    }

    @Test fun `archivar y aprobar simultaneamente dejan la cuenta sin reservas futuras activas`() {
        val id = id(call("POST", "/reservas", cadete, solicitud()))
        val titular = usuario(cadete)
        val statuses = simultaneas(Callable { call("PATCH", "/usuarios/$titular/estado", admin, """{"activo":false}""").statusCode() },
            Callable { call("PATCH", "/reservas/$id/aprobar", admin).statusCode() })
        assertEquals(200, statuses[0], statuses.toString())
        assertTrue(statuses[1] == 200 || statuses[1] == 409, statuses.toString())
        assertEquals("CANCELADA", estado(id, admin))
    }

    @Test fun `archivar y solicitar simultaneamente no deja reservas de una cuenta inactiva`() {
        val titular = usuario(cadete)
        val statuses = simultaneas(Callable { call("PATCH", "/usuarios/$titular/estado", admin, """{"activo":false}""").statusCode() },
            Callable { call("POST", "/reservas", cadete, solicitud()).statusCode() })
        assertEquals(200, statuses[0], statuses.toString())
        assertTrue(statuses[1] in listOf(201, 401, 403), statuses.toString())
        assertEquals(0, jdbc.queryForObject("select count(*) from $schema.reservas where usuario_id = ? and estado in ('PENDIENTE','CONFIRMADA')", Int::class.java, titular))
    }


    private fun evento(canchas: Set<Long> = setOf(cancha()), inicio: Int = 10, fin: Int = 13,
                       cupos: Int = 8, minimo: Int = 1, fecha: String = this.fecha) =
        """{"titulo":"Competencia de prueba","disciplina":"Atletismo","descripcion":"Intercompañías", "fecha":"$fecha","horaInicio":$inicio,"horaFin":$fin,"cupoEquipos":$cupos,"minimoIntegrantes":$minimo,"canchaIds":[${canchas.joinToString(",")}] }"""
    private fun equipo(eventoId: Long, nombre: String = "Equipo Bravo", miembros: Set<Long> = emptySet()) =
        """{"eventoId":$eventoId,"nombre":"$nombre","integrantes":[${miembros.joinToString(",")}] }"""
    private fun espera(correo: String = otro, cancha: Long = cancha(), hora: Int = 11) =
        call("POST", "/esperas", correo, """{"canchaId":$cancha,"fecha":"$fecha","horaInicio":$hora}""")
    private fun snapshot(correo: String = cadete) = json.readTree(call("GET", "/estado", correo).also {
        assertEquals(200, it.statusCode(), it.body())
    }.body())

    @Test fun `eventos bloquean varias canchas se notifican y al cancelar liberan sus horarios`() {
        val eventoId = id(call("POST", "/eventos", admin, evento(setOf(cancha(), cancha(1)))))
        val visto = snapshot()["eventos"].single()
        assertEquals(2, visto["canchaIds"].size())
        assertEquals("Atletismo", visto["disciplina"].asText())
        assertTrue(snapshot()["notificaciones"].any { it["titulo"].asText() == "Nuevo evento" })
        assertEquals(409, call("POST", "/reservas", cadete, solicitud()).statusCode())
        assertEquals(409, call("POST", "/reservas", cadete, solicitud(cancha(1))).statusCode())
        assertEquals(403, call("PATCH", "/eventos/$eventoId/cancelar", cadete).statusCode())
        assertEquals(200, call("PATCH", "/eventos/$eventoId/cancelar", admin).statusCode())
        assertFalse(snapshot()["eventos"].single()["activo"].asBoolean())
        id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(409, call("PATCH", "/eventos/$eventoId/cancelar", admin).statusCode())
    }

    @Test fun `evento respeta horarios reservas y otros eventos sin guardar relaciones parciales`() {
        assertEquals(403, call("POST", "/eventos", cadete, evento()).statusCode())
        listOf(evento(emptySet()), evento(inicio = 13, fin = 10), evento(inicio = 7),
            evento(cupos = 0), evento(minimo = 9), evento(fecha = "2020-01-01")).forEach {
            assertEquals(400, call("POST", "/eventos", admin, it).statusCode(), it)
        }
        val reservaId = id(call("POST", "/reservas", cadete, solicitud(cancha(1))))
        assertEquals(409, call("POST", "/eventos", admin, evento(setOf(cancha(), cancha(1)))).statusCode())
        assertEquals(0, snapshot()["eventos"].size())
        call("PATCH", "/reservas/$reservaId/rechazar", admin, "{}")
        id(call("POST", "/eventos", admin, evento()))
        assertEquals(409, call("POST", "/eventos", admin, evento()).statusCode())
    }

    @Test fun `evento y reserva simultaneos dejan un solo ocupante de la cancha`() {
        val resultados = simultaneas(Callable { call("POST", "/eventos", admin, evento()).statusCode() },
            Callable { call("POST", "/reservas", cadete, solicitud()).statusCode() })
        assertEquals(listOf(201, 409), resultados.sorted())
        assertEquals(1, snapshot()["eventos"].size() + snapshot()["reservas"].size())
    }

    @Test fun `equipos verifican integrantes activos duplicados capitan y retiro autorizado`() {
        val eventoId = id(call("POST", "/eventos", admin, evento(minimo = 2)))
        val diego = usuario("d.morales@escuelamilitar.cl")
        assertEquals(400, call("POST", "/equipos", cadete, equipo(eventoId)).statusCode())
        assertEquals(400, call("POST", "/equipos", cadete, equipo(eventoId, miembros = setOf(usuario("i.fuentes@escuelamilitar.cl")))).statusCode())
        assertEquals(403, call("POST", "/equipos", admin, equipo(eventoId, miembros = setOf(diego))).statusCode())
        val equipoId = id(call("POST", "/equipos", cadete, equipo(eventoId, miembros = setOf(diego))))
        val inscrito = snapshot()["equipos"].single()
        assertEquals(usuario(cadete), inscrito["capitanId"].asLong())
        assertEquals(2, inscrito["integrantes"].size())
        assertEquals(409, call("POST", "/equipos", "d.morales@escuelamilitar.cl", equipo(eventoId, "Otro Bravo", setOf(usuario(cadete)))).statusCode())
        assertEquals(403, call("DELETE", "/equipos/$equipoId", otro).statusCode())
        assertEquals(204, call("DELETE", "/equipos/$equipoId", cadete).statusCode())
        assertEquals(0, snapshot()["equipos"].size())
        assertEquals(0, jdbc.queryForObject("select count(*) from $schema.equipo_integrantes", Int::class.java))
    }

    @Test fun `dos inscripciones concurrentes no sobrepasan el cupo ni duplican un integrante`() {
        val eventoId = id(call("POST", "/eventos", admin, evento(cupos = 1)))
        val resultados = simultaneas(Callable { call("POST", "/equipos", cadete, equipo(eventoId)).statusCode() },
            Callable { call("POST", "/equipos", otro, equipo(eventoId, "Equipo Charlie")).statusCode() })
        assertEquals(listOf(201, 409), resultados.sorted())
        assertEquals(1, snapshot()["equipos"].size())
        val eventoDos = id(call("POST", "/eventos", admin, evento(setOf(cancha(1)))))
        val diego = "d.morales@escuelamilitar.cl"
        val compartido = simultaneas(Callable { call("POST", "/equipos", cadete, equipo(eventoDos, "Bravo Uno", setOf(usuario(diego)))).statusCode() },
            Callable { call("POST", "/equipos", diego, equipo(eventoDos, "Bravo Dos", setOf(usuario(cadete)))).statusCode() })
        assertEquals(listOf(201, 409), compartido.sorted())
    }

    @Test fun `cancelar evento cierra inscripciones conserva equipos y avisa al capitan`() {
        val eventoId = id(call("POST", "/eventos", admin, evento()))
        val equipoId = id(call("POST", "/equipos", cadete, equipo(eventoId)))
        assertEquals(200, call("PATCH", "/eventos/$eventoId/cancelar", admin).statusCode())
        assertEquals(1, snapshot()["equipos"].size())
        assertTrue(snapshot()["notificaciones"].any { it["titulo"].asText() == "Evento cancelado" })
        assertEquals(409, call("POST", "/equipos", otro, equipo(eventoId)).statusCode())
        assertEquals(204, call("DELETE", "/equipos/$equipoId", admin).statusCode())
        val pasado = id(call("POST", "/eventos", admin, evento()))
        val equipoPasado = id(call("POST", "/equipos", cadete, equipo(pasado)))
        jdbc.update("update $schema.eventos set fecha = '2020-01-01' where id = ?", pasado)
        assertEquals(409, call("DELETE", "/equipos/$equipoPasado", admin).statusCode())
    }

    @Test fun `editar evento conserva identidad e inscritos valida superposiciones y libera el horario anterior`() {
        val eid = id(call("POST", "/eventos", admin, evento()))
        val equipoId = id(call("POST", "/equipos", cadete, equipo(eid)))
        assertEquals(403, call("PUT", "/eventos/$eid", cadete, evento()).statusCode())
        assertEquals(200, call("PUT", "/eventos/$eid", admin, evento()).statusCode()) // No se superpone consigo mismo.
        val cambio = evento(setOf(cancha(1)), inicio = 14, fin = 16).replace("Competencia de prueba", "Competencia editada")
        assertEquals(200, call("PUT", "/eventos/$eid", admin, cambio).statusCode())
        val visto = snapshot()["eventos"].single()
        assertEquals(eid, visto["id"].asLong())
        assertEquals("Competencia editada", visto["titulo"].asText())
        assertEquals(equipoId, snapshot()["equipos"].single()["id"].asLong())
        assertTrue(snapshot()["notificaciones"].any { it["titulo"].asText() == "Evento actualizado" })
        id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(409, call("PUT", "/eventos/$eid", admin, evento()).statusCode())
        assertEquals("Competencia editada", snapshot()["eventos"].single()["titulo"].asText())
        assertEquals(409, call("POST", "/reservas", otro, solicitud(cancha(1), hora = 14)).statusCode())
    }

    @Test fun `editar no invalida equipos inscritos ni permite cambios de eventos cerrados`() {
        val eid = id(call("POST", "/eventos", admin, evento()))
        id(call("POST", "/equipos", cadete, equipo(eid)))
        id(call("POST", "/equipos", otro, equipo(eid, "Charlie")))
        assertEquals(409, call("PUT", "/eventos/$eid", admin, evento(cupos = 1)).statusCode())
        assertEquals(409, call("PUT", "/eventos/$eid", admin, evento(minimo = 2)).statusCode())
        assertEquals(2, snapshot()["equipos"].size())
        assertEquals(200, call("PATCH", "/eventos/$eid/cancelar", admin).statusCode())
        assertEquals(409, call("PUT", "/eventos/$eid", admin, evento()).statusCode())
    }

    @Test fun `solo admin elimina evento inscripciones y relaciones y los clientes dejan de verlo`() {
        val eid = id(call("POST", "/eventos", admin, evento()))
        id(call("POST", "/equipos", cadete, equipo(eid)))
        assertEquals(403, call("DELETE", "/eventos/$eid", cadete).statusCode())
        assertEquals(1, snapshot()["equipos"].size())
        assertEquals(204, call("DELETE", "/eventos/$eid", admin).statusCode())
        assertEquals(0, snapshot()["eventos"].size())
        assertEquals(0, snapshot()["equipos"].size())
        assertEquals(0, jdbc.queryForObject("select count(*) from $schema.equipo_integrantes", Int::class.java))
        assertEquals(0, jdbc.queryForObject("select count(*) from $schema.evento_canchas", Int::class.java))
        assertTrue(snapshot()["notificaciones"].any { it["titulo"].asText() == "Evento eliminado" })
        assertEquals(404, call("DELETE", "/eventos/$eid", admin).statusCode())
        id(call("POST", "/reservas", cadete, solicitud()))
    }

    @Test fun `equipos mixtos admiten companias distintas y el directorio omite correos ajenos`() {
        val eid = id(call("POST", "/eventos", admin, evento(minimo = 2)))
        id(call("POST", "/equipos", cadete, equipo(eid, miembros = setOf(usuario(otro)))))
        val equipo = snapshot()["equipos"].single()
        assertEquals("Mixta", equipo["compania"].asText())
        assertEquals(2, equipo["integrantes"].size())
        val directorio = snapshot()["usuarios"]
        assertTrue(directorio.any { it["id"].asLong() == usuario(otro) && it["compania"].asText() == "Charlie" })
        assertTrue(directorio.filter { it["id"].asLong() != usuario(cadete) }.all { it["correo"].asText().isEmpty() })
    }

    @Test fun `espera usa titular autenticado y permite salir solo al propietario`() {
        assertEquals(409, espera().statusCode())
        val reservaId = id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(409, espera(cadete).statusCode())
        assertEquals(403, espera(admin).statusCode())
        assertEquals(409, espera().statusCode()) // Las pendientes aceptan otras solicitudes, no lista de espera.
        assertEquals(200, call("PATCH", "/reservas/$reservaId/aprobar", admin).statusCode())
        val esperaId = id(espera())
        assertEquals(409, espera().statusCode())
        assertEquals(403, call("DELETE", "/esperas/$esperaId", cadete).statusCode())
        assertEquals(0, snapshot()["esperas"].single()["usuarioId"].asLong())
        assertEquals(usuario(otro), snapshot(otro)["esperas"].single()["usuarioId"].asLong())
        assertEquals(204, call("DELETE", "/esperas/$esperaId", otro).statusCode())
        id(espera()) // Se espera una reserva confirmada.
        assertEquals(400, call("POST", "/esperas", otro, """{"canchaId":${cancha()},"fecha":"$fecha","horaInicio":11,"usuarioId":${usuario(cadete)}}""").statusCode())
    }

    @Test fun `cancelar asigna al primero elegible y rechazar promueve al siguiente con notificaciones`() {
        val reservaId = id(call("POST", "/reservas", cadete, solicitud()))
        call("PATCH", "/reservas/$reservaId/aprobar", admin)
        id(espera(otro))
        id(espera("d.morales@escuelamilitar.cl"))
        assertEquals(200, call("PATCH", "/reservas/$reservaId/cancelar", cadete).statusCode())
        val promovida = snapshot(otro)["reservas"].first { it["estado"].asText() == "PENDIENTE" }
        assertEquals(usuario(otro), promovida["usuarioId"].asLong())
        assertEquals(1, snapshot(otro)["esperas"].size())
        assertTrue(snapshot(otro)["notificaciones"].any { it["titulo"].asText() == "Cupo asignado desde lista de espera" })
        assertEquals(200, call("PATCH", "/reservas/${promovida["id"].asLong()}/rechazar", admin, "{}").statusCode())
        assertEquals(0, snapshot(admin)["esperas"].size())
        val siguiente = snapshot(admin)["reservas"].first { it["estado"].asText() == "PENDIENTE" }
        assertEquals(usuario("d.morales@escuelamilitar.cl"), siguiente["usuarioId"].asLong())
    }

    @Test fun `espera omite cuentas sin tokens y confirma segun politica vigente`() {
        val reservaId = id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(200, call("PATCH", "/reservas/$reservaId/aprobar", admin).statusCode())
        id(espera())
        id(espera("v.soto@escuelamilitar.cl"))
        id(call("POST", "/reservas", otro, solicitud(cancha(1), 12)))
        jdbc.update("update $schema.politicas set valor = 'false' where clave = 'TENIENTE_APROBACION'")
        assertEquals(200, call("PATCH", "/reservas/$reservaId/cancelar", cadete).statusCode())
        val resultante = snapshot(admin)["reservas"].first { it["canchaId"].asLong() == cancha() && it["estado"].asText() == "CONFIRMADA" }
        assertEquals(usuario("v.soto@escuelamilitar.cl"), resultante["usuarioId"].asLong())
        assertTrue(snapshot(otro)["notificaciones"].any { it["titulo"].asText() == "Lista de espera procesada" })
        assertEquals(0, snapshot(admin)["esperas"].size())
    }

    @Test fun `reprogramar y archivar tambien procesan la espera sin perder la reserva original`() {
        val reservaId = id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(200, call("PATCH", "/reservas/$reservaId/aprobar", admin).statusCode())
        id(espera())
        assertEquals(200, call("PATCH", "/reservas/$reservaId/reprogramar", admin, """{"fecha":"$fecha","horaInicio":12}""").statusCode())
        assertEquals(2, snapshot(admin)["reservas"].size())
        id(espera("d.morales@escuelamilitar.cl", hora = 12))
        assertEquals(200, call("PATCH", "/usuarios/${usuario(cadete)}/estado", admin, """{"activo":false}""").statusCode())
        val filas = snapshot(admin)["reservas"]
        assertEquals(1, filas.count { it["estado"].asText() == "CANCELADA" })
        assertEquals(1, filas.count { it["usuarioId"].asLong() == usuario("d.morales@escuelamilitar.cl") && it["estado"].asText() == "PENDIENTE" })
    }

    @Test fun `cancelaciones simultaneas con espera no duplican reservas ni notificaciones de asignacion`() {
        val reservaId = id(call("POST", "/reservas", cadete, solicitud()))
        call("PATCH", "/reservas/$reservaId/aprobar", admin)
        id(espera())
        val resultados = simultaneas(Callable { call("PATCH", "/reservas/$reservaId/cancelar", cadete).statusCode() },
            Callable { call("PATCH", "/reservas/$reservaId/cancelar", admin).statusCode() })
        assertEquals(listOf(200, 409), resultados.sorted())
        assertEquals(1, snapshot(admin)["reservas"].count { it["estado"].asText() == "PENDIENTE" })
        assertEquals(1, snapshot(otro)["notificaciones"].count { it["titulo"].asText() == "Cupo asignado desde lista de espera" })
    }

    @Test fun `notificaciones solo son visibles y modificables por su destinatario`() {
        id(call("POST", "/reservas", cadete, solicitud()))
        val notificacionId = snapshot()["notificaciones"].first()["id"].asLong()
        assertTrue(snapshot(otro)["notificaciones"].isEmpty())
        assertEquals(403, call("GET", "/notificaciones/usuario/${usuario(cadete)}", otro).statusCode())
        assertEquals(403, call("PATCH", "/notificaciones/$notificacionId/leer", admin).statusCode())
        assertEquals(200, call("PATCH", "/notificaciones/$notificacionId/leer", cadete).statusCode())
        assertEquals(0, json.readTree(call("GET", "/notificaciones/usuario/${usuario(cadete)}?soloNoLeidas=true").body()).size())
        assertTrue(snapshot(admin)["notificaciones"].all { it["usuarioId"].asLong() == usuario(admin) })
    }

    private fun lote(ids: List<Long>, aprobar: Boolean = true, correo: String = admin) =
        call("POST", "/reservas/resolver-lote", correo, json.writeValueAsString(mapOf("ids" to ids, "aprobar" to aprobar)))

    @Test fun `aprobar elige una solicitud rechaza competidoras libera tokens y notifica`() {
        val primera = id(call("POST", "/reservas", cadete, solicitud()))
        val segunda = id(call("POST", "/reservas", otro, solicitud()))
        assertEquals(2, snapshot(admin)["reservas"].count { it["estado"].asText() == "PENDIENTE" })
        val respuesta = lote(listOf(segunda))
        assertEquals(200, respuesta.statusCode(), respuesta.body())
        assertEquals(2, json.readTree(respuesta.body())["reservas"].size())
        assertEquals("RECHAZADA", estado(primera))
        assertEquals("CONFIRMADA", estado(segunda, otro))
        assertTrue(snapshot()["notificaciones"].any { it["titulo"].asText() == "Solicitud rechazada" && it["detalle"].asText().contains("token") })
        id(call("POST", "/reservas", cadete, solicitud(cancha(1), 12)))
        assertEquals(409, call("POST", "/reservas", "d.morales@escuelamilitar.cl", solicitud()).statusCode())
    }

    @Test fun `lote con dos solicitudes del mismo bloque falla entero sin aprobar otra instalacion`() {
        val a = id(call("POST", "/reservas", cadete, solicitud()))
        val b = id(call("POST", "/reservas", otro, solicitud()))
        val c = id(call("POST", "/reservas", "d.morales@escuelamilitar.cl", solicitud(cancha(1), 12)))
        val respuesta = lote(listOf(c, a, b))
        assertEquals(409, respuesta.statusCode(), respuesta.body())
        assertTrue(respuesta.body().contains("misma instalación, fecha y horario"))
        assertEquals(3, snapshot(admin)["reservas"].count { it["estado"].asText() == "PENDIENTE" })
        assertEquals(0, jdbc.queryForObject("select count(*) from $schema.reservas where estado = 'CONFIRMADA'", Int::class.java))
    }

    @Test fun `lote valido aprueba distintos bloques y un lote obsoleto no produce cambios parciales`() {
        val a = id(call("POST", "/reservas", cadete, solicitud()))
        val b = id(call("POST", "/reservas", otro, solicitud(cancha(1), 12)))
        val c = id(call("POST", "/reservas", "d.morales@escuelamilitar.cl", solicitud(cancha(2), 13)))
        assertEquals(200, lote(listOf(a, b)).statusCode())
        assertEquals(409, lote(listOf(c, a)).statusCode())
        assertEquals("PENDIENTE", estado(c, admin))
        assertEquals(2, jdbc.queryForObject("select count(*) from $schema.reservas where estado = 'CONFIRMADA'", Int::class.java))
        assertEquals(404, lote(listOf(c, 9999999)).statusCode())
        assertEquals("PENDIENTE", estado(c, admin))
    }

    @Test fun `rechazar lote es directo libera tokens y exige administracion`() {
        val a = id(call("POST", "/reservas", cadete, solicitud()))
        val b = id(call("POST", "/reservas", otro, solicitud()))
        assertEquals(403, lote(listOf(a), false, cadete).statusCode())
        assertEquals(400, lote(emptyList()).statusCode())
        assertEquals(400, lote(listOf(a, a)).statusCode())
        assertEquals(200, lote(listOf(a, b), false).statusCode())
        assertEquals("RECHAZADA", estado(a))
        assertEquals("RECHAZADA", estado(b, otro))
        id(call("POST", "/reservas", cadete, solicitud()))
    }

    @Test fun `pendientes pasadas expiran y limpiar archiva sin borrar historial ni reservas vigentes`() {
        val pasada = id(call("POST", "/reservas", cadete, solicitud()))
        val vigente = id(call("POST", "/reservas", otro, solicitud(cancha(1), 12)))
        jdbc.update("update $schema.reservas set fecha = ? where id = ?", LocalDate.parse(fecha).minusDays(2), pasada)
        assertEquals("EXPIRADA", estado(pasada))
        assertEquals("EXPIRADA", jdbc.queryForObject("select estado from $schema.reservas where id = ?", String::class.java, pasada))
        assertEquals(409, call("PATCH", "/reservas/$pasada/aprobar", admin).statusCode())
        assertEquals(403, call("POST", "/reservas/expiradas/archivar", cadete).statusCode())
        val archivadas = call("POST", "/reservas/expiradas/archivar", admin)
        assertEquals(200, archivadas.statusCode(), archivadas.body())
        assertEquals(pasada, json.readTree(archivadas.body()).single()["id"].asLong())
        assertTrue(json.readTree(archivadas.body()).single()["archivada"].asBoolean())
        assertEquals(2, jdbc.queryForObject("select count(*) from $schema.reservas", Int::class.java))
        assertEquals("PENDIENTE", estado(vigente, otro))
        assertEquals(0, json.readTree(call("POST", "/reservas/expiradas/archivar", admin).body()).size())
        id(call("POST", "/reservas", cadete, solicitud())) // La expirada liberó el token.
    }

    @Test fun `confirmacion automatica y reprogramacion rechazan las pendientes del destino`() {
        val a = id(call("POST", "/reservas", cadete, solicitud()))
        assertEquals(200, call("PUT", "/politicas/grados", admin, politicas(aprobacion = false)).statusCode())
        val b = id(call("POST", "/reservas", otro, solicitud()))
        assertEquals("RECHAZADA", estado(a))
        assertEquals("CONFIRMADA", estado(b, otro))
        assertEquals(200, call("PUT", "/politicas/grados", admin, politicas()).statusCode())
        val c = id(call("POST", "/reservas", cadete, solicitud(hora = 12)))
        assertEquals(200, call("PATCH", "/reservas/$b/reprogramar", admin, """{"fecha":"$fecha","horaInicio":12}""").statusCode())
        assertEquals("RECHAZADA", estado(c))
        assertEquals("CONFIRMADA", estado(b, otro))
    }
}
