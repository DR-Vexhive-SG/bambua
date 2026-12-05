// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: perfil de conducta inferido en el teléfono (R6, D5 b). Se calcula
// con los datos locales y viaja efímero dentro de cada propuesta; el servidor no lo persiste.
package com.bambua.app.domain

import com.bambua.app.data.db.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Infiere el perfil financiero de la teoría R6 (`TEORIA-PERFIL-R6.md`) a partir de la conducta local.
 *
 * Reglas obligatorias de R6 §4, aplicadas tal cual:
 * 1. ningún rasgo con menos de [MIN_EVENTS] eventos o [MIN_DAYS] días de observación;
 * 2. ventana móvil de [WINDOW_DAYS] días, nunca el histórico completo;
 * 3. `unknown` es el estado por defecto: un campo que no se puede medir viaja como `null`;
 * 4. el rasgo no se le dice al usuario, solo cambia lo que Saldito propone.
 *
 * Solo se infieren los rasgos con señal en los datos del teléfono. Los otros tres del contrato
 * (`moneyScript`, `cushionRule`, `riskGap`) necesitan datos que hoy la app no registra —el declarado por
 * el usuario y las pantallas que abre—, así que quedan en `null` en vez de inventarse.
 */
/** Los seis campos del contrato, con la clave que viaja en el JSON. */
enum class SalditoProfileField(val key: String) {
    MONEY_SCRIPT("moneyScript"),
    TIME_BIAS("timeBias"),
    DEBT_AVOIDANCE("debtAvoidance"),
    CUSHION_RULE("cushionRule"),
    ABANDONMENT_SIGNAL("abandonmentSignal"),
    RISK_GAP("riskGap"),
}

object SalditoProfileInference {

    /** Versión del perfil que entiende el motor (el contrato la lleva en cada petición). */
    const val VERSION = 1

    /** Ventana móvil de la conducta (R6 §4.2). */
    const val WINDOW_DAYS = 30L

    /** Mínimo de eventos para marcar un rasgo (R6 §4.1). */
    const val MIN_EVENTS = 5

    /** Mínimo de días observados para marcar un rasgo (R6 §4.1). */
    const val MIN_DAYS = 14L

    /** Días de retraso a partir de los cuales el sesgo temporal es «presente» (R6 §2.2). */
    const val PRESENT_DAYS = 2L

    /** Silencio sobre una deuda que la vuelve «selectiva» (R6 §2.3). */
    const val DEBT_SILENCE_DAYS = 21L

    /** Silencio sobre una meta o un presupuesto que marca abandono (R6 §2.5). */
    const val ABANDON_SILENCE_DAYS = 14L

    /** Registros mínimos antes del silencio para contar abandono (R6 §2.5). */
    const val ABANDON_MIN_RECORDS = 3

    /**
     * Perfil del teléfono, o `null` si todavía no hay conducta suficiente para marcar ningún rasgo.
     * `null` es una respuesta válida: el motor funciona igual con hechos agregados (R6 §7).
     */
    fun infer(
        snapshot: Snapshot,
        today: LocalDate,
        tone: SalditoTone = SalditoTone.NEUTRAL,
        /** Rasgos que el usuario apagó con «no soy así» (R6 §4.4): no se envían, aunque la conducta los marque. */
        muted: Set<SalditoProfileField> = emptySet(),
    ): SalditoProfile? {
        val timeBias = timeBias(snapshot, today)?.takeUnless { SalditoProfileField.TIME_BIAS in muted }
        val debtAvoidance = debtAvoidance(snapshot, today)?.takeUnless { SalditoProfileField.DEBT_AVOIDANCE in muted }
        val abandonmentSignal = abandonmentSignal(snapshot, today)?.takeUnless { SalditoProfileField.ABANDONMENT_SIGNAL in muted }
        if (timeBias == null && debtAvoidance == null && abandonmentSignal == null) return null
        return SalditoProfile(
            profileVersion = VERSION,
            tone = tone,
            timeBias = timeBias,
            debtAvoidance = debtAvoidance,
            abandonmentSignal = abandonmentSignal,
        )
    }

    /**
     * Días entre la fecha del movimiento y el día en que se registró (R6 §2.2).
     *
     * Es el único rasgo que detecta el sesgo que el usuario no ve: el autoinforme miente, el retraso de
     * registro no. Mediana de la ventana: `present` con más de [PRESENT_DAYS] días, `future` si registra
     * el mismo día de forma sostenida, `neutral` en el medio.
     */
    fun timeBias(snapshot: Snapshot, today: LocalDate): String? {
        val from = today.minusDays(WINDOW_DAYS)
        val zone = ZoneId.systemDefault()
        // Las transferencias entre cuentas propias no son gasto ni ingreso: no dicen nada del sesgo.
        val recent = snapshot.txs.filter {
            it.type != TxType.TRANSFER && !it.date.isBefore(from) && !it.date.isAfter(today)
        }
        if (recent.size < MIN_EVENTS) return null
        if (ChronoUnit.DAYS.between(recent.minOf { it.date }, today) < MIN_DAYS) return null
        // Un movimiento con fecha futura se registró antes de su fecha: no es retraso de registro.
        val delays = recent
            .map { ChronoUnit.DAYS.between(it.date, Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()) }
            .filter { it >= 0 }
        if (delays.size < MIN_EVENTS) return null
        val median = delays.sorted()[delays.size / 2]
        return when {
            median > PRESENT_DAYS -> "present"
            median == 0L -> "future"
            else -> "neutral"
        }
    }

    /**
     * Evitación de la deuda (R6 §2.3): hay una deuda vieja y ni abonos ni ajustes en
     * [DEBT_SILENCE_DAYS] días.
     *
     * Se llega como máximo a `selective`: `chronic` exige además saber que el usuario no abre la pantalla
     * de deudas, y la app no registra visitas a pantallas. No se inventa.
     */
    fun debtAvoidance(snapshot: Snapshot, today: LocalDate): String? {
        val open = snapshot.debts.filter { !it.archived }
        if (open.isEmpty()) return null
        val zone = ZoneId.systemDefault()
        val oldest = open.minOf { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() }
        if (ChronoUnit.DAYS.between(oldest, today) < DEBT_SILENCE_DAYS) return null
        val lastTouch = (snapshot.txs.filter { it.debtId != null }.map { it.date } +
            snapshot.debtAdjustments.map { it.date }).maxOrNull()
        if (lastTouch != null && ChronoUnit.DAYS.between(lastTouch, today) < DEBT_SILENCE_DAYS) return null
        return "selective"
    }

    /**
     * Abandono posterior a la prueba (R6 §2.5): una meta o un presupuesto con al menos
     * [ABANDON_MIN_RECORDS] registros y luego [ABANDON_SILENCE_DAYS] días sin tocarlo.
     *
     * `watch` con un frente silenciado, `active` con dos o más: es el patrón que R6 describe como
     * «energía en la prueba, cero en la cosecha».
     */
    fun abandonmentSignal(snapshot: Snapshot, today: LocalDate): String? {
        fun silent(dates: List<LocalDate>): Boolean =
            dates.size >= ABANDON_MIN_RECORDS &&
                ChronoUnit.DAYS.between(dates.max(), today) >= ABANDON_SILENCE_DAYS

        val goals = snapshot.goals.filter { !it.archived }.count { goal ->
            silent(snapshot.txs.filter { it.goalId == goal.id }.map { it.date })
        }
        val budgets = snapshot.budgets.count { budget ->
            silent(snapshot.txs.filter { it.categoryId == budget.categoryId && it.type == TxType.EXPENSE }.map { it.date })
        }
        return when {
            goals + budgets >= 2 -> "active"
            goals + budgets == 1 -> "watch"
            else -> null
        }
    }
}
