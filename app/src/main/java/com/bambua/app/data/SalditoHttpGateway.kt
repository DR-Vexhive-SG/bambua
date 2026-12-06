// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: cliente de Saldito. El teléfono habla únicamente con el
// backend del operador (D10, `saldito-backend/`: `/v1/session` + `/v1/propose`), que es el único que
// conoce al proveedor del modelo. Aquí no viven prompts ni claves (ARQUITECTURA-SALDITO §3).
package com.bambua.app.data

import com.bambua.app.data.db.TxType
import com.bambua.app.domain.GoalDirection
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
import com.bambua.app.domain.Precondition
import com.bambua.app.domain.PreconditionEntity
import com.bambua.app.domain.PreconditionKind
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.SalditoCatalog
import com.bambua.app.domain.SalditoChannel
import com.bambua.app.domain.SalditoEntitlement
import com.bambua.app.domain.SalditoPurchase
import com.bambua.app.domain.SalditoServerQuota
import com.bambua.app.domain.SalditoChatReply
import com.bambua.app.domain.SalditoChatRequest
import com.bambua.app.domain.SalditoContext
import com.bambua.app.domain.SalditoContextReceipt
import com.bambua.app.domain.SalditoFacts
import com.bambua.app.domain.SalditoGateway
import com.bambua.app.domain.SalditoOp
import com.bambua.app.domain.SalditoProbe
import com.bambua.app.domain.SalditoProfile
import com.bambua.app.domain.SalditoProposeRequest
import com.bambua.app.domain.SalditoReplyMode
import com.bambua.app.domain.SalditoTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.time.LocalDate

/** Error del motor tal como llegó del proveedor o del backend. 402 = falta suscripción; 429 = cupo. */
class SalditoException(val status: Int?, message: String) : Exception(message)

/** El servidor no contestó a tiempo. No es lo mismo que estar sin red: había conexión. */
class SalditoTimeoutException : IOException("el servidor no contestó a tiempo")

/**
 * Camino normal: el teléfono habla con el servidor del operador, nunca con el proveedor del LLM.
 *
 * Hay dos servidores con el mismo contrato de propuesta:
 * - `saldito-backend/` (docker local): `/v1/session` con el `deviceId` del teléfono.
 * - el Worker de Cloudflare (`zerog-tee-gateway/`): registro del dispositivo con la clave de
 *   arranque, `/v1/session` con la credencial del dispositivo y `/v1/propose` con el JWT de sesión.
 *   El prompt de Saldito vive en el Worker; el teléfono solo manda la intención y los agregados.
 *
 * `bootstrapKey` solo viene en la compilación de depuración: sin ella se usa el contrato del backend
 * local. La credencial del dispositivo se guarda en el teléfono y se reutiliza.
 *
 * La sesión se pide por cada propuesta: el token es de vida corta y de un solo uso, así que no se
 * guarda.
 */
class SalditoBackendGateway(
    private val serverUrl: String,
    private val deviceId: String,
    private val bootstrapKey: String = "",
    secret: String? = null,
    private val saveSecret: (String) -> Unit = {},
) : SalditoGateway {

    private var deviceSecret: String? = secret?.takeIf { it.isNotBlank() }

    override suspend fun putContext(context: SalditoContext): SalditoContextReceipt =
        SalditoProtocol.localReceipt(context)

    override suspend fun propose(request: SalditoProposeRequest): Proposal {
        val s = session()
        val body = JSONObject()
            .put("intent", request.intent)
            .put("locale", request.locale)
            .put("tone", request.tone.name.lowercase())
            .put("channel", request.channel.name.lowercase())
        request.facts?.let { body.put("facts", SalditoProtocol.factsJson(it)) }
        request.profile?.let { body.put("profile", SalditoProtocol.profileJson(it)) }
        request.catalog?.let { body.put("catalog", SalditoProtocol.catalogJson(it)) }

        // El backend deja al motor hasta 60 s (router.js) y recién entonces responde con un error y
        // devuelve el cupo. La app espera un poco más para recibir esa respuesta en vez de rendirse antes
        // (MEDIDO 2026-12-04: con 60 s en ambos lados, la app decía "no hay conexión" cuando el motor tardaba).
        val reply = post("/v1/propose", body, s.token, readTimeoutMs = 75_000, nonce = s.nonce)
        // El backend envuelve la propuesta: {"proposal": {...}, "cupos": {...}}.
        val raw = reply.optJSONObject("proposal")?.toString() ?: reply.toString()
        // Las referencias del catálogo son posiciones: se traducen a ids reales aquí, en el teléfono.
        return SalditoProtocol.parseProposal(raw, request.catalog).copy(
            intentText = request.intent,
            factsCents = request.facts?.let { listOf(it.weeklyBalanceCents, it.weeklyIncomeCents) }.orEmpty(),
            nonce = reply.optString("nonce").ifBlank { s.nonce.orEmpty() }.ifBlank { null },
            nonceExpiresAt = reply.optLong("nonceExpiresAt", 0L).takeIf { it > 0L } ?: s.nonceExpiresAt,
            sessionId = reply.optString("sessionId").ifBlank { s.sessionId.orEmpty() }.ifBlank { null },
            // El servidor dice qué día y cuántas consultas lleva: es la verdad del cupo, no el reloj
            // del teléfono (que puede ir un día atrás).
            serverQuota = reply.optJSONObject("cupos")?.let {
                SalditoServerQuota(
                    limit = it.optInt("limit"),
                    used = it.optInt("used"),
                    left = it.optInt("left"),
                    day = it.optString("day").ifBlank { null },
                )
            },
        )
    }

    override suspend fun chat(request: SalditoChatRequest): SalditoChatReply {
        val s = session()
        val body = JSONObject()
            .put("message", request.message)
            .put("locale", request.locale)
            .put("tone", request.tone.name.lowercase())
            .put(
                "history",
                JSONArray().apply {
                    request.history.forEach { put(JSONObject().put("fromUser", it.fromUser).put("text", it.text)) }
                },
            )
        val reply = post("/v1/chat", body, s.token)
        return SalditoChatReply(
            mode = SalditoReplyMode.ANSWER,
            text = reply.optString("text").trim(),
            requestId = reply.optString("requestId").ifBlank { null },
        )
    }

    /**
     * `POST /v1/purchase/verify`: el servidor valida el recibo con Google Play y guarda el plan hasta
     * el vencimiento que informa Play. El teléfono solo lleva el recibo; nunca decide el plan.
     */
    override suspend fun verifyPurchase(purchase: SalditoPurchase): SalditoEntitlement {
        val s = session()
        val body = JSONObject().put("purchaseToken", purchase.purchaseToken).put("productId", purchase.productId)
        val reply = post("/v1/purchase/verify", body, s.token)
        return SalditoEntitlement(paid = reply.optString("plan") == "PAID", until = reply.optLong("until"))
    }

    /** `POST /v1/account/delete`: derecho de supresión de la cuenta anónima del servidor. */
    override suspend fun deleteAccount(): Boolean {
        val s = session()
        return post("/v1/account/delete", JSONObject(), s.token).optBoolean("deleted")
    }

    /** `GET /v1/health` (sin token): 2xx = el servidor responde; 401/403 = la dirección es de otro. */
    override suspend fun probe(): SalditoProbe = withContext(Dispatchers.IO) {
        val url = SalditoProtocol.https(base()) { it + "/v1/health" }
            ?: return@withContext SalditoProbe.UNREACHABLE
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Device-Id", deviceId)
        }
        try {
            when (conn.responseCode) {
                in 200..299 -> SalditoProbe.OK
                401, 403 -> SalditoProbe.REJECTED
                else -> SalditoProbe.UNREACHABLE
            }
        } catch (e: IOException) {
            SalditoProbe.UNREACHABLE
        } finally {
            conn.disconnect()
        }
    }

    /** La dirección puede venir con o sin `/v1`: el contrato fija las rutas y acá se normaliza. */
    private fun base(): String = serverUrl.trim().trimEnd('/').removeSuffix("/v1")

    private data class Session(
        val token: String,
        val nonce: String?,
        val sessionId: String?,
        val nonceExpiresAt: Long?,
    )

    private suspend fun session(): Session {
        if (bootstrapKey.isNotBlank()) return workerSession()
        val reply = post("/v1/session", JSONObject().put("deviceId", deviceId), null)
        return sessionOf(reply)
    }

    /**
     * Worker: la credencial del dispositivo se gasta en `/v1/register` una sola vez y luego se cambia
     * por un JWT de sesión. El nonce viene firmado dentro del token y se manda en cada propuesta.
     */
    private suspend fun workerSession(): Session {
        val secret = deviceSecret ?: register()
        val reply = post("/v1/session", JSONObject(), secret)
        return sessionOf(reply)
    }

    /**
     * Worker: primero se pide un desafío de un solo uso atado a este `device_id`; sin él, el registro
     * responde `426 upgrade_required`. La clave de arranque solo existe en la compilación debug.
     */
    private suspend fun register(): String {
        val challenge = post(
            "/v1/register/challenge",
            JSONObject().put("device_id", deviceId),
            token = null,
        )
        val nonce = challenge.optString("nonce").takeIf { it.isNotBlank() }
            ?: throw SalditoException(null, "el servidor no emitió el desafío")
        val body = JSONObject()
            .put("device_id", deviceId)
            .put("bootstrap_key", bootstrapKey)
            .put("nonce", nonce)
        val reply = post("/v1/register", body, token = null)
        val secret = reply.optString("device_secret").takeIf { it.isNotBlank() }
            ?: throw SalditoException(null, "el servidor no registró el dispositivo")
        deviceSecret = secret
        saveSecret(secret)
        return secret
    }

    private fun sessionOf(reply: JSONObject): Session {
        val token = reply.optString("token").takeIf { it.isNotBlank() }
            ?: throw SalditoException(null, "el servidor no devolvió la sesión")
        return Session(
            token = token,
            nonce = reply.optString("nonce").ifBlank { null },
            sessionId = reply.optString("sessionId").ifBlank { null },
            nonceExpiresAt = reply.optLong("nonceExpiresAt", 0L).takeIf { it > 0L },
        )
    }

    /* ------------------------------- HTTP -------------------------------- */

    private suspend fun post(
        path: String,
        body: JSONObject,
        token: String?,
        readTimeoutMs: Int = 60_000,
        nonce: String? = null,
    ): JSONObject =
        withContext(Dispatchers.IO) {
            val url = SalditoProtocol.https(base()) { it + path }
                ?: throw SalditoException(null, "Saldito solo habla por HTTPS")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Device-Id", deviceId)
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                if (nonce != null) setRequestProperty("X-Session-Nonce", nonce)
            }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    // El backend responde {"error":{"code":"...","message":"..."}}: se muestra el
                    // mensaje para el usuario, no un JSON crudo; el código manda para la pantalla.
                    throw SalditoException(code, SalditoProtocol.errorMessage(code, text))
                }
                JSONObject(text)
            } catch (e: SocketTimeoutException) {
                throw SalditoTimeoutException()
            } finally {
                conn.disconnect()
            }
        }
}

/** Sobre HTTP y parseo del contrato v1. El prompt vive en el servidor: aquí solo viaja la petición. */
internal object SalditoProtocol {
    // 10.0.2.2 es el loopback del host visto desde el emulador de Android: sirve para el docker local.
    private val LOOPBACK = setOf("127.0.0.1", "localhost", "::1", "10.0.2.2")

    fun https(base: String, path: (String) -> String): URL? {
        val url = runCatching { URL(path(base)) }.getOrNull() ?: return null
        if (url.protocol != "https" && url.host !in LOOPBACK) return null
        return url
    }

    fun errorMessage(code: Int, text: String): String = runCatching {
        val err = JSONObject(text).optJSONObject("error")
        listOfNotNull(
            err?.optString("message")?.ifBlank { null },
            err?.optString("code")?.ifBlank { null }?.takeIf { m -> !text.contains(m) },
        ).joinToString(": ")
    }.getOrNull()?.ifBlank { null } ?: text.take(400).ifBlank { "HTTP $code" }

    fun localReceipt(context: SalditoContext): SalditoContextReceipt {
        val version = "${context.facts.asOf}-${context.facts.hashCode().toUInt().toString(16)}"
        return SalditoContextReceipt(contextVersion = version, profileVersion = context.profile?.profileVersion)
    }

    fun factsJson(f: SalditoFacts): JSONObject = JSONObject()
        .put("asOf", f.asOf.toString())
        .put("currency", f.currency)
        .put("state", f.state.name.lowercase())
        .put("runwayMonths", f.runwayMonths)
        .put("weeklyBalanceCents", f.weeklyBalanceCents)
        .put("weeklyIncomeCents", f.weeklyIncomeCents)
        .put("streakDays", f.streakDays)

    fun profileJson(p: SalditoProfile): JSONObject = JSONObject()
        // El contrato exige `profileVersion` (Profile.required); `version` era un desajuste del cliente.
        .put("profileVersion", p.profileVersion)
        .put("tone", p.tone.name.lowercase())
        .apply {
            p.moneyScript?.let { put("moneyScript", it) }
            p.timeBias?.let { put("timeBias", it) }
            p.debtAvoidance?.let { put("debtAvoidance", it) }
            p.cushionRule?.let { put("cushionRule", it) }
            p.abandonmentSignal?.let { put("abandonmentSignal", it) }
            p.riskTolerance?.let { put("riskTolerance", it) }
            p.riskGap?.let { put("riskGap", it) }
            // D22: el origen dice si el valor lo declaró la persona o lo midió la app. Solo códigos.
            if (p.origins.isNotEmpty()) put("origin", JSONObject(p.origins as Map<*, *>))
        }

    fun catalogJson(c: SalditoCatalog): JSONObject = JSONObject()
        .put("accounts", entries(c.accounts.map { "acc_${it.ref}" to it.label }))
        .put("cards", entries(c.cards.map { "card_${it.ref}" to it.label }))
        .put("categories", entries(c.categories.map { "cat_${it.ref}" to it.label }))
        .put("goals", entries(c.goals.map { "goal_${it.ref}" to it.label }))
        .put("budgets", entries(c.budgets.map { "budget_${it.ref}" to it.label }))

    private fun entries(pairs: List<Pair<String, String>>): JSONArray =
        JSONArray().apply { pairs.forEach { put(JSONObject().put("ref", it.first).put("label", it.second)) } }

    /**
     * Acepta el objeto directo o envuelto en `{"proposal": {...}}`, con o sin cercas de código.
     *
     * Con [catalog], las referencias (`acc_1`, `cat_2`…) son posiciones de ese catálogo y se traducen
     * a los ids reales del teléfono; solo `tx_7` y `debt_9` (que no viajan en él), y todo el caso sin
     * catálogo, conservan el significado anterior: el número es el id.
     */
    fun parseProposal(rawIn: String, catalog: SalditoCatalog? = null): Proposal {
        val raw = rawIn.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val root = runCatching { JSONObject(raw) }.getOrElse { throw SalditoException(null, "JSON inválido: ${raw.take(120)}") }
        val obj = root.optJSONObject("proposal") ?: root
        val opsJson = obj.optJSONArray("ops") ?: JSONArray()
        val ops = ArrayList<SalditoOp>(opsJson.length())
        for (i in 0 until opsJson.length()) {
            val o = opsJson.optJSONObject(i) ?: continue
            runCatching { parseOp(o, resolver(catalog)) }.getOrNull()?.let { ops += it }
        }
        return Proposal(
            proposalId = obj.optString("proposalId").ifBlank { "prop-${System.currentTimeMillis()}" },
            ops = ops,
            summary = obj.optString("summary").ifBlank { null },
            requiresConfirmation = obj.optBoolean("requiresConfirmation", true),
        )
    }

    /** Referencias que no viajan en el catálogo y siguen siendo el id interno del teléfono. */
    private val ID_PREFIXES = setOf("tx", "debt")

    /**
     * Con [catalog], las referencias (`acc_1`, `cat_2`…) son posiciones de ese catálogo y se traducen a
     * los ids reales del teléfono. Solo `tx_` y `debt_`, que no viajan en el catálogo, siguen siendo el
     * id interno. Cualquier otra cosa que no esté en el catálogo (`acc_9` habiendo dos cuentas,
     * `account_3`, `3`) se resuelve a `null` y la op se descarta o queda sin ese campo: nunca se cae al
     * número, porque un id interno puede existir por casualidad y la op apuntaría a otra cuenta.
     *
     * Sin catálogo (tests y propuesta de ejemplo), el número de la referencia es el id.
     */
    private fun resolver(catalog: SalditoCatalog?): (String) -> Long? = { ref ->
        when {
            catalog == null -> number(ref)
            ref.substringBefore('_') in ID_PREFIXES -> number(ref)
            else -> catalog.idOf(ref)
        }
    }

    private fun parseOp(o: JSONObject, idOf: (String) -> Long?): SalditoOp {
        val id = o.getString("id")
        val kind = o.getString("op")
        val description = o.optString("description").ifBlank { kind }
        val rationale = o.optString("rationale").ifBlank { null }
        val confirm = o.optString("confirmText").ifBlank { null }
        val pre = o.optJSONObject("precondition")?.let { parsePrecondition(it, idOf) }
        val p = o.optJSONObject("payload") ?: JSONObject()

        return when (kind) {
            "add_transaction" -> OpAddTransaction(
                id = id, description = description, rationale = rationale, precondition = pre,
                txType = TxType.valueOf(p.getString("txType")),
                amountCents = p.getLong("amountCents"),
                date = isoDate(p.getString("date")) ?: throw SalditoException(null, "fecha inválida"),
                txDescription = p.optString("description").ifBlank { null },
                categoryId = idOf(p.optString("categoryRef")),
                accountId = idOf(p.optString("accountRef")),
                cardId = idOf(p.optString("cardRef")),
                installments = p.optInt("installments", 1).coerceAtLeast(1),
                debtId = idOf(p.optString("debtRef")),
                note = p.optString("note").ifBlank { null },
            )
            "transfer" -> OpTransfer(
                id = id, description = description, rationale = rationale, precondition = pre,
                amountCents = p.getLong("amountCents"),
                date = isoDate(p.getString("date")) ?: throw SalditoException(null, "fecha inválida"),
                fromAccountId = idOf(p.optString("fromAccountRef")) ?: throw SalditoException(null, "fromAccountRef"),
                toAccountId = idOf(p.optString("toAccountRef")) ?: throw SalditoException(null, "toAccountRef"),
                note = p.optString("note").ifBlank { null },
            )
            "goal_contribution" -> OpGoalContribution(
                id = id, description = description, rationale = rationale, precondition = pre,
                goalId = idOf(p.optString("goalRef")) ?: throw SalditoException(null, "goalRef"),
                accountId = idOf(p.optString("accountRef")),
                amountCents = p.getLong("amountCents"),
                direction = if (p.getString("direction").equals("out", true)) GoalDirection.OUT else GoalDirection.IN,
                date = isoDate(p.getString("date")) ?: throw SalditoException(null, "fecha inválida"),
            )
            "set_budget" -> OpSetBudget(
                id = id, description = description, rationale = rationale, precondition = pre,
                categoryId = idOf(p.optString("categoryRef")) ?: throw SalditoException(null, "categoryRef"),
                limitCents = p.getLong("limitCents"),
            )
            "adjust_goal" -> OpAdjustGoal(
                id = id, description = description, rationale = rationale, precondition = pre,
                goalId = idOf(p.optString("goalRef")) ?: throw SalditoException(null, "goalRef"),
                targetCents = if (p.has("targetCents")) p.getLong("targetCents") else null,
                deadline = isoDate(p.optString("deadline")),
            )
            "edit_transaction" -> OpEditTransaction(
                id = id, description = description, confirmText = confirm, rationale = rationale, precondition = pre,
                txId = idOf(p.optString("txRef")) ?: throw SalditoException(null, "txRef"),
                amountCents = if (p.has("amountCents")) p.getLong("amountCents") else null,
                date = isoDate(p.optString("date")),
                txDescription = p.optString("description").ifBlank { null },
                categoryId = idOf(p.optString("categoryRef")),
                accountId = idOf(p.optString("accountRef")),
                cardId = idOf(p.optString("cardRef")),
                note = p.optString("note").ifBlank { null },
            )
            "delete_transaction" -> OpDeleteTransaction(
                id = id, description = description, confirmText = confirm, rationale = rationale, precondition = pre,
                txId = idOf(p.optString("txRef")) ?: throw SalditoException(null, "txRef"),
            )
            "edit_debt" -> OpEditDebt(
                id = id, description = description, confirmText = confirm, rationale = rationale, precondition = pre,
                debtId = idOf(p.optString("debtRef")) ?: throw SalditoException(null, "debtRef"),
                name = p.optString("name").ifBlank { null },
                creditor = p.optString("creditor").ifBlank { null },
                installmentCents = if (p.has("installmentCents")) p.getLong("installmentCents") else null,
                dueDay = if (p.has("dueDay")) p.getInt("dueDay") else null,
                deadline = isoDate(p.optString("deadline")),
                accountId = idOf(p.optString("accountRef")),
            )
            "delete_debt" -> OpDeleteDebt(
                id = id, description = description, confirmText = confirm, rationale = rationale, precondition = pre,
                debtId = idOf(p.optString("debtRef")) ?: throw SalditoException(null, "debtRef"),
            )
            "edit_card" -> OpEditCard(
                id = id, description = description, confirmText = confirm, rationale = rationale, precondition = pre,
                cardId = idOf(p.optString("cardRef")) ?: throw SalditoException(null, "cardRef"),
                name = p.optString("name").ifBlank { null },
                limitCents = if (p.has("limitCents")) p.getLong("limitCents") else null,
                closingDay = if (p.has("closingDay")) p.getInt("closingDay") else null,
                dueDay = if (p.has("dueDay")) p.getInt("dueDay") else null,
                payAccountId = idOf(p.optString("payAccountRef")),
            )
            else -> throw SalditoException(null, "op desconocida: $kind")
        }
    }

    private fun parsePrecondition(o: JSONObject, idOf: (String) -> Long?): Precondition? = runCatching {
        Precondition(
            kind = PreconditionKind.valueOf(o.getString("kind").uppercase()),
            entity = o.optString("entity").takeIf { it.isNotBlank() }?.let { PreconditionEntity.valueOf(it.uppercase()) },
            ref = idOf(o.optString("ref")),
            cents = if (o.has("cents")) o.getLong("cents") else null,
            days = if (o.has("days")) o.getInt("days") else null,
        )
    }.getOrNull()

    private fun number(ref: String): Long? = ref.substringAfterLast('_')?.toLongOrNull()

    private fun isoDate(value: String?): LocalDate? =
        value?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}
