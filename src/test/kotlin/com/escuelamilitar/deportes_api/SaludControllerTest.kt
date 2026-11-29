package com.escuelamilitar.deportes_api

import com.escuelamilitar.deportes_api.controller.SaludController
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.jdbc.core.JdbcTemplate

class SaludControllerTest {
    @Test fun `un fallo de PostgreSQL devuelve 503 sin publicar detalles de conexion`() {
        val jdbc = mock(JdbcTemplate::class.java)
        doThrow(DataAccessResourceFailureException("Detalle privado de la conexión"))
            .`when`(jdbc).queryForObject("SELECT 1", Int::class.java)
        val respuesta = SaludController(jdbc).leer()
        assertEquals(503, respuesta.statusCode.value())
        assertEquals(mapOf("estado" to "NO_DISPONIBLE"), respuesta.body)
    }
}
