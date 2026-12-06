// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: el runway cuenta los movimientos, no solo el saldo inicial.
package com.bambua.app

import com.bambua.app.data.db.Account
import com.bambua.app.data.db.AccountType
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.SalditoMetricsCalculator
import com.bambua.app.domain.SalditoState
import com.bambua.app.domain.SalditoStateEvaluator
import com.bambua.app.domain.SalditoThresholds
import com.bambua.app.domain.Snapshot
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * MEDIDO 2026-12-05 en el teléfono: ingreso de 1.000.000, cuatro gastos de 50.000 y saldo de 800.000
 * daban `runwayMonths: 0` y «En crisis» porque el cálculo usaba sólo `initialBalance`.
 */
class SalditoMetricsCalculatorTest {

    private val today = LocalDate.of(2026, 12, 5)
    private val account = Account(
        id = 1,
        name = "Cuenta principal",
        type = AccountType.CHECKING,
        initialBalance = 0,
        color = 0,
    )

    private fun tx(id: Long, type: TxType, amount: Long) = Tx(
        id = id,
        type = type,
        amount = amount,
        date = today,
        accountId = 1,
    )

    private fun snapshot(vararg txs: Tx) = Snapshot(accounts = listOf(account), txs = txs.toList())

    @Test
    fun `el runway cuenta los movimientos y no solo el saldo inicial`() {
        val s = snapshot(
            tx(1, TxType.INCOME, 1_000_000),
            tx(2, TxType.EXPENSE, 50_000),
            tx(3, TxType.EXPENSE, 50_000),
            tx(4, TxType.EXPENSE, 50_000),
            tx(5, TxType.EXPENSE, 50_000),
        )
        val m = SalditoMetricsCalculator.of(s, today)
        assertEquals("800.000 de saldo contra 200.000 de gasto mensual", 4.0, m.runwayMonths, 0.001)
        assertEquals(800_000, m.weeklyBalance)
        assertEquals(SalditoState.SALUDABLE, SalditoStateEvaluator.evaluate(m, SalditoThresholds()))
    }

    @Test
    fun `sin movimientos el saldo inicial sigue mandando`() {
        val s = Snapshot(accounts = listOf(account.copy(initialBalance = 300_000)), txs = emptyList())
        val m = SalditoMetricsCalculator.of(s, today)
        // Sin gasto no hay meses que cubrir: runway infinito y estado PODEROSO/SALUDABLE, no CRISIS.
        assertEquals(999.0, m.runwayMonths, 0.001)
        assertEquals(0, m.weeklyBalance)
    }
}
