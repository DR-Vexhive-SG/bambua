// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: deshacer la última tanda aplicada por Saldito.
package com.bambua.app.data

import android.content.Context

/**
 * Deshace la última tanda **solo si es reversible**: movimientos creados por Saldito (altas,
 * transferencias y aportes a metas). Una tanda con ediciones, borrados, presupuestos o pagos de
 * tarjeta no se ofrece, porque revertirla no es borrar filas: se avisa en vez de hacer algo a medias.
 */
object SalditoUndo {

    suspend fun undo(ctx: Context, repo: FinanceRepository): Boolean {
        val last = SalditoApplyLog.last(ctx) ?: return false
        if (!last.undoable || last.txIds.isEmpty()) return false
        repo.inTransaction {
            for (id in last.txIds) repo.txById(id)?.let { repo.deleteTx(it) }
        }
        SalditoApplyLog.markUndone(ctx)
        return true
    }
}
