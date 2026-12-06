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
import com.bambua.app.data.db.Tx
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
        val libro = snap().txs
        val cuentas = snap().accounts

        val second = applier().apply(p)
        assertTrue("se reconoce como ya aplicada", second.alreadyApplied)
        assertEquals(0, second.appliedCount)
        assertEquals("el saldo no se movió dos veces", saldo, Ledger(snap(), today).balance(acc))
        assertEquals("el libro quedó idéntico", libro, snap().txs)
        assertEquals("las cuentas quedaron idénticas", cuentas, snap().accounts)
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

    @Test fun deshacerRevierteSoloElUltimoLoteYDejaElRestoIntacto() = runBlocking {
        // Un movimiento anterior a la tanda y otro posterior: ninguno de los dos se toca.
        c.repo.saveTx(
            Tx(
                type = TxType.EXPENSE, amount = 111_000, date = today.minusDays(2),
                description = "antes", accountId = acc,
            ),
        )
        val antes = snap()
        val tanda = Proposal(
            "prop-undo-0002",
            listOf(alta(id = "op-add-0002", amount = 23_000), alta(id = "op-add-0003", amount = 31_000)),
        )
        val aplicada = applier().apply(tanda)
        assertEquals(2, aplicada.appliedCount)
        c.repo.saveTx(
            Tx(
                type = TxType.EXPENSE, amount = 7_000, date = today,
                description = "despues", accountId = acc,
            ),
        )
        val conTodo = snap()
        assertEquals(4, conTodo.txs.size)

        assertTrue(SalditoUndo.undo(ctx, c.repo))
        val despues = snap()

        assertEquals("quedan sólo el anterior y el posterior", 2, despues.txs.size)
        assertTrue("el anterior sigue igual", despues.txs.any { it.description == "antes" && it.amount == 111_000L })
        assertTrue("el posterior sigue igual", despues.txs.any { it.description == "despues" && it.amount == 7_000L })
        assertFalse("no quedó nada de la tanda", despues.txs.any { it.amount == 23_000L || it.amount == 31_000L })
        assertEquals(
            "el saldo vuelve al de antes de la tanda, menos el movimiento posterior",
            Ledger(antes, today).balance(acc) - 7_000,
            Ledger(despues, today).balance(acc),
        )
        assertEquals("cuentas intactas", antes.accounts, despues.accounts)
        assertEquals("categorías intactas", antes.categories, despues.categories)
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
