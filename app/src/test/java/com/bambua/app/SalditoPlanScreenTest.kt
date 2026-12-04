// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests del paywall (Play Billing y servidor simulados). El plan
// Pro no existe porque Play cobre: existe cuando el servidor valida el recibo, y vence cuando Play ya
// no da la suscripción por activa.
package com.bambua.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.SalditoException
import com.bambua.app.data.SalditoPlan
import com.bambua.app.data.SalditoSubscription
import com.bambua.app.data.ThemeMode
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoBilling
import com.bambua.app.domain.SalditoBillingResult
import com.bambua.app.domain.SalditoChatReply
import com.bambua.app.domain.SalditoChatRequest
import com.bambua.app.domain.SalditoContext
import com.bambua.app.domain.SalditoContextReceipt
import com.bambua.app.domain.SalditoEntitlement
import com.bambua.app.domain.SalditoGateway
import com.bambua.app.domain.SalditoPaidPlan
import com.bambua.app.domain.SalditoProposeRequest
import com.bambua.app.domain.SalditoPurchase
import com.bambua.app.domain.Proposal
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.Navigator
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.LocalFixedToday
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.screens.SalditoPlanScreen
import com.bambua.app.ui.theme.BambuaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoPlanScreenTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var c: AppContainer
    private val today: LocalDate = LocalDate.of(2026, 12, 4)
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** Mensajes que la pantalla le mandó a la app (el snackbar), para leerlos desde el test. */
    private val mensajes = java.util.Collections.synchronizedList(mutableListOf<String>())
    private var colector: Job? = null

    private val dentroDeUnMes get() = System.currentTimeMillis() + 30L * 86_400_000
    private val dentroDeUnaHora get() = System.currentTimeMillis() + 60L * 60_000

    /**
     * Play simulado. `compras`: lo que Play sigue dando por comprado. Lista vacía = ya no hay
     * suscripción; `null` = Play no está disponible ahora. Al cobrar, la compra pasa a estar activa.
     */
    private class Play(
        private val alComprar: SalditoBillingResult = SalditoBillingResult.UNAVAILABLE,
        var compras: List<SalditoPurchase>? = null,
    ) : SalditoBilling {
        override suspend fun buy(plan: SalditoPaidPlan): SalditoBillingResult {
            if (alComprar == SalditoBillingResult.PURCHASED) compras = listOf(reciboDe(plan))
            return alComprar
        }

        override suspend fun restore(): SalditoBillingResult = when (compras) {
            null -> SalditoBillingResult.UNAVAILABLE
            else -> if (compras!!.isEmpty()) SalditoBillingResult.CANCELLED else SalditoBillingResult.PURCHASED
        }

        var consultas = 0

        override suspend fun activePurchases(): List<SalditoPurchase>? {
            consultas++
            return compras
        }
    }

    /** Servidor simulado: cuenta cada validación y responde lo que diga el test. */
    private class Servidor(private val respuesta: () -> SalditoEntitlement) : SalditoGateway {
        var validaciones = 0
        var ultimoRecibo: String? = null

        override suspend fun verifyPurchase(purchase: SalditoPurchase): SalditoEntitlement {
            validaciones++
            ultimoRecibo = purchase.purchaseToken
            return respuesta()
        }

        override suspend fun putContext(context: SalditoContext): SalditoContextReceipt =
            throw UnsupportedOperationException("no se usa en el paywall")

        override suspend fun chat(request: SalditoChatRequest): SalditoChatReply =
            throw UnsupportedOperationException("no se usa en el paywall")

        override suspend fun propose(request: SalditoProposeRequest): Proposal =
            throw UnsupportedOperationException("no se usa en el paywall")
    }

    private fun billing(resultado: SalditoBillingResult) = object : SalditoBilling {
        override suspend fun buy(plan: SalditoPaidPlan) = resultado
        override suspend fun restore() = resultado
    }

    private fun Wrap(billing: SalditoBilling, gateway: SalditoGateway? = null) {
        compose.setContent {
            BambuaTheme(mode = ThemeMode.LIGHT, dynamicColor = false) {
                val nav = rememberNavController()
                val navigator = remember { Navigator(nav) }
                CompositionLocalProvider(
                    LocalContainer provides c,
                    LocalSettings provides com.bambua.app.data.AppSettings(onboardingDone = true),
                    LocalNav provides navigator,
                    LocalFixedToday provides today,
                ) {
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier) {
                        SalditoPlanScreen(billing, gateway)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Before fun setUp() {
        c = AppContainer(ApplicationProvider.getApplicationContext())
        SalditoSubscription.clear(ctx)
        SalditoConfig.clear(ctx)
        colector = c.messages.onEach { mensajes += it.text }.launchIn(CoroutineScope(Dispatchers.Unconfined))
    }

    @After fun tearDown() {
        colector?.cancel()
    }

    private fun esperarMensaje(texto: String) = compose.waitUntil(5_000) { mensajes.any { it == texto } }

    private fun textoDelPlanPro() =
        compose.onAllNodesWithText(Res.s(R.string.saldito_plan_actual_pago, SalditoSubscription.PAID_PER_DAY))
            .fetchSemanticsNodes().isNotEmpty()

    private fun proHastaDentroDeUnMes() = SalditoSubscription.activate(ctx, dentroDeUnMes)

    /** Pro confirmado, pero a menos de un día de vencer: toca volver a mirar Play. */
    private fun proPorVencer() = SalditoSubscription.activate(ctx, dentroDeUnaHora)

    /* ------------------------------ plan gratuito ------------------------------ */

    @Test fun elPlanGratuitoSeVeConSuPrecioYCupos() {
        Wrap(billing(SalditoBillingResult.UNAVAILABLE))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_actual_gratis, SalditoSubscription.FREE_PER_DAY)).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_plan_precio, "14.900 COP")).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).assertExists()
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun elPrecioAnualSeVeEnElPaywall() {
        Wrap(billing(SalditoBillingResult.UNAVAILABLE))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_precio_anual, "149.000 COP")).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar_anual)).performScrollTo().assertExists()
    }

    @Test fun sinPlaySeExplicaYNoCambiaElPlan() {
        Wrap(billing(SalditoBillingResult.UNAVAILABLE))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.s(R.string.saldito_plan_no_disponible)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun pagoPendienteNoActivaElPlan() {
        Wrap(billing(SalditoBillingResult.PENDING))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    /* --------------------- comprar: Play cobra, el servidor decide --------------------- */

    @Test fun laCompraMensualActivaElPlanProCuandoElServidorValidaElRecibo() {
        val servidor = Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) }
        Wrap(Play(SalditoBillingResult.PURCHASED, compras = emptyList()), servidor)

        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        compose.waitUntil(5_000) { SalditoSubscription.plan(ctx) == SalditoPlan.PAID }
        compose.waitUntil(5_000) { textoDelPlanPro() }

        assertEquals("el servidor validó el recibo una sola vez: el de la compra", 1, servidor.validaciones)
        assertEquals("tok-${SalditoPaidPlan.MONTHLY.productId}", servidor.ultimoRecibo)
        assertEquals(10, SalditoSubscription.cupos(ctx, today).limit)
        esperarMensaje(Res.s(R.string.saldito_plan_gracias))
    }

    @Test fun laCompraAnualActivaElPlanProConElReciboAnual() {
        val servidor = Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) }
        Wrap(Play(SalditoBillingResult.PURCHASED, compras = emptyList()), servidor)

        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar_anual)).performScrollTo().performClick()
        compose.waitUntil(5_000) { SalditoSubscription.plan(ctx) == SalditoPlan.PAID }

        assertEquals("tok-${SalditoPaidPlan.YEARLY.productId}", servidor.ultimoRecibo)
    }

    @Test fun comprarSinServidorGuardadoDejaLaCompraPendienteYNoActivaPro() {
        // Play cobró, pero este teléfono no tiene quién valide el recibo: no hay Pro hasta que lo haya.
        Wrap(Play(SalditoBillingResult.PURCHASED, compras = emptyList()), gateway = null)

        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        esperarMensaje(Res.s(R.string.saldito_plan_pendiente_servidor))

        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun siElServidorNoRespondeLaCompraQuedaParaDespues() {
        val servidor = Servidor { throw IOException("sin red") }
        Wrap(Play(SalditoBillingResult.PURCHASED, compras = emptyList()), servidor)

        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        esperarMensaje(Res.s(R.string.saldito_plan_pendiente_servidor))

        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
        assertEquals(1, servidor.validaciones)
    }

    @Test fun siElServidorNoDaElPlanElTelefonoSigueGratuito() {
        val servidor = Servidor { SalditoEntitlement(paid = false, until = 0) }
        Wrap(Play(SalditoBillingResult.PURCHASED, compras = emptyList()), servidor)

        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        esperarMensaje(Res.s(R.string.saldito_plan_rechazada, Res.s(R.string.saldito_plan_sin_compra)))

        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun unReciboQueElServidorDaPorInactivoTerminaElPlanYaConfirmado() {
        proPorVencer()
        val servidor = Servidor { throw SalditoException(400, "la suscripción no está activa") }
        Wrap(Play(compras = listOf(reciboDe(SalditoPaidPlan.MONTHLY))), servidor)

        esperarMensaje(Res.s(R.string.saldito_plan_rechazada, "la suscripción no está activa"))
        assertEquals("el servidor manda: vuelve al plan gratuito", SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun unServidorCaidoNoQuitaElPlanQueYaHabiaConfirmado() {
        proPorVencer()
        val servidor = Servidor { throw SalditoException(503, "NOT_CONFIGURED") }
        Wrap(Play(compras = listOf(reciboDe(SalditoPaidPlan.MONTHLY))), servidor)

        esperarMensaje(Res.s(R.string.saldito_plan_pendiente_servidor))
        assertEquals("lo confirmado antes sigue hasta su fecha", SalditoPlan.PAID, SalditoSubscription.plan(ctx))
    }

    @Test fun unReciboRechazadoPorElServidorSeExplicaYNoActivaPro() {
        val servidor = Servidor { throw SalditoException(409, "RELINK_LIMIT") }
        Wrap(Play(SalditoBillingResult.PURCHASED, compras = emptyList()), servidor)

        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        esperarMensaje(Res.s(R.string.saldito_plan_rechazada, "RELINK_LIMIT"))

        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    /* --------------------------- al entrar y al restaurar --------------------------- */

    @Test fun alEntrarSeValidaElReciboQuePlaySigueTeniendo() {
        SalditoSubscription.markPurchaseSeen(ctx)
        val servidor = Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) }
        Wrap(Play(compras = listOf(reciboDe(SalditoPaidPlan.YEARLY))), servidor)

        compose.waitUntil(5_000) { SalditoSubscription.plan(ctx) == SalditoPlan.PAID }
        assertEquals(1, servidor.validaciones)
        assertTrue("sin novedad que contar: el usuario no acaba de comprar", mensajes.isEmpty())
    }

    @Test fun alEntrarSiPlayYaNoTieneLaCompraElPlanVuelveAGratuito() {
        proPorVencer()
        Wrap(Play(compras = emptyList()), Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) })

        compose.waitUntil(5_000) { SalditoSubscription.plan(ctx) == SalditoPlan.FREE }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.s(R.string.saldito_plan_actual_gratis, SalditoSubscription.FREE_PER_DAY))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun siPlayNoEstaDisponibleAhoraElPlanNoSeToca() {
        proPorVencer()
        Wrap(Play(compras = null), Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) })
        compose.waitForIdle()

        assertEquals("lo que el servidor confirmó sigue vigente hasta su fecha", SalditoPlan.PAID, SalditoSubscription.plan(ctx))
    }

    @Test fun restaurarSinCompraAvisa() {
        Wrap(Play(compras = emptyList()), Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) })

        compose.onNodeWithText(Res.s(R.string.saldito_plan_restaurar)).performScrollTo().performClick()
        esperarMensaje(Res.s(R.string.saldito_plan_sin_compra))

        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun restaurarConUnaCompraActivaVuelveAValidarConElServidor() {
        // La primera vez el servidor todavía no daba el plan (p. ej. Play aún no propagaba la compra);
        // la compra sigue en Play, así que "Restaurar" le vuelve a preguntar.
        var activa = false
        val servidor = Servidor { SalditoEntitlement(paid = activa, until = dentroDeUnMes) }
        Wrap(Play(compras = listOf(reciboDe(SalditoPaidPlan.MONTHLY))), servidor)
        compose.waitForIdle()
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))

        activa = true
        compose.onNodeWithText(Res.s(R.string.saldito_plan_restaurar)).performScrollTo().performClick()
        compose.waitUntil(5_000) { SalditoSubscription.plan(ctx) == SalditoPlan.PAID }

        assertEquals("al entrar no consultó (nunca compró aquí); al restaurar, una vez", 1, servidor.validaciones)
        esperarMensaje(Res.s(R.string.saldito_plan_gracias))
    }

    /* ------------------ no molestar a Google Play sin motivo ------------------ */

    @Test fun quienNuncaComproNoConsultaPlayAlEntrar() {
        val play = Play(compras = emptyList())
        Wrap(play, Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) })
        compose.waitForIdle()

        assertEquals("sin compras no hay nada que sincronizar", 0, play.consultas)
        compose.onNodeWithText(Res.s(R.string.saldito_plan_restaurar)).performScrollTo().performClick()
        compose.waitUntil(5_000) { play.consultas == 1 }
    }

    @Test fun elProConfirmadoConMargenNoConsultaPlayAlEntrar() {
        proHastaDentroDeUnMes()
        val play = Play(compras = listOf(reciboDe(SalditoPaidPlan.MONTHLY)))
        Wrap(play, Servidor { SalditoEntitlement(paid = true, until = dentroDeUnMes) })
        compose.waitForIdle()

        assertEquals(0, play.consultas)
        assertEquals(SalditoPlan.PAID, SalditoSubscription.plan(ctx))
    }

    @Test fun elProPorVencerSeRenuevaConLoQueConfirmeElServidor() {
        proPorVencer()
        val renovado = System.currentTimeMillis() + 31L * 86_400_000
        Wrap(
            Play(compras = listOf(reciboDe(SalditoPaidPlan.MONTHLY))),
            Servidor { SalditoEntitlement(paid = true, until = renovado) },
        )

        compose.waitUntil(5_000) { SalditoSubscription.paidUntil(ctx) == renovado }
        assertEquals(SalditoPlan.PAID, SalditoSubscription.plan(ctx, dentroDeUnMes))
    }
}

/** El recibo que Play entrega para un plan, tal como lo ve el teléfono. */
private fun reciboDe(plan: SalditoPaidPlan) = SalditoPurchase("tok-${plan.productId}", plan.productId)
