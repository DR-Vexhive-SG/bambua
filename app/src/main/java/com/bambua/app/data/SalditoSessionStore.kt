// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: sesión activa de Saldito para validar el nonce al aplicar.
package com.bambua.app.data

import android.content.Context

/**
 * Sesión que emitió la propuesta que está en pantalla. El backend firma el nonce dentro de su token
 * de sesión y lo devuelve junto con la propuesta; la app exige que la op que se va a aplicar sea de
 * **esta** sesión y que el nonce no haya vencido.
 *
 * No es un dato financiero: es estado efímero de la confirmación. Al pedir otra propuesta, la sesión
 * anterior deja de ser la activa y una propuesta vieja ya no se puede aplicar.
 */
object SalditoSessionStore {
    private const val FILE = "bambua_saldito_session"
    private const val KEY_SESSION = "sessionId"
    private const val KEY_NONCE = "nonce"
    private const val KEY_EXPIRES = "nonceExpiresAt"

    data class Active(val sessionId: String, val nonce: String, val expiresAt: Long)

    fun remember(ctx: Context, sessionId: String?, nonce: String?, expiresAt: Long?) {
        if (sessionId.isNullOrBlank() || nonce.isNullOrBlank() || expiresAt == null || expiresAt <= 0L) {
            clear(ctx)
            return
        }
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_SESSION, sessionId)
            .putString(KEY_NONCE, nonce)
            .putLong(KEY_EXPIRES, expiresAt)
            .commit()
    }

    fun current(ctx: Context): Active? {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val session = p.getString(KEY_SESSION, null)?.takeIf { it.isNotBlank() } ?: return null
        val nonce = p.getString(KEY_NONCE, null)?.takeIf { it.isNotBlank() } ?: return null
        val expires = p.getLong(KEY_EXPIRES, 0L)
        if (expires <= 0L) return null
        return Active(session, nonce, expires)
    }

    fun clear(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().commit()
}
