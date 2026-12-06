// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests de la hoja de confirmación (D7, sin red).
package com.bambua.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoLocal
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.data.SalditoApplyLog
import com.bambua.app.data.SalditoSessionStore
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.OpDeleteTransaction
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.ProposalValidator
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoSamples
import com.bambua.app.domain.Snapshot
import com.bambua.app.domain.ValidationResult
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.QuickConfirmContent
import com.bambua.app.ui.theme.BambuaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * La garantía central del protocolo: **nada se escribe sin confirmación humana**.
 * Cada test usa la base real (Room) y la hoja real; no hay dobles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class QuickConfirmSheetTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var c: AppContainer
    private val today: LocalDate = LocalDate.of(2026, 12, 4)
    private var acc = 0L
    private var cat = 0L
    private var tx = 0L

    private fun snap(): Snapshot = runBlocking { c.repo.loadOnce() }

    @Before fun setUp() {
        SalditoSessionStore.remember(
            ApplicationProvider.getApplicationContext(),
            SalditoSamples.SESSION_ID, SalditoSamples.NONCE, Long.MAX_VALUE,
        )
        runBlocking {
            c = AppContainer(ApplicationProvider.getApplicationContext())
            c.repo.ensureSeeded()
            acc = c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
            cat = c.repo.saveCategory(Category(name = "Transporte", kind = CategoryKind.EXPENSE, icon = "more", color = 0))
            tx = c.repo.saveTx(
                Tx(type = TxType.EXPENSE, amount = 10_000, date = today.minusDays(1), description = "Taxi", accountId = acc),
            )
        }
    }

    private fun validate(p: Proposal): ValidationResult = ProposalValidator(Ledger(snap(), today)).validate(p)

    private fun sampleProposal() = SalditoSamples.proposal(snap(), today)

    private fun Wrap(content: @Composable () -> Unit) {
        compose.setContent {
            BambuaTheme(mode = com.bambua.app.data.ThemeMode.LIGHT, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier) {
                    CompositionLocalProvider(LocalContainer provides c) { content() }
                }
            }
        }
    }

    private fun esperar(cond: () -> Boolean) {
        val limite = System.currentTimeMillis() + 5_000
        while (!cond() && System.currentTimeMillis() < limite) Thread.sleep(20)
    }

    private val botonAplicar get() = Res.s(R.string.saldito_confirmar_aplicar)
    private val botonCancelar get() = Res.s(R.string.wallet_cancelar)

    /* ------------------------------ cancelar ------------------------------ */

    @Test fun cancelarNoEscribeNada() {
        val p = sampleProposal()
        val r = validate(p)
        var cancelado = false
        var aplicado = false
        val antes = snap().txs.map { it.id }.toSet()

        Wrap { QuickConfirmContent(p, r, onCancel = { cancelado = true }, onApplied = { aplicado = true }) }
        compose.onNodeWithText(botonCancelar).performClick()
        compose.waitForIdle()

        assertTrue("debe avisar al llamador", cancelado)
        assertFalse("no debe aplicar", aplicado)
        // Y de verdad no tocó la base: mismo conjunto de movimientos.
        assertEquals(antes, snap().txs.map { it.id }.toSet())
    }

    @Test fun cerrarLaHojaSinAplicarNoEscribeNada() {
        val p = sampleProposal()
        val r = validate(p)
        var cancelado = false
        val antes = snap().txs.size

        Wrap { QuickConfirmContent(p, r, onCancel = { cancelado = true }, onApplied = {}) }
        // Cerrar = cancelar: el gesto y el botón llaman al mismo onDismiss (§ hoja).
        compose.onNodeWithText(botonCancelar).performClick()
        compose.waitForIdle()

        assertTrue(cancelado)
        assertEquals(antes, snap().txs.size)
    }

    /* ---------------------------- destructivas ---------------------------- */

    @Test fun destructivaNoSeConfirmaSinEscribirElTexto() {
        val p = sampleProposal()
        val r = validate(p)
        val esperado = p.ops.first { it.destructive }.confirmText!!

        Wrap { QuickConfirmContent(p, r, onCancel = {}, onApplied = {}) }
        compose.onNodeWithText(botonAplicar).assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextInput("no")
        compose.waitForIdle()
        compose.onNodeWithText(botonAplicar).assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput(esperado)
        compose.waitForIdle()
        compose.onNodeWithText(botonAplicar).assertIsEnabled()
    }

    @Test fun elTextoDebeCoincidirExacto() {
        val p = sampleProposal()
        val r = validate(p)
        val esperado = p.ops.first { it.destructive }.confirmText!!

        Wrap { QuickConfirmContent(p, r, onCancel = {}, onApplied = {}) }
        compose.onNode(hasSetTextAction()).performTextInput("$esperado!")
        compose.waitForIdle()
        compose.onNodeWithText(botonAplicar).assertIsNotEnabled()
    }

    /* ------------------------------ confirmar ----------------------------- */

    @Test fun confirmarAplicaLaPropuesta() {
        val p = sampleProposal()
        val r = validate(p)
        val borrado = tx
        val alta = Res.s(R.string.saldito_dev_ejemplo_alta)

        Wrap { QuickConfirmContent(p, r, onCancel = {}, onApplied = {}) }
        compose.onNode(hasSetTextAction()).performTextInput(p.ops.first { it.destructive }.confirmText!!)
        compose.onNodeWithText(botonAplicar).performClick()

        esperar { snap().txs.any { it.description == alta } }
        val despues = snap()
        assertNull("el movimiento borrado ya no está", despues.txs.firstOrNull { it.id == borrado })
        assertTrue("el alta de ejemplo sí entró", despues.txs.any { it.description == alta && it.amount == 23_000L })
    }

    /* -------------------------- rechazadas y vacío ------------------------ */

    @Test fun lasRechazadasSeVenConSuMotivo() {
        val p = Proposal(
            "dev-prop-bad",
            listOf(OpAddTransaction(
                id = "op-bad-0001", description = "Gasto raro", txType = TxType.EXPENSE,
                amountCents = 5_000, date = today, accountId = 99_999,
            )),
        )
        val r = validate(p)
        assertEquals(RejectReason.UNKNOWN_ACCOUNT, r.rejected.single().reason)

        Wrap { QuickConfirmContent(p, r, onCancel = {}, onApplied = {}) }
        // El motivo va en palabras, no como nombre de enum (MEDIDO 2026-12-05: mostraba UNKNOWN_ACCOUNT).
        val motivo = Res.s(R.string.saldito_confirmar_motivo, Res.s(R.string.saldito_rechazo_referencia))
        compose.onNodeWithText(motivo, substring = true).assertExists()
        compose.onAllNodesWithText(RejectReason.UNKNOWN_ACCOUNT.name, substring = true).assertCountEquals(0)
        compose.onNodeWithText(Res.s(R.string.saldito_confirmar_rechazadas)).assertExists()
        compose.onNodeWithText(botonAplicar).assertIsNotEnabled()
    }

    @Test fun propuestaDeEjemploTieneAltaYDestructiva() {
        val p = sampleProposal()
        assertEquals(2, p.ops.size)
        assertTrue(p.ops.any { !it.destructive })
        assertTrue(p.ops.any { it.destructive && !it.confirmText.isNullOrBlank() })
        assertTrue("el ejemplo debe pasar el validador", validate(p).isFullyAccepted)
    }

    /* ---------------------- a dónde va cada cambio ---------------------- */

    @Test fun cadaCambioDiceASuCuentaCategoriaYMovimientoConLosNombresDelTelefono() {
        val p = sampleProposal()
        val r = validate(p)
        val alta = p.ops.filterIsInstance<OpAddTransaction>().single()
        val baja = p.ops.filterIsInstance<OpDeleteTransaction>().single()
        // El motor solo vio acc_1 / cat_1: los nombres reales los pone el teléfono al mostrar la hoja.
        val nombres = SalditoLocal.Names(
            accounts = mapOf(alta.accountId!! to "Banco de Lorena"),
            categories = mapOf(alta.categoryId!! to "Transporte"),
            transactions = mapOf(baja.txId to "Taxi · 2026-12-03"),
        )

        Wrap { QuickConfirmContent(p, r, onCancel = {}, onApplied = {}, names = nombres) }

        compose.onNodeWithText(Res.s(R.string.saldito_confirmar_cuenta, "Banco de Lorena")).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_confirmar_categoria, "Transporte")).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_confirmar_movimiento, "Taxi · 2026-12-03")).assertExists()
    }

    @Test fun losNombresRealesVienenDelTelefono() {
        val nombres = SalditoLocal.names(snap())
        assertEquals("Efectivo", nombres.accounts[acc])
        assertEquals("Transporte", nombres.categories[cat])
        assertTrue("el movimiento se nombra por su descripción y su fecha", nombres.transactions[tx]!!.startsWith("Taxi · "))
    }

    @Test fun dosToquesSeguidosEnAplicarEscribenUnaSolaVez() {
        SalditoApplyLog.clear(ApplicationProvider.getApplicationContext())
        val p = sampleProposal()
        val r = validate(p)
        var aplicaciones = 0
        val antes = snap().txs.size
        val alta = Res.s(R.string.saldito_dev_ejemplo_alta)

        Wrap { QuickConfirmContent(p, r, onCancel = {}, onApplied = { aplicaciones++ }) }
        compose.onNode(hasSetTextAction()).performTextInput(p.ops.first { it.destructive }.confirmText!!)
        val aplicar = compose.onNodeWithText(botonAplicar)
        // Sin esperar a que la pantalla se redibuje entre uno y otro: es el caso que hay que cubrir.
        aplicar.performClick()
        aplicar.performClick()

        compose.waitForIdle()
        esperar { snap().txs.any { it.description == alta } }
        compose.waitForIdle()
        assertEquals("la propuesta se aplica una sola vez", 1, aplicaciones)
        assertEquals("un alta y un borrado: el total no cambia", antes, snap().txs.size)
        assertEquals(1, snap().txs.count { it.description == alta })
    }
}
