// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: consentimiento explícito del reconocedor de voz (D3).
package com.bambua.app.data

import android.content.Context

/**
 * Consentimiento de voz, una sola vez y por teléfono. El `RecognizerIntent` del sistema puede resolver
 * a un servicio en la nube (Google, fabricante): el aviso lo dice antes de abrir el micrófono y Bambua
 * no guarda audio en ningún caso. Dejar de usar la voz no envía nada.
 */
object VoiceConsent {
    private const val FILE = "bambua_voz"
    private const val KEY = "stt_consent"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun has(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY, false)

    fun accept(ctx: Context) {
        prefs(ctx).edit().putBoolean(KEY, true).apply()
    }

    fun clear(ctx: Context) {
        prefs(ctx).edit().remove(KEY).apply()
    }
}
