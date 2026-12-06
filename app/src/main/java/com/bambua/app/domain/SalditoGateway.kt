// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: puerta del motor Saldito (interfaz de dominio puro, D7). Aquí no
// hay HTTP ni llamadas: el único cliente es data/SalditoHttpGateway.kt (D10) y habla con el servidor.
package com.bambua.app.domain

import java.time.LocalDate

/** Canal por el que entró la intención. La voz ya viene transcrita por el teléfono (D3 = V1). */
enum class SalditoChannel { TEXT, VOICE, BUTTON }

/** Tono de los textos; reusa la preferencia `colombianTone` del onboarding. */
enum class SalditoTone { NEUTRAL, COLOMBIAN, DIRECT }

/** Forma de la respuesta del motor. */
enum class SalditoReplyMode { ANSWER, QUESTION, PROPOSAL, REFUSED }

/**
 * Hechos agregados que el teléfono calcula y envía (ARQUITECTURA-SALDITO.md §6).
 * Nunca incluye movimientos, descripciones, notas ni saldos por cuenta.
 */
data class SalditoFacts(
    val asOf: LocalDate,
    val currency: String,
    val locale: String,
    val state: SalditoState,
    val runwayMonths: Double,
    val weeklyBalanceCents: Long,
    val weeklyIncomeCents: Long,
    val streakDays: Int,
)

data class SalditoContext(
    val deviceId: String,
    val facts: SalditoFacts,
    val profile: SalditoProfile? = null,
    val consentVersion: String? = null,
)

/**
 * Cupos que devuelve el servidor. `day` es el día UTC con el que el servidor contó: el teléfono puede
 * ir un día atrás (medido 2026-12-05) y no debe decidir el día por su cuenta.
 */
data class SalditoServerQuota(
    val limit: Int,
    val used: Int,
    val left: Int,
    val day: String? = null,
)

data class SalditoContextReceipt(
    val contextVersion: String,
    val profileVersion: Int? = null,
    val warnings: List<String> = emptyList(),
)

/** Perfil efímero (D5 b): viaja en la petición y el servidor no lo persiste. */
data class SalditoProfile(
    val profileVersion: Int,
    val tone: SalditoTone = SalditoTone.NEUTRAL,
    val moneyScript: String? = null,
    val timeBias: String? = null,
    val debtAvoidance: String? = null,
    val cushionRule: String? = null,
    val abandonmentSignal: String? = null,
    /** Tolerancia declarada al riesgo (TX-1, escala `G-riesgo`). */
    val riskTolerance: String? = null,
    val riskGap: String? = null,
    /**
     * Origen de cada rasgo que viaja: `moneyScript` → `declared`, `timeBias` → `inferred`…
     * D22 (2026-12-05): el motor tiene que poder distinguir una intención que el usuario declaró de un
     * hecho que la app observó, y por eso el origen viaja junto al valor. Solo códigos; nunca el texto
     * de las respuestas del test.
     */
    val origins: Map<String, String> = emptyMap(),
)

data class SalditoCatalogEntry(val ref: Long, val label: String)

/**
 * Entidades que el motor puede referenciar; salen del Snapshot local.
 *
 * Minimización (ARQUITECTURA-SALDITO §6, D2 y D5): las referencias son **posiciones** (`acc_1`,
 * `cat_2`…), nunca ids internos de la base; las cuentas y las tarjetas viajan **sin su nombre** (solo
 * el tipo de cuenta, o su orden); las categorías, las metas y los presupuestos conservan el nombre
 * porque el motor lo necesita para entender la frase (decidido en D5 b).
 *
 * [ids] es la traducción posición → id real y **no se serializa**: vive solo en el teléfono.
 */
data class SalditoCatalog(
    val accounts: List<SalditoCatalogEntry> = emptyList(),
    val cards: List<SalditoCatalogEntry> = emptyList(),
    val categories: List<SalditoCatalogEntry> = emptyList(),
    val goals: List<SalditoCatalogEntry> = emptyList(),
    val budgets: List<SalditoCatalogEntry> = emptyList(),
    val ids: Map<String, Long> = emptyMap(),
) {
    /** Id real detrás de una referencia del catálogo (`acc_1`), o `null` si no está en este catálogo. */
    fun idOf(ref: String): Long? = ids[ref]
}

/** Lo que el servidor confirma sobre el plan de esta cuenta anónima. */
data class SalditoEntitlement(val paid: Boolean, val until: Long)

data class SalditoChatRequest(
    val contextVersion: String,
    val message: String,
    val channel: SalditoChannel,
    val locale: String,
    val tone: SalditoTone,
    val history: List<SalditoTurn> = emptyList(),
)

data class SalditoTurn(val fromUser: Boolean, val text: String)

data class SalditoChatReply(
    val mode: SalditoReplyMode,
    val text: String,
    val proposal: Proposal? = null,
    val dignityApplied: Boolean = false,
    val requestId: String? = null,
)

data class SalditoProposeRequest(
    val contextVersion: String,
    val intent: String,
    val channel: SalditoChannel,
    val locale: String,
    val tone: SalditoTone,
    val catalog: SalditoCatalog? = null,
    /** Hechos agregados del teléfono; viajan en la petición y no se persisten (D5 b). */
    val facts: SalditoFacts? = null,
    val profile: SalditoProfile? = null,
)

/**
 * Puerta única al motor. El motor es propietario y vive en el servidor; la única implementación es el
 * cliente HTTP `SalditoBackendGateway` (D10), que habla con el backend del operador. Prompts, claves y
 * orquestación no existen en este repo (ARQUITECTURA-SALDITO §3).
 */
interface SalditoGateway {
    suspend fun putContext(context: SalditoContext): SalditoContextReceipt
    suspend fun chat(request: SalditoChatRequest): SalditoChatReply
    suspend fun propose(request: SalditoProposeRequest): Proposal

    /**
     * Comprueba que el servidor guardado responde, sin gastar una propuesta: `GET /v1/health`.
     * `UNCHECKED` por defecto para que un doble de test no tenga que implementarlo.
     */
    suspend fun probe(): SalditoProbe = SalditoProbe.UNCHECKED

    /**
     * Valida en el servidor un recibo de Play para la cuenta anónima de este teléfono. Devuelve
     * `null` si este gateway no habla con el servidor: el plan solo cambia con el visto bueno del
     * servidor (D10), nunca porque el teléfono lo diga.
     */
    suspend fun verifyPurchase(purchase: SalditoPurchase): SalditoEntitlement? = null

    /** Borra del servidor la cuenta anónima de este teléfono (derecho de supresión). */
    suspend fun deleteAccount(): Boolean = false
}

/** Resultado de comprobar la dirección del servidor. */
enum class SalditoProbe {
    /** El servidor de Saldito responde. */
    OK,

    /** El servidor rechazó la dirección (401/403): no es el de Bambua o no acepta este teléfono. */
    REJECTED,

    /** No se pudo comprobar (sin red, DNS, timeout, 404 de ruta...). No significa que esté mal. */
    UNREACHABLE,

    /** No se intentó (doble de test, o no hay gateway). */
    UNCHECKED,
}
