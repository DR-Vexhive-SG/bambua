// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: deshacer la última tanda aplicada por Saldito.
package com.bambua.app.data

import android.content.Context
import kotlinx.coroutines.sync.withLock

/**
 * Deshace la última tanda **solo si es reversible**: movimientos creados por Saldito (altas,
 * transferencias y aportes a metas). Una tanda con ediciones, borrados, presupuestos o pagos de
 * tarjeta no se ofrece, porque revertirla no es borrar filas: se avisa en vez de hacer algo a medias.
 *
 * No hay pila de deshacer: después de revertir se borra la marca de la última tanda, así que un
 * segundo «Deshacer» no toca la tanda anterior; las ops posteriores del usuario nunca se borran.
 * Un lote parcialmente aplicado (`undoable = false`) tampoco se ofrece.
 */
object SalditoUndo {

    suspend fun undo(ctx: Context, repo: FinanceRepository): Boolean = SalditoApplyMutex.withLock {
        val last = SalditoApplyLog.last(ctx) ?: return false
        if (!last.undoable || last.txIds.isEmpty()) return false
        repo.inTransaction {
            // `wholeGroup`: una compra en cuotas creó varias filas y hay que borrarlas todas, no solo
            // la primera. Si el id ya no existe, no hay nada que borrar.
            for (id in last.txIds) repo.txById(id)?.let { repo.deleteTx(it, wholeGroup = true) }
        }
        SalditoApplyLog.markUndone(ctx)
        return true
    }
}
