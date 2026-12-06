// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: deshacer la última tanda aplicada por Saldito.
package com.bambua.app.data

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

    suspend fun undo(repo: FinanceRepository): Boolean = SalditoApplyMutex.withLock {
        // Leer la última tanda, borrar sus asientos y borrar la marca ocurre en **una sola**
        // transacción de Room: un kill después de borrar no deja la marca viva apuntando a una tanda
        // que ya no existe, y un kill antes no borra nada.
        repo.inTransaction {
            val last = repo.lastSalditoApply() ?: return@inTransaction false
            if (!last.undoable || last.txIds.isEmpty()) return@inTransaction false
            // `wholeGroup`: una compra en cuotas creó varias filas y hay que borrarlas todas, no solo
            // la primera. Si el id ya no existe, no hay nada que borrar.
            for (id in last.txIds) repo.txById(id)?.let { repo.deleteTx(it, wholeGroup = true) }
            repo.markSalditoUndone(last.proposalId)
            true
        }
    }
}
