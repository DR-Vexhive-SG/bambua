// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: hoja de confirmación del protocolo Saldito (D7, sin red).
// Desde el 2026-12-04 muestra a qué cuenta, categoría, meta o movimiento va cada operación: el motor
// trabaja con referencias anónimas, así que el usuario ve los nombres reales antes de aceptar.
package com.bambua.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.ProposalApplier
import com.bambua.app.data.SalditoLocal
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.GoalDirection
import com.bambua.app.domain.Money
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
import com.bambua.app.domain.Rejection
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoOp
import com.bambua.app.domain.ValidationResult

/** Motivo legible de un rechazo: el importe inventado se explica en palabras, el resto por su código. */
fun motivoDeRechazo(r: Rejection): String =
    Res.s(R.string.saldito_confirmar_motivo, motivoLegible(r.reason))

/**
 * Una fila de rechazo en palabras: qué cambio era y por qué no se aplica. Antes se mostraba el
 * `op_6de4e218-…` del motor (MEDIDO en el emulador, 2026-12-05), que no le dice nada a nadie.
 */
fun filaDeRechazo(r: Rejection, ops: List<SalditoOp>): String {
    val descripcion = ops.firstOrNull { it.id == r.opId }?.description?.takeIf { it.isNotBlank() }
    return listOfNotNull(descripcion, motivoDeRechazo(r)).joinToString(" · ")
}

/**
 * El motivo en palabras del usuario. Nunca el nombre del enum: hasta el 2026-12-05 la pantalla
 * mostraba «Motivo: MISSING_FIELD», que no le dice nada a nadie (MEDIDO en el emulador).
 */
fun motivoLegible(reason: RejectReason): String = when (reason) {
    RejectReason.AMOUNT_NOT_IN_SOURCE -> R.string.saldito_motivo_importe
    RejectReason.MISSING_FIELD -> R.string.saldito_rechazo_dato_faltante
    RejectReason.MISSING_CONFIRM_TEXT, RejectReason.CONFIRM_TEXT_TOO_SHORT -> R.string.saldito_rechazo_confirmacion
    RejectReason.AMOUNT_NOT_POSITIVE, RejectReason.AMOUNT_TOO_LARGE -> R.string.saldito_rechazo_importe
    RejectReason.INVALID_DATE -> R.string.saldito_rechazo_fecha
    RejectReason.INVALID_TX_TYPE -> R.string.saldito_rechazo_tipo
    RejectReason.INVALID_INSTALLMENTS -> R.string.saldito_rechazo_cuotas
    RejectReason.INVALID_DAY -> R.string.saldito_rechazo_dia
    RejectReason.SAME_ACCOUNT -> R.string.saldito_rechazo_misma_cuenta
    RejectReason.UNKNOWN_ACCOUNT,
    RejectReason.UNKNOWN_CARD,
    RejectReason.UNKNOWN_CATEGORY,
    RejectReason.UNKNOWN_GOAL,
    RejectReason.UNKNOWN_DEBT,
    RejectReason.UNKNOWN_TX,
    -> R.string.saldito_rechazo_referencia
    RejectReason.CATEGORY_NOT_EXPENSE -> R.string.saldito_rechazo_categoria
    RejectReason.NOTHING_TO_EDIT -> R.string.saldito_rechazo_nada_que_editar
    RejectReason.PRECONDITION_FAILED -> R.string.saldito_rechazo_precondicion
    RejectReason.NO_CONFIRMATION -> R.string.saldito_rechazo_sin_confirmar
    RejectReason.EMPTY_PROPOSAL -> R.string.saldito_rechazo_vacia
    RejectReason.TOO_MANY_OPS -> R.string.saldito_rechazo_demasiadas
    RejectReason.DUPLICATE_ID, RejectReason.BLANK_ID, RejectReason.SHORT_ID -> R.string.saldito_rechazo_malformada
    RejectReason.NONCE_MISSING,
    RejectReason.NONCE_EXPIRED,
    RejectReason.NONCE_SESSION_MISMATCH,
    -> R.string.saldito_rechazo_nonce
}.let { Res.s(it) }

/**
 * Hoja de confirmación humana del protocolo (ARQUITECTURA-SALDITO.md §5): la propuesta del motor no
 * se escribe hasta que el usuario la acepta aquí. Es la **única** puerta al [ProposalApplier].
 *
 * Reglas que la UI hace cumplir (probadas en `QuickConfirmSheetTest`):
 * - cada op aceptada se ve con su texto, su tipo, su importe en la moneda del usuario y **a qué
 *   cuenta, categoría, meta, tarjeta, deuda o movimiento** va (los nombres reales del teléfono);
 * - las ops descartadas por el validador se muestran aparte, con su motivo;
 * - en las destructivas hay que **escribir** el `confirmText` exacto; hasta entonces el botón está
 *   deshabilitado;
 * - cancelar, cerrar con el gesto o tocar fuera no escribe nada: aplica solo el botón de confirmar;
 * - un toque aplica una sola vez: mientras escribe, el botón no vuelve a disparar.
 */
@Composable
fun QuickConfirmSheet(
    proposal: Proposal,
    result: ValidationResult,
    onDismiss: () -> Unit,
    onApplied: (ProposalApplier.Outcome) -> Unit,
    names: SalditoLocal.Names = SalditoLocal.Names(),
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        QuickConfirmContent(proposal, result, onCancel = onDismiss, onApplied = onApplied, names = names)
    }
}

@Composable
fun QuickConfirmContent(
    proposal: Proposal,
    result: ValidationResult,
    onCancel: () -> Unit,
    onApplied: (ProposalApplier.Outcome) -> Unit,
    names: SalditoLocal.Names = SalditoLocal.Names(),
) {
    val c = LocalContainer.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val typed = remember(result) { mutableStateMapOf<String, String>() }
    var aplicando by remember { mutableStateOf(false) }
    val destructivas = result.accepted.filter { it.destructive }
    val faltaTexto = destructivas.any { typed[it.id]?.trim() != it.confirmText?.trim() }
    val puedeAplicar = result.accepted.isNotEmpty() && !faltaTexto && !aplicando

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
    ) {
        Text(Res.s(R.string.saldito_confirmar_titulo), style = MaterialTheme.typography.titleLarge)
        Text(
            Res.s(R.string.saldito_confirmar_aviso),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )

        result.accepted.forEach { op ->
            OpRow(op, names)
        }

        if (result.rejected.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                Res.s(R.string.saldito_confirmar_rechazadas),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error,
            )
            result.rejected.forEach { r ->
                Text(
                    filaDeRechazo(r, proposal.ops),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        destructivas.forEach { op ->
            val esperado = op.confirmText.orEmpty()
            Spacer(Modifier.height(12.dp))
            Text(
                Res.s(R.string.saldito_confirmar_escribe, esperado),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            OutlinedTextField(
                value = typed[op.id].orEmpty(),
                onValueChange = { typed[op.id] = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) { Text(Res.s(R.string.wallet_cancelar)) }
            Spacer(Modifier.padding(horizontal = 4.dp))
            Button(
                onClick = {
                    // Único punto de escritura de toda la hoja. El estado se comprueba aquí, no solo en
                    // `enabled`: dos toques seguidos antes de recomponer aplicarían la propuesta dos veces.
                    if (!aplicando) {
                        aplicando = true
                        c.launch { onApplied(ProposalApplier(c.repo, ctx = ctx).apply(proposal)) }
                    }
                },
                enabled = puedeAplicar,
            ) {
                Text(Res.s(R.string.saldito_confirmar_aplicar))
            }
        }
    }
}

/**
 * A qué entidad real va cada op, con el nombre que el usuario le puso en la app. El motor nunca vio
 * estos nombres de cuentas y tarjetas: trabajó con referencias anónimas del catálogo.
 */
private fun detalles(op: SalditoOp, n: SalditoLocal.Names): List<String> = buildList {
    when (op) {
        is OpAddTransaction -> {
            n.cards[op.cardId]?.let { add(Res.s(R.string.saldito_confirmar_tarjeta, it)) }
            n.accounts[op.accountId]?.let { add(Res.s(R.string.saldito_confirmar_cuenta, it)) }
            n.categories[op.categoryId]?.let { add(Res.s(R.string.saldito_confirmar_categoria, it)) }
        }
        is OpTransfer -> {
            val desde = n.accounts[op.fromAccountId]
            val hacia = n.accounts[op.toAccountId]
            if (desde != null && hacia != null) add(Res.s(R.string.saldito_confirmar_transferencia, desde, hacia))
        }
        is OpGoalContribution -> {
            n.goals[op.goalId]?.let { add(Res.s(R.string.saldito_confirmar_meta, it)) }
            n.accounts[op.accountId]?.let { add(Res.s(R.string.saldito_confirmar_cuenta, it)) }
        }
        is OpSetBudget -> n.categories[op.categoryId]?.let { add(Res.s(R.string.saldito_confirmar_categoria, it)) }
        is OpAdjustGoal -> n.goals[op.goalId]?.let { add(Res.s(R.string.saldito_confirmar_meta, it)) }
        is OpEditTransaction -> n.transactions[op.txId]?.let { add(Res.s(R.string.saldito_confirmar_movimiento, it)) }
        is OpDeleteTransaction -> n.transactions[op.txId]?.let { add(Res.s(R.string.saldito_confirmar_movimiento, it)) }
        is OpEditDebt -> n.debts[op.debtId]?.let { add(Res.s(R.string.saldito_confirmar_deuda, it)) }
        is OpDeleteDebt -> n.debts[op.debtId]?.let { add(Res.s(R.string.saldito_confirmar_deuda, it)) }
        is OpEditCard -> n.cards[op.cardId]?.let { add(Res.s(R.string.saldito_confirmar_tarjeta, it)) }
    }
}

/** Una op aceptada: qué se va a hacer, de qué tipo, por cuánto dinero y a dónde va. */
@Composable
private fun OpRow(op: SalditoOp, names: SalditoLocal.Names) {
    val tipo = opTypeLabel(op)
    val importe = op.amountCents?.let { Money.format(it) }
    val detalle = listOfNotNull(tipo, importe).joinToString(" · ")
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(op.description, style = MaterialTheme.typography.bodyLarge)
        if (detalle.isNotBlank()) {
            Text(
                detalle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        detalles(op, names).forEach { linea ->
            Text(
                linea,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        op.precondition?.let { p ->
            Text(
                p.kind.name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Tipo de movimiento de la op, cuando lo tiene (las ediciones y presupuestos no son un importe nuevo). */
private fun opTypeLabel(op: SalditoOp): String? = when (op) {
    is OpAddTransaction -> typeLabel(op.txType)
    is OpTransfer -> typeLabel(TxType.TRANSFER)
    is OpGoalContribution -> typeLabel(if (op.direction == GoalDirection.IN) TxType.GOAL_IN else TxType.GOAL_OUT)
    else -> null
}
