// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: la misma propuesta no se aplica dos veces y se puede deshacer.
package com.bambua.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.ProposalApplier
import com.bambua.app.data.SalditoApplyLog
import com.bambua.app.data.SalditoUndo
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.OpSetBudget
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.Snapshot
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Seguridad del dinero del lado del teléfono: aplicar dos veces la misma propuesta no mueve el saldo
 * dos veces, y lo aplicado se puede deshacer cuando la tanda es reversible.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoApplyLogTest {

    private lateinit var c: AppContainer
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val today: LocalDate = LocalDate.of(2026, 12, 6)
    private var acc = 0L
    private var comida = 0L

    @Before fun setUp() {
        SalditoApplyLog.clear(ctx)
        runBlocking {
            c = AppContainer(ApplicationProvider.getApplicationContext())
            c.repo.ensureSeeded()
            acc = c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
            comida = c.repo.saveCategory(Category(name = "Comida", kind = CategoryKind.EXPENSE, icon = "more", color = 0))
        }
    }

    private fun alta(id: String = "op-add-0001", amount: Long = 23_000) = OpAddTransaction(
        id = id,
        description = "Gasto de café",
        txType = TxType.EXPENSE,
        amountCents = amount,
        date = today,
        categoryId = comida,
        accountId = acc,
    )

    private fun applier() = ProposalApplier(c.repo, { today }, ctx)
    private suspend fun snap(): Snapshot = c.repo.loadOnce()

    @Test fun laMismaPropuestaNoSeAplicaDosVeces() = runBlocking {
        val p = Proposal("prop-idem-0001", listOf(alta()))
        val first = applier().apply(p)
        assertEquals(1, first.appliedCount)
        val saldo = Ledger(snap(), today).balance(acc)

        val second = applier().apply(p)
        assertTrue("se reconoce como ya aplicada", second.alreadyApplied)
        assertEquals(0, second.appliedCount)
        assertEquals("el saldo no se movió dos veces", saldo, Ledger(snap(), today).balance(acc))
        assertEquals(1, snap().txs.count { it.amount == 23_000L })
    }

    @Test fun deshacerBorraLosMovimientosDeLaTanda() = runBlocking {
        val antes = Ledger(snap(), today).balance(acc)
        applier().apply(Proposal("prop-undo-0001", listOf(alta())))
        assertTrue(Ledger(snap(), today).balance(acc) < antes)

        assertTrue(SalditoUndo.undo(ctx, c.repo))
        assertEquals(antes, Ledger(snap(), today).balance(acc))
        assertNull("ya no se ofrece deshacer", SalditoApplyLog.last(ctx))
        assertFalse("la propuesta puede volver a pedirse", SalditoApplyLog.wasApplied(ctx, "prop-undo-0001"))
    }

    @Test fun unaTandaConPresupuestoNoSeOfreceParaDeshacer() = runBlocking {
        applier().apply(
            Proposal(
                "prop-budget-01",
                listOf(OpSetBudget(id = "op-bud-0001", description = "Comida", categoryId = comida, limitCents = 300_000)),
            ),
        )
        val last = SalditoApplyLog.last(ctx)
        assertTrue(last != null && !last.undoable)
        assertFalse(SalditoUndo.undo(ctx, c.repo))
    }

    @Test fun sinNadaAplicadoDeshacerNoHaceNada() = runBlocking {
        assertFalse(SalditoUndo.undo(ctx, c.repo))
    }
}
