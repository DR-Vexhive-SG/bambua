// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests de la regla «el motor no inventa cifras» (D7, sin red).
package com.bambua.app

import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.OpTransfer
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.ProposalValidator
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.SalditoSamples
import com.bambua.app.domain.Snapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (b) del encargo: un importe que no viene de lo que dijo el humano ni de los hechos se rechaza, y el
 * motivo es legible. La comparación es por dígitos, así que "23.000" y "23000" son la misma cifra.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class MoneySourceTest {

    private lateinit var c: AppContainer
    private val today: LocalDate = LocalDate.of(2026, 12, 4)
    private var acc = 0L

    private fun snap(): Snapshot = runBlocking { c.repo.loadOnce() }
    private fun validator() = ProposalValidator(Ledger(snap(), today))

    @Before fun setUp() {
        runBlocking {
            c = AppContainer(ApplicationProvider.getApplicationContext())
            c.repo.ensureSeeded()
            acc = c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
        }
    }

    private fun gasto(amount: Long, id: String = "op-money-001") = OpAddTransaction(
        id = id, description = "Transporte", txType = TxType.EXPENSE,
        amountCents = amount, date = today, accountId = acc,
    )

    private fun propuesta(intent: String?, vararg ops: com.bambua.app.domain.SalditoOp, facts: List<Long> = emptyList()) =
        Proposal("prop-money", ops.toList(), intentText = intent, factsCents = facts)

    @Test fun importeEscritoPorElHumanoSeAcepta() {
        val r = validator().validate(propuesta("gasté 23.000 en transporte", gasto(23_000)))
        assertTrue("debe aceptarse: la cifra está en la intención", r.isFullyAccepted)
    }

    @Test fun importeInventadoSeRechazaConMotivo() {
        val r = validator().validate(propuesta("gasté en transporte", gasto(23_000)))
        assertEquals(RejectReason.AMOUNT_NOT_IN_SOURCE, r.rejected.single().reason)
        assertTrue("no se aplica nada", r.accepted.isEmpty())
    }

    @Test fun importeDeLosHechosSeAcepta() {
        val r = validator().validate(propuesta("pasá lo del balance semanal", gasto(23_000), facts = listOf(23_000)))
        assertTrue(r.isFullyAccepted)
    }

    @Test fun cifraParecidaNoAlcanza() {
        val r = validator().validate(propuesta("gasté 2.300 en transporte", gasto(50_000)))
        assertEquals(RejectReason.AMOUNT_NOT_IN_SOURCE, r.rejected.single().reason)
    }

    /** El humano escribe pesos y el protocolo manda centavos: "gasté 23.000" = 2.300.000 centavos. */
    @Test fun importeEnPesosDelHumanoSeAceptaConCentavos() {
        val r = validator().validate(propuesta("gasté 23.000 en taxi", gasto(2_300_000)))
        assertTrue("debe aceptarse: 2.300.000 centavos son los 23.000 escritos", r.isFullyAccepted)
    }

    @Test fun sinFuenteDeclaradaNoSeInventaUnRechazo() {
        // El ejemplo del modo desarrollador no trae intención: no hay nada que comprobar.
        val p = SalditoSamples.proposal(snap(), today)
        assertTrue(validator().validate(p).isFullyAccepted)
    }

    @Test fun transferenciaTambienRevisaSuImporte() {
        val otra = runBlocking { c.repo.saveAccount(Account(name = "Banco", initialBalance = 0, color = 0)) }
        val p = propuesta(
            "pasá plata al banco",
            OpTransfer(
                id = "op-money-002", description = "Pasar al banco", amountCents = 50_000,
                date = today, fromAccountId = acc, toAccountId = otra,
            ),
        )
        assertEquals(RejectReason.AMOUNT_NOT_IN_SOURCE, validator().validate(p).rejected.single().reason)
    }
}
