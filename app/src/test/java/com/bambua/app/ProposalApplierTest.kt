// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests del aplicador local del protocolo Saldito (D7).
package com.bambua.app

import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.ProposalApplier
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.CreditCard
import com.bambua.app.data.db.Debt
import com.bambua.app.data.db.Goal
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.GoalDirection
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.OpAdjustGoal
import com.bambua.app.domain.OpDeleteDebt
import com.bambua.app.domain.OpDeleteTransaction
import com.bambua.app.domain.OpEditCard
import com.bambua.app.domain.OpEditDebt
import com.bambua.app.domain.OpEditTransaction
import com.bambua.app.domain.OpGoalContribution
import com.bambua.app.domain.OpSetBudget
import com.bambua.app.domain.OpTransfer
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.SalditoOp
import com.bambua.app.domain.Snapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * El último tramo del flujo: una Proposal validada se escribe en la base real (Room), sin red.
 * Cada test verifica el efecto en el `Snapshot`, no el id que devuelve la op.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class ProposalApplierTest {

    private lateinit var c: AppContainer
    private val today: LocalDate = LocalDate.of(2026, 12, 4)

    private var acc = 0L
    private var banco = 0L
    private var visa = 0L
    private var transporte = 0L
    private var viaje = 0L
    private var moto = 0L
    private var taxi = 0L

    private fun applier() = ProposalApplier(c.repo, { today })
    private suspend fun snap(): Snapshot = c.repo.loadOnce()

    @Before fun setUp() {
        runBlocking {
            c = AppContainer(ApplicationProvider.getApplicationContext())
            c.repo.ensureSeeded()
            acc = c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
            banco = c.repo.saveAccount(Account(name = "Banco", initialBalance = 100_000, color = 0))
            visa = c.repo.saveCard(
                CreditCard(name = "Visa", limitAmount = 1_000_000, closingDay = 15, dueDay = 25, color = 0, payAccountId = acc),
            )
            transporte = c.repo.saveCategory(
                Category(name = "Transporte", kind = CategoryKind.EXPENSE, icon = "more", color = 0),
            )
            viaje = c.repo.saveGoal(Goal(name = "Viaje", target = 1_000_000, color = 0))
            moto = c.repo.saveDebt(Debt(name = "Moto", color = 0, initialBalance = 500_000, startYm = 202612))
            taxi = c.repo.saveTx(
                Tx(type = TxType.EXPENSE, amount = 10_000, date = today.minusDays(1), description = "Taxi", accountId = acc),
            )
        }
    }

    /* ------------------------------ ops base ------------------------------ */

    private fun addOp(
        id: String = "op-add-0001",
        amount: Long = 23_000,
        accountId: Long? = acc,
        cardId: Long? = null,
        installments: Int = 1,
        type: TxType = TxType.EXPENSE,
    ) = OpAddTransaction(
        id = id, description = "Gasto de $23.000 en Transporte", txType = type, amountCents = amount,
        date = today, categoryId = transporte, accountId = accountId, cardId = cardId, installments = installments,
    )

    private fun transferOp(id: String = "op-trf-0001") = OpTransfer(
        id = id, description = "Pasar al banco", amountCents = 50_000, date = today,
        fromAccountId = acc, toAccountId = banco,
    )

    private fun goalOp(id: String = "op-goal-001") = OpGoalContribution(
        id = id, description = "Guardar para el viaje", goalId = viaje, accountId = acc,
        amountCents = 100_000, direction = GoalDirection.IN, date = today,
    )

    private suspend fun apply(vararg ops: SalditoOp) = applier().apply(Proposal("prop-test", ops.toList()))

    /* ------------------------------ escrituras ----------------------------- */

    @Test fun altaEnCuentaEscribeYbajaElSaldo() = runBlocking {
        val antes = Ledger(snap(), today).balance(acc)
        val out = apply(addOp())
        assertEquals(1, out.appliedCount)
        assertNotNull(out.written["op-add-0001"])
        val s = snap()
        val tx = s.txs.first { it.id == out.written["op-add-0001"] }
        assertEquals(TxType.EXPENSE, tx.type)
        assertEquals(23_000L, tx.amount)
        assertEquals(antes - 23_000L, Ledger(s, today).balance(acc))
    }

    @Test fun altaEnTarjetaEnTresCuotasCreaTresParcelas() = runBlocking {
        apply(addOp(amount = 10_000, accountId = null, cardId = visa, installments = 3))
        val parts = snap().txs.filter { it.installmentGroup != null }.sortedBy { it.installmentNumber }
        assertEquals(3, parts.size)
        assertEquals(listOf(3334L, 3333L, 3333L), parts.map { it.amount })
        assertEquals(listOf(1, 2, 3), parts.map { it.installmentNumber })
        assertEquals(10_000L, parts.sumOf { it.amount })
    }

    @Test fun pagoDeTarjetaQuedaEnLaFactura() = runBlocking {
        val out = apply(addOp(id = "op-pay-0001", amount = 40_000, type = TxType.CARD_PAYMENT, cardId = visa))
        assertEquals(1, out.appliedCount)
        val pay = snap().txs.first { it.type == TxType.CARD_PAYMENT }
        assertEquals(visa, pay.cardId)
        assertEquals(40_000L, pay.amount)
        assertEquals(-40_000L, Ledger(snap(), today).cardOutstanding(visa))
    }

    @Test fun transferenciaMueveLasDosCuentas() = runBlocking {
        val antes = Ledger(snap(), today)
        val desde = antes.balance(acc)
        val hacia = antes.balance(banco)
        apply(transferOp())
        val l = Ledger(snap(), today)
        assertEquals(desde - 50_000L, l.balance(acc))
        assertEquals(hacia + 50_000L, l.balance(banco))
    }

    @Test fun contribucionAMetaEscribeGoalin() = runBlocking {
        val antes = Ledger(snap(), today).balance(acc)
        apply(goalOp())
        val s = snap()
        val tx = s.txs.first { it.type == TxType.GOAL_IN }
        assertEquals(viaje, tx.goalId)
        assertEquals(100_000L, tx.amount)
        assertEquals(antes - 100_000L, Ledger(s, today).balance(acc))
    }

    @Test fun presupuestoSesobrescribe() = runBlocking {
        apply(OpSetBudget(id = "op-bud-0001", description = "Transporte", categoryId = transporte, limitCents = 300_000))
        assertEquals(300_000L, snap().budgets.first { it.categoryId == transporte }.limitAmount)
        apply(OpSetBudget(id = "op-bud-0002", description = "Transporte", categoryId = transporte, limitCents = 150_000))
        assertEquals(150_000L, snap().budgets.first { it.categoryId == transporte }.limitAmount)
    }

    @Test fun ajusteDeMetaCambiaElObjetivo() = runBlocking {
        apply(OpAdjustGoal(id = "op-adj-0001", description = "Nueva meta", goalId = viaje, targetCents = 1_500_000))
        assertEquals(1_500_000L, snap().goals.first { it.id == viaje }.target)
    }

    @Test fun editarYBorrarMovimiento() = runBlocking {
        val edit = OpEditTransaction(
            id = "op-edt-0001", description = "Corregir", confirmText = "Vas a editar el taxi",
            txId = taxi, amountCents = 12_000,
        )
        assertEquals(1, apply(edit).appliedCount)
        assertEquals(12_000L, c.repo.txById(taxi)?.amount)

        val del = OpDeleteTransaction(id = "op-dtx-0001", description = "Borrar", confirmText = "Vas a borrar el taxi", txId = taxi)
        assertEquals(1, apply(del).appliedCount)
        assertNull(c.repo.txById(taxi))
    }

    @Test fun editarYBorrarDeuda() = runBlocking {
        val edit = OpEditDebt(
            id = "op-edb-0001", description = "Cambiar cuota", confirmText = "Vas a editar la deuda Moto",
            debtId = moto, installmentCents = 90_000, dueDay = 12,
        )
        assertEquals(1, apply(edit).appliedCount)
        val updated = snap().debts.first { it.id == moto }
        assertEquals(90_000L, updated.installmentAmount)
        assertEquals(12, updated.dueDay)

        val del = OpDeleteDebt(id = "op-ddb-0001", description = "Borrar deuda", confirmText = "Vas a borrar la deuda Moto", debtId = moto)
        assertEquals(1, apply(del).appliedCount)
        assertTrue(snap().debts.none { it.id == moto })
    }

    @Test fun editarTarjetaCambiaElCupo() = runBlocking {
        val edit = OpEditCard(
            id = "op-edc-0001", description = "Subir cupo", confirmText = "Vas a editar la tarjeta Visa",
            cardId = visa, limitCents = 2_000_000,
        )
        assertEquals(1, apply(edit).appliedCount)
        assertEquals(2_000_000L, snap().cards.first { it.id == visa }.limitAmount)
    }

    /* ------------------------------- guardas ------------------------------- */

    @Test fun opInvalidaNoSeAplicaPeroLaValidaSi() = runBlocking {
        val out = apply(addOp(), addOp(id = "op-bad-0001", accountId = 99_999))
        assertEquals(1, out.appliedCount)
        assertEquals("op-add-0001", out.applied.single())
        assertEquals(1, out.rejected.size)
        assertEquals(RejectReason.UNKNOWN_ACCOUNT, out.rejected.single().reason)
        assertEquals(1, snap().txs.count { it.type == TxType.EXPENSE && it.amount == 23_000L })
    }

    @Test fun sinConfirmacionNoEscribeNada() = runBlocking {
        val before = snap().txs.size
        val out = applier().apply(Proposal("prop-nope", listOf(addOp()), requiresConfirmation = false))
        assertEquals(RejectReason.NO_CONFIRMATION, out.proposalRejected)
        assertTrue(!out.didWrite)
        assertEquals(before, snap().txs.size)
    }
}
