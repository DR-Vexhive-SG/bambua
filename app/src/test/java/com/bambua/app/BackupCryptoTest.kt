// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: la copia cifrada abre solo con la contraseña correcta.
package com.bambua.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.Backup
import com.bambua.app.data.BackupCrypto
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.CreditCard
import com.bambua.app.data.db.Debt
import com.bambua.app.data.db.DebtAdjustment
import com.bambua.app.data.db.DebtKind
import com.bambua.app.data.db.Goal
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.Snapshot
import java.time.LocalDate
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

    @Test fun `ida y vuelta devuelve movimientos, cuentas, tarjetas, metas y deudas iguales`() {
        val dia = LocalDate.of(2026, 12, 6)
        val cuenta = Account(id = 1, name = "Efectivo", initialBalance = 500_000, color = 0)
        val tarjeta = CreditCard(id = 2, name = "Visa", limitAmount = 2_000_000, closingDay = 15, dueDay = 25, color = 0)
        val categoria = Category(id = 3, name = "Comida", kind = CategoryKind.EXPENSE, icon = "more", color = 0)
        val movimiento = Tx(
            id = 4, type = TxType.EXPENSE, amount = 23_000, date = dia, description = "Café",
            categoryId = 3, accountId = 1, createdAt = 0,
        )
        val meta = Goal(id = 5, name = "Viaje", target = 100_000_000, color = 0, createdAt = 0)
        val deuda = Debt(
            id = 6, name = "Moto", creditor = "Banco", kind = DebtKind.LOAN, color = 0,
            initialBalance = 50_000_000, startYm = 202612, createdAt = 0,
        )
        val ajuste = DebtAdjustment(id = 7, debtId = 6, date = dia, amount = 2_000_000, note = "interés")
        val original = Snapshot(
            accounts = listOf(cuenta), cards = listOf(tarjeta), categories = listOf(categoria),
            txs = listOf(movimiento), goals = listOf(meta), debts = listOf(deuda),
            debtAdjustments = listOf(ajuste),
        )
        val plain = Backup.export(original, exportedAt = 0)
        val clave = "clave-larga".toCharArray()
        val box = BackupCrypto.encrypt(plain, clave)
        val restaurado = Backup.import(BackupCrypto.decrypt(box, clave)).snapshot

        assertEquals("el mismo conjunto completo vuelve", original, restaurado)
        assertEquals(listOf("Café"), restaurado.txs.map { it.description })
        assertEquals(listOf("Visa"), restaurado.cards.map { it.name })
        assertEquals(listOf("Viaje"), restaurado.goals.map { it.name })
        assertEquals(listOf("Moto"), restaurado.debts.map { it.name })
        assertEquals("la contraseña no queda dentro del archivo", false, box.contains("clave-larga"))
    }

    @Test fun `cifrar y descifrar no escribe la contrasena en disco`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        fun archivos() = (ctx.filesDir.walkTopDown().toList() + ctx.cacheDir.walkTopDown().toList())
            .map { it.absolutePath }.toSet()
        val antes = archivos()
        val clave = "clave-que-no-se-guarda".toCharArray()
        val box = BackupCrypto.encrypt(json, clave)
        assertEquals(json, BackupCrypto.decrypt(box, clave))
        assertEquals("el contenido cifrado no contiene la contraseña", false, box.contains(String(clave)))
        assertEquals("no se creó ningún archivo", antes, archivos())
    }

    @Test fun `un archivo truncado no restaura nada`() {
        val box = BackupCrypto.encrypt(json, "clave-segura".toCharArray())
        val roto = box.substring(0, box.length / 2)
        try {
            BackupCrypto.decrypt(roto, "clave-segura".toCharArray())
            throw AssertionError("un archivo truncado no puede abrir")
        } catch (_: BackupCrypto.WrongPassword) {
            // esperado: falla limpio, sin devolver datos a medias
        }
    }
}
