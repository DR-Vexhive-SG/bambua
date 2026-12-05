// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: la cuenta que el motor omite se completa con la principal.
package com.bambua.app

import com.bambua.app.data.db.Account
import com.bambua.app.data.db.AccountType
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.CreditCard
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.ProposalValidator
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.Snapshot
import com.bambua.app.domain.conCuentaPorDefecto
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Caso MEDIDO en el emulador el 2026-12-05 con el motor real: «gaste 23.000 en taxi» volvió sin
 * `accountRef` y el validador descartaba el gasto entero con `MISSING_FIELD`.
 */
class ProposalDefaultAccountTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 5)
    private val cuenta = Account(id = 3, name = "Cuenta principal", type = AccountType.CHECKING, color = 0)
    private val tarjeta = CreditCard(id = 1, name = "Visa", limitAmount = 500_000, closingDay = 20, dueDay = 5, color = 0)
    private val transporte = Category(id = 28, name = "Transporte", kind = CategoryKind.EXPENSE, icon = "", color = 0)

    private fun gasto(accountId: Long? = null, cardId: Long? = null, tipo: TxType = TxType.EXPENSE) =
        Proposal(
            "prop-1",
            listOf(
                OpAddTransaction(
                    id = "op-12345678",
                    description = "Taxi",
                    txType = tipo,
                    amountCents = 23_000,
                    date = today,
                    categoryId = 28,
                    accountId = accountId,
                    cardId = cardId,
                ),
            ),
            intentText = "gaste 23.000 en taxi",
        )

    private fun validar(p: Proposal) =
        ProposalValidator(
            Ledger(
                Snapshot(accounts = listOf(cuenta), cards = listOf(tarjeta), categories = listOf(transporte)),
                today,
            ),
        ).validate(p)

    @Test
    fun `sin cuenta por defecto el gasto sigue descartandose`() {
        assertTrue(
            validar(gasto()).rejected.single().reason == RejectReason.MISSING_FIELD,
        )
    }

    @Test
    fun `con la cuenta principal el mismo gasto pasa el validador`() {
        val fixed = gasto().conCuentaPorDefecto(cuenta.id)
        assertEquals(cuenta.id, (fixed.ops.single() as OpAddTransaction).accountId)
        assertTrue("el validador ya no lo descarta", validar(fixed).isFullyAccepted)
    }

    @Test
    fun `un ingreso tambien se completa`() {
        val fixed = gasto(tipo = TxType.INCOME).conCuentaPorDefecto(cuenta.id)
        assertEquals(cuenta.id, (fixed.ops.single() as OpAddTransaction).accountId)
    }

    @Test
    fun `una op que ya trae cuenta no se toca`() {
        val p = gasto(accountId = 99)
        assertEquals(99L, ((p.conCuentaPorDefecto(cuenta.id).ops.single()) as OpAddTransaction).accountId)
    }

    @Test
    fun `una compra con tarjeta no se cambia por una cuenta`() {
        val p = gasto(cardId = tarjeta.id)
        assertNull((p.conCuentaPorDefecto(cuenta.id).ops.single() as OpAddTransaction).accountId)
    }

    @Test
    fun `un pago de tarjeta no se completa a ciegas`() {
        val p = gasto(tipo = TxType.CARD_PAYMENT)
        assertNull((p.conCuentaPorDefecto(cuenta.id).ops.single() as OpAddTransaction).accountId)
    }

    @Test
    fun `sin cuenta en el telefono la propuesta queda igual`() {
        val p = gasto()
        assertEquals(p, p.conCuentaPorDefecto(null))
    }
}
