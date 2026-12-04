// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests de umbral del validador del protocolo Saldito (D7).
package com.bambua.app

import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Budget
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
import com.bambua.app.domain.Precondition
import com.bambua.app.domain.PreconditionEntity
import com.bambua.app.domain.PreconditionKind
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.ProposalValidator
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.SalditoOp
import com.bambua.app.domain.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Fronteras del validador: una por cada precondición y por cada una de las 10 ops del contrato,
 * con énfasis en las 5 destructivas de D4 (c) y su `confirmText`.
 */
class ProposalValidatorTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 4)

    /* ----------------------------- datos base ----------------------------- */

    private fun account(id: Long, balance: Long = 0, archived: Boolean = false) = Account(
        id = id, name = "Cuenta $id", initialBalance = balance, color = 0, archived = archived,
    )

    private fun card(id: Long, archived: Boolean = false) = CreditCard(
        id = id, name = "Tarjeta $id", limitAmount = 1_000_000, closingDay = 15, dueDay = 25,
        color = 0, archived = archived,
    )

    private fun category(id: Long, kind: CategoryKind = CategoryKind.EXPENSE, archived: Boolean = false) =
        Category(id = id, name = "Cat $id", kind = kind, icon = "more", color = 0, archived = archived)

    private fun goal(id: Long, archived: Boolean = false) =
        Goal(id = id, name = "Meta $id", target = 1_000_000, color = 0, archived = archived)

    private fun debt(id: Long, archived: Boolean = false) = Debt(
        id = id, name = "Deuda $id", color = 0, initialBalance = 500_000, startYm = 202612, archived = archived,
    )

    private fun snapshot(
        accounts: List<Account> = listOf(account(1, balance = 800_000), account(2, balance = 100_000)),
        cards: List<CreditCard> = listOf(card(10)),
        categories: List<Category> = listOf(category(20), category(21, CategoryKind.INCOME)),
        goals: List<Goal> = listOf(goal(30)),
        debts: List<Debt> = listOf(debt(40)),
        txs: List<Tx> = listOf(Tx(id = 50, type = TxType.EXPENSE, amount = 10_000, date = today.minusDays(1), accountId = 1)),
        budgets: List<Budget> = listOf(Budget(categoryId = 20, limitAmount = 200_000)),
    ) = Snapshot(accounts = accounts, cards = cards, categories = categories, goals = goals, debts = debts, txs = txs, budgets = budgets)

    private fun validator(s: Snapshot = snapshot()) = ProposalValidator(Ledger(s, today))

    /* ------------------------------ ops base ------------------------------ */

    private fun addExpense(id: String = "op-add-0001", amount: Long = 23_000) = OpAddTransaction(
        id = id, description = "Gasto de $23.000 en Transporte", txType = TxType.EXPENSE,
        amountCents = amount, date = today, categoryId = 20, accountId = 1,
    )

    private fun transfer(id: String = "op-trf-0001") = OpTransfer(
        id = id, description = "Transferencia al banco", amountCents = 50_000, date = today,
        fromAccountId = 1, toAccountId = 2,
    )

    private fun goalIn(id: String = "op-goal-001") = OpGoalContribution(
        id = id, description = "Guardar para el viaje", goalId = 30, accountId = 1,
        amountCents = 100_000, direction = GoalDirection.IN, date = today,
    )

    private fun setBudget(id: String = "op-bud-0001") =
        OpSetBudget(id = id, description = "Presupuesto de Transporte", categoryId = 20, limitCents = 300_000)

    private fun adjustGoal(id: String = "op-adj-0001") =
        OpAdjustGoal(id = id, description = "Meta del viaje a $1.500.000", goalId = 30, targetCents = 1_500_000)

    private fun editTx(id: String = "op-edt-0001", confirm: String? = "Vas a editar el gasto de ayer") =
        OpEditTransaction(id = id, description = "Corregir importe", confirmText = confirm, txId = 50, amountCents = 12_000)

    private fun deleteTx(id: String = "op-dtx-0001", confirm: String? = "Vas a borrar el gasto de ayer") =
        OpDeleteTransaction(id = id, description = "Borrar gasto duplicado", confirmText = confirm, txId = 50)

    private fun editDebt(id: String = "op-edb-0001", confirm: String? = "Vas a editar la deuda Moto") =
        OpEditDebt(id = id, description = "Cambiar cuota de la deuda", confirmText = confirm, debtId = 40, dueDay = 12)

    private fun deleteDebt(id: String = "op-ddb-0001", confirm: String? = "Vas a borrar la deuda Moto") =
        OpDeleteDebt(id = id, description = "Borrar deuda saldada", confirmText = confirm, debtId = 40)

    private fun editCard(id: String = "op-edc-0001", confirm: String? = "Vas a editar la tarjeta Visa") =
        OpEditCard(id = id, description = "Subir cupo de la tarjeta", confirmText = confirm, cardId = 10, limitCents = 2_000_000)

    private fun reasonOf(op: SalditoOp): RejectReason? = validator().check(op)?.reason

    /* --------------------------- propuesta completa ------------------------ */

    @Test fun propuestaValidaSeAceptaCompleta() {
        val r = validator().validate(Proposal("prop-0001", listOf(addExpense(), transfer())))
        assertNull(r.proposalRejected)
        assertTrue(r.isFullyAccepted)
        assertEquals(2, r.accepted.size)
    }

    @Test fun sinConfirmacionSeRechazaEntera() {
        val r = validator().validate(Proposal("prop-0002", listOf(addExpense()), requiresConfirmation = false))
        assertEquals(RejectReason.NO_CONFIRMATION, r.proposalRejected)
        assertTrue(r.accepted.isEmpty())
    }

    @Test fun propuestaVaciaSeRechaza() {
        val r = validator().validate(Proposal("prop-0003", emptyList()))
        assertEquals(RejectReason.EMPTY_PROPOSAL, r.proposalRejected)
    }

    @Test fun cincoOpsEsElMaximo() {
        val cinco = (1..5).map { addExpense("op-max-000$it") }
        assertEquals(5, validator().validate(Proposal("prop-0004", cinco)).accepted.size)
        val seis = (1..6).map { addExpense("op-over-00$it") }
        assertEquals(RejectReason.TOO_MANY_OPS, validator().validate(Proposal("prop-0005", seis)).proposalRejected)
    }

    @Test fun idsDuplicadosSeDescartan() {
        val r = validator().validate(Proposal("prop-0006", listOf(addExpense("op-dup-0001"), transfer("op-dup-0001"))))
        assertEquals(1, r.accepted.size)
        assertEquals(RejectReason.DUPLICATE_ID, r.rejected.single().reason)
    }

    @Test fun idVacioOCortoSeRechaza() {
        assertEquals(RejectReason.SHORT_ID, reasonOf(addExpense("op-1")))
        assertEquals(RejectReason.BLANK_ID, reasonOf(addExpense("   ")))
    }

    @Test fun lasOpsAceptadasConservanElOrden() {
        val ops = listOf(transfer(), addExpense(), setBudget())
        assertEquals(
            listOf("op-trf-0001", "op-add-0001", "op-bud-0001"),
            validator().validate(Proposal("prop-0007", ops)).accepted.map { it.id },
        )
    }

    /* ------------------------------- importes ----------------------------- */

    @Test fun importeCeroONegativoSeRechaza() {
        assertEquals(RejectReason.AMOUNT_NOT_POSITIVE, reasonOf(addExpense(amount = 0)))
        assertEquals(RejectReason.AMOUNT_NOT_POSITIVE, reasonOf(addExpense(amount = -1)))
    }

    @Test fun importeSobreElTechoSeRechaza() {
        assertNull(reasonOf(addExpense(amount = ProposalValidator.MAX_CENTS)))
        assertEquals(RejectReason.AMOUNT_TOO_LARGE, reasonOf(addExpense(amount = ProposalValidator.MAX_CENTS + 1)))
    }

    /* -------------------------------- fechas ------------------------------ */

    @Test fun fechaAntesDe2000SeRechaza() {
        val op = addExpense().copy(date = LocalDate.of(1999, 12, 31))
        assertEquals(RejectReason.INVALID_DATE, reasonOf(op))
    }

    @Test fun fechaMuyFuturaSeRechaza() {
        val ok = addExpense().copy(date = today.plusDays(ProposalValidator.MAX_FUTURE_DAYS))
        assertNull(reasonOf(ok))
        val mal = addExpense().copy(date = today.plusDays(ProposalValidator.MAX_FUTURE_DAYS + 1))
        assertEquals(RejectReason.INVALID_DATE, reasonOf(mal))
    }

    /* ---------------------------- entidades ------------------------------- */

    @Test fun cuentaArchivadaSeRechaza() {
        val v = validator(snapshot(accounts = listOf(account(1, balance = 800_000, archived = true), account(2))))
        assertEquals(RejectReason.UNKNOWN_ACCOUNT, v.check(addExpense())?.reason)
    }

    @Test fun tarjetaDesconocidaSeRechaza() {
        val op = addExpense().copy(cardId = 999, accountId = null)
        assertEquals(RejectReason.UNKNOWN_CARD, reasonOf(op))
    }

    @Test fun categoriaArchivadaSeRechaza() {
        val s = snapshot(categories = listOf(category(20, archived = true), category(21, CategoryKind.INCOME)))
        assertEquals(RejectReason.UNKNOWN_CATEGORY, validator(s).check(addExpense())?.reason)
    }

    @Test fun metaDeudaYMovimientoInexistentesSeRechazan() {
        assertEquals(RejectReason.UNKNOWN_GOAL, reasonOf(goalIn().copy(goalId = 999)))
        assertEquals(RejectReason.UNKNOWN_DEBT, reasonOf(deleteDebt().copy(debtId = 999)))
        assertEquals(RejectReason.UNKNOWN_TX, reasonOf(deleteTx().copy(txId = 999)))
    }

    /* ---------------------------- add_transaction -------------------------- */

    @Test fun ingresoRequiereCuenta() {
        val op = addExpense().copy(txType = TxType.INCOME, accountId = null, cardId = null)
        assertEquals(RejectReason.MISSING_FIELD, reasonOf(op))
    }

    @Test fun gastoDebeTenerCuentaOTarjeta() {
        val op = addExpense().copy(accountId = null, cardId = null)
        assertEquals(RejectReason.MISSING_FIELD, reasonOf(op))
    }

    @Test fun pagoDeTarjetaRequiereTarjeta() {
        val op = addExpense().copy(txType = TxType.CARD_PAYMENT, cardId = null)
        assertEquals(RejectReason.MISSING_FIELD, reasonOf(op))
    }

    @Test fun cuotasFueraDeRangoOsinTarjetaSeRechazan() {
        assertEquals(RejectReason.INVALID_INSTALLMENTS, reasonOf(addExpense().copy(cardId = 10, installments = 49)))
        assertEquals(RejectReason.INVALID_INSTALLMENTS, reasonOf(addExpense().copy(installments = 3)))
        assertNull(reasonOf(addExpense().copy(cardId = 10, installments = 12, accountId = null)))
    }

    @Test fun transferenciaYMetasNoValenComoAdd() {
        assertEquals(RejectReason.INVALID_TX_TYPE, reasonOf(addExpense().copy(txType = TxType.TRANSFER)))
        assertEquals(RejectReason.INVALID_TX_TYPE, reasonOf(addExpense().copy(txType = TxType.GOAL_IN)))
    }

    /* -------------------------------- transfer ----------------------------- */

    @Test fun transferenciaAMismaCuentaSeRechaza() {
        assertEquals(RejectReason.SAME_ACCOUNT, reasonOf(transfer().copy(toAccountId = 1)))
    }

    @Test fun transferenciaACuentaArchivadaSeRechaza() {
        val s = snapshot(accounts = listOf(account(1, balance = 800_000), account(2, archived = true)))
        assertEquals(RejectReason.UNKNOWN_ACCOUNT, validator(s).check(transfer())?.reason)
    }

    /* ---------------------------- goal_contribution ------------------------ */

    @Test fun contribucionAMetaAceptaLasDosDirecciones() {
        assertNull(reasonOf(goalIn()))
        assertNull(reasonOf(goalIn().copy(direction = GoalDirection.OUT, id = "op-goal-002")))
    }

    @Test fun contribucionAMetaArchivadaSeRechaza() {
        val s = snapshot(goals = listOf(goal(30, archived = true)))
        assertEquals(RejectReason.UNKNOWN_GOAL, validator(s).check(goalIn())?.reason)
    }

    /* -------------------------------- set_budget --------------------------- */

    @Test fun presupuestoEnCategoriaDeIngresoSeRechaza() {
        assertEquals(RejectReason.CATEGORY_NOT_EXPENSE, reasonOf(setBudget().copy(categoryId = 21)))
    }

    @Test fun presupuestoConLimiteCeroSeRechaza() {
        assertEquals(RejectReason.AMOUNT_NOT_POSITIVE, reasonOf(setBudget().copy(limitCents = 0)))
    }

    /* -------------------------------- adjust_goal -------------------------- */

    @Test fun ajusteDeMetaSinCambiosSeRechaza() {
        assertEquals(RejectReason.NOTHING_TO_EDIT, reasonOf(adjustGoal().copy(targetCents = null, deadline = null)))
    }

    @Test fun ajusteDeMetaConFechaAcepta() {
        assertNull(reasonOf(adjustGoal().copy(targetCents = null, deadline = today.plusMonths(6))))
    }

    /* --------------------------- ops destructivas -------------------------- */

    @Test fun destructivaSinConfirmTextSeRechaza() {
        assertEquals(RejectReason.MISSING_CONFIRM_TEXT, reasonOf(deleteTx(confirm = null)))
        assertEquals(RejectReason.MISSING_CONFIRM_TEXT, reasonOf(deleteDebt(confirm = "   ")))
        assertEquals(RejectReason.MISSING_CONFIRM_TEXT, reasonOf(editCard(confirm = null)))
    }

    @Test fun destructivaConConfirmTextCortoSeRechaza() {
        assertEquals(RejectReason.CONFIRM_TEXT_TOO_SHORT, reasonOf(deleteTx(confirm = "sí")))
        assertNull(reasonOf(deleteTx(confirm = "Vas a borrar el gasto")))
    }

    @Test fun todasLasDestructivasExigenConfirmacion() {
        // Las 5 que el contrato marca destructivas (required: confirmText en el YAML).
        val destructivas: List<SalditoOp> = listOf(editTx(), deleteTx(), editDebt(), deleteDebt(), editCard())
        destructivas.forEach { op ->
            assertTrue("debe ser destructiva: ${op.id}", op.destructive)
            assertEquals(RejectReason.MISSING_CONFIRM_TEXT, reasonOf(op.copyForTest(confirmText = null)))
        }
    }

    @Test fun edicionDeMovimientoSinCambiosSeRechaza() {
        val op = editTx().copy(amountCents = null)
        assertEquals(RejectReason.NOTHING_TO_EDIT, reasonOf(op))
    }

    @Test fun edicionDeDeudaConDiaInvalidoSeRechaza() {
        assertEquals(RejectReason.INVALID_DAY, reasonOf(editDebt().copy(dueDay = 32)))
        assertEquals(RejectReason.INVALID_DAY, reasonOf(editDebt().copy(dueDay = 0)))
    }

    @Test fun edicionDeTarjetaConDiaInvalidoSeRechaza() {
        assertEquals(RejectReason.INVALID_DAY, reasonOf(editCard().copy(dueDay = 31 + 1)))
        assertNull(reasonOf(editCard().copy(closingDay = 31, dueDay = 31)))
    }

    @Test fun edicionesValidasSeAceptan() {
        assertNull(reasonOf(editTx()))
        assertNull(reasonOf(editDebt()))
        assertNull(reasonOf(editCard()))
        assertNull(reasonOf(deleteTx()))
        assertNull(reasonOf(deleteDebt()))
    }

    @Test fun borrarDeudaArchivadaSeRechaza() {
        val s = snapshot(debts = listOf(debt(40, archived = true)))
        assertEquals(RejectReason.UNKNOWN_DEBT, validator(s).check(deleteDebt())?.reason)
    }

    /* ----------------------------- precondiciones -------------------------- */

    @Test fun precondicionDeSaldoSeCumpleYSeIncumple() {
        val p = Precondition(PreconditionKind.BALANCE_AT_LEAST, PreconditionEntity.ACCOUNT, ref = 1, cents = 500_000)
        assertNull(reasonOf(addExpense().copy(precondition = p)))
        // 800.000 de saldo inicial contra 900.000 exigidos: falla.
        val caro = addExpense().copy(precondition = p.copy(cents = 900_000))
        assertEquals(RejectReason.PRECONDITION_FAILED, reasonOf(caro))
    }

    @Test fun precondicionDeFechaNoFutura() {
        val p = Precondition(PreconditionKind.DATE_NOT_FUTURE)
        assertNull(reasonOf(addExpense().copy(precondition = p)))
        val futuro = addExpense().copy(date = today.plusDays(1), precondition = p)
        assertEquals(RejectReason.PRECONDITION_FAILED, reasonOf(futuro))
    }

    @Test fun precondicionDeVentanaDeDias() {
        val p = Precondition(PreconditionKind.DATE_WITHIN_DAYS, days = 7)
        assertNull(reasonOf(addExpense().copy(precondition = p)))
        val viejo = addExpense().copy(date = today.minusDays(8), precondition = p)
        assertEquals(RejectReason.PRECONDITION_FAILED, reasonOf(viejo))
    }

    @Test fun precondicionDeImporteTope() {
        val p = Precondition(PreconditionKind.AMOUNT_AT_MOST, cents = 20_000)
        assertEquals(RejectReason.PRECONDITION_FAILED, reasonOf(addExpense(amount = 23_000).copy(precondition = p)))
        assertNull(reasonOf(addExpense(amount = 20_000).copy(precondition = p)))
    }

    @Test fun precondicionDeEntidadYPresupuesto() {
        val existe = Precondition(PreconditionKind.ENTITY_EXISTS, PreconditionEntity.GOAL, ref = 30)
        assertNull(reasonOf(goalIn().copy(precondition = existe)))
        val noExiste = goalIn().copy(precondition = existe.copy(ref = 999))
        assertEquals(RejectReason.PRECONDITION_FAILED, reasonOf(noExiste))

        val conPresupuesto = Precondition(PreconditionKind.BUDGET_FOR_CATEGORY, ref = 20)
        assertNull(reasonOf(setBudget().copy(precondition = conPresupuesto)))
        val sinPresupuesto = setBudget().copy(precondition = conPresupuesto.copy(ref = 999))
        assertEquals(RejectReason.PRECONDITION_FAILED, reasonOf(sinPresupuesto))
    }

    @Test fun precondicionDeImportePositivo() {
        val p = Precondition(PreconditionKind.AMOUNT_POSITIVE, cents = 1_000)
        assertNull(reasonOf(addExpense().copy(precondition = p)))
        val incoherente = addExpense().copy(precondition = p.copy(cents = 0))
        assertEquals(RejectReason.PRECONDITION_FAILED, reasonOf(incoherente))
    }
}

/**
 * Copia una op con otro `confirmText`. Existe porque `confirmText` solo está en las ops destructivas y
 * los tests lo necesitan de forma uniforme.
 */
private fun SalditoOp.copyForTest(confirmText: String?): SalditoOp = when (this) {
    is OpEditTransaction -> copy(confirmText = confirmText)
    is OpDeleteTransaction -> copy(confirmText = confirmText)
    is OpEditDebt -> copy(confirmText = confirmText)
    is OpDeleteDebt -> copy(confirmText = confirmText)
    is OpEditCard -> copy(confirmText = confirmText)
    else -> this
}
