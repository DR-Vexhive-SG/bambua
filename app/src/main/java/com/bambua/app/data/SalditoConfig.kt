// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: configuración de Saldito (D10: el teléfono habla con el
// servidor del operador; la clave del proveedor del modelo nunca está en el teléfono).
package com.bambua.app.data

import android.content.Context
import java.util.UUID

/**
 * Dónde vive el motor: el teléfono solo conoce la **dirección del servidor del operador**
 * ([serverUrl]) y su propia identidad anónima ([deviceId]). La sesión es anónima por dispositivo y la
 * clave del proveedor del modelo vive únicamente en el servidor (ARQUITECTURA-SALDITO §3).
 */
object SalditoConfig {
    private const val FILE = "bambua_saldito"
    private const val KEY_SERVER = "server_url"
    private const val KEY_DEVICE = "device_id"
    private const val KEY_DEVICE_SECRET = "device_secret"

    // Claves del respaldo de desarrollo que existió hasta el 2026-12-04. Ya no se escriben; se borran
    // si una instalación de pruebas las dejó guardadas (una de ellas era una clave del proveedor).
    private val LEGACY_DEV_KEYS = listOf("dev_enabled", "dev_base_url", "dev_model", "dev_api_key")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun serverUrl(ctx: Context): String {
        val p = prefs(ctx)
        if (LEGACY_DEV_KEYS.any(p::contains)) p.edit().apply { LEGACY_DEV_KEYS.forEach(::remove) }.apply()
        return p.getString(KEY_SERVER, null).orEmpty()
    }

    fun setServerUrl(ctx: Context, value: String) {
        prefs(ctx).edit().putString(KEY_SERVER, value.trim()).apply()
    }

    /** Hay servidor guardado: es lo único que hace falta para hablar con el motor. */
    fun isConfigured(ctx: Context): Boolean = serverUrl(ctx).isNotBlank()

    /**
     * Desconecta este teléfono: borra la dirección del servidor y las claves viejas de desarrollo.
     * La identidad anónima ([deviceId]) se conserva: no es un dato personal y evita que Saldito trate
     * a este teléfono como otro usuario si vuelve a conectarse. Los datos financieros no se tocan.
     */
    fun clear(ctx: Context) {
        prefs(ctx).edit().remove(KEY_SERVER).apply { LEGACY_DEV_KEYS.forEach(::remove) }.apply()
    }

    /**
     * Credencial anónima del dispositivo que emite el Worker en `/v1/register` (una sola vez).
     * No es una clave de proveedor: solo sirve para pedir sesiones de este teléfono. Se guarda en el
     * almacenamiento privado de la app y nunca sale del teléfono salvo hacia el servidor.
     */
    fun deviceSecret(ctx: Context): String? =
        prefs(ctx).getString(KEY_DEVICE_SECRET, null)?.takeIf { it.isNotBlank() }

    fun setDeviceSecret(ctx: Context, value: String) {
        prefs(ctx).edit().putString(KEY_DEVICE_SECRET, value.trim()).apply()
    }

    /** D2: identidad anónima del dispositivo, generada aquí y nunca derivada de datos personales. */
    fun deviceId(ctx: Context): String {
        val p = prefs(ctx)
        p.getString(KEY_DEVICE, null)?.let { if (it.isNotBlank()) return it }
        val id = UUID.randomUUID().toString()
        p.edit().putString(KEY_DEVICE, id).apply()
        return id
    }
}
