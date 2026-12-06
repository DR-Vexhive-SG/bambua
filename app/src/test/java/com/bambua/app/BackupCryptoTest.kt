// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: la copia cifrada abre solo con la contraseña correcta.
package com.bambua.app

import com.bambua.app.data.Backup
import com.bambua.app.data.BackupCrypto
import com.bambua.app.data.db.Account
import com.bambua.app.domain.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupCryptoTest {

    private val json = Backup.export(
        Snapshot(accounts = listOf(Account(id = 1, name = "Efectivo", initialBalance = 500_000, color = 0))),
        exportedAt = 0,
    )

    @Test fun `ida y vuelta con la misma contrasena`() {
        val box = BackupCrypto.encrypt(json, "clave-segura".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(box))
        assertFalse("el contenido no queda legible", box.contains("Efectivo"))
        assertEquals(json, BackupCrypto.decrypt(box, "clave-segura".toCharArray()))
        assertEquals("Efectivo", Backup.import(BackupCrypto.decrypt(box, "clave-segura".toCharArray())).snapshot.accounts.single().name)
    }

    @Test(expected = BackupCrypto.WrongPassword::class)
    fun `otra contrasena no abre nada`() {
        val box = BackupCrypto.encrypt(json, "clave-segura".toCharArray())
        BackupCrypto.decrypt(box, "otra-clave".toCharArray())
    }

    @Test(expected = BackupCrypto.WrongPassword::class)
    fun `un archivo manipulado no restaura a medias`() {
        val box = BackupCrypto.encrypt(json, "clave-segura".toCharArray())
        BackupCrypto.decrypt(box.replace("\"data\"", "\"dataX\""), "clave-segura".toCharArray())
    }

    @Test fun `una copia normal no se confunde con una cifrada`() {
        assertFalse(BackupCrypto.isEncrypted(json))
    }
}
