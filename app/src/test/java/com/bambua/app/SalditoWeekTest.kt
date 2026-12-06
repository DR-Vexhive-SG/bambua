// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: el cierre de semana es local y no gasta consulta.
package com.bambua.app

import com.bambua.app.domain.Snapshot
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.weekOf
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SalditoWeekTest {

    private val today = LocalDate.of(2026, 12, 7) // lunes

    private fun tx(id: Long, type: TxType, amount: Long, date: LocalDate) =
        Tx(id = id, type = type, amount = amount, date = date, accountId = 1)

    @Test
    fun `la semana empieza el lunes y compara con la anterior`() {
        val s = Snapshot(
            txs = listOf(
                tx(1, TxType.INCOME, 1_000_000, today),
                tx(2, TxType.EXPENSE, 150_000, today),
                tx(3, TxType.EXPENSE, 100_000, today.minusDays(1)),
                tx(4, TxType.EXPENSE, 500_000, today.minusDays(7)), // semana anterior
            ),
        )
        val w = weekOf(s, today)
        assertEquals(today, w.from)
        assertEquals(1_000_000, w.incomeCents)
        assertEquals(150_000, w.expenseCents)
        assertEquals(600_000, w.previousExpenseCents)
        assertEquals(850_000, w.balanceCents)
        assertEquals("gasta menos que la semana pasada", -1, w.trend)
    }

    @Test
    fun `sin semana anterior no hay tendencia`() {
        val w = weekOf(Snapshot(txs = emptyList()), today)
        assertEquals(0, w.trend)
        assertTrue(!w.comparable)
        assertEquals(0, w.incomeCents)
    }
}
