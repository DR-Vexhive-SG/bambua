// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: la copia cifrada restaura el mismo libro en Room.
package com.bambua.app

import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.Backup
import com.bambua.app.data.BackupCrypto
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.CreditCard
import com.bambua.app.data.db.Debt
import com.bambua.app.data.db.Goal
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * La copia cifrada no es sólo criptografía: al restaurarla, Room tiene que quedar con exactamente
 * los mismos movimientos, cuentas, tarjetas, metas, deudas y presupuestos. Y una contraseña mala no
 * puede tocar nada.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class EncryptedBackupRestoreTest {

    private lateinit var c: AppContainer
    private val dia: LocalDate = LocalDate.of(2026, 12, 6)
    private val clave = "clave-larga".toCharArray()

    @Before fun setUp() {
        c = AppContainer(ApplicationProvider.getApplicationContext())
    }

    private suspend fun datos() {
        c.repo.ensureSeeded()
        val cuenta = c.repo.saveAccount(Account(name = "Efectivo", initialBalance = 500_000, color = 0))
        val categoria = c.repo.saveCategory(Category(name = "Comida", kind = CategoryKind.EXPENSE, icon = "more", color = 0))
        c.repo.saveCard(CreditCard(name = "Visa", limitAmount = 2_000_000, closingDay = 15, dueDay = 25, color = 0))
        c.repo.saveGoal(Goal(name = "Viaje", target = 100_000_000, color = 0))
        c.repo.saveDebt(Debt(name = "Moto", color = 0, initialBalance = 50_000_000, startYm = 202612))
        c.repo.saveTx(
            Tx(
                type = TxType.EXPENSE, amount = 23_000, date = dia, description = "Café",
                categoryId = categoria, accountId = cuenta,
            ),
        )
        c.repo.saveBudget(categoria, 300_000)
    }

    @Test fun `restaurar cifrado deja el mismo conjunto que se exporto`() = runBlocking {
        datos()
        val original = c.repo.loadOnce()
        val caja = BackupCrypto.encrypt(Backup.export(original, exportedAt = 0), clave)

        // Después de exportar entra otra cuenta y otro movimiento: la restauración debe borrarlos.
        val otra = c.repo.saveAccount(Account(name = "Otra", color = 0))
        c.repo.saveTx(Tx(type = TxType.EXPENSE, amount = 9_000, date = dia, description = "Después", accountId = otra))
        assertTrue(c.repo.loadOnce().accounts.size > original.accounts.size)

        val restaurado = Backup.import(BackupCrypto.decrypt(caja, clave)).snapshot
        c.repo.replaceAll(restaurado)
        val despues = c.repo.loadOnce()

        assertEquals("mismo libro completo", original, despues)
        assertEquals(original.txs.map { it.description }, despues.txs.map { it.description })
        assertEquals(original.cards.map { it.name }, despues.cards.map { it.name })
        assertEquals(original.goals.map { it.name }, despues.goals.map { it.name })
        assertEquals(original.debts.map { it.name }, despues.debts.map { it.name })
        assertEquals(original.budgets, despues.budgets)
    }

    @Test fun `una contrasena incorrecta no toca los datos`() = runBlocking {
        datos()
        val antes = c.repo.loadOnce()
        val caja = BackupCrypto.encrypt(Backup.export(antes, exportedAt = 0), clave)
        var fallo = false
        try {
            BackupCrypto.decrypt(caja, "otra-clave".toCharArray())
        } catch (_: BackupCrypto.WrongPassword) {
            fallo = true
        }
        assertTrue("la contraseña incorrecta tiene que fallar", fallo)
        assertEquals("nada se restauró a medias", antes, c.repo.loadOnce())
    }
}
