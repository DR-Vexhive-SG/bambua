// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests de la conexión con el servidor (D10). La app no lleva
// ningún camino directo al proveedor: solo la dirección del servidor del operador.
package com.bambua.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.ThemeMode
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoProbe
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.Navigator
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.screens.SalditoConfigScreen
import com.bambua.app.ui.theme.BambuaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * La conexión con el asistente es una pantalla de usuario: escribe la **dirección del servidor** en el
 * único almacén que lee el gateway (`SalditoConfig`) y comprueba que responde. No hay campo de clave:
 * la del proveedor del modelo vive solo en el servidor.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoConfigScreenTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var c: AppContainer
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val ctx get() = app

    /** Mensajes que la pantalla le mandó a la app (el snackbar), para leerlos desde el test. */
    private val mensajes = java.util.Collections.synchronizedList(mutableListOf<String>())
    private var colector: Job? = null

    private fun Wrap(content: @Composable () -> Unit) {
        compose.setContent {
            BambuaTheme(mode = ThemeMode.LIGHT, dynamicColor = false) {
                val nav = rememberNavController()
                val navigator = remember { Navigator(nav) }
                CompositionLocalProvider(
                    LocalContainer provides c,
                    LocalSettings provides com.bambua.app.data.AppSettings(onboardingDone = true),
                    LocalNav provides navigator,
                ) {
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    @Before fun setUp() {
        c = AppContainer(app)
        c.dev.enabled = false
        SalditoConfig.clear(ctx)
        colector = c.messages.onEach { mensajes += it.text }.launchIn(CoroutineScope(Dispatchers.Unconfined))
    }

    @After fun tearDown() {
        colector?.cancel()
    }

    private fun esperarMensaje(texto: String) = compose.waitUntil(5_000) { mensajes.any { it == texto } }

    private fun campo(indice: Int) = compose.onAllNodes(hasSetTextAction())[indice]

    @Test fun sinServidorNoSePuedeGuardarYSeVeLaNotaDePrivacidad() {
        Wrap { SalditoConfigScreen(probe = { SalditoProbe.UNREACHABLE }) }
        compose.onNodeWithText(Res.s(R.string.saldito_config_guardar)).assertIsNotEnabled()
        compose.onNodeWithText(Res.s(R.string.saldito_config_privacidad)).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_config_estado_no)).assertExists()
        assertFalse("arranca sin servidor", SalditoConfig.isConfigured(ctx))
    }

    @Test fun guardarDejaElServidorEnElTelefonoSinClave() {
        Wrap { SalditoConfigScreen(probe = { SalditoProbe.UNREACHABLE }) }
        campo(0).performTextInput("https://api.ejemplo.test")
        compose.onNodeWithText(Res.s(R.string.saldito_config_guardar)).performClick()
        compose.waitForIdle()

        assertTrue("el teléfono queda conectado", SalditoConfig.isConfigured(ctx))
        assertEquals("https://api.ejemplo.test", SalditoConfig.serverUrl(ctx))
    }

    @Test fun servidorAceptadoSeInformaYElAsistenteQuedaListo() {
        var seguido = false
        Wrap { SalditoConfigScreen(onSaved = { seguido = true }, probe = { SalditoProbe.OK }) }
        campo(0).performTextInput("https://api.ejemplo.test")
        compose.onNodeWithText(Res.s(R.string.saldito_config_guardar)).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.s(R.string.saldito_config_probe_ok)).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("el servidor respondió", seguido)
    }

    @Test fun servidorRechazadoSeExplicaYNoAvanza() {
        var seguido = false
        Wrap { SalditoConfigScreen(onSaved = { seguido = true }, probe = { SalditoProbe.REJECTED }) }
        campo(0).performTextInput("https://api.ejemplo.test")
        compose.onNodeWithText(Res.s(R.string.saldito_config_guardar)).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.s(R.string.saldito_config_probe_bad)).fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse("no se sigue con un servidor rechazado", seguido)
    }

    @Test fun desconectarQuitaElServidorDeEsteTelefono() {
        SalditoConfig.setServerUrl(ctx, "https://ejemplo.test")
        // Sin lambda inyectada la pantalla le hablaría al servidor de verdad: aquí se simula.
        Wrap { SalditoConfigScreen(probe = { SalditoProbe.UNREACHABLE }, deleteAccount = { true }) }

        compose.onNodeWithText(Res.s(R.string.saldito_config_borrar)).performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText(Res.s(R.string.saldito_config_estado_no)).assertExists()
        assertFalse("la dirección ya no está", SalditoConfig.isConfigured(ctx))
        assertEquals("", SalditoConfig.serverUrl(ctx))
    }

    @Test fun desconectarTambienBorraLaCuentaAnonimaDelServidor() {
        SalditoConfig.setServerUrl(ctx, "https://ejemplo.test")
        var borradoEnElServidor = 0
        Wrap { SalditoConfigScreen(probe = { SalditoProbe.UNREACHABLE }, deleteAccount = { borradoEnElServidor++; true }) }

        compose.onNodeWithText(Res.s(R.string.saldito_config_borrar_aviso)).assertExists()
        compose.onNodeWithText(Res.s(R.string.saldito_config_borrar)).performScrollTo().performClick()
        esperarMensaje(Res.s(R.string.saldito_config_borrada_servidor))

        assertEquals("se le pidió al servidor borrar la cuenta una vez", 1, borradoEnElServidor)
        assertFalse(SalditoConfig.isConfigured(ctx))
    }

    @Test fun siElServidorNoRespondeSeDesconectaIgualYNoDiceQueBorroNada() {
        SalditoConfig.setServerUrl(ctx, "https://ejemplo.test")
        Wrap { SalditoConfigScreen(probe = { SalditoProbe.UNREACHABLE }, deleteAccount = { false }) }

        compose.onNodeWithText(Res.s(R.string.saldito_config_borrar)).performScrollTo().performClick()
        esperarMensaje(Res.s(R.string.saldito_config_borrada_sin_servidor))

        assertFalse("el teléfono queda desconectado aunque el servidor no conteste", SalditoConfig.isConfigured(ctx))
        assertTrue("no se dice que se borró algo que no se borró", mensajes.none { it == Res.s(R.string.saldito_config_borrada_servidor) })
    }

    @Test fun inclusoEnModoDesarrolladorNoHayCampoDeClave() {
        // La app no lleva el respaldo directo con el proveedor: ni el campo ni el texto existen.
        c.dev.enabled = true
        Wrap { SalditoConfigScreen(probe = { SalditoProbe.UNREACHABLE }) }
        compose.onNodeWithText(Res.s(R.string.saldito_config_guardar)).performScrollTo().assertExists()
        assertEquals("un solo campo de texto: la dirección del servidor", 1, compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
    }
}
