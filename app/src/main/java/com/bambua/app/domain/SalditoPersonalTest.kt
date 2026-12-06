// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: instrumento TX-1 de perfil declarado (43 ítems, 14 escalas).
package com.bambua.app.domain

import kotlin.math.round

/**
 * De dónde sale el valor de un rasgo del perfil. Decidido por el operador el 2026-12-05:
 *
 * - [DECLARED]: lo contestó el usuario en el instrumento TX-1. No se apaga con «no soy así» —una
 *   respuesta que dio a propósito no es una corrección—; se cambia rehaciendo el test.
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
 * Instrumento **TX-1** de perfil declarado (`TX-1-INSTRUMENTO.md`, versión 2 del anexo): 43 ítems
 * Likert 1–5, 14 escalas con ítems invertidos, y el mapeo a los campos del contrato.
 *
 * Lo que declara y lo que no (TX-1 §6), y por qué:
 * - **Declara** `moneyScript` (mayor de las cuatro escalas de guion; `freedom` si la mayor < 3.0),
 *   `cushionRule` (ítems 42–43) y `riskTolerance` (escala `G-riesgo`).
 * - **No declara** `timeBias`, `debtAvoidance` ni `abandonmentSignal`: el auto-reporte falló justo
 *   ahí el 14-nov y reemplazar una medida buena por una mala no es una mejora. Sus escalas
 *   (`B-present`, `B-future`, `A-av`, `F-tarea`, `F-meta`) se guardan como evidencia y delta.
 * - `riskGap` no es una respuesta: se **calcula** comparando `riskTolerance` con la conducta (§7).
 *
 * Reglas que respeta:
 * - `unknown` sigue siendo válido: una escala incompleta o un empate no eligen por desempate.
 * - Ningún puntaje se muestra al usuario: el valor solo cambia cómo habla Saldito (R6 §4.6).
 * - No guarda el texto de las respuestas: solo el valor resultante de cada campo.
 */
object SalditoPersonalTest {

    /** Versión del instrumento (`tx1.version` del anexo). Sube si cambian ítems o corrección. */
    const val VERSION = 2

    /** Ítems del instrumento: 41 canónicos + 2 de colchón. */
    const val ITEMS = 43

    /** Límite de la pregunta abierta de metas: 1000 caracteres (decisión del operador, 2026-12-05). */
    const val GOALS_MAX = 1000

    /** Escala Likert: 1 = totalmente en desacuerdo, 5 = totalmente de acuerdo. */
    const val MIN_ANSWER = 1
    const val MAX_ANSWER = 5

    /** TX-1 §6: si la mayor escala de guion no llega a 3.0, el dinero es instrumental. */
    const val MONEY_SCRIPT_FLOOR = 3.0

    /** TX-1 §5: bandas de la regla del colchón. La zona media no declara. */
    const val CUSHION_CAPTURE = 4.0
    const val CUSHION_NONE = 2.4

    /** TX-1 §6: bandas de tolerancia declarada al riesgo. */
    const val RISK_TAKING = 4.0
    const val RISK_CONSERVATIVE = 2.5

    /** TX-1 §7: proxy conductual de `riskGap`. */
    const val RISK_GAP_MIN_RECORDS = 5
    const val RISK_GAP_OVER = 0.35
    const val RISK_GAP_UNDER = 0.15
    const val RISK_GAP_WINDOW_DAYS = 30L

    /** Las 14 escalas del anexo, con sus ítems y los invertidos (se recodifican como `6 − x`). */
    enum class Scale(val key: String, val items: List<Int>, val inverted: Set<Int>) {
        A_AV("A-av", listOf(1, 2, 3), emptySet()),
        A_WO("A-wo", listOf(4, 5, 6), emptySet()),
        A_ST("A-st", listOf(7, 8, 9), emptySet()),
        A_VG("A-vg", listOf(10, 11, 12), emptySet()),
        B_PRESENT("B-present", listOf(13, 14, 15), emptySet()),
        B_FUTURE("B-future", listOf(16, 17), emptySet()),
        C_ANSX("C-ansx", listOf(18, 19, 20, 21), emptySet()),
        D_LOCUS("D-locus", listOf(22, 23, 24, 25), setOf(23, 25)),
        E_IMPUL("E-impul", listOf(26, 27, 28, 29), emptySet()),
        F_TAREA("F-tarea", listOf(30, 31), setOf(31)),
        F_META("F-meta", listOf(32, 33), emptySet()),
        G_RIESGO("G-riesgo", listOf(34, 35, 36, 37), setOf(34, 37)),
        H_AUTEF("H-autef", listOf(38, 39, 40, 41), emptySet()),
        CUSHION("cushion", listOf(42, 43), setOf(43)),
    }

    /** Un ítem del instrumento y la escala a la que pertenece. */
    data class Item(val id: Int, val block: Char, val scale: Scale)

    /** Bloque del ítem, para agrupar la pantalla (A…I). */
    fun blockOf(id: Int): Char = when (id) {
        in 1..12 -> 'A'
        in 13..17 -> 'B'
        in 18..21 -> 'C'
        in 22..25 -> 'D'
        in 26..29 -> 'E'
        in 30..33 -> 'F'
        in 34..37 -> 'G'
        in 38..41 -> 'H'
        else -> 'I'
    }

    /** Los 43 ítems en orden, tomados del anexo (no se interpretan: se transcriben). */
    val items: List<Item> =
        Scale.entries.flatMap { scale -> scale.items.map { Item(it, blockOf(it), scale) } }.sortedBy { it.id }

    /** Los rasgos que este instrumento declara. Los demás siguen siendo inferidos o `unknown`. */
    val fields: Set<SalditoProfileField> =
        setOf(
            SalditoProfileField.MONEY_SCRIPT,
            SalditoProfileField.CUSHION_RULE,
            SalditoProfileField.RISK_TOLERANCE,
        )

    /**
     * Promedio de cada escala **completa** (con los invertidos recodificados). Una escala a la que le
     * falta un ítem no aparece: un perfil incompleto es honesto, uno inventado no.
     */
    fun score(answers: Map<Int, Int>): Map<Scale, Double> {
        val valid = answers.filterValues { it in MIN_ANSWER..MAX_ANSWER }
        return Scale.entries.mapNotNull { scale ->
            if (!scale.items.all { it in valid }) return@mapNotNull null
            val mean = scale.items.sumOf { id ->
                val v = valid.getValue(id)
                if (id in scale.inverted) (MIN_ANSWER + MAX_ANSWER - v) else v
            }.toDouble() / scale.items.size
            scale to round(mean * 100) / 100
        }.toMap()
    }

    /**
     * Los campos que el instrumento declara con las respuestas dadas (TX-1 §6).
     *
     * [cushionChosen] es una elección explícita de la persona en Ajustes: manda sobre lo medido
     * (TX-1 §5, excepción de precedencia). Sin esa elección, decide el instrumento.
     */
    fun declared(
        answers: Map<Int, Int>,
        cushionChosen: String? = null,
    ): Map<SalditoProfileField, String> {
        val scores = score(answers)
        return buildMap {
            moneyScript(scores)?.let { put(SalditoProfileField.MONEY_SCRIPT, it) }
            cushionRule(answers, cushionChosen)?.let { put(SalditoProfileField.CUSHION_RULE, it) }
            riskTolerance(scores)?.let { put(SalditoProfileField.RISK_TOLERANCE, it) }
        }
    }

    /**
     * Guion del dinero: si la mayor escala no llega a [MONEY_SCRIPT_FLOOR], el dinero es instrumental
     * (`freedom`) aunque las cuatro empaten. Por encima del piso, un empate no elige.
     */
    fun moneyScript(scores: Map<Scale, Double>): String? {
        val money = listOf(Scale.A_AV, Scale.A_WO, Scale.A_ST, Scale.A_VG)
        if (!money.all { it in scores }) return null
        val max = money.maxOf { scores.getValue(it) }
        if (max < MONEY_SCRIPT_FLOOR) return "freedom"
        if (money.count { scores.getValue(it) == max } > 1) return null
        return when (money.first { scores.getValue(it) == max }) {
            Scale.A_AV -> "avoidance"
            Scale.A_WO -> "worship"
            Scale.A_ST -> "status"
            else -> "vigilance"
        }
    }

    /** Regla del colchón: media de (42, 6 − 43), con bandas de TX-1 §5. */
    fun cushionRule(answers: Map<Int, Int>, chosen: String? = null): String? {
        if (chosen == "capture_first" || chosen == "none") return chosen
        val v42 = answers[42]?.takeIf { it in MIN_ANSWER..MAX_ANSWER } ?: return null
        val v43 = answers[43]?.takeIf { it in MIN_ANSWER..MAX_ANSWER } ?: return null
        val mean = (v42 + (MIN_ANSWER + MAX_ANSWER - v43)) / 2.0
        return when {
            mean >= CUSHION_CAPTURE -> "capture_first"
            mean <= CUSHION_NONE -> "none"
            else -> null
        }
    }

    /** Tolerancia declarada al riesgo (escala `G-riesgo`), con las bandas de TX-1 §6. */
    fun riskTolerance(scores: Map<Scale, Double>): String? {
        val v = scores[Scale.G_RIESGO] ?: return null
        return when {
            v >= RISK_TAKING -> "risk_taking"
            v >= RISK_CONSERVATIVE -> "balanced"
            else -> "conservative"
        }
    }

    /**
     * `riskGap` (TX-1 §7): compara lo declarado con un **proxy** conductual, no con una tolerancia
     * medida. `variableCents` es el gasto variable no recurrente de los últimos 30 días e
     * `incomeCents` el ingreso de la misma ventana; con menos de [RISK_GAP_MIN_RECORDS] registros o
     * sin ingreso, no hay brecha que declarar.
     *
     * Se usa como pregunta, nunca como etiqueta del usuario.
     */
    fun riskGap(
        tolerance: String?,
        variableCents: Long,
        incomeCents: Long,
        records: Int,
    ): String? {
        if (tolerance !in setOf("conservative", "balanced", "risk_taking")) return null
        if (records < RISK_GAP_MIN_RECORDS || incomeCents <= 0 || variableCents < 0) return null
        val ratio = variableCents.toDouble() / incomeCents
        return when {
            tolerance != "risk_taking" && ratio > RISK_GAP_OVER -> "over"
            tolerance == "risk_taking" && ratio < RISK_GAP_UNDER -> "under"
            else -> "aligned"
        }
    }
}
