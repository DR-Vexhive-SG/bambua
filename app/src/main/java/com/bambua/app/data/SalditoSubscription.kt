// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: plan, cupos diarios y contadores de uso (D2/D4). Desde el
// 2026-12-04 el plan Pro tiene vencimiento y solo lo activa el servidor (ver SalditoPlanSync).
package com.bambua.app.data

import android.content.Context
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/** Plan efectivo del teléfono. La compra se hace en Play Billing; acá solo se refleja lo que el servidor confirmó. */
enum class SalditoPlan { FREE, PAID }

/** Cupos del día: 2 en el plan gratuito, 10 en Pro (decisión del operador, 2026-12-04). */
data class SalditoCupos(val plan: SalditoPlan, val day: LocalDate, val used: Int) {
    val limit: Int get() = if (plan == SalditoPlan.PAID) SalditoSubscription.PAID_PER_DAY else SalditoSubscription.FREE_PER_DAY
    val left: Int get() = (limit - used).coerceAtLeast(0)
    val exhausted: Boolean get() = left == 0
}

/**
 * Cuota local y contadores de uso. Es deliberadamente **local y fuera del backup**: son números de
 * consumo, no datos financieros, y no deben viajar en las copias del usuario. La cuenta es anónima por
 * dispositivo (D2) y el servidor guarda solo contadores por 30 días (D11).
 */
object SalditoSubscription {
    const val FREE_PER_DAY = 2
    const val PAID_PER_DAY = 10

    /** Precio mensual en centavos de COP: 14.900 COP (operador, 2026-12-04). */
    const val PRICE_COP_CENTS = 1_490_000L

    /** Precio anual en centavos de COP: 149.000 COP (operador, 2026-12-04, D9). */
    const val ANNUAL_PRICE_COP_CENTS = 14_900_000L

    private const val FILE = "bambua_saldito_plan"
    private const val KEY_PLAN = "plan"
    private const val KEY_UNTIL = "until"
    private const val KEY_DAY = "day"
    private const val KEY_USED = "used"
    private const val KEY_PURCHASE_SEEN = "purchase_seen"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * Plan efectivo: Pro solo mientras no haya vencido lo que confirmó el servidor. Pasada esa fecha
     * vuelve a FREE solo, igual que del lado del servidor.
     */
    fun plan(ctx: Context, now: Long = System.currentTimeMillis()): SalditoPlan =
        if (prefs(ctx).getString(KEY_PLAN, null) == SalditoPlan.PAID.name && prefs(ctx).getLong(KEY_UNTIL, 0) > now) {
            SalditoPlan.PAID
        } else {
            SalditoPlan.FREE
        }

    /** Hasta cuándo confirmó el servidor el plan Pro (0 si nunca lo confirmó en este teléfono). */
    fun paidUntil(ctx: Context): Long = prefs(ctx).getLong(KEY_UNTIL, 0)

    /**
     * Este teléfono ya vio una compra del plan Pro en Play. Mientras sea así hay que volver a mirar Play
     * al entrar (por si venció, se canceló o se renovó); quien nunca compró no abre conexión con Play.
     */
    fun markPurchaseSeen(ctx: Context) = prefs(ctx).edit().putBoolean(KEY_PURCHASE_SEEN, true).apply()

    fun clearPurchaseSeen(ctx: Context) = prefs(ctx).edit().putBoolean(KEY_PURCHASE_SEEN, false).apply()

    fun hasPurchaseSeen(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_PURCHASE_SEEN, false)

    /** El servidor validó el recibo de Play: plan Pro hasta [until] (el vencimiento que informó Play). */
    fun activate(ctx: Context, until: Long) {
        prefs(ctx).edit().putString(KEY_PLAN, SalditoPlan.PAID.name).putLong(KEY_UNTIL, until).apply()
    }

    /** Play ya no da la suscripción por activa: el teléfono vuelve al plan gratuito. */
    fun expire(ctx: Context) {
        prefs(ctx).edit().putString(KEY_PLAN, SalditoPlan.FREE.name).putLong(KEY_UNTIL, 0).apply()
    }

    /**
     * Estado del día. Si el servidor ya dijo a qué día pertenecen los cupos, ese día manda: el teléfono
     * puede ir un día atrás (medido 2026-12-05) y antes se agotaba solo antes de llamar.
     */
    fun cupos(ctx: Context, today: LocalDate = LocalDate.now()): SalditoCupos {
        val p = prefs(ctx)
        val stored = p.getString(KEY_DAY, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // Si el reloj del teléfono pasó el día guardado, el día nuevo empieza en cero. Si el guardado
        // va adelante (lo dijo el servidor), se respeta: el teléfono no le gana al servidor.
        val day = when {
            stored == null -> today
            today.isAfter(stored) -> today
            else -> stored
        }
        val used = if (day == stored) p.getInt(KEY_USED, 0) else 0
        if (day != stored) {
            p.edit().putString(KEY_DAY, day.toString()).putInt(KEY_USED, 0).apply()
        }
        return SalditoCupos(plan(ctx), day, used)
    }

    /** Copia el cupo que devolvió el servidor: su día y su contador reemplazan al local. */
    fun adoptServer(ctx: Context, day: String?, used: Int) {
        val d = day?.takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        prefs(ctx).edit().putString(KEY_DAY, d.toString()).putInt(KEY_USED, used.coerceAtLeast(0)).apply()
    }

    /** Gasta un cupo. `null` si ya no quedaban: la pantalla lo explica, no se llama al motor. */
    fun consumir(ctx: Context, today: LocalDate = LocalDate.now()): SalditoCupos? {
        val actual = cupos(ctx, today)
        if (actual.exhausted) return null
        val nuevo = actual.used + 1
        prefs(ctx).edit().putString(KEY_DAY, actual.day.toString()).putInt(KEY_USED, nuevo).apply()
        return actual.copy(used = nuevo)
    }

    /** Borra plan y contadores (borrado de datos del usuario / cambio de teléfono). */
    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()

    /** "14.900 COP": precio fijo en pesos colombianos, con el formato de Colombia para todos. */
    fun priceLabel(): String = NumberFormat.getIntegerInstance(Locale("es", "CO")).format(PRICE_COP_CENTS / 100) + " COP"

    /** "149.000 COP": precio de la suscripción anual (dos meses gratis frente al pago mensual). */
    fun annualPriceLabel(): String =
        NumberFormat.getIntegerInstance(Locale("es", "CO")).format(ANNUAL_PRICE_COP_CENTS / 100) + " COP"
}
