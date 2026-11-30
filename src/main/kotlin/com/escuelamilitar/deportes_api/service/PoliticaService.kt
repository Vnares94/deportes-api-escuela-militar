package com.escuelamilitar.deportes_api.service

import com.escuelamilitar.deportes_api.dto.*
import com.escuelamilitar.deportes_api.entity.Grado
import com.escuelamilitar.deportes_api.entity.Politica
import com.escuelamilitar.deportes_api.repository.PoliticaRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
@Transactional(readOnly = true)
class PoliticaService(private val politicas: PoliticaRepository, private val actor: ActorActual) {
    fun listar(): List<PoliticaResponse> = politicas.findAll().map { it.respuesta() }
    fun obtenerPorClave(clave: String): PoliticaResponse = (politicas.findByClave(clave.trim().uppercase())
        ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Política no encontrada.")).respuesta()

    // Una sola lectura evita mezclar valores anteriores y nuevos durante una solicitud.
    fun listarPorGrado(): List<PoliticaReservaResponse> {
        val valores = politicas.findAll().associate { it.clave to it.valor }
        return Grado.entries.map { grado ->
            PoliticaReservaResponse(grado,
                valores["${grado.name}_TOKENS"]?.toIntOrNull() ?: when (grado) { Grado.CADETE -> 3; Grado.CABO -> 4; Grado.TENIENTE -> 5 },
                valores["${grado.name}_ANTICIPACION"]?.toIntOrNull() ?: when (grado) { Grado.CADETE -> 3; Grado.CABO -> 7; Grado.TENIENTE -> 14 },
                valores["${grado.name}_APROBACION"]?.toBooleanStrictOrNull() ?: true)
        }
    }
    fun obtenerPorGrado(grado: Grado) = listarPorGrado().first { it.grado == grado }

    @Transactional
    fun guardarPorGrado(request: GuardarPoliticasRequest): List<PoliticaReservaResponse> {
        actor.admin()
        exigir(request.politicas.size == Grado.entries.size && request.politicas.map { it.grado }.toSet() == Grado.entries.toSet(),
            "Debes definir una sola política para cada grado.")
        request.politicas.forEach {
            exigir(it.tokensSemana in 1..20 && it.anticipacionDias in 1..30, "Usa entre 1 y 20 tokens y entre 1 y 30 días de anticipación.")
        }
        val filas = politicas.findAll().associateBy { it.clave }
        val nuevas = request.politicas.sortedBy { it.grado.ordinal }.flatMap { p ->
            listOf("${p.grado.name}_TOKENS" to p.tokensSemana.toString(),
                "${p.grado.name}_ANTICIPACION" to p.anticipacionDias.toString(),
                "${p.grado.name}_APROBACION" to p.requiereAprobacion.toString())
        }.map { (clave, valor) -> (filas[clave] ?: Politica(clave = clave)).apply { this.valor = valor } }
        politicas.saveAllAndFlush(nuevas)
        return listarPorGrado()
    }

    /** La ruta anterior también respeta los límites; no permite saltarse la validación del formulario. */
    @Transactional
    fun guardarOActualizar(request: PoliticaRequest): PoliticaResponse {
        actor.admin()
        val clave = request.clave.trim().uppercase()
        val valor = request.valor.trim()
        val grado = Grado.entries.firstOrNull { clave.startsWith("${it.name}_") }
        exigir(grado != null, "Selecciona una política de grado válida.")
        when (clave.removePrefix("${grado!!.name}_")) {
            "TOKENS" -> exigir(valor.toIntOrNull() in 1..20, "Usa entre 1 y 20 tokens.")
            "ANTICIPACION" -> exigir(valor.toIntOrNull() in 1..30, "Usa entre 1 y 30 días de anticipación.")
            "APROBACION" -> exigir(valor.toBooleanStrictOrNull() != null, "La aprobación debe ser true o false.")
            else -> throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una política de grado válida.")
        }
        val fila = politicas.findByClave(clave) ?: Politica(clave = clave)
        fila.valor = valor
        fila.descripcion = request.descripcion?.trim()
        return politicas.saveAndFlush(fila).respuesta()
    }

    private fun exigir(ok: Boolean, mensaje: String) { if (!ok) throw ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje) }
    private fun Politica.respuesta() = PoliticaResponse(id, clave, valor, descripcion)
}
