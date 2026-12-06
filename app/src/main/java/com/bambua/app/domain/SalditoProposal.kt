// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: modelo del protocolo Saldito v1 (Proposal/Op/Precondition),
// espejo de saldito-protocol.v1.yaml. Sin red y sin Android: dominio puro (D7).
package com.bambua.app.domain

import com.bambua.app.data.db.TxType
import java.time.LocalDate

/**
 * Precondición cerrada del contrato. La app la evalúa **antes** de aplicar una op: si falla, la op se
 * descarta y se explica por qué — nunca se "arregla" en silencio.
 */
enum class PreconditionKind {
    ENTITY_EXISTS,
    AMOUNT_POSITIVE,
    AMOUNT_AT_MOST,
    DATE_NOT_FUTURE,
    DATE_WITHIN_DAYS,
    BALANCE_AT_LEAST,
    BUDGET_FOR_CATEGORY,
}

enum class PreconditionEntity { ACCOUNT, CARD, CATEGORY, GOAL, DEBT, BUDGET, TX }

data class Precondition(
    val kind: PreconditionKind,
    val entity: PreconditionEntity? = null,
    /** Id local de la entidad a la que se refiere (cuenta, tarjeta, categoría, meta, deuda, tx). */
    val ref: Long? = null,
    val cents: Long? = null,
    val days: Int? = null,
)

/** Dirección de una contribución a meta: guardar (GOAL_IN) o retirar (GOAL_OUT). */
enum class GoalDirection { IN, OUT }

/**
 * Operación de esquema cerrado. Cada tipo del contrato es un tipo de Kotlin: el servidor no puede
 * inventar una op nueva, y una op destructiva **no puede** fingir que no lo es (lo dice el tipo).
 */
sealed interface SalditoOp {
    val id: String
    /** Texto para el usuario, en su idioma. */
    val description: String
    /** Por qué el motor la propone. No puede introducir cifras que el teléfono no haya dado. */
    val rationale: String?
    val destructive: Boolean get() = false
    val confirmText: String? get() = null
    val precondition: Precondition? get() = null
    /** Importe implicado, para evaluar precondiciones sin conocer el tipo concreto. */
    val amountCents: Long? get() = null
    val date: LocalDate? get() = null
}

/** Alta de gasto/ingreso (incluye pago de tarjeta, aporte/rescate y préstamo recibido). */
data class OpAddTransaction(
    override val id: String,
    override val description: String,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val txType: TxType,
    override val amountCents: Long,
    override val date: LocalDate,
    val txDescription: String? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val cardId: Long? = null,
    val installments: Int = 1,
    val debtId: Long? = null,
    val note: String? = null,
) : SalditoOp

data class OpTransfer(
    override val id: String,
    override val description: String,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    override val amountCents: Long,
    override val date: LocalDate,
    val fromAccountId: Long,
    val toAccountId: Long,
    val note: String? = null,
) : SalditoOp

data class OpGoalContribution(
    override val id: String,
    override val description: String,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val goalId: Long,
    val accountId: Long? = null,
    override val amountCents: Long,
    val direction: GoalDirection,
    override val date: LocalDate,
) : SalditoOp

data class OpSetBudget(
    override val id: String,
    override val description: String,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val categoryId: Long,
    val limitCents: Long,
) : SalditoOp {
    override val amountCents: Long get() = limitCents
}

/**
 * Cambiar objetivo o fecha de una meta (no mueve dinero; eso es [OpGoalContribution]).
 * El contrato v1 NO la marca destructiva: no borra nada, y la hoja de confirmación ya muestra el
 * valor anterior y el nuevo. Las 5 destructivas reales están más abajo.
 */
data class OpAdjustGoal(
    override val id: String,
    override val description: String,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val goalId: Long,
    val targetCents: Long? = null,
    val deadline: LocalDate? = null,
) : SalditoOp

/** Edición de un movimiento existente. */
data class OpEditTransaction(
    override val id: String,
    override val description: String,
    override val confirmText: String?,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val txId: Long,
    override val amountCents: Long? = null,
    override val date: LocalDate? = null,
    val txDescription: String? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val cardId: Long? = null,
    val note: String? = null,
) : SalditoOp {
    override val destructive: Boolean get() = true
}

data class OpDeleteTransaction(
    override val id: String,
    override val description: String,
    override val confirmText: String?,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val txId: Long,
) : SalditoOp {
    override val destructive: Boolean get() = true
}

/** Edición de una deuda. Cambiar el saldo inicial no es una edición: los cargos van por ajustes. */
data class OpEditDebt(
    override val id: String,
    override val description: String,
    override val confirmText: String?,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val debtId: Long,
    val name: String? = null,
    val creditor: String? = null,
    val installmentCents: Long? = null,
    val dueDay: Int? = null,
    val deadline: LocalDate? = null,
    val accountId: Long? = null,
) : SalditoOp {
    override val destructive: Boolean get() = true
}

data class OpDeleteDebt(
    override val id: String,
    override val description: String,
    override val confirmText: String?,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val debtId: Long,
) : SalditoOp {
    override val destructive: Boolean get() = true
}

data class OpEditCard(
    override val id: String,
    override val description: String,
    override val confirmText: String?,
    override val rationale: String? = null,
    override val precondition: Precondition? = null,
    val cardId: Long,
    val name: String? = null,
    val limitCents: Long? = null,
    val closingDay: Int? = null,
    val dueDay: Int? = null,
    val payAccountId: Long? = null,
) : SalditoOp {
    override val destructive: Boolean get() = true
}

/**
 * Propuesta del motor: 0..5 ops que la app valida y el usuario confirma.
 *
 * [requiresConfirmation] existe solo para poder **rechazar** una propuesta mal formada: el motor no
 * puede pedir ejecución sin confirmación humana (el contrato lo fija en `const: true`).
 */
data class Proposal(
    val proposalId: String,
    val ops: List<SalditoOp>,
    val summary: String? = null,
    val requiresConfirmation: Boolean = true,
    /**
     * Lo que escribió el humano. El validador lo usa para comprobar que **ningún importe fue
     * inventado**: toda cifra de una op tiene que aparecer en este texto o en [factsCents].
     */
    val intentText: String? = null,
    /** Cifras del contexto local que el motor recibió (hechos agregados), en centavos. */
    val factsCents: List<Long> = emptyList(),
    /** Cupos que devolvió el servidor en esta misma respuesta (el día lo decide él). */
    val serverQuota: SalditoServerQuota? = null,
    /**
     * Nonce de la sesión que emitió esta propuesta. El servidor lo valida al emitirla y la app lo
     * vuelve a validar antes de escribir: sin él, vencido o de otra sesión, no se aplica nada.
     */
    val nonce: String? = null,
    val nonceExpiresAt: Long? = null,
    val sessionId: String? = null,
)

/**
 * Completa la cuenta que el motor omitió en un gasto o un ingreso, con la cuenta principal del
 * teléfono (`SalditoLocal.defaultAccountId`).
 *
 * MEDIDO 2026-12-05 con el motor real: a «gaste 23.000 en taxi» el modelo devolvió `categoryRef` y
 * **ningún** `accountRef`; el validador descartaba el gasto entero con `MISSING_FIELD` y el usuario
 * veía «Saldito propone 1 cambio · Descartadas por el validador». La cuenta no es un dato que haya
 * que inventar: es la que el usuario ya eligió como principal y la hoja de confirmación la muestra
 * antes de aplicar, así que rellenarla no oculta nada. Si no hay cuenta por defecto, la op se queda
 * como vino y el validador la rechaza con su motivo.
 */
fun Proposal.conCuentaPorDefecto(accountId: Long?): Proposal {
    if (accountId == null) return this
    var cambiada = false
    val completas = ops.map { op ->
        val hueco = op is OpAddTransaction && op.accountId == null && op.cardId == null &&
            (op.txType == TxType.EXPENSE || op.txType == TxType.INCOME)
        if (hueco) {
            cambiada = true
            (op as OpAddTransaction).copy(accountId = accountId)
        } else {
            op
        }
    }
    return if (cambiada) copy(ops = completas) else this
}
