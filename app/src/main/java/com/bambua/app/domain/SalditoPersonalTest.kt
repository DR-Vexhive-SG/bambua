// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: instrumento corto propio (temporal) para los rasgos declarados.
package com.bambua.app.domain

/**
 * De dónde sale el valor de un rasgo del perfil. Decidido por el operador el 2026-12-05:
 *
 * - [DECLARED]: lo contestó el usuario en el test corto. No se apaga con «no soy así» —una respuesta
 *   que dio a propósito no es una corrección—; se cambia rehaciendo el test.
 * - [INFERRED]: lo dedujo la app de su conducta (R6 §4). Ese sí se apaga, y vuelve a `unknown`.
 *
 * Viaja al motor con cada consulta para que sepa qué peso darle: lo declarado es una intención, lo
 * inferido es un hecho observado. Nunca se le muestra al usuario como etiqueta (R6 §4.6).
 */
enum class SalditoOrigin(val key: String) {
    DECLARED("declared"),
    INFERRED("inferred"),
}

/**
 * Instrumento corto y **temporal** para los rasgos que la conducta no puede medir sola
 * (`moneyScript`, `cushionRule`): seis preguntas con opciones cerradas. Cuando el Coach entregue el
 * TX-1 de 41 ítems (R6 §8), este test se reemplaza; por eso no se guarda el texto de las respuestas,
 * solo el valor resultante.
 *
 * Reglas que respeta:
 * - `unknown` sigue siendo válido: si las respuestas se reparten, el rasgo queda en `null` en vez de
 *   elegir por desempate (R6 §4.5: un perfil incompleto es honesto).
 * - No produce etiqueta visible: el valor solo cambia cómo habla Saldito (R6 §4.6).
 */
object SalditoPersonalTest {

    /** Versión del instrumento. Sube si cambian las preguntas o la forma de contar. */
    const val VERSION = 1

    /** Votos mínimos para marcar un rasgo declarado. */
    const val MIN_VOTES = 2

    /** Límite de la pregunta abierta de metas: 1000 caracteres (decisión del operador, 2026-12-05). */
    const val GOALS_MAX = 1000

    /** Una opción de respuesta: a qué rasgo apunta y con qué valor. */
    data class TestOption(val field: SalditoProfileField, val value: String)

    /**
     * Cuenta votos por rasgo. Gana el valor con más votos **si** llega a [MIN_VOTES] y es único; si hay
     * empate o no alcanza, ese rasgo no se declara.
     */
    fun tally(votes: List<TestOption>): Map<SalditoProfileField, String> =
        votes.groupBy { it.field }.mapNotNull { (field, list) ->
            val counts = list.groupingBy { it.value }.eachCount()
            val top = counts.maxByOrNull { it.value } ?: return@mapNotNull null
            val unique = counts.count { it.value == top.value } == 1
            if (unique && top.value >= MIN_VOTES) field to top.key else null
        }.toMap()

    /** Los rasgos que este instrumento declara. Los demás siguen siendo inferidos o `unknown`. */
    val fields: Set<SalditoProfileField> =
        setOf(SalditoProfileField.MONEY_SCRIPT, SalditoProfileField.CUSHION_RULE)
}
