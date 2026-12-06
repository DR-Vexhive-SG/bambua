// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: idempotencia y «deshacer» de la última propuesta aplicada.
package com.bambua.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Registro local de propuestas ya aplicadas.
 *
 * Un reintento, un doble toque o volver a la pantalla con la misma propuesta en memoria podían
 * escribir dos veces el mismo gasto. La hoja de confirmación ya bloquea el doble toque inmediato;
 * esto cubre el resto: si el `proposalId` está en el registro, el aplicador no vuelve a escribir.
 *
 * También guarda la última tanda reversible: los ids de los movimientos que creó, para poder
 * deshacerla. No viaja al servidor ni al backup: es estado de la app, no un dato financiero.
 */
object SalditoApplyLog {
    private const val FILE = "bambua_saldito_apply"
    private const val KEY_APPLIED = "applied"
    private const val KEY_LAST = "last"
    private const val MAX_APPLIED = 40

    data class Last(
        val proposalId: String,
        val at: Long,
        val txIds: List<Long>,
        val undoable: Boolean,
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun wasApplied(ctx: Context, proposalId: String): Boolean {
        if (proposalId.isBlank()) return false
        return appliedIds(ctx).any { it == proposalId }
    }

    fun record(ctx: Context, proposalId: String, txIds: List<Long>, undoable: Boolean) {
        if (proposalId.isBlank()) return
        val ids = (appliedIds(ctx) + proposalId).takeLast(MAX_APPLIED)
        val last = JSONObject()
            .put("proposalId", proposalId)
            .put("at", System.currentTimeMillis())
            .put("txIds", JSONArray(txIds))
            .put("undoable", undoable)
        prefs(ctx).edit()
            .putString(KEY_APPLIED, JSONArray(ids).toString())
            .putString(KEY_LAST, last.toString())
            .apply()
    }

    fun last(ctx: Context): Last? = runCatching {
        val raw = prefs(ctx).getString(KEY_LAST, null) ?: return null
        val o = JSONObject(raw)
        val arr = o.optJSONArray("txIds") ?: JSONArray()
        Last(
            proposalId = o.optString("proposalId", ""),
            at = o.optLong("at", 0),
            txIds = (0 until arr.length()).mapNotNull { arr.optLong(it).takeIf { id -> id > 0 } },
            undoable = o.optBoolean("undoable", false),
        )
    }.getOrNull()

    /**
     * La última tanda se deshizo: no se ofrece otra vez y su propuesta deja de estar «aplicada», para
     * que el usuario pueda volver a pedirla si el resultado no era el que quería.
     */
    fun markUndone(ctx: Context) {
        val undone = last(ctx)?.proposalId
        val rest = appliedIds(ctx).filterNot { it == undone }
        prefs(ctx).edit()
            .putString(KEY_APPLIED, JSONArray(rest).toString())
            .remove(KEY_LAST)
            .apply()
    }

    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()

    private fun appliedIds(ctx: Context): List<String> = runCatching {
        val arr = JSONArray(prefs(ctx).getString(KEY_APPLIED, "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { id -> id.isNotBlank() } }
    }.getOrDefault(emptyList())
}
