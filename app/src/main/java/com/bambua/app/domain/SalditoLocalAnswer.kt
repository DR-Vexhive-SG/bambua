// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: respuestas locales para preguntas triviales (2026-12-05).
package com.bambua.app.domain

/**
 * Preguntas que el teléfono puede contestar sin gastar una consulta ni llamar al motor.
 *
 * MEDIDO 2026-12-05: «¿cuánto tengo?» gastó una de las dos consultas diarias para devolver un dato que
 * la app ya tiene. El cupo queda para lo que necesita criterio.
 */
enum class LocalAsk { BALANCE, STREAK, END_OF_MONTH }

object SalditoLocalAnswer {

    private val endOfMonth = listOf(
        "fin de mes", "fin del mes", "me alcanza", "end of month", "fim do mês", "fim do mes",
        "fin du mois", "ende des monats", "fine mese", "月末", "월말", "月底",
        "महीने के अंत", "महीने के अंत में",
    )

    private val streak = listOf(
        "racha", "streak", "sequência", "sequencia", "série", "serie", "série de", "serie de",
        "strähne", "série de jours", "連続", "연속", "连续", "लगातार",
    )

    private val balance = listOf(
        "cuanto tengo", "cuánto tengo", "cuanta plata", "cuánta plata", "mi saldo", "saldo",
        "how much do i have", "my balance", "quanto tenho", "meu saldo", "combien", "mon solde",
        "wie viel", "mein kontostand", "quanto ho", "いくら", "얼마", "多少钱", "कितना",
    )

    /**
     * Devuelve la pregunta trivial, o `null` si necesita al motor. Si el texto trae cifras se deja
     * pasar: «pagué 50.000, ¿cuánto tengo?» no es una pregunta trivial.
     */
    fun of(text: String): LocalAsk? {
        val t = text.lowercase().trim()
        if (t.isEmpty() || t.any { it.isDigit() }) return null
        return when {
            endOfMonth.any { t.contains(it) } -> LocalAsk.END_OF_MONTH
            streak.any { t.contains(it) } -> LocalAsk.STREAK
            t.length <= 40 && balance.any { t.contains(it) } -> LocalAsk.BALANCE
            else -> null
        }
    }
}
