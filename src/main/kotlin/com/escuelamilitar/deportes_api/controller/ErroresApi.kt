package com.escuelamilitar.deportes_api.controller

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.server.ResponseStatusException

data class ErrorApi(val mensaje: String)

@RestControllerAdvice
class ErroresApi {
    @ExceptionHandler(ResponseStatusException::class)
    fun regla(error: ResponseStatusException) = ResponseEntity.status(error.statusCode)
        .body(ErrorApi(error.reason ?: "No se pudo completar la operación."))

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun conflicto() = ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ErrorApi("El bloque o el cupo acaba de ser ocupado. Actualiza y selecciona otro horario."))

    @ExceptionHandler(HttpMessageNotReadableException::class, MethodArgumentTypeMismatchException::class)
    fun formato() = ResponseEntity.badRequest().body(ErrorApi("Revisa los datos: fecha AAAA-MM-DD y horaInicio entera de 0 a 23."))
}
