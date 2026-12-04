// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: contexto local que se envía al motor (D5 b: efímero).
package com.bambua.app.data

import com.bambua.app.domain.AppLocale
import com.bambua.app.domain.HabitStreak
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.SalditoCatalog
import com.bambua.app.domain.SalditoCatalogEntry
import com.bambua.app.domain.SalditoChannel
import com.bambua.app.domain.SalditoFacts
import com.bambua.app.domain.SalditoMetricsCalculator
import com.bambua.app.domain.SalditoProposeRequest
import com.bambua.app.domain.SalditoStateEvaluator
import com.bambua.app.domain.SalditoThresholds
import com.bambua.app.domain.SalditoTone
import com.bambua.app.domain.Snapshot

/**
 * Lo único que sale del teléfono cuando se habla con el motor: cifras agregadas y nombres de
 * entidades (para que el motor pueda referenciarlas). Nunca descripciones, notas ni movimientos.
 * Vive en un solo lugar para que la pantalla de usuario y el modo desarrollador digan lo mismo.
 */
object SalditoLocal {

    fun facts(snapshot: Snapshot, ledger: Ledger, thresholds: SalditoThresholds): SalditoFacts {
        val metrics = SalditoMetricsCalculator.of(snapshot, ledger.today)
        return SalditoFacts(
            asOf = ledger.today,
            currency = AppLocale.currency.currencyCode,
            locale = AppLocale.locale.toLanguageTag(),
            state = SalditoStateEvaluator.evaluate(metrics, thresholds),
            runwayMonths = metrics.runwayMonths,
            weeklyBalanceCents = metrics.weeklyBalance,
            weeklyIncomeCents = metrics.weeklyIncome,
            streakDays = HabitStreak.streakOf(snapshot.txs, ledger.today),
        )
    }

    fun catalog(snapshot: Snapshot): SalditoCatalog = SalditoCatalog(
        accounts = snapshot.accounts.filter { !it.archived }.map { SalditoCatalogEntry(it.id, it.name) },
        cards = snapshot.cards.filter { !it.archived }.map { SalditoCatalogEntry(it.id, it.name) },
        categories = snapshot.categories.filter { !it.archived }.map { SalditoCatalogEntry(it.id, it.name) },
        goals = snapshot.goals.filter { !it.archived }.map { SalditoCatalogEntry(it.id, it.name) },
        // El nombre del presupuesto es el de su categoría: nada escrito en el código.
        budgets = snapshot.budgets.mapNotNull { b ->
            snapshot.categories.firstOrNull { it.id == b.categoryId }?.let { SalditoCatalogEntry(b.categoryId, it.name) }
        },
    )

    fun request(
        intent: String,
        facts: SalditoFacts,
        catalog: SalditoCatalog,
        tone: SalditoTone,
    ): SalditoProposeRequest = SalditoProposeRequest(
        contextVersion = "${facts.asOf}-${facts.hashCode().toUInt().toString(16)}",
        intent = intent,
        channel = SalditoChannel.TEXT,
        locale = facts.locale,
        tone = tone,
        catalog = catalog,
        facts = facts,
    )

    /**
     * Gateway real, o `null` si este teléfono todavía no está conectado (estado de degradación).
     *
     * Un único camino: el backend del operador (`SalditoBackendGateway`), que es el único que conoce
     * al proveedor del modelo. Sin dirección de servidor no hay motor, y el registro a mano sigue igual.
     */
    fun gateway(ctx: android.content.Context): com.bambua.app.domain.SalditoGateway? =
        SalditoConfig.serverUrl(ctx).takeIf { it.isNotBlank() }?.let {
            SalditoBackendGateway(serverUrl = it, deviceId = SalditoConfig.deviceId(ctx))
        }
}
