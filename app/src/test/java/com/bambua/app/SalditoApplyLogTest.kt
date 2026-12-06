// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: la misma propuesta no se aplica dos veces y se puede deshacer.
package com.bambua.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.ProposalApplier
import com.bambua.app.data.SalditoUndo
import com.bambua.app.data.SalditoSessionStore
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.CreditCard
import com.bambua.app.data.db.Goal
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.GoalDirection
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.OpGoalContribution
import com.bambua.app.domain.OpSetBudget
import com.bambua.app.domain.OpTransfer
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.SalditoOp
import com.bambua.app.domain.Snapshot
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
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
    private var banco = 0L
    private var comida = 0L
    private var visa = 0L
    private var viaje = 0L

    @Before fun setUp() {
        SalditoSessionStore.remember(ctx, "session-test", "nonce-test", Long.MAX_VALUE)
        runBlocking {
            c = AppContainer(ApplicationProvider.getApplicationContext())
            c.repo.clearSalditoApplyLog()
            c.repo.ensureSeeded()
            acc = c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
            banco = c.repo.saveAccount(Account(name = "Banco", initialBalance = 100_000, color = 0))
            comida = c.repo.saveCategory(Category(name = "Comida", kind = CategoryKind.EXPENSE, icon = "more", color = 0))
            visa = c.repo.saveCard(
                CreditCard(name = "Visa", limitAmount = 1_000_000, closingDay = 15, dueDay = 25, color = 0, payAccountId = acc),
            )
            viaje = c.repo.saveGoal(Goal(name = "Viaje", target = 1_000_000, color = 0))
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

    private fun prop(id: String, ops: List<SalditoOp>) = Proposal(
        id, ops,
        nonce = "nonce-test",
        nonceExpiresAt = Long.MAX_VALUE,
        sessionId = "session-test",
    )

    @Test fun laMismaPropuestaNoSeAplicaDosVeces() = runBlocking {
        val p = prop("prop-idem-0001", listOf(alta()))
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

    @Test fun replayTrasRecrearElProcesoNoDuplica() = runBlocking {
        val p = prop("prop-reinicio-1", listOf(alta(id = "op-reinicio-1")))
        applier().apply(p)
        val trasPrimera = snap()

        // Simula el corte entre aplicar y registrar: se tira el proceso y también el viejo registro
        // en SharedPreferences. La marca tiene que sobrevivir porque está en la misma transacción de Room.
        ctx.getSharedPreferences("bambua_saldito_apply", Context.MODE_PRIVATE).edit().clear().commit()
        c.appScope.cancel()
        c.db.close()
        c = AppContainer(ApplicationProvider.getApplicationContext())
        c.repo.ensureSeeded()

        val replay = ProposalApplier(c.repo, { today }, ctx).apply(p)
        assertTrue("el proceso nuevo reconoce la propuesta", replay.alreadyApplied)
        assertEquals(0, replay.appliedCount)
        assertEquals("saldo, movimientos y refs idénticos", trasPrimera, snap())
        assertTrue(c.repo.wasSalditoApplied(p.proposalId))
    }

    @Test fun deshacerTrasRecrearElProcesoSigueSiendoAtomico() = runBlocking {
        val antes = snap()
        applier().apply(prop("prop-reinicio-undo", listOf(alta(id = "op-reinicio-undo"))))
        c.appScope.cancel()
        c.db.close()
        c = AppContainer(ApplicationProvider.getApplicationContext())
        c.repo.ensureSeeded()

        assertTrue(SalditoUndo.undo(c.repo))
        assertEquals(antes, snap())
        assertFalse(SalditoUndo.undo(c.repo))
    }

    @Test fun dosToquesConcurrentesEscribenUnaSolaVez() = runBlocking {
        val p = prop("prop-concurrente-1", listOf(alta(id = "op-concurrente-1")))
        val outcomes = coroutineScope {
            (1..8).map { async(Dispatchers.Default) { applier().apply(p) } }.awaitAll()
        }
        assertEquals("una sola llamada escribe", 1, outcomes.count { it.appliedCount == 1 })
        assertEquals("las demás reconocen el replay", 7, outcomes.count { it.alreadyApplied })
        assertEquals(1, snap().txs.count { it.amount == 23_000L })
    }

    @Test fun unaOpRepetidaEnOtraPropuestaTampocoSeEscribeDosVeces() = runBlocking {
        val op = alta(id = "op-compartida-1")
        assertEquals(1, applier().apply(prop("prop-op-a", listOf(op))).appliedCount)
        val otra = applier().apply(prop("prop-op-b", listOf(op)))
        assertTrue(otra.alreadyApplied)
        assertEquals(0, otra.appliedCount)
        assertEquals(1, snap().txs.count { it.amount == 23_000L })
    }

    @Test fun nonceAusenteVencidoODeOtraSesionSeRechazaSinEscribir() = runBlocking {
        val base = prop("prop-nonce-1", listOf(alta(id = "op-nonce-1")))
        val antes = snap().txs.size

        val sin = applier().apply(base.copy(nonce = null))
        assertEquals(RejectReason.NONCE_MISSING, sin.proposalRejected)
        val vencido = applier().apply(base.copy(nonceExpiresAt = 0L))
        assertEquals(RejectReason.NONCE_EXPIRED, vencido.proposalRejected)
        val ajeno = applier().apply(base.copy(sessionId = "otra-sesion"))
        assertEquals(RejectReason.NONCE_SESSION_MISMATCH, ajeno.proposalRejected)

        assertEquals("ninguna propuesta inválida tocó la base", antes, snap().txs.size)
    }

    @Test fun deshacerBorraLosMovimientosDeLaTanda() = runBlocking {
        val antes = Ledger(snap(), today).balance(acc)
        applier().apply(prop("prop-undo-0001", listOf(alta())))
        assertTrue(Ledger(snap(), today).balance(acc) < antes)

        assertTrue(SalditoUndo.undo(c.repo))
        assertEquals(antes, Ledger(snap(), today).balance(acc))
        assertNull("ya no se ofrece deshacer", c.repo.lastSalditoApply())
        assertFalse("la propuesta puede volver a pedirse", c.repo.wasSalditoApplied("prop-undo-0001"))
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
        val tanda = prop(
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

        assertTrue(SalditoUndo.undo(c.repo))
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

    @Test fun deshacerDevuelveElSnapshotExactoYElSegundoNoRevierteElAnterior() = runBlocking {
        val antesA = snap()
        applier().apply(prop("prop-lote-a", listOf(alta(id = "op-lote-a", amount = 23_000))))
        val trasA = snap()
        applier().apply(prop("prop-lote-b", listOf(alta(id = "op-lote-b", amount = 31_000))))

        assertTrue(SalditoUndo.undo(c.repo))
        assertEquals("vuelve exactamente al estado previo al último lote", trasA, snap())
        assertFalse("un segundo undo no revierte el lote A", SalditoUndo.undo(c.repo))
        assertEquals(trasA, snap())
        assertTrue("A sigue aplicado", c.repo.wasSalditoApplied("prop-lote-a"))
        assertFalse("B ya no está aplicado", c.repo.wasSalditoApplied("prop-lote-b"))
    }

    @Test fun deshacerUnaCompraEnCuotasBorraTodoElGrupo() = runBlocking {
        val p = prop(
            "prop-cuotas-1",
            listOf(
                OpAddTransaction(
                    id = "op-cuotas-1", description = "Compra en cuotas", txType = TxType.EXPENSE,
                    amountCents = 10_000, date = today, categoryId = comida, cardId = visa, installments = 3,
                ),
            ),
        )
        applier().apply(p)
        assertEquals(3, snap().txs.count { it.installmentGroup != null })
        assertTrue(SalditoUndo.undo(c.repo))
        assertEquals(0, snap().txs.count { it.installmentGroup != null })
        assertEquals(0L, Ledger(snap(), today).cardOutstanding(visa))
    }

    @Test fun deshacerTransferenciaYAporteRestauraSaldosYRefs() = runBlocking {
        val antes = snap()
        val p = prop(
            "prop-movimientos-1",
            listOf(
                OpTransfer(
                    id = "op-trf-1", description = "Pasar al banco", amountCents = 50_000,
                    date = today, fromAccountId = acc, toAccountId = banco,
                ),
                OpGoalContribution(
                    id = "op-goal-1", description = "Guardar", goalId = viaje, accountId = acc,
                    amountCents = 20_000, direction = GoalDirection.IN, date = today,
                ),
            ),
        )
        applier().apply(p)
        assertTrue(SalditoUndo.undo(c.repo))
        assertEquals("saldos, movimientos y refs vuelven al estado previo", antes, snap())
    }

    @Test fun unaTandaConPresupuestoNoSeOfreceParaDeshacer() = runBlocking {
        applier().apply(
            prop(
                "prop-budget-01",
                listOf(OpSetBudget(id = "op-bud-0001", description = "Comida", categoryId = comida, limitCents = 300_000)),
            ),
        )
        val last = c.repo.lastSalditoApply()
        assertTrue(last != null && !last.undoable)
        assertFalse(SalditoUndo.undo(c.repo))
    }

    @Test fun sinNadaAplicadoDeshacerNoHaceNada() = runBlocking {
        assertFalse(SalditoUndo.undo(c.repo))
    }
}
