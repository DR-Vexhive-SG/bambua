// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: propuesta de ejemplo del modo desarrollador (D7, sin red).
package com.bambua.app.domain

import com.bambua.app.R
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.TxType
import java.time.LocalDate

/**
 * Propuesta de ejemplo para ver el flujo completo (validador → hoja → escritura) sin motor de IA.
 * Se arma con los datos reales del teléfono: un alta de gasto y el borrado del último movimiento.
 */
object SalditoSamples {

    const val PROP_ID = "dev-prop-0001"
    const val SESSION_ID = "dev-session"
    const val NONCE = "dev-nonce"

    fun proposal(s: Snapshot, today: LocalDate): Proposal {
        val ops = ArrayList<SalditoOp>(2)

        val account = s.accounts.firstOrNull { !it.archived }
        if (account != null) {
            val category = s.categories.firstOrNull { !it.archived && it.kind == CategoryKind.EXPENSE }
            ops += OpAddTransaction(
                id = "dev-alta-0001",
                description = Res.s(R.string.saldito_dev_ejemplo_alta),
                txType = TxType.EXPENSE,
                amountCents = 23_000,
                date = today,
                categoryId = category?.id,
                accountId = account.id,
            )
        }

        val victim = s.txs.maxByOrNull { it.id }
        if (victim != null) {
            val texto = Res.s(R.string.saldito_dev_ejemplo_baja)
            ops += OpDeleteTransaction(
                id = "dev-baja-0001",
                description = texto,
                confirmText = texto,
                txId = victim.id,
            )
        }

        return Proposal(
            PROP_ID, ops,
            nonce = NONCE,
            nonceExpiresAt = Long.MAX_VALUE,
            sessionId = SESSION_ID,
        )
    }
}
