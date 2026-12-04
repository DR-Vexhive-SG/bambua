// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: sincronía del plan entre Play, el servidor y el teléfono
// (D8–D10). Hasta el 2026-12-04 el teléfono se ponía en Pro él solo y nunca volvía al plan gratuito.
package com.bambua.app.data

import android.content.Context
import com.bambua.app.domain.SalditoBilling
import com.bambua.app.domain.SalditoEntitlement
import com.bambua.app.domain.SalditoGateway
import com.bambua.app.domain.SalditoPurchase
import java.io.IOException

/**
 * El plan Pro existe solo cuando **el servidor** validó el recibo de Play (ARQUITECTURA §15, regla 2).
 * Este objeto mantiene al teléfono de acuerdo con esa verdad:
 *
 * - tras comprar o restaurar, manda el recibo a `/v1/purchase/verify` y activa Pro hasta el vencimiento
 *   que devuelve el servidor;
 * - al entrar a una pantalla de Saldito, relee Play: si ya no hay compra activa, el plan vuelve a FREE;
 * - si Play no está disponible ahora (sin tienda, sin red), no se sabe y **no se cambia nada**.
 *
 * Lo que el servidor confirmó antes sigue vigente en el teléfono hasta su fecha, aunque ahora no haya
 * red: pasada esa fecha vuelve a FREE solo (`SalditoSubscription.plan`). Lo único que adelanta el
 * regreso a FREE es una respuesta firme: Play ya no tiene la compra, o el servidor dijo que no vale.
 */
object SalditoPlanSync {

    sealed interface Outcome {
        /** El servidor confirmó el plan Pro hasta `until`. */
        data class Activated(val until: Long) : Outcome

        /** Play ya no tiene una compra activa del plan Pro: plan gratuito. */
        data object StillFree : Outcome

        /** Play no está disponible ahora: no se sabe y no se cambió nada. */
        data object Unavailable : Outcome

        /** Hay compra en Play pero el servidor todavía no la validó (sin servidor, caído o sin
         *  configurar): se vuelve a intentar la próxima vez que se use Saldito. */
        data object Pending : Outcome

        /**
         * El servidor contestó que el recibo no vale (suscripción inactiva, producto que no es del plan,
         * límite de cambios de teléfono). [message] es lo que dijo; vacío si no dijo nada.
         */
        data class Rejected(val message: String) : Outcome
    }

    /** Con el Pro confirmado a más de un día de vencer no hace falta molestar a Play. */
    const val MARGIN_MS: Long = 24 * 60 * 60 * 1000L

    /**
     * Si al entrar a una pantalla hay que consultar a Play. Quien nunca compró no abre conexión con
     * Google Play; quien está Pro con margen tampoco. Se consulta cuando el Pro vence en menos de un
     * día (para renovarlo si Play renovó la suscripción) o cuando este teléfono ya vio una compra.
     * "Restaurar compra" consulta siempre, a propósito.
     */
    fun needsRefresh(ctx: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (SalditoSubscription.plan(ctx, now) == SalditoPlan.PAID) return SalditoSubscription.paidUntil(ctx) <= now + MARGIN_MS
        return SalditoSubscription.hasPurchaseSeen(ctx)
    }

    /** Al entrar a una pantalla de Saldito: relee Play y pone el teléfono de acuerdo. */
    suspend fun refresh(ctx: Context, billing: SalditoBilling, gateway: SalditoGateway?): Outcome {
        val purchases = billing.activePurchases() ?: return Outcome.Unavailable
        if (purchases.isEmpty()) {
            SalditoSubscription.expire(ctx)
            SalditoSubscription.clearPurchaseSeen(ctx)
            return Outcome.StillFree
        }
        return confirm(ctx, gateway, purchases)
    }

    /** Con una compra ya confirmada por Play: el servidor tiene que validar el recibo. */
    suspend fun confirm(ctx: Context, gateway: SalditoGateway?, purchases: List<SalditoPurchase>): Outcome {
        if (purchases.isEmpty()) {
            SalditoSubscription.expire(ctx)
            SalditoSubscription.clearPurchaseSeen(ctx)
            return Outcome.StillFree
        }
        // A partir de aquí este teléfono sigue mirando Play al entrar, hasta que Play diga que ya no hay compra.
        SalditoSubscription.markPurchaseSeen(ctx)
        val gw = gateway ?: run {
            // Sin servidor no hay Pro: es el servidor quien da los 10 cupos. Pero lo que ya confirmó
            // sigue vigente hasta su fecha, así que aquí no se toca el plan.
            return Outcome.Pending
        }
        var pendiente = false
        var rechazo: String? = null
        for (purchase in purchases) {
            try {
                val confirmed = gw.verifyPurchase(purchase)
                if (confirmed != null && confirmed.paid) {
                    SalditoSubscription.activate(ctx, confirmed.until)
                    return Outcome.Activated(confirmed.until)
                }
                // Respondió, pero no dio el plan: es un no, no un "vuelva más tarde".
                rechazo = rechazo ?: ""
            } catch (e: SalditoException) {
                when (e.status) {
                    // 400, 409: el servidor miró el recibo y lo rechazó. 404: un servidor viejo sin la ruta.
                    400, 404, 409 -> rechazo = rechazo ?: e.message.orEmpty()
                    // 401/403 (sesión), 503 (validación no configurada), 5xx o cualquier otra cosa: después.
                    else -> pendiente = true
                }
            } catch (e: IOException) {
                pendiente = true
            }
        }
        // No hubo ninguno válido. Si alguno quedó sin respuesta, no se decide todavía.
        if (pendiente) return Outcome.Pending
        // Nadie quedó pendiente: es un no firme y este teléfono vuelve al plan gratuito.
        SalditoSubscription.expire(ctx)
        return if (rechazo != null) Outcome.Rejected(rechazo) else Outcome.StillFree
    }
}
