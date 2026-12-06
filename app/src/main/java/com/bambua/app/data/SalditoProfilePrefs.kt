// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: preferencias del perfil que viven solo en el teléfono.
package com.bambua.app.data

import android.content.Context
import com.bambua.app.domain.SalditoPersonalTest
import com.bambua.app.domain.SalditoProfileField

/**
 * Lo que el usuario dice de su perfil, guardado **solo** en el teléfono (`SharedPreferences` propio,
 * fuera del backup: son preferencias, no datos financieros).
 *
 * Tres cosas distintas viven aquí, y no se pisan entre sí:
 *
 * - **Correcciones** («no soy así», R6 §4.4): apagan un rasgo **inferido**; el campo vuelve a `unknown`.
 * - **Declarados** (instrumento TX-1, 2026-12-05): lo que el usuario contestó. No son una corrección:
 *   se cambian rehaciendo el test, no apagándolos. Se guarda el valor por campo, nunca el texto de las
 *   respuestas ni la puntuación de las escalas.
 * - **Consentimiento** del test: cuándo aceptó que esos códigos viajen con cada consulta.
 *
 * La meta escrita a mano (`goalsNote`, hasta [SalditoPersonalTest.GOALS_MAX] caracteres) se queda en el
 * teléfono y **no** viaja: el contrato manda códigos, no texto libre del usuario.
 */
object SalditoProfilePrefs {

    private const val FILE = "bambua_saldito_profile"
    private const val KEY_MUTED = "muted"
    private const val KEY_CONSENT_AT = "consent_at"
    private const val KEY_DECLARED_AT = "declared_at"
    private const val KEY_GOALS = "goals_note"
    private const val KEY_DRAFT = "draft_answers"
    private const val KEY_DRAFT_BLOCK = "draft_block"
    private const val KEY_ACT_INCOME = "activation_income_cents"
    private const val KEY_ACT_EXPENSE = "activation_expense_cents"
    private const val KEY_WEEK_DISMISSED = "week_dismissed"
    private const val KEY_WEEK_NOTICE = "week_notice"

    private fun declaredKey(field: SalditoProfileField) = "declared_" + field.key

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- correcciones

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

    /**
     * Vuelve a dejar que la conducta mande: borra las correcciones pero **respeta** el test y su
     * consentimiento — rehacer el test es otra decisión, y apagar un rasgo no debería borrar respuestas.
     */
    fun clearMuted(ctx: Context) {
        prefs(ctx).edit().remove(KEY_MUTED).apply()
    }

    // ---------------------------------------------------------------- test declarado

    /** Cuándo aceptó el test de Saldito (0 si nunca). Es el permiso para mandar los códigos. */
    fun consentAt(ctx: Context): Long = prefs(ctx).getLong(KEY_CONSENT_AT, 0)

    /** Si ya hizo el test alguna vez. */
    fun hasTest(ctx: Context): Boolean = prefs(ctx).getLong(KEY_DECLARED_AT, 0) > 0

    fun declaredAt(ctx: Context): Long = prefs(ctx).getLong(KEY_DECLARED_AT, 0)

    /** Rasgos declarados que hoy viajan en cada consulta. */
    fun declared(ctx: Context): Map<SalditoProfileField, String> {
        val p = prefs(ctx)
        return SalditoPersonalTest.fields.mapNotNull { field ->
            p.getString(declaredKey(field), null)?.takeIf { it.isNotBlank() }?.let { field to it }
        }.toMap()
    }

    /**
     * Borrador del test: lo contestado y el último bloque, para poder retomarlo. 43 ítems en un solo
     * scroll que se pierden al salir es la forma más fácil de que nadie termine el TX-1.
     */
    fun draft(ctx: Context): Map<Int, Int> = runCatching {
        val o = org.json.JSONObject(prefs(ctx).getString(KEY_DRAFT, "{}") ?: "{}")
        o.keys().asSequence().mapNotNull { k ->
            val id = k.toIntOrNull()
            val v = o.optInt(k, 0)
            if (id != null && v in 1..5) id to v else null
        }.toMap()
    }.getOrDefault(emptyMap())

    fun saveDraft(ctx: Context, answers: Map<Int, Int>, block: Char? = null) {
        val o = org.json.JSONObject()
        answers.forEach { (k, v) -> o.put(k.toString(), v) }
        val e = prefs(ctx).edit().putString(KEY_DRAFT, o.toString())
        if (block != null) e.putString(KEY_DRAFT_BLOCK, block.toString())
        e.apply()
    }

    fun draftBlock(ctx: Context): Char? = prefs(ctx).getString(KEY_DRAFT_BLOCK, null)?.firstOrNull()

    fun clearDraft(ctx: Context) {
        prefs(ctx).edit().remove(KEY_DRAFT).remove(KEY_DRAFT_BLOCK).apply()
    }

    /**
     * Arranque en frío: ingreso y gasto variable aproximados, declarados en dos preguntas. No crean
     * movimientos (serían datos falsos en el libro): son la primera lectura mientras el perfil madura.
     */
    fun activation(ctx: Context): Pair<Long, Long>? {
        val p = prefs(ctx)
        val income = p.getLong(KEY_ACT_INCOME, 0)
        val expense = p.getLong(KEY_ACT_EXPENSE, 0)
        return if (income > 0 && expense >= 0) income to expense else null
    }

    fun saveActivation(ctx: Context, incomeCents: Long, expenseCents: Long) {
        prefs(ctx).edit()
            .putLong(KEY_ACT_INCOME, incomeCents)
            .putLong(KEY_ACT_EXPENSE, expenseCents)
            .apply()
    }

    /** Semana (ISO) en la que el usuario cerró el resumen: no se le vuelve a mostrar esa semana. */
    fun weekDismissed(ctx: Context): String? = prefs(ctx).getString(KEY_WEEK_DISMISSED, null)

    fun dismissWeek(ctx: Context, key: String) {
        prefs(ctx).edit().putString(KEY_WEEK_DISMISSED, key).apply()
    }

    fun weeklyNotice(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_WEEK_NOTICE, false)

    fun setWeeklyNotice(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_WEEK_NOTICE, on).apply()
    }

    /** La meta en palabras del usuario (solo en el teléfono; no viaja). */
    fun goalsNote(ctx: Context): String = prefs(ctx).getString(KEY_GOALS, "").orEmpty()

    /**
     * Guarda el resultado del test. `values` son los rasgos que quedaron definidos; lo que no quede
     * definido se borra, para que un test nuevo no deje vivo el valor viejo.
     */
    fun saveTest(ctx: Context, values: Map<SalditoProfileField, String>, goals: String, now: Long = System.currentTimeMillis()) {
        val e = prefs(ctx).edit()
        SalditoPersonalTest.fields.forEach { field ->
            val v = values[field]
            if (v != null) e.putString(declaredKey(field), v) else e.remove(declaredKey(field))
        }
        e.putString(KEY_GOALS, goals.take(SalditoPersonalTest.GOALS_MAX))
        e.putLong(KEY_DECLARED_AT, now)
        e.putLong(KEY_CONSENT_AT, if (consentAt(ctx) > 0) consentAt(ctx) else now)
        e.apply()
    }

    /** Registra el consentimiento antes de mandar códigos por primera vez. */
    fun accept(ctx: Context, now: Long = System.currentTimeMillis()) {
        prefs(ctx).edit().putLong(KEY_CONSENT_AT, now).apply()
    }

    /** Borra el test y su consentimiento: el perfil declarado vuelve a `unknown`. */
    fun clearTest(ctx: Context) {
        val e = prefs(ctx).edit()
        SalditoPersonalTest.fields.forEach { e.remove(declaredKey(it)) }
        e.remove(KEY_GOALS).remove(KEY_DECLARED_AT).remove(KEY_CONSENT_AT).apply()
    }

    /** Borra todo (correcciones, test y consentimiento). */
    fun clear(ctx: Context) {
        prefs(ctx).edit().clear().apply()
    }
}
