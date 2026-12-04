// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests del paywall (Play Billing simulado).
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
import com.bambua.app.data.SalditoPlan
import com.bambua.app.data.SalditoSubscription
import com.bambua.app.data.ThemeMode
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoBilling
import com.bambua.app.domain.SalditoBillingResult
import com.bambua.app.domain.SalditoPaidPlan
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.Navigator
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.LocalFixedToday
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.screens.SalditoPlanScreen
import com.bambua.app.ui.theme.BambuaTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** El paywall solo cambia el plan cuando la pasarela dice que la compra se hizo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoPlanScreenTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var c: AppContainer
    private val today: LocalDate = LocalDate.of(2026, 12, 4)
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun billing(resultado: SalditoBillingResult) = object : SalditoBilling {
        override suspend fun buy(plan: SalditoPaidPlan) = resultado
        override suspend fun restore() = resultado
    }

    private fun Wrap(billing: SalditoBilling, content: @Composable () -> Unit = { SalditoPlanScreen(billing) }) {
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
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    @Before fun setUp() {
        c = AppContainer(ApplicationProvider.getApplicationContext())
        SalditoSubscription.clear(ctx)
    }

    @Test fun elPlanGratuitoSeVeConSuPrecioYCupos() {
        Wrap(billing(SalditoBillingResult.UNAVAILABLE))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_actual_gratis, SalditoSubscription.FREE_PER_DAY)).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_plan_precio, "14.900 COP")).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).assertExists()
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun compraConPlayActivaElPlanPro() {
        Wrap(billing(SalditoBillingResult.PURCHASED))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        compose.waitUntil(5_000) { SalditoSubscription.plan(ctx) == SalditoPlan.PAID }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.s(R.string.saldito_plan_actual_pago, SalditoSubscription.PAID_PER_DAY))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(10, SalditoSubscription.cupos(ctx, today).limit)
    }

    @Test fun sinPlaySeExplicaYNoCambiaElPlan() {
        Wrap(billing(SalditoBillingResult.UNAVAILABLE))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.s(R.string.saldito_plan_no_disponible)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    @Test fun elPrecioAnualSeVeEnElPaywall() {
        Wrap(billing(SalditoBillingResult.UNAVAILABLE))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_precio_anual, "149.000 COP")).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar_anual)).performScrollTo().assertExists()
    }

    @Test fun laCompraAnualActivaElPlanPro() {
        Wrap(billing(SalditoBillingResult.PURCHASED))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar_anual)).performScrollTo().performClick()
        compose.waitUntil(5_000) { SalditoSubscription.plan(ctx) == SalditoPlan.PAID }
    }

    @Test fun pagoPendienteNoActivaElPlan() {
        Wrap(billing(SalditoBillingResult.PENDING))
        compose.onNodeWithText(Res.s(R.string.saldito_plan_comprar)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }
}
