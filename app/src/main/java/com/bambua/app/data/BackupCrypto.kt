// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: copia de seguridad cifrada con contraseña (AES-GCM).
package com.bambua.app.data

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * Contenedor cifrado del backup. El JSON de [Backup] ya está probado; esto solo lo envuelve.
 *
 * - La clave sale de la contraseña con PBKDF2-HMAC-SHA256 (120.000 iteraciones, sal de 16 bytes).
 * - Se cifra con AES-256-GCM (IV de 12 bytes, etiqueta de 128 bits): si el archivo se toca, falla al
 *   abrir en vez de restaurar datos a medias.
 * - El contenedor es JSON legible (app, versión, sal, IV y datos), así el usuario reconoce el archivo.
 *
 * No hay contraseña guardada en ningún lado: si se pierde, la copia no se puede abrir (y se dice).
 */
object BackupCrypto {
    const val MAGIC = "BambuaCipher"
    const val VERSION = 1
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    class WrongPassword : IllegalArgumentException("contraseña incorrecta o archivo dañado")

    fun isEncrypted(text: String): Boolean = runCatching {
        JSONObject(text).optString("app") == MAGIC
    }.getOrDefault(false)

    fun encrypt(plain: String, password: CharArray, iterations: Int = ITERATIONS): String {
        require(password.size >= 6) { "la contraseña necesita al menos 6 caracteres" }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return JSONObject()
            .put("app", MAGIC)
            .put("version", VERSION)
            .put("kdf", "PBKDF2-HMAC-SHA256")
            .put("iterations", iterations)
            .put("cipher", "AES-256-GCM")
            .put("salt", enc.encodeToString(salt))
            .put("iv", enc.encodeToString(iv))
            .put("data", enc.encodeToString(data))
            .put("hint", "Copia cifrada de Bambua. Sin la contraseña no se puede abrir.")
            .toString(2)
    }

    fun decrypt(container: String, password: CharArray): String {
        val o = runCatching { JSONObject(container) }.getOrElse { throw WrongPassword() }
        if (o.optString("app") != MAGIC) throw WrongPassword()
        if (o.optString("cipher") != "AES-256-GCM") throw WrongPassword()
        val iterations = o.optInt("iterations", ITERATIONS).coerceIn(10_000, 1_000_000)
        val dec = Base64.getDecoder()
        return runCatching {
            val salt = dec.decode(o.getString("salt"))
            val iv = dec.decode(o.getString("iv"))
            val data = dec.decode(o.getString("data"))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrElse { throw WrongPassword() }
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}
