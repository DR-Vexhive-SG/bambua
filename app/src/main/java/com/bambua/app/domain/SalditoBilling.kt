// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: puerta de compra del plan (Google Play Billing, D8/D9).
package com.bambua.app.domain

/** Planes de pago: mensual 14.900 COP y anual 149.000 COP (D9, 2026-12-04). */
enum class SalditoPaidPlan(val productId: String) {
    MONTHLY("saldito_pro_mensual"),
    YEARLY("saldito_pro_anual"),
}

/**
 * Compra del plan Pro. La implementación real usa Google Play Billing; acá queda la puerta para que
 * la pantalla no dependa de la librería ni del servicio de Play. Un solo punto a conectar.
 */
interface SalditoBilling {
    suspend fun buy(plan: SalditoPaidPlan = SalditoPaidPlan.MONTHLY): SalditoBillingResult
    suspend fun restore(): SalditoBillingResult
}

enum class SalditoBillingResult {
    PURCHASED,
    CANCELLED,

    /** Play aceptó el pago pero aún lo está confirmando (efectivo, revisión, etc.). */
    PENDING,

    /** Play Billing no está disponible en esta build (sin dependencia o app no publicada). */
    UNAVAILABLE,
    FAILED,
}

/** Implementación por defecto: informa que la compra todavía no está disponible. */
object SalditoBillingUnavailable : SalditoBilling {
    override suspend fun buy(plan: SalditoPaidPlan): SalditoBillingResult = SalditoBillingResult.UNAVAILABLE
    override suspend fun restore(): SalditoBillingResult = SalditoBillingResult.UNAVAILABLE
}
