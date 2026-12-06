// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: validador estructural del protocolo Saldito (D4 c / D7).
// Dominio puro: sin Android, sin red, sin estado global. Espejo de las reglas del contrato v1.
package com.bambua.app.domain

import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Budget
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.CreditCard
import com.bambua.app.data.db.Debt
import com.bambua.app.data.db.Goal
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import java.time.LocalDate

/** Motivo de rechazo. Código estable: la UI decide por código, nunca por texto libre. */
enum class RejectReason {
    NO_CONFIRMATION,
    EMPTY_PROPOSAL,
    TOO_MANY_OPS,
    DUPLICATE_ID,
    BLANK_ID,
    SHORT_ID,
    MISSING_FIELD,
    MISSING_CONFIRM_TEXT,
    CONFIRM_TEXT_TOO_SHORT,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_TOO_LARGE,
    INVALID_DATE,
    INVALID_TX_TYPE,
    INVALID_INSTALLMENTS,
    INVALID_DAY,
    SAME_ACCOUNT,
    UNKNOWN_ACCOUNT,
    UNKNOWN_CARD,
    UNKNOWN_CATEGORY,
    UNKNOWN_GOAL,
    UNKNOWN_DEBT,
    UNKNOWN_TX,
    CATEGORY_NOT_EXPENSE,
    NOTHING_TO_EDIT,
    PRECONDITION_FAILED,
    /** La op mueve un importe que no aparece en lo que dijo el usuario ni en los hechos. */
    AMOUNT_NOT_IN_SOURCE,
    /** La propuesta no trae el nonce de la sesión que la emitió. */
    NONCE_MISSING,
    /** El nonce venció: la confirmación llegó tarde y hay que pedir una propuesta nueva. */
    NONCE_EXPIRED,
    /** El nonce pertenece a otra sesión; no se puede aplicar una propuesta vieja. */
    NONCE_SESSION_MISMATCH,
}

data class Rejection(val opId: String, val reason: RejectReason, val detail: String = "")

data class ValidationResult(
    val proposalId: String,
    val accepted: List<SalditoOp>,
    val rejected: List<Rejection>,
    /** Si no es null, la propuesta se descarta entera. */
    val proposalRejected: RejectReason? = null,
) {
    val isFullyAccepted: Boolean get() = proposalRejected == null && rejected.isEmpty()
}

/**
 * Valida una propuesta **antes** de que la UI la muestre y el usuario confirme. No escribe nada:
 * solo dice qué ops son aplicables y por qué se descartan las demás (nunca "arregla" en silencio).
 *
 * Reglas (todas con test de frontera en `ProposalValidatorTest`):
 * - máximo 5 ops, ids únicos y no cortos;
 * - ninguna propuesta sin confirmación humana;
 * - importes > 0 y bajo el techo; fechas razonables (desde 2000 hasta hoy + 366 días);
 * - entidades existentes y **no archivadas**;
 * - ops destructivas con `confirmText` obligatorio y suficientemente explícito;
 * - precondiciones del contrato evaluadas contra el Ledger local.
 */
class ProposalValidator(private val l: Ledger) {

    companion object {
        const val MAX_OPS = 5
        const val MAX_CENTS = 99_999_999_999L
        const val MIN_CONFIRM_CHARS = 8
        const val MAX_FUTURE_DAYS = 366L
        val MIN_DATE: LocalDate = LocalDate.of(2000, 1, 1)

        /** Types que este op admite; transferencias y metas tienen su propia op. */
        val ADD_TX_TYPES: Set<TxType> = setOf(
            TxType.EXPENSE, TxType.INCOME, TxType.CARD_PAYMENT,
            TxType.INVEST_IN, TxType.INVEST_OUT, TxType.DEBT_IN,
        )
    }

    private val today: LocalDate = l.today

    fun validate(proposal: Proposal): ValidationResult {
        if (!proposal.requiresConfirmation) {
            return ValidationResult(proposal.proposalId, emptyList(), emptyList(), RejectReason.NO_CONFIRMATION)
        }
        if (proposal.ops.isEmpty()) {
            return ValidationResult(proposal.proposalId, emptyList(), emptyList(), RejectReason.EMPTY_PROPOSAL)
        }
        if (proposal.ops.size > MAX_OPS) {
            return ValidationResult(proposal.proposalId, emptyList(), emptyList(), RejectReason.TOO_MANY_OPS)
        }

        val accepted = ArrayList<SalditoOp>(proposal.ops.size)
        val rejected = ArrayList<Rejection>()
        val seen = HashSet<String>()
        for (op in proposal.ops) {
            if (!seen.add(op.id)) {
                rejected += Rejection(op.id, RejectReason.DUPLICATE_ID)
                continue
            }
            val problem = check(op) ?: sourceProblem(op, proposal)
            if (problem == null) accepted += op else rejected += problem
        }
        return ValidationResult(proposal.proposalId, accepted, rejected)
    }

    /** `null` = la op es aplicable. Devuelve la primera regla que falla. */
    fun check(op: SalditoOp): Rejection? {
        if (op.id.isBlank()) return Rejection(op.id, RejectReason.BLANK_ID)
        if (op.id.length < 8) return Rejection(op.id, RejectReason.SHORT_ID)
        if (op.description.isBlank()) return Rejection(op.id, RejectReason.MISSING_FIELD, "description")

        if (op.destructive) {
            val confirm = op.confirmText?.trim().orEmpty()
            if (confirm.isEmpty()) return Rejection(op.id, RejectReason.MISSING_CONFIRM_TEXT)
            if (confirm.length < MIN_CONFIRM_CHARS) return Rejection(op.id, RejectReason.CONFIRM_TEXT_TOO_SHORT)
        }

        op.precondition?.let { p -> preconditionError(op, p)?.let { return it } }

        return when (op) {
            is OpAddTransaction -> checkAdd(op)
            is OpTransfer -> checkTransfer(op)
            is OpGoalContribution -> checkGoalContribution(op)
            is OpSetBudget -> checkSetBudget(op)
            is OpAdjustGoal -> checkAdjustGoal(op)
            is OpEditTransaction -> checkEditTransaction(op)
            is OpDeleteTransaction -> if (tx(op.txId) == null) Rejection(op.id, RejectReason.UNKNOWN_TX) else null
            is OpEditDebt -> checkEditDebt(op)
            is OpDeleteDebt -> if (activeDebt(op.debtId) == null) Rejection(op.id, RejectReason.UNKNOWN_DEBT) else null
            is OpEditCard -> checkEditCard(op)
        }
    }

    /* ------------------------- procedencia de las cifras -------------------- */

    /**
     * Regla dura (ARQUITECTURA §2): el motor **no calcula ni inventa dinero**. Si la propuesta trae la
     * intención del humano, todo importe tiene que poder rastrearse a ese texto o a los hechos que se
     * le enviaron. Si no hay fuente declarada (p. ej. la propuesta de ejemplo), no se puede comprobar y
     * se deja pasar: la regla nunca inventa un rechazo.
     */
    private fun sourceProblem(op: SalditoOp, proposal: Proposal): Rejection? {
        val amount = op.amountCents ?: return null
        val intent = proposal.intentText
        if (intent.isNullOrBlank() && proposal.factsCents.isEmpty()) return null
        val digits = intent.orEmpty().filter { it.isDigit() }
        // El humano escribe pesos ("23.000"); el protocolo manda centavos. Se acepta cualquiera de las
        // dos lecturas exactas: 2.300.000 centavos = 23.000 pesos, y 23.000 "unidades" tal cual.
        val pesos = if (amount % 100L == 0L) (amount / 100L).toString() else null
        val hay = amount.toString() in digits ||
            (pesos != null && pesos in digits) ||
            proposal.factsCents.contains(amount)
        return if (hay) null else Rejection(op.id, RejectReason.AMOUNT_NOT_IN_SOURCE, amount.toString())
    }

    /* ---------------------------- precondiciones ---------------------------- */

    private fun preconditionError(op: SalditoOp, p: Precondition): Rejection? {
        fun fail(detail: String) = Rejection(op.id, RejectReason.PRECONDITION_FAILED, detail)

        when (p.kind) {
            PreconditionKind.ENTITY_EXISTS -> {
                val entity = p.entity ?: return fail("entity")
                val ref = p.ref ?: return fail("ref")
                if (!entityExists(entity, ref)) return fail("${entity.name.lowercase()}=$ref")
            }
            PreconditionKind.AMOUNT_POSITIVE -> {
                val cents = p.cents ?: return fail("cents")
                if (cents <= 0) return fail("amount>0")
            }
            PreconditionKind.AMOUNT_AT_MOST -> {
                val max = p.cents ?: return fail("cents")
                val amount = op.amountCents ?: return fail("amount_missing")
                if (amount > max) return fail("amount<=$max")
            }
            PreconditionKind.DATE_NOT_FUTURE -> {
                val date = op.date ?: return fail("date_missing")
                if (date.isAfter(today)) return fail("date<=$today")
            }
            PreconditionKind.DATE_WITHIN_DAYS -> {
                val days = p.days ?: return fail("days")
                val date = op.date ?: return fail("date_missing")
                val floor = today.minusDays(days.toLong())
                if (date.isBefore(floor)) return fail("date>=$floor")
            }
            PreconditionKind.BALANCE_AT_LEAST -> {
                val ref = p.ref ?: return fail("ref")
                val cents = p.cents ?: return fail("cents")
                if (activeAccount(ref) == null) return fail("account=$ref")
                if (l.balance(ref) < cents) return fail("balance<${cents}")
            }
            PreconditionKind.BUDGET_FOR_CATEGORY -> {
                val ref = p.ref ?: return fail("ref")
                if (l.s.budgets.none { it.categoryId == ref }) return fail("budget=$ref")
            }
        }
        return null
    }

    private fun entityExists(entity: PreconditionEntity, ref: Long): Boolean = when (entity) {
        PreconditionEntity.ACCOUNT -> activeAccount(ref) != null
        PreconditionEntity.CARD -> activeCard(ref) != null
        PreconditionEntity.CATEGORY -> activeCategory(ref) != null
        PreconditionEntity.GOAL -> activeGoal(ref) != null
        PreconditionEntity.DEBT -> activeDebt(ref) != null
        PreconditionEntity.BUDGET -> l.s.budgets.any { it.categoryId == ref }
        PreconditionEntity.TX -> tx(ref) != null
    }

    /* ------------------------------- por op -------------------------------- */

    private fun checkAdd(op: OpAddTransaction): Rejection? {
        amountProblem(op.id, op.amountCents)?.let { return it }
        dateProblem(op.id, op.date)?.let { return it }
        if (op.txType !in ADD_TX_TYPES) return Rejection(op.id, RejectReason.INVALID_TX_TYPE, op.txType.name)
        if (op.installments !in 1..48) return Rejection(op.id, RejectReason.INVALID_INSTALLMENTS, "${op.installments}")
        if (op.installments > 1 && op.cardId == null) {
            return Rejection(op.id, RejectReason.INVALID_INSTALLMENTS, "cuotas sin tarjeta")
        }
        op.categoryId?.let { if (activeCategory(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_CATEGORY) }
        op.accountId?.let { if (activeAccount(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_ACCOUNT) }
        op.cardId?.let { if (activeCard(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_CARD) }
        op.debtId?.let { if (activeDebt(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_DEBT) }
        when (op.txType) {
            TxType.CARD_PAYMENT -> if (op.cardId == null || op.accountId == null) {
                return Rejection(op.id, RejectReason.MISSING_FIELD, "cardId+accountId")
            }
            TxType.INCOME -> if (op.accountId == null) {
                return Rejection(op.id, RejectReason.MISSING_FIELD, "accountId")
            }
            TxType.EXPENSE -> if (op.accountId == null && op.cardId == null) {
                return Rejection(op.id, RejectReason.MISSING_FIELD, "accountId|cardId")
            }
            else -> Unit
        }
        return null
    }

    private fun checkTransfer(op: OpTransfer): Rejection? {
        amountProblem(op.id, op.amountCents)?.let { return it }
        dateProblem(op.id, op.date)?.let { return it }
        if (op.fromAccountId == op.toAccountId) return Rejection(op.id, RejectReason.SAME_ACCOUNT)
        if (activeAccount(op.fromAccountId) == null) return Rejection(op.id, RejectReason.UNKNOWN_ACCOUNT, "from")
        if (activeAccount(op.toAccountId) == null) return Rejection(op.id, RejectReason.UNKNOWN_ACCOUNT, "to")
        return null
    }

    private fun checkGoalContribution(op: OpGoalContribution): Rejection? {
        amountProblem(op.id, op.amountCents)?.let { return it }
        dateProblem(op.id, op.date)?.let { return it }
        if (activeGoal(op.goalId) == null) return Rejection(op.id, RejectReason.UNKNOWN_GOAL)
        op.accountId?.let { if (activeAccount(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_ACCOUNT) }
        return null
    }

    private fun checkSetBudget(op: OpSetBudget): Rejection? {
        amountProblem(op.id, op.limitCents)?.let { return it }
        val category = activeCategory(op.categoryId) ?: return Rejection(op.id, RejectReason.UNKNOWN_CATEGORY)
        if (category.kind != CategoryKind.EXPENSE) return Rejection(op.id, RejectReason.CATEGORY_NOT_EXPENSE)
        return null
    }

    private fun checkAdjustGoal(op: OpAdjustGoal): Rejection? {
        if (activeGoal(op.goalId) == null) return Rejection(op.id, RejectReason.UNKNOWN_GOAL)
        if (op.targetCents == null && op.deadline == null) return Rejection(op.id, RejectReason.NOTHING_TO_EDIT)
        op.targetCents?.let { amountProblem(op.id, it)?.let { p -> return p } }
        op.deadline?.let { dateProblem(op.id, it)?.let { p -> return p } }
        return null
    }

    private fun checkEditTransaction(op: OpEditTransaction): Rejection? {
        if (tx(op.txId) == null) return Rejection(op.id, RejectReason.UNKNOWN_TX)
        val changes = listOfNotNull(
            op.amountCents, op.date, op.txDescription, op.categoryId, op.accountId, op.cardId, op.note,
        )
        if (changes.isEmpty()) return Rejection(op.id, RejectReason.NOTHING_TO_EDIT)
        op.amountCents?.let { amountProblem(op.id, it)?.let { p -> return p } }
        op.date?.let { dateProblem(op.id, it)?.let { p -> return p } }
        op.categoryId?.let { if (activeCategory(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_CATEGORY) }
        op.accountId?.let { if (activeAccount(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_ACCOUNT) }
        op.cardId?.let { if (activeCard(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_CARD) }
        return null
    }

    private fun checkEditDebt(op: OpEditDebt): Rejection? {
        if (activeDebt(op.debtId) == null) return Rejection(op.id, RejectReason.UNKNOWN_DEBT)
        val changes = listOfNotNull(
            op.name, op.creditor, op.installmentCents, op.dueDay, op.deadline, op.accountId,
        )
        if (changes.isEmpty()) return Rejection(op.id, RejectReason.NOTHING_TO_EDIT)
        op.installmentCents?.let { amountProblem(op.id, it)?.let { p -> return p } }
        op.dueDay?.let { if (it !in 1..31) return Rejection(op.id, RejectReason.INVALID_DAY, "$it") }
        op.deadline?.let { dateProblem(op.id, it)?.let { p -> return p } }
        op.accountId?.let { if (activeAccount(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_ACCOUNT) }
        return null
    }

    private fun checkEditCard(op: OpEditCard): Rejection? {
        if (activeCard(op.cardId) == null) return Rejection(op.id, RejectReason.UNKNOWN_CARD)
        val changes = listOfNotNull(op.name, op.limitCents, op.closingDay, op.dueDay, op.payAccountId)
        if (changes.isEmpty()) return Rejection(op.id, RejectReason.NOTHING_TO_EDIT)
        op.limitCents?.let { amountProblem(op.id, it)?.let { p -> return p } }
        op.closingDay?.let { if (it !in 1..31) return Rejection(op.id, RejectReason.INVALID_DAY, "closing=$it") }
        op.dueDay?.let { if (it !in 1..31) return Rejection(op.id, RejectReason.INVALID_DAY, "due=$it") }
        op.payAccountId?.let { if (activeAccount(it) == null) return Rejection(op.id, RejectReason.UNKNOWN_ACCOUNT) }
        return null
    }

    /* ------------------------------- ayudas -------------------------------- */

    private fun amountProblem(id: String, cents: Long): Rejection? = when {
        cents <= 0 -> Rejection(id, RejectReason.AMOUNT_NOT_POSITIVE, "$cents")
        cents > MAX_CENTS -> Rejection(id, RejectReason.AMOUNT_TOO_LARGE, "$cents")
        else -> null
    }

    private fun dateProblem(id: String, date: LocalDate): Rejection? = when {
        date.isBefore(MIN_DATE) -> Rejection(id, RejectReason.INVALID_DATE, "$date")
        date.isAfter(today.plusDays(MAX_FUTURE_DAYS)) -> Rejection(id, RejectReason.INVALID_DATE, "$date")
        else -> null
    }

    private fun account(id: Long): Account? = l.s.accounts.firstOrNull { it.id == id }
    private fun activeAccount(id: Long): Account? = account(id)?.takeIf { !it.archived }
    private fun activeCard(id: Long): CreditCard? = l.s.cards.firstOrNull { it.id == id && !it.archived }
    private fun activeCategory(id: Long): Category? = l.s.categories.firstOrNull { it.id == id && !it.archived }
    private fun activeGoal(id: Long): Goal? = l.s.goals.firstOrNull { it.id == id && !it.archived }
    private fun activeDebt(id: Long): Debt? = l.s.debts.firstOrNull { it.id == id && !it.archived }
    private fun tx(id: Long): Tx? = l.s.txs.firstOrNull { it.id == id }

    /** Presupuesto vigente de una categoría, si existe. */
    fun budgetOf(categoryId: Long): Budget? = l.s.budgets.firstOrNull { it.categoryId == categoryId }
}
