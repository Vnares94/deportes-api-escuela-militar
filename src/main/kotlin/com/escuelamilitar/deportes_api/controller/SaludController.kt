package com.escuelamilitar.deportes_api.controller

import org.springframework.dao.DataAccessException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** Render comprueba aplicación y conexión a PostgreSQL sin consultar datos personales. */
@RestController
class SaludController(private val jdbc: JdbcTemplate) {
    @GetMapping("/api/v1/salud")
    fun leer(): ResponseEntity<Map<String, String>> = try {
        jdbc.queryForObject("SELECT 1", Int::class.java)
        ResponseEntity.ok(mapOf("estado" to "OK"))
    } catch (e: DataAccessException) {
        ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(mapOf("estado" to "NO_DISPONIBLE"))
    }
}
