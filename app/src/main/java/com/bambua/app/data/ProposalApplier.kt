// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: aplicador local del protocolo Saldito (D7, sin red).
// Convierte una Proposal ya validada en escrituras del Repository. Nada sale del teléfono.
package com.bambua.app.data

import android.content.Context
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.CardMath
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
import com.bambua.app.domain.ProposalValidator
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.Rejection
import com.bambua.app.domain.SalditoOp
import com.bambua.app.domain.Snapshot
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Un solo candado para el camino de escritura: dos toques concurrentes (o un undo mientras se aplica)
 * no pueden leer el registro a la vez y escribir dos veces. La UI también bloquea el botón, pero la
 * garantía de dinero no puede depender de que la pantalla se redibuje a tiempo.
 */
internal val SalditoApplyMutex = Mutex()

/**
 * Aplica una propuesta del motor a los datos locales. Es el último tramo del flujo de
 * `ARQUITECTURA-SALDITO.md` §5: validar → confirmar (UI) → escribir.
 *
 * Garantías:
 * - **Valida otra vez** antes de escribir, con la foto fresca del teléfono: lo que el motor vio puede
 *   haber cambiado entre la propuesta y la confirmación.
 * - **Atómico**: las ops aceptadas entran todas o ninguna. Si una escritura falla, la transacción
 *   revierte y no queda media propuesta aplicada.
 * - **Parcial explícito**: si el validador descarta una op, las demás se aplican y la descartada se
 *   devuelve con su motivo (la UI lo muestra; nunca se "arregla" sola).
 * - **Sin red**: no importa nada del paquete de red ni escribe fuera de Room.
 */
class ProposalApplier(
    private val repo: FinanceRepository,
    private val clock: () -> LocalDate = LocalDate::now,
    /** Si viene, la propuesta se aplica una sola vez y queda registrada para «Deshacer». */
    private val ctx: Context? = null,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {

    data class Outcome(
        val proposalId: String,
        /** Ids de las ops que se escribieron, en orden. */
        val applied: List<String>,
        /** Id de la entidad escrita por op (movimiento, meta, deuda, tarjeta), cuando aplica. */
        val written: Map<String, Long>,
        val rejected: List<Rejection>,
        val proposalRejected: RejectReason? = null,
        /** La misma propuesta ya se había aplicado en este teléfono: no se escribió nada. */
        val alreadyApplied: Boolean = false,
        /** La tanda se puede deshacer con [SalditoUndo]. */
        val undoable: Boolean = false,
    ) {
        val appliedCount: Int get() = applied.size
        val didWrite: Boolean get() = applied.isNotEmpty()
    }

    suspend fun apply(proposal: Proposal): Outcome = SalditoApplyMutex.withLock { applyLocked(proposal) }

    private suspend fun applyLocked(proposal: Proposal): Outcome {
        // Idempotencia: un reintento o un doble toque que llegue hasta acá no duplica el gasto.
        if (ctx != null && repo.wasSalditoApplied(proposal.proposalId)) {
            return Outcome(proposal.proposalId, emptyList(), emptyMap(), emptyList(), alreadyApplied = true)
        }
        // La propuesta tiene que ser de la sesión activa y su nonce no puede estar vencido. El servidor
        // ya validó el nonce al emitirla; esta es la segunda mitad, en el teléfono, antes de escribir.
        if (ctx != null) {
            nonceProblem(proposal)?.let { reason ->
                return Outcome(proposal.proposalId, emptyList(), emptyMap(), emptyList(), proposalRejected = reason)
            }
        }
        val today = clock()
        val snapshot = repo.loadOnce()
        val result = ProposalValidator(Ledger(snapshot, today)).validate(proposal)

        if (result.proposalRejected != null) {
            return Outcome(proposal.proposalId, emptyList(), emptyMap(), result.rejected, result.proposalRejected)
        }
        if (result.accepted.isEmpty()) {
            return Outcome(proposal.proposalId, emptyList(), emptyMap(), result.rejected)
        }
        // Idempotencia por op: si otra propuesta repite una op ya escrita, esa op no se escribe otra vez.
        val pending = result.accepted.filterNot { ctx != null && repo.wasSalditoOpApplied(it.id) }
        if (pending.isEmpty()) {
            return Outcome(proposal.proposalId, emptyList(), emptyMap(), result.rejected, alreadyApplied = true)
        }

        val applied = ArrayList<String>(pending.size)
        val written = LinkedHashMap<String, Long>()
        var undoable = false
        repo.inTransaction {
            for (op in pending) {
                val id = write(op, snapshot, today)
                applied += op.id
                if (id != null) written[op.id] = id
            }
            if (ctx != null) {
                // Solo es reversible una tanda que creó movimientos: editar, borrar, presupuestar o pagar
                // tarjeta no se deshace borrando filas.
                undoable = pending.all {
                    it is OpAddTransaction || it is OpTransfer || it is OpGoalContribution
                } && written.size == applied.size
                // Misma transacción que los asientos: si el proceso muere antes de confirmar, no queda
                // ni el asiento ni la marca; si confirma, quedan los dos. Nunca uno sin el otro.
                repo.recordSalditoApply(
                    proposal.proposalId, applied, written.values.toList(), undoable,
                )
            }
        }
        return Outcome(proposal.proposalId, applied, written, result.rejected, undoable = undoable)
    }

    /** Nonce ausente, vencido o de otra sesión: `null` sólo si la propuesta es aplicable. */
    private fun nonceProblem(p: Proposal): RejectReason? {
        val active = ctx?.let { SalditoSessionStore.current(it) } ?: return RejectReason.NONCE_SESSION_MISMATCH
        if (p.nonce.isNullOrBlank() || p.sessionId.isNullOrBlank() || p.nonceExpiresAt == null) {
            return RejectReason.NONCE_MISSING
        }
        if (p.nonceExpiresAt <= nowMs()) return RejectReason.NONCE_EXPIRED
        if (active.sessionId != p.sessionId || active.nonce != p.nonce) {
            return RejectReason.NONCE_SESSION_MISMATCH
        }
        return null
    }

    /** Escribe una op y devuelve el id de la entidad tocada (`null` si fue un borrado o un ajuste sin id). */
    private suspend fun write(op: SalditoOp, s: Snapshot, today: LocalDate): Long? = when (op) {
        is OpAddTransaction -> writeAdd(op, s)
        is OpTransfer -> repo.saveTx(
            Tx(
                type = TxType.TRANSFER, amount = op.amountCents, date = op.date,
                description = op.description, accountId = op.fromAccountId,
                toAccountId = op.toAccountId, note = op.note.orEmpty(),
            ),
        )
        is OpGoalContribution -> repo.saveTx(
            Tx(
                type = if (op.direction == GoalDirection.IN) TxType.GOAL_IN else TxType.GOAL_OUT,
                amount = op.amountCents, date = op.date, description = op.description,
                accountId = op.accountId, goalId = op.goalId,
            ),
        )
        is OpSetBudget -> {
            repo.saveBudget(op.categoryId, op.limitCents)
            null
        }
        is OpAdjustGoal -> {
            val goal = s.goals.firstOrNull { it.id == op.goalId }
            if (goal == null) null
            else repo.saveGoal(goal.copy(target = op.targetCents ?: goal.target, deadline = op.deadline ?: goal.deadline))
        }
        is OpEditTransaction -> {
            val tx = repo.txById(op.txId)
            if (tx == null) null
            else repo.updateTx(
                tx.copy(
                    amount = op.amountCents ?: tx.amount,
                    date = op.date ?: tx.date,
                    description = op.txDescription ?: tx.description,
                    categoryId = op.categoryId ?: tx.categoryId,
                    accountId = op.accountId ?: tx.accountId,
                    cardId = op.cardId ?: tx.cardId,
                    note = op.note ?: tx.note,
                ),
            )
        }
        is OpDeleteTransaction -> {
            repo.txById(op.txId)?.let { repo.deleteTx(it) }
            null
        }
        is OpEditDebt -> {
            val debt = s.debts.firstOrNull { it.id == op.debtId }
            if (debt == null) null
            else repo.saveDebt(
                debt.copy(
                    name = op.name ?: debt.name,
                    creditor = op.creditor ?: debt.creditor,
                    installmentAmount = op.installmentCents ?: debt.installmentAmount,
                    dueDay = op.dueDay ?: debt.dueDay,
                    deadline = op.deadline ?: debt.deadline,
                    accountId = op.accountId ?: debt.accountId,
                ),
            )
        }
        is OpDeleteDebt -> {
            s.debts.firstOrNull { it.id == op.debtId }?.let { repo.deleteDebt(it) }
            null
        }
        is OpEditCard -> {
            val card = s.cards.firstOrNull { it.id == op.cardId }
            if (card == null) null
            else repo.saveCard(
                card.copy(
                    name = op.name ?: card.name,
                    limitAmount = op.limitCents ?: card.limitAmount,
                    closingDay = op.closingDay ?: card.closingDay,
                    dueDay = op.dueDay ?: card.dueDay,
                    payAccountId = op.payAccountId ?: card.payAccountId,
                ),
            )
        }
    }

    private suspend fun writeAdd(op: OpAddTransaction, s: Snapshot): Long? {
        val card = op.cardId?.let { id -> s.cards.firstOrNull { it.id == id } }
        val base = Tx(
            type = op.txType, amount = op.amountCents, date = op.date,
            description = op.txDescription ?: op.description,
            categoryId = op.categoryId, accountId = op.accountId, cardId = op.cardId,
            debtId = op.debtId, note = op.note.orEmpty(),
        )
        return when {
            // Pago de tarjeta: el Repository ya sabe marcarlo en la factura y en la cuenta.
            op.txType == TxType.CARD_PAYMENT -> {
                val accountId = op.accountId
                if (card == null || accountId == null) {
                    null
                } else {
                    repo.payInvoice(card, CardMath.invoiceFor(card, op.date), op.amountCents, accountId, op.date)
                    null
                }
            }
            card != null -> repo.saveCardPurchase(base, card, op.installments).id
            else -> repo.saveTx(base)
        }
    }
}
