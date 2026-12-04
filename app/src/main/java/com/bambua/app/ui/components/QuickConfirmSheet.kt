// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: hoja de confirmación del protocolo Saldito (D7, sin red).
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.ProposalApplier
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.GoalDirection
import com.bambua.app.domain.Money
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.OpGoalContribution
import com.bambua.app.domain.OpTransfer
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.Rejection
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoOp
import com.bambua.app.domain.ValidationResult

/** Motivo legible de un rechazo: el importe inventado se explica en palabras, el resto por su código. */
fun motivoDeRechazo(r: Rejection): String =
    if (r.reason == RejectReason.AMOUNT_NOT_IN_SOURCE) {
        Res.s(R.string.saldito_motivo_importe)
    } else {
        Res.s(R.string.saldito_confirmar_motivo, r.reason.name)
    }

/**
 * Hoja de confirmación humana del protocolo (ARQUITECTURA-SALDITO.md §5): la propuesta del motor no
 * se escribe hasta que el usuario la acepta aquí. Es la **única** puerta al [ProposalApplier].
 *
 * Reglas que la UI hace cumplir (probadas en `QuickConfirmSheetTest`):
 * - cada op aceptada se ve con su texto, su tipo y su importe en la moneda del usuario;
 * - las ops descartadas por el validador se muestran aparte, con su motivo;
 * - en las destructivas hay que **escribir** el `confirmText` exacto; hasta entonces el botón está
 *   deshabilitado;
 * - cancelar, cerrar con el gesto o tocar fuera no escribe nada: aplica solo el botón de confirmar.
 */
@Composable
fun QuickConfirmSheet(
    proposal: Proposal,
    result: ValidationResult,
    onDismiss: () -> Unit,
    onApplied: (ProposalApplier.Outcome) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        QuickConfirmContent(proposal, result, onCancel = onDismiss, onApplied = onApplied)
    }
}

@Composable
fun QuickConfirmContent(
    proposal: Proposal,
    result: ValidationResult,
    onCancel: () -> Unit,
    onApplied: (ProposalApplier.Outcome) -> Unit,
) {
    val c = LocalContainer.current
    val typed = remember(result) { mutableStateMapOf<String, String>() }
    val destructivas = result.accepted.filter { it.destructive }
    val faltaTexto = destructivas.any { typed[it.id]?.trim() != it.confirmText?.trim() }
    val puedeAplicar = result.accepted.isNotEmpty() && !faltaTexto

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
            OpRow(op)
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
                    "${r.opId} · ${motivoDeRechazo(r)}",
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
                    // Único punto de escritura de toda la hoja.
                    c.launch { onApplied(ProposalApplier(c.repo).apply(proposal)) }
                },
                enabled = puedeAplicar,
            ) {
                Text(Res.s(R.string.saldito_confirmar_aplicar))
            }
        }
    }
}

/** Una op aceptada: qué se va a hacer, de qué tipo y por cuánto dinero. */
@Composable
private fun OpRow(op: SalditoOp) {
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
