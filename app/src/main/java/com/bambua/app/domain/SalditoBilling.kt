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
 * Una suscripción del plan Pro que Play sigue dando por comprada: su recibo (`purchaseToken`) y el
 * producto. El teléfono **no** decide el plan con esto: manda el recibo al servidor y ese responde
 * hasta cuándo vale (`SalditoEntitlement`).
 */
data class SalditoPurchase(val purchaseToken: String, val productId: String)

/**
 * Compra del plan Pro. La implementación real usa Google Play Billing; acá queda la puerta para que
 * la pantalla no dependa de la librería ni del servicio de Play. Un solo punto a conectar.
 */
interface SalditoBilling {
    suspend fun buy(plan: SalditoPaidPlan = SalditoPaidPlan.MONTHLY): SalditoBillingResult
    suspend fun restore(): SalditoBillingResult

    /**
     * Suscripciones del plan Pro que Play sigue dando por compradas en esta cuenta de Google, con su
     * recibo. Lista vacía si ya no hay ninguna (el plan venció o se canceló); `null` si Play no está
     * disponible ahora (sin tienda, sin red): en ese caso no se sabe y no se cambia nada.
     */
    suspend fun activePurchases(): List<SalditoPurchase>? = null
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
