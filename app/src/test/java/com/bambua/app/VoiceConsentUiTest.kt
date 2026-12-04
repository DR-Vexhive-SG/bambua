// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: aviso de voz antes de abrir el micrófono (D3).
package com.bambua.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.ThemeMode
import com.bambua.app.data.VoiceConsent
import com.bambua.app.data.db.Account
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.Res
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.Navigator
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.LocalFixedToday
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.theme.BambuaTheme
import com.bambua.app.ui.tx.QuickEntryBar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * El reconocedor del sistema puede ser un servicio en la nube: el primer toque en el micrófono muestra
 * el aviso y no abre el micrófono. Solo el botón de aceptar deja el consentimiento guardado.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class VoiceConsentUiTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var c: AppContainer
    private val today: LocalDate = LocalDate.of(2026, 12, 4)
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before fun setUp() {
        runBlocking {
            c = AppContainer(ApplicationProvider.getApplicationContext())
            c.repo.ensureSeeded()
            c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
        }
        VoiceConsent.clear(ctx)
        SalditoConfig.clear(ctx)
    }

    @Test fun elPrimerToqueExplicaYNoAbreElMicrofono() {
        val ledger = runBlocking { Ledger(c.repo.loadOnce(), today) }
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
                        QuickEntryBar(ledger)
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription(Res.s(R.string.quick_registrar_falando)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(Res.s(R.string.voz_aviso), useUnmergedTree = true).assertExists()
        compose.onNodeWithText(Res.s(R.string.voz_aceptar), useUnmergedTree = true).assertExists()
        assertFalse("sin aceptar no queda consentimiento", VoiceConsent.has(ctx))
    }

    @Test fun cancelarElAvisoLoCierraSinConsentimiento() {
        val ledger = runBlocking { Ledger(c.repo.loadOnce(), today) }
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
                        QuickEntryBar(ledger)
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription(Res.s(R.string.quick_registrar_falando)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(Res.s(R.string.wallet_cancelar), useUnmergedTree = true).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(Res.s(R.string.voz_aviso), useUnmergedTree = true).assertDoesNotExist()
        assertFalse(VoiceConsent.has(ctx))
    }
}
