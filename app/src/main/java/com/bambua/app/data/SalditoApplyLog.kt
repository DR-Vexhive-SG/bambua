// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: idempotencia y «deshacer» de la última propuesta aplicada.
package com.bambua.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Registro local de propuestas y ops ya aplicadas.
 *
 * Un reintento, un doble toque o volver a la pantalla con la misma propuesta en memoria podían
 * escribir dos veces el mismo gasto. Se guardan **dos** llaves: el `proposalId` (replay exacto) y el
 * `op.id` de cada op (una op repetida dentro de otra propuesta tampoco se vuelve a escribir).
 *
 * También guarda la última tanda reversible: la propuesta, las ops y los movimientos que creó, para
 * poder deshacerla. No viaja al servidor ni al backup: es estado de la app, no un dato financiero.
 *
 * Las escrituras usan `commit()` (no `apply()`): el registro tiene que estar en disco antes de que el
 * aplicador devuelva el resultado; si no, un cierre inmediato de la app podría perder la marca.
 */
object SalditoApplyLog {
    private const val FILE = "bambua_saldito_apply"
    private const val KEY_APPLIED = "applied"
    private const val KEY_OPS = "appliedOps"
    private const val KEY_LAST = "last"
    private const val MAX_APPLIED = 40

    data class Last(
        val proposalId: String,
        val at: Long,
        val opIds: List<String>,
        val txIds: List<Long>,
        val undoable: Boolean,
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun wasApplied(ctx: Context, proposalId: String): Boolean {
        if (proposalId.isBlank()) return false
        return appliedIds(ctx).any { it == proposalId }
    }

    fun wasAppliedOp(ctx: Context, opId: String): Boolean {
        if (opId.isBlank()) return false
        return appliedOpIds(ctx).any { it == opId }
    }

    fun record(
        ctx: Context,
        proposalId: String,
        opIds: List<String>,
        txIds: List<Long>,
        undoable: Boolean,
    ) {
        if (proposalId.isBlank()) return
        val ids = (appliedIds(ctx) + proposalId).takeLast(MAX_APPLIED)
        val ops = (appliedOpIds(ctx) + opIds.filter { it.isNotBlank() })
            .distinct()
            .takeLast(MAX_APPLIED)
        val last = JSONObject()
            .put("proposalId", proposalId)
            .put("at", System.currentTimeMillis())
            .put("opIds", JSONArray(ops))
            .put("txIds", JSONArray(txIds))
            .put("undoable", undoable)
        prefs(ctx).edit()
            .putString(KEY_APPLIED, JSONArray(ids).toString())
            .putString(KEY_OPS, JSONArray(ops).toString())
            .putString(KEY_LAST, last.toString())
            .commit()
    }

    fun last(ctx: Context): Last? = runCatching {
        val raw = prefs(ctx).getString(KEY_LAST, null) ?: return null
        val o = JSONObject(raw)
        val txs = o.optJSONArray("txIds") ?: JSONArray()
        val ops = o.optJSONArray("opIds") ?: JSONArray()
        Last(
            proposalId = o.optString("proposalId", ""),
            at = o.optLong("at", 0),
            opIds = (0 until ops.length()).mapNotNull { ops.optString(it).takeIf { id -> id.isNotBlank() } },
            txIds = (0 until txs.length()).mapNotNull { txs.optLong(it).takeIf { id -> id > 0 } },
            undoable = o.optBoolean("undoable", false),
        )
    }.getOrNull()

    /**
     * La última tanda se deshizo: no se ofrece otra vez y sus ops dejan de estar «aplicadas», para
     * que el usuario pueda volver a pedirla si el resultado no era el que quería. La tanda anterior
     * (si existe) no se toca ni se convierte en la siguiente: un segundo «Deshacer» devuelve false.
     */
    fun markUndone(ctx: Context) {
        val last = last(ctx) ?: return
        val rest = appliedIds(ctx).filterNot { it == last.proposalId }
        val restOps = appliedOpIds(ctx).filterNot { it in last.opIds }
        prefs(ctx).edit()
            .putString(KEY_APPLIED, JSONArray(rest).toString())
            .putString(KEY_OPS, JSONArray(restOps).toString())
            .remove(KEY_LAST)
            .commit()
    }

    fun clear(ctx: Context) = prefs(ctx).edit().clear().commit()

    private fun appliedIds(ctx: Context): List<String> = stringList(ctx, KEY_APPLIED)

    private fun appliedOpIds(ctx: Context): List<String> = stringList(ctx, KEY_OPS)

    private fun stringList(ctx: Context, key: String): List<String> = runCatching {
        val arr = JSONArray(prefs(ctx).getString(key, "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { id -> id.isNotBlank() } }
    }.getOrDefault(emptyList())
}
