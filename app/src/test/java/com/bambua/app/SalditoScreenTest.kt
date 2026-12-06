// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests de la pantalla de usuario de Saldito (D1).
package com.bambua.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.SalditoPlan
import com.bambua.app.data.SalditoSubscription
import com.bambua.app.data.SalditoException
import com.bambua.app.data.ThemeMode
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoChatReply
import com.bambua.app.domain.SalditoChatRequest
import com.bambua.app.domain.SalditoContext
import com.bambua.app.domain.SalditoContextReceipt
import com.bambua.app.domain.SalditoGateway
import com.bambua.app.domain.SalditoProposeRequest
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.Navigator
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.LocalFixedToday
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.screens.SalditoConfigScreen
import com.bambua.app.ui.screens.SalditoScreen
import com.bambua.app.ui.theme.BambuaTheme
import kotlinx.coroutines.runBlocking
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

/**
 * La pantalla que ve un usuario normal: escribe la intención y el protocolo hace el resto. Cuando no
 * hay clave, no hay red o el motor responde 402, la pantalla lo explica y **no se cae**: el resto de la
 * app (registro manual) nunca depende de Saldito.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoScreenTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var c: AppContainer
    private val today: LocalDate = LocalDate.of(2026, 12, 4)
    private var acc = 0L

    private fun peticionEnviada(texto: String) {
        compose.onAllNodes(hasSetTextAction())[2].performTextInput(texto)
        compose.onNodeWithText(Res.s(R.string.saldito_enviar)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun gateway(responder: suspend (SalditoProposeRequest) -> Proposal) = object : SalditoGateway {
        override suspend fun putContext(context: SalditoContext): SalditoContextReceipt =
            throw UnsupportedOperationException("no se usa en la pantalla")

        override suspend fun chat(request: SalditoChatRequest): SalditoChatReply =
            throw UnsupportedOperationException("no se usa en la pantalla")

        override suspend fun propose(request: SalditoProposeRequest): Proposal = responder(request)
    }

    private fun Wrap(gateway: SalditoGateway?, content: @Composable () -> Unit = { SalditoScreen(gateway) }) {
        compose.setContent {
            BambuaTheme(mode = ThemeMode.LIGHT, dynamicColor = false) {
                val nav = rememberNavController()
                val navigator = remember { Navigator(nav) }
                val s = com.bambua.app.data.AppSettings(onboardingDone = true, defaultAccountId = acc)
                CompositionLocalProvider(
                    LocalContainer provides c,
                    LocalSettings provides s,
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
        runBlocking {
            c = AppContainer(ApplicationProvider.getApplicationContext())
            c.repo.ensureSeeded()
            acc = c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
        }
        // Un teléfono conectado por su dueño desde Ajustes (sin modo desarrollador).
        SalditoConfig.setServerUrl(ApplicationProvider.getApplicationContext(), "https://api.saldito.test")
        SalditoSubscription.clear(ApplicationProvider.getApplicationContext())
    }

    /* --------------------------- degradación limpia -------------------------- */

    @Test fun sinClaveExplicaYNoSeCae() {
        // Usuario nuevo: nadie configuró el motor en este teléfono.
        SalditoConfig.clear(ApplicationProvider.getApplicationContext())
        Wrap(null)
        peticionEnviada("gasté 23.000 en transporte")
        compose.onNodeWithText(useUnmergedTree = true, text = Res.s(R.string.saldito_sin_clave)).assertExists()
        // La app sigue viva: el campo y el botón siguen ahí.
        compose.onNodeWithText(useUnmergedTree = true, text = Res.s(R.string.saldito_pedido_hint)).assertExists()
    }

    @Test fun sinRedLoDiceYNoSeCae() {
        Wrap(gateway { throw IOException("sin ruta al host") })
        peticionEnviada("gasté 23.000 en transporte")
        compose.onNodeWithText(useUnmergedTree = true, text = Res.s(R.string.saldito_sin_red)).assertExists()
    }

    @Test fun cuandoElMotorTardaDemasiadoNoSeDiceSinConexionNiSeGastaElCupo() {
        // MEDIDO en el emulador (2026-12-04): con 60 s de espera en la app y en el backend, cuando el
        // motor tardaba la app se rendía antes y le decía "no hay conexión" a quien sí la tenía.
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Wrap(gateway { throw com.bambua.app.data.SalditoTimeoutException() })

        peticionEnviada("gasté 23.000 en transporte")
        compose.onNodeWithText(useUnmergedTree = true, text = Res.s(R.string.saldito_tardo)).assertExists()
        compose.onAllNodesWithText(useUnmergedTree = true, text = Res.s(R.string.saldito_sin_red)).assertCountEquals(0)
        assertEquals("el cupo local solo se gasta cuando llega la propuesta", 2, SalditoSubscription.cupos(ctx).left)
    }

    @Test fun motorSinSuscripcionSeExplicaComoEstado() {
        Wrap(gateway { throw SalditoException(402, "subscription required") })
        peticionEnviada("gasté 23.000 en transporte")
        // La llamada al motor corre en su propia corrutina: se espera el estado, no el reloj. En la
        // corrida completa este test fallaba de forma intermitente por leer antes de que llegara el 402.
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.s(R.string.saldito_sin_suscripcion), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(useUnmergedTree = true, text = Res.s(R.string.saldito_sin_suscripcion)).assertExists()
    }

    @Test fun errorDelMotorMuestraSuMensaje() {
        Wrap(gateway { throw SalditoException(500, "boom") })
        peticionEnviada("gasté 23.000 en transporte")
        compose.onNodeWithText(useUnmergedTree = true, text = Res.s(R.string.saldito_error, "boom")).assertExists()
    }

    /* ------------------------------ ciclo completo --------------------------- */

    @Test fun intencionLlegaAlMotorYProducePropuestaValidada() {
        var recibida: SalditoProposeRequest? = null
        Wrap(
            gateway { req ->
                recibida = req
                Proposal(
                    "prop-ui",
                    listOf(
                        OpAddTransaction(
                            id = "op-ui-0001", description = "Transporte", txType = TxType.EXPENSE,
                            amountCents = 23_000, date = today, accountId = acc,
                        ),
                    ),
                    intentText = req.intent,
                )
            },
        )
        peticionEnviada("gasté 23.000 en transporte")

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(
                Res.p(R.plurals.saldito_propuesta_lista, 1), useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("el motor recibe la intención tal cual", recibida?.intent == "gasté 23.000 en transporte")
        assertTrue("y los hechos agregados del teléfono", recibida?.facts != null)
    }

    @Test fun configuradoDesdeAjustesHabilitaElCicloCompleto() {
        SalditoConfig.clear(ApplicationProvider.getApplicationContext())
        val fake = gateway { req ->
            Proposal(
                "prop-cfg",
                listOf(
                    OpAddTransaction(
                        id = "op-cfg-0001", description = "Transporte", txType = TxType.EXPENSE,
                        amountCents = 23_000, date = today, accountId = acc,
                    ),
                ),
                intentText = req.intent,
            )
        }
        Wrap(fake) {
            var configurando by remember { mutableStateOf(true) }
            if (configurando) {
                SalditoConfigScreen(onSaved = { configurando = false }, probe = { com.bambua.app.domain.SalditoProbe.OK })
            } else {
                SalditoScreen(fake)
            }
        }

        // Configura desde la pantalla de usuario: solo la dirección del servidor (sin clave).
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("https://api.saldito.test")
        compose.onNodeWithText(Res.s(R.string.saldito_config_guardar)).performClick()
        compose.waitForIdle()
        assertTrue("quedó guardada en el teléfono", SalditoConfig.isConfigured(ApplicationProvider.getApplicationContext()))

        // Y ahora el ciclo real: intención → gateway falso → Proposal → validador → hoja.
        compose.onAllNodes(hasSetTextAction())[2].performTextInput("gasté 23.000 en transporte")
        compose.onNodeWithText(Res.s(R.string.saldito_enviar)).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(
                Res.p(R.plurals.saldito_propuesta_lista, 1), useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun elCupoLocalViejoNoBloqueaYElServidorDecide() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // El teléfono puede ir un día atrás: su contador local agotado no debe impedir preguntar.
        repeat(SalditoSubscription.FREE_PER_DAY) { SalditoSubscription.consumir(ctx) }
        var llamadas = 0
        Wrap(gateway { llamadas++; throw SalditoException(429, "sin cupo") })
        peticionEnviada("gasté 23.000 en transporte")
        assertEquals("se pregunta igual: el cupo lo decide el servidor", 1, llamadas)
        compose.onNodeWithText(
            Res.s(R.string.saldito_cupos_servidor),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test fun propuestaSinConfirmacionSeExplicaYNoAbreLaHoja() {
        Wrap(
            gateway {
                Proposal(
                    "prop-noconf",
                    listOf(
                        OpAddTransaction(
                            id = "op-noconf-1", description = "Transporte", txType = TxType.EXPENSE,
                            amountCents = 23_000, date = today, accountId = acc,
                        ),
                    ),
                    intentText = it.intent,
                    requiresConfirmation = false,
                )
            },
        )
        peticionEnviada("gasté 23.000 en transporte")
        // El motivo se dice en palabras (2026-12-05): antes acá aparecía «NO_CONFIRMATION".
        compose.onNodeWithText(
            Res.s(R.string.saldito_propuesta_descartada, Res.s(R.string.saldito_rechazo_sin_confirmar)),
            useUnmergedTree = true,
        ).assertExists()
        // La hoja vacía no se abre: no hay un «Aplicar cambios» deshabilitado sin explicación.
        compose.onAllNodesWithText(Res.s(R.string.saldito_confirmar_aplicar), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test fun cupoDelServidorNoPrometeElLimiteDelPlanLocal() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Teléfono en Pro: el plan local dice 10, pero el que cortó fue el servidor (429).
        SalditoSubscription.activate(ctx, System.currentTimeMillis() + 30L * 86_400_000)
        Wrap(gateway { throw SalditoException(429, "quota") })
        peticionEnviada("gasté 23.000 en transporte")
        compose.onNodeWithText(
            Res.s(R.string.saldito_cupos_servidor),
            useUnmergedTree = true,
        ).assertExists()
        compose.onAllNodesWithText(
            Res.s(R.string.saldito_cupos_agotados, SalditoSubscription.PAID_PER_DAY),
            useUnmergedTree = true,
        ).assertCountEquals(0)
    }

    @Test fun elPlanProGastaCupoYDejaNueve() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SalditoSubscription.activate(ctx, System.currentTimeMillis() + 30L * 86_400_000)
        Wrap(
            gateway { req ->
                Proposal(
                    "prop-pro",
                    listOf(
                        OpAddTransaction(
                            id = "op-pro-0001", description = "Transporte", txType = TxType.EXPENSE,
                            amountCents = 23_000, date = today, accountId = acc,
                        ),
                    ),
                    intentText = req.intent,
                )
            },
        )
        peticionEnviada("gasté 23.000 en transporte")
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(Res.p(R.plurals.saldito_propuesta_lista, 1), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(SalditoSubscription.PAID_PER_DAY - 1, SalditoSubscription.cupos(ctx).left)
    }

    @Test fun propuestaConImporteInventadoSeVeRechazadaConMotivo() {
        Wrap(
            gateway {
                Proposal(
                    "prop-ui-bad",
                    listOf(
                        OpAddTransaction(
                            id = "op-ui-0002", description = "Transporte", txType = TxType.EXPENSE,
                            amountCents = 99_000, date = today, accountId = acc,
                        ),
                    ),
                    intentText = it.intent,
                )
            },
        )
        peticionEnviada("gasté 23.000 en transporte")
        // El motivo aparece en la pantalla (y en la hoja): al menos una vez, en palabras.
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(
                Res.s(R.string.saldito_motivo_importe), substring = true, useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun unaPreguntaSeRespondeConElResumenYNoAbreLaHoja() {
        // MEDIDO con el motor real (2026-12-05): a «¿me alcanza para gastar 200.000 en un celular?»
        // el backend devuelve ops vacías y la respuesta en `summary`. Antes ese texto se tiraba.
        val respuesta = "No te alcanza: tu balance de la semana es 150.000 y el celular cuesta 200.000."
        Wrap(gateway { Proposal("prop-resp", emptyList(), summary = respuesta) })
        peticionEnviada("¿me alcanza para gastar 200.000 en un celular?")
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(respuesta, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(respuesta, useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText(Res.s(R.string.saldito_confirmar_titulo), useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText(Res.s(R.string.saldito_nada_que_hacer), useUnmergedTree = true).assertCountEquals(0)
    }
}
