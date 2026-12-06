// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: cierre de semana calculado en el teléfono, sin red ni cupo.
package com.bambua.app.domain

import com.bambua.app.data.db.TxType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * La semana que empieza el lunes y termina hoy, contra la semana anterior completa. Es la misma
 * cuenta que el resto de la app, mirada de a siete días: no llama al motor ni gasta consulta.
 */
data class SalditoWeek(
    val from: LocalDate,
    val to: LocalDate,
    val incomeCents: Long,
    val expenseCents: Long,
    val previousExpenseCents: Long,
    val streakDays: Int,
) {
    val balanceCents: Long get() = incomeCents - expenseCents

    /** La semana anterior tuvo gasto como para comparar. */
    val comparable: Boolean get() = previousExpenseCents > 0

    /** -1 gasta menos, 0 parecido (±10 %), 1 gasta más. */
    val trend: Int
        get() = when {
            !comparable -> 0
            expenseCents < previousExpenseCents * 9 / 10 -> -1
            expenseCents > previousExpenseCents * 11 / 10 -> 1
            else -> 0
        }
}

fun weekOf(snapshot: Snapshot, today: LocalDate): SalditoWeek {
    val from = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val previousFrom = from.minusDays(7)
    val previousTo = from.minusDays(1)
    fun sum(type: TxType, start: LocalDate, end: LocalDate): Long =
        snapshot.txs.filter { it.type == type && !it.date.isBefore(start) && !it.date.isAfter(end) }
            .sumOf { it.amount }
    return SalditoWeek(
        from = from,
        to = today,
        incomeCents = sum(TxType.INCOME, from, today),
        expenseCents = sum(TxType.EXPENSE, from, today),
        previousExpenseCents = sum(TxType.EXPENSE, previousFrom, previousTo),
        streakDays = HabitStreak.streakOf(snapshot.txs, today),
    )
}
