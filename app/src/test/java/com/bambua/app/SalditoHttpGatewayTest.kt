// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests del cliente del backend de Saldito. La app tiene un solo
// camino: el servidor del operador. No existe aquí ningún cliente directo del proveedor del modelo.
package com.bambua.app

import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoBackendGateway
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.SalditoLocal
import com.bambua.app.data.SalditoProtocol
import com.bambua.app.data.SalditoException
import com.bambua.app.domain.OpAddTransaction
import com.bambua.app.domain.OpAdjustGoal
import com.bambua.app.domain.OpDeleteDebt
import com.bambua.app.domain.OpDeleteTransaction
import com.bambua.app.domain.OpEditCard
import com.bambua.app.domain.OpEditDebt
import com.bambua.app.domain.OpEditTransaction
import com.bambua.app.domain.OpGoalContribution
import com.bambua.app.domain.OpSetBudget
import com.bambua.app.domain.OpTransfer
import com.bambua.app.domain.SalditoCatalog
import com.bambua.app.domain.SalditoCatalogEntry
import com.bambua.app.domain.SalditoChannel
import com.bambua.app.domain.SalditoProbe
import com.bambua.app.domain.SalditoProfile
import com.bambua.app.domain.SalditoProposeRequest
import com.bambua.app.domain.SalditoPurchase
import com.bambua.app.domain.SalditoTone
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

private fun request(intent: String = "Registra un gasto de 23.000 en transporte") = SalditoProposeRequest(
    contextVersion = "v1",
    intent = intent,
    channel = SalditoChannel.TEXT,
    locale = "es-CO",
    tone = SalditoTone.NEUTRAL,
)

private fun proposalJson(): JSONObject = JSONObject()
    .put("proposalId", "prop-test-1")
    .put("summary", "Un alta y un borrado")
    .put("requiresConfirmation", true)
    .put("ops", JSONArray())

private fun op(id: String, kind: String, payload: JSONObject, confirm: String? = null) = JSONObject()
    .put("id", id).put("op", kind).put("description", "Op $kind")
    .put("payload", payload)
    .apply { confirm?.let { put("confirmText", it) } }

/** Las diez ops del contrato v1 tal como las manda el motor, para probar el parseo completo. */
private fun diezOps(date: String): JSONArray = JSONArray()
    .put(op("op-add-0001", "add_transaction", JSONObject().put("txType", "EXPENSE").put("amountCents", 23000).put("date", date).put("accountRef", "acc_1")))
    .put(op("op-trf-0001", "transfer", JSONObject().put("amountCents", 50000).put("date", date).put("fromAccountRef", "acc_1").put("toAccountRef", "acc_2")))
    .put(op("op-goal-001", "goal_contribution", JSONObject().put("goalRef", "goal_3").put("amountCents", 100000).put("direction", "in").put("date", date)))
    .put(op("op-bud-0001", "set_budget", JSONObject().put("categoryRef", "cat_4").put("limitCents", 300000)))
    .put(op("op-adj-0001", "adjust_goal", JSONObject().put("goalRef", "goal_3").put("targetCents", 1500000)))
    .put(op("op-edt-0001", "edit_transaction", JSONObject().put("txRef", "tx_7").put("amountCents", 12000), "Vas a editar el taxi"))
    .put(op("op-dtx-0001", "delete_transaction", JSONObject().put("txRef", "tx_7"), "Vas a borrar el taxi"))
    .put(op("op-edb-0001", "edit_debt", JSONObject().put("debtRef", "debt_9").put("dueDay", 12), "Vas a editar la deuda Moto"))
    .put(op("op-ddb-0001", "delete_debt", JSONObject().put("debtRef", "debt_9"), "Vas a borrar la deuda Moto"))
    .put(op("op-edc-0001", "edit_card", JSONObject().put("cardRef", "card_5").put("limitCents", 2000000), "Vas a editar la tarjeta Visa"))

/**
 * Camino normal: la app habla con el backend del operador (`/v1/session` + `/v1/propose`). El teléfono
 * no lleva la clave del proveedor: solo el token de sesión anónimo que devuelve el servidor.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoBackendGatewayTest {

    private lateinit var http: TinyHttpServer

    @Before fun setUp() {
        http = TinyHttpServer()
        http.start()
        http.routes["/v1/session"] =
            200 to """{"token":"tok-1","expiresAt":1,"nonce":"nonce-1","sessionId":"sess-1",
                "nonceExpiresAt":9999999999999,"plan":"FREE","cupos":{"limit":2,"used":0,"left":2}}"""
    }

    @After fun tearDown() = http.stop()

    private fun gateway(base: String? = null) =
        SalditoBackendGateway(serverUrl = base ?: "http://127.0.0.1:${http.port}", deviceId = "dev-123")

    @Test fun laPropuestaVaAlBackendConTokenYNoConClaveDelProveedor() = runBlocking {
        http.routes["/v1/propose"] = 200 to
            """{"proposal":{"proposalId":"prop-b1","summary":"Límite de transporte","requiresConfirmation":true,
               "ops":[{"id":"op-b1","op":"set_budget","description":"Límite","payload":{"categoryRef":"cat_4","limitCents":300000}}]},
               "cupos":{"limit":2,"used":1,"left":1}}"""
        val p = gateway().propose(request())

        assertEquals("prop-b1", p.proposalId)
        assertEquals(300000L, p.ops.filterIsInstance<OpSetBudget>().single().limitCents)
        assertEquals("Bearer tok-1", http.lastAuth)
        assertEquals("nonce-1", http.lastNonce)
        assertEquals("nonce-1", p.nonce)
        assertEquals("sess-1", p.sessionId)
        assertTrue("el token es el del backend, no el de un proveedor", http.bodies.none { it.contains("sk-") })
        assertTrue(http.bodies.last().contains("\"intent\""))
        assertEquals("dev-123", http.lastDevice)
    }

    @Test fun elPerfilViajaConSuOrigenYSinLaMetaEscrita() = runBlocking {
        http.routes["/v1/propose"] = 200 to """{"proposal":{"proposalId":"p-org","ops":[]}}"""
        val perfil = SalditoProfile(
            profileVersion = 2,
            moneyScript = "vigilance",
            timeBias = "present",
            origins = mapOf("moneyScript" to "declared", "timeBias" to "inferred"),
        )
        gateway().propose(request().copy(profile = perfil))

        val cuerpo = http.bodies.last()
        val enviado = JSONObject(cuerpo).getJSONObject("profile")
        assertEquals("vigilance", enviado.getString("moneyScript"))
        // El contrato exige `profileVersion`; `version` era el desajuste del cliente.
        assertEquals(2, enviado.getInt("profileVersion"))
        assertFalse("el contrato no tiene `version`", enviado.has("version"))
        assertEquals("declared", enviado.getJSONObject("origin").getString("moneyScript"))
        assertEquals("inferred", enviado.getJSONObject("origin").getString("timeBias"))
        assertEquals("el origen solo de lo que viaja", 2, enviado.getJSONObject("origin").length())
        // D23: la meta que escribió la persona se queda en el teléfono, no viaja.
        assertFalse("la meta escrita no viaja", cuerpo.contains("goalsNote") || cuerpo.contains("meta"))
    }

    @Test fun laSesionEsAnonimaYNoLlevaClave() = runBlocking {
        http.routes["/v1/propose"] = 200 to """{"proposal":{"proposalId":"p","ops":[]}}"""
        gateway().propose(request())
        val sesion = http.bodies.first()
        assertEquals("dev-123", JSONObject(sesion).getString("deviceId"))
        assertFalse(sesion.contains("sk-"))
        assertNull("la sesión no lleva Authorization", http.authFor("/v1/session"))
    }

    @Test fun parseaLasDiezOpsDelContrato() = runBlocking {
        val date = "2026-12-04"
        http.routes["/v1/propose"] = 200 to
            JSONObject().put("proposal", proposalJson().put("ops", diezOps(date))).put("cupos", JSONObject()).toString()

        val p = gateway().propose(request())
        assertEquals("prop-test-1", p.proposalId)
        assertEquals(10, p.ops.size)
        assertTrue(p.requiresConfirmation)

        assertEquals(23000L, p.ops.filterIsInstance<OpAddTransaction>().single().amountCents)
        assertEquals(1L, p.ops.filterIsInstance<OpAddTransaction>().single().accountId)
        assertEquals(1, p.ops.filterIsInstance<OpTransfer>().size)
        assertEquals(3L, p.ops.filterIsInstance<OpGoalContribution>().single().goalId)
        assertEquals(4L, p.ops.filterIsInstance<OpSetBudget>().single().categoryId)
        assertEquals(1500000L, p.ops.filterIsInstance<OpAdjustGoal>().single().targetCents)
        assertEquals(12000L, p.ops.filterIsInstance<OpEditTransaction>().single().amountCents)
        assertEquals(7L, p.ops.filterIsInstance<OpDeleteTransaction>().single().txId)
        assertEquals(12, p.ops.filterIsInstance<OpEditDebt>().single().dueDay)
        assertEquals(9L, p.ops.filterIsInstance<OpDeleteDebt>().single().debtId)
        assertEquals(2000000L, p.ops.filterIsInstance<OpEditCard>().single().limitCents)
        assertNotNull("las destructivas conservan su frase", p.ops.filterIsInstance<OpDeleteDebt>().single().confirmText)
    }

    @Test fun opDesconocidaSeDescartaYNoRompeLaPropuesta() = runBlocking {
        http.routes["/v1/propose"] = 200 to JSONObject().put("proposal", proposalJson().put("ops", JSONArray().put(op("op-xxx-0001", "teleport", JSONObject())))).toString()
        assertEquals(0, gateway().propose(request()).ops.size)
    }

    @Test fun cupoAgotadoLlegaComo429ConMensajeParaElUsuario() {
        http.routes["/v1/propose"] = 429 to
            """{"error":{"code":"QUOTA_EXHAUSTED","message":"llegaste a las 2 consultas de hoy"}}"""
        val e = runCatching { runBlocking { gateway().propose(request()) } }.exceptionOrNull()
        assertTrue(e is SalditoException)
        assertEquals(429, (e as SalditoException).status)
        assertTrue(e!!.message!!.contains("llegaste"))
    }

    @Test fun faltaSuscripcionSePropagaConSuCodigo() {
        http.routes["/v1/propose"] = 402 to """{"error":{"code":"SUBSCRIPTION_REQUIRED","message":"hace falta el plan Pro"}}"""
        val e = runCatching { runBlocking { gateway().propose(request()) } }.exceptionOrNull()
        assertTrue(e is SalditoException)
        assertEquals(402, (e as SalditoException).status)
    }

    @Test fun elHealthRespondeYNoPideClave() = runBlocking {
        http.routes["/v1/health"] = 200 to """{"ok":true}"""
        assertEquals(SalditoProbe.OK, gateway().probe())
        assertNull("el health no lleva Authorization", http.authFor("/v1/health"))
    }

    @Test fun elHealthCaidoEsNoVerificado() = runBlocking {
        http.routes["/v1/health"] = 500 to ""
        assertEquals(SalditoProbe.UNREACHABLE, gateway().probe())
    }

    @Test fun elChatDelBackendDevuelveTexto() = runBlocking {
        http.routes["/v1/chat"] = 200 to """{"text":"Puedes gastar 20.000 esta semana."}"""
        val reply = gateway().chat(
            com.bambua.app.domain.SalditoChatRequest(
                contextVersion = "v1",
                message = "¿Puedo gastar?",
                channel = SalditoChannel.TEXT,
                locale = "es-CO",
                tone = SalditoTone.NEUTRAL,
            ),
        )
        assertEquals("Puedes gastar 20.000 esta semana.", reply.text)
    }

    @Test fun noHablaHttpFueraDeLoopback() = runBlocking {
        assertEquals(SalditoProbe.UNREACHABLE, gateway("http://example.com").probe())
        val e = runCatching { runBlocking { gateway("http://example.com").propose(request()) } }.exceptionOrNull()
        assertTrue(e is SalditoException)
        assertTrue(e!!.message!!.contains("HTTPS"))
    }

    /* ---------------------- plan Pro: manda lo que diga el servidor ---------------------- */

    @Test fun elReciboDePlaySeValidaEnElServidorConSesion() = runBlocking {
        http.routes["/v1/purchase/verify"] = 200 to
            """{"plan":"PAID","until":1800000000000,"productId":"saldito_pro_mensual"}"""
        val r = gateway().verifyPurchase(SalditoPurchase("recibo-abc", "saldito_pro_mensual"))

        assertTrue(r.paid)
        assertEquals(1800000000000L, r.until)
        assertEquals("Bearer tok-1", http.authFor("/v1/purchase/verify"))
        val cuerpo = JSONObject(http.bodies.last())
        assertEquals("recibo-abc", cuerpo.getString("purchaseToken"))
        assertEquals("saldito_pro_mensual", cuerpo.getString("productId"))
        assertEquals(listOf("/v1/session", "/v1/purchase/verify"), http.calls.toList())
    }

    @Test fun unaSuscripcionQuePlayYaNoDaPorActivaLlegaComo400() {
        http.routes["/v1/purchase/verify"] = 400 to """{"error":{"code":"PURCHASE_INACTIVE","message":"la suscripción no está activa"}}"""
        val e = runCatching {
            runBlocking { gateway().verifyPurchase(SalditoPurchase("recibo-abc", "saldito_pro_mensual")) }
        }.exceptionOrNull()
        assertTrue(e is SalditoException)
        assertEquals(400, (e as SalditoException).status)
        assertTrue(e!!.message!!.contains("no está activa"))
    }

    @Test fun elLimiteDeCambiosDeTelefonoLlegaComo409() {
        http.routes["/v1/purchase/verify"] = 409 to """{"error":{"code":"RELINK_LIMIT","message":"ya cambió de teléfono"}}"""
        val e = runCatching {
            runBlocking { gateway().verifyPurchase(SalditoPurchase("recibo-abc", "saldito_pro_anual")) }
        }.exceptionOrNull()
        assertEquals(409, (e as SalditoException).status)
    }

    @Test fun borrarLaCuentaSePideAlServidorConSesion() = runBlocking {
        http.routes["/v1/account/delete"] = 200 to """{"deleted":true}"""
        assertTrue(gateway().deleteAccount())
        assertEquals("Bearer tok-1", http.authFor("/v1/account/delete"))
        assertEquals(listOf("/v1/session", "/v1/account/delete"), http.calls.toList())
    }

    @Test fun siElServidorFallaAlBorrarSaltaUnErrorQueLaPantallaAtrapa() {
        // La pantalla desconecta igual, pero avisa de que el servidor no respondió: nunca dice que borró.
        http.routes["/v1/account/delete"] = 500 to ""
        val e = runCatching { runBlocking { gateway().deleteAccount() } }.exceptionOrNull()
        assertEquals(500, (e as SalditoException).status)
    }

    /* ------------------- referencias: posiciones del catálogo, nunca ids ------------------- */

    @Test fun conCatalogoLasReferenciasSonPosicionesQueTraduceElTelefono() {
        // Dos cuentas con ids internos 40 y 7: el motor ve acc_1 y acc_2, y no tiene forma de adivinarlos.
        val catalog = SalditoCatalog(
            accounts = listOf(SalditoCatalogEntry(1, "cuenta principal (efectivo)"), SalditoCatalogEntry(2, "cuenta 2 (ahorros)")),
            categories = listOf(SalditoCatalogEntry(1, "Transporte")),
            goals = listOf(SalditoCatalogEntry(1, "Viaje")),
            ids = mapOf("acc_1" to 40L, "acc_2" to 7L, "cat_1" to 12L, "goal_1" to 3L),
        )
        val ops = JSONArray()
            .put(op("op-trf-0001", "transfer", JSONObject().put("amountCents", 50000).put("date", "2026-12-04").put("fromAccountRef", "acc_1").put("toAccountRef", "acc_2")))
            .put(op("op-add-0002", "add_transaction", JSONObject().put("txType", "EXPENSE").put("amountCents", 23000).put("date", "2026-12-04").put("accountRef", "acc_2").put("categoryRef", "cat_1")))
            .put(op("op-goal-0003", "goal_contribution", JSONObject().put("goalRef", "goal_1").put("amountCents", 100000).put("direction", "in").put("date", "2026-12-04")))
            .put(op("op-dtx-0004", "delete_transaction", JSONObject().put("txRef", "tx_9")))
        val p = SalditoProtocol.parseProposal(JSONObject().put("proposal", proposalJson().put("ops", ops)).toString(), catalog)

        val trf = p.ops.filterIsInstance<OpTransfer>().single()
        assertEquals(40L, trf.fromAccountId)
        assertEquals(7L, trf.toAccountId)
        val alta = p.ops.filterIsInstance<OpAddTransaction>().single()
        assertEquals(7L, alta.accountId)
        assertEquals(12L, alta.categoryId)
        assertEquals(3L, p.ops.filterIsInstance<OpGoalContribution>().single().goalId)
        assertEquals("movimientos y deudas no van en el catálogo: la referencia sigue siendo el id", 9L, p.ops.filterIsInstance<OpDeleteTransaction>().single().txId)
    }

    @Test fun unaReferenciaQueNoEstaEnElCatalogoNuncaCaeEnUnIdInterno() {
        val catalog = SalditoCatalog(accounts = listOf(SalditoCatalogEntry(1, "cuenta principal")), ids = mapOf("acc_1" to 40L))
        fun transfer(id: String, desde: String) =
            op(id, "transfer", JSONObject().put("amountCents", 50000).put("date", "2026-12-04").put("fromAccountRef", desde).put("toAccountRef", "acc_1"))
        // El motor inventa una segunda cuenta, o escribe el prefijo equivocado, o un número suelto.
        // En este teléfono existe una cuenta con id interno 3 y otra con id 2: ninguna puede recibir la op.
        val ops = JSONArray()
            .put(transfer("op-trf-0001", "acc_2"))
            .put(transfer("op-trf-0002", "account_3"))
            .put(transfer("op-trf-0003", "3"))
            .put(transfer("op-trf-0004", "acc_01"))
            .put(transfer("op-trf-0005", "accounts_1"))

        val conCatalogo = SalditoProtocol.parseProposal(JSONObject().put("proposal", proposalJson().put("ops", ops)).toString(), catalog)
        assertTrue("ninguna op apunta a una cuenta que no está en el catálogo: ${conCatalogo.ops}", conCatalogo.ops.isEmpty())

        // Sin catálogo (tests, propuesta de ejemplo) el número sigue siendo el id: nada cambió ahí.
        val sinCatalogo = SalditoProtocol.parseProposal(JSONObject().put("proposal", proposalJson().put("ops", ops)).toString())
        assertEquals(listOf(2L, 3L, 3L, 1L, 1L), sinCatalogo.ops.filterIsInstance<OpTransfer>().map { it.fromAccountId })
    }
}

/** La elección del camino: con servidor guardado hay gateway; sin servidor no hay nada que llamar. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoGatewayChoiceTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before fun setUp() = SalditoConfig.clear(ctx)

    @Test fun elUnicoCaminoEsElBackend() {
        SalditoConfig.setServerUrl(ctx, "https://api.saldito.test")
        assertTrue(SalditoLocal.gateway(ctx) is SalditoBackendGateway)
    }

    @Test fun sinServidorNoHayGateway() {
        assertNull(SalditoLocal.gateway(ctx))
        assertFalse(SalditoConfig.isConfigured(ctx))
    }
}

/** HTTP/1.1 mínimo: una respuesta por conexión, suficiente para probar el cliente. */
private class TinyHttpServer {
    private val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))

    val port: Int get() = server.localPort

    val routes: MutableMap<String, Pair<Int, String>> = java.util.Collections.synchronizedMap(mutableMapOf())
    @Volatile var lastBody: String = ""
    @Volatile var lastAuth: String? = null
    @Volatile var lastNonce: String? = null
    @Volatile var lastDevice: String? = null
    val bodies: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    val calls: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    private val auths: MutableMap<String, String?> = java.util.Collections.synchronizedMap(mutableMapOf())

    fun authFor(path: String): String? = auths[path]

    private val worker = Thread {
        runCatching {
            while (!server.isClosed) server.accept().use { handle(it) }
        }
    }

    fun start() {
        worker.isDaemon = true
        worker.start()
    }

    fun stop() {
        runCatching { server.close() }
    }

    private fun handle(s: Socket) {
        val input = s.getInputStream()
        val requestLine = readLine(input) ?: return
        val path = requestLine.split(" ").getOrNull(1)?.substringBefore('?') ?: "/"
        var length = 0
        var auth: String? = null
        var nonce: String? = null
        var device: String? = null
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val i = line.indexOf(':')
            if (i <= 0) continue
            val name = line.substring(0, i).trim().lowercase()
            val value = line.substring(i + 1).trim()
            when (name) {
                "content-length" -> length = value.toIntOrNull() ?: 0
                "authorization" -> auth = value
                "x-session-nonce" -> nonce = value
                "x-device-id" -> device = value
            }
        }
        // Content-Length son BYTES: leer por bytes (el cuerpo lleva acentos en UTF-8).
        val bytesBody = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(bytesBody, read, length - read)
            if (n < 0) break
            read += n
        }
        lastBody = String(bytesBody, 0, read, Charsets.UTF_8)
        lastAuth = auth
        lastNonce = nonce
        lastDevice = device
        bodies += lastBody
        calls += path
        auths[path] = auth

        val (code, payload) = routes[path] ?: (404 to """{"error":{"code":"NOT_FOUND","message":"ruta desconocida"}}""")
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 $code ${if (code in 200..299) "OK" else "Error"}\r\n" +
            "Content-Type: application/json\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        s.getOutputStream().apply {
            write(head.toByteArray(Charsets.UTF_8))
            write(bytes)
            flush()
        }
    }

    private fun readLine(input: java.io.InputStream): String? {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val c = input.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (prev == '\r'.code && c == '\n'.code) {
                sb.setLength(sb.length - 1)
                return sb.toString()
            }
            sb.append(c.toChar())
            prev = c
        }
    }
}
