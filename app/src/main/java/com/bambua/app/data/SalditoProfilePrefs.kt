// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: preferencias del perfil que viven solo en el teléfono.
package com.bambua.app.data

import android.content.Context
import com.bambua.app.domain.SalditoProfileField

/**
 * Lo que el usuario corrige del perfil inferido (R6 §4.4: «el usuario puede decir “no soy así” y el campo
 * vuelve a `unknown`, sin discutir»). Se guarda en `SharedPreferences` propio, junto a los contadores del
 * plan: son preferencias del teléfono, no datos financieros, y **no** se envían al servidor como tales
 * (solo cambian lo que viaja dentro de cada propuesta).
 *
 * No hay campos declarados todavía: `moneyScript`, `cushionRule` y `riskGap` necesitan el instrumento
 * TX-1 del Coach (§8 de la teoría), que es una decisión de producto y no se improvisa con tres botones.
 */
object SalditoProfilePrefs {

    private const val FILE = "bambua_saldito_profile"
    private const val KEY_MUTED = "muted"

    /** Rasgos que el usuario apagó («no soy así»). */
    fun muted(ctx: Context): Set<SalditoProfileField> =
        (prefs(ctx).getStringSet(KEY_MUTED, emptySet()) ?: emptySet())
            .mapNotNull { key -> SalditoProfileField.entries.firstOrNull { it.key == key } }
            .toSet()

    fun muted(ctx: Context, field: SalditoProfileField): Boolean = field in muted(ctx)

    fun mute(ctx: Context, field: SalditoProfileField, mute: Boolean = true) {
        val set = muted(ctx).toMutableSet()
        if (mute) set += field else set -= field
        prefs(ctx).edit()
            .putStringSet(KEY_MUTED, set.map { it.key }.toSet())
            .apply()
    }

    /** Vuelve a dejar que la conducta mande: el próximo cálculo trae otra vez los tres rasgos. */
    fun clear(ctx: Context) {
        prefs(ctx).edit().clear().apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
