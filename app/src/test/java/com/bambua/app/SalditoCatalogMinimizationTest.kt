// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests de la minimización del catálogo (ARQUITECTURA-SALDITO §6).
// Del teléfono no salen nombres de cuentas ni tarjetas, ni ids internos de la base.
package com.bambua.app

import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.SalditoLocal
import com.bambua.app.data.SalditoProtocol
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.AccountType
import com.bambua.app.data.db.Budget
import com.bambua.app.data.db.Category
import com.bambua.app.data.db.CategoryKind
import com.bambua.app.data.db.CreditCard
import com.bambua.app.data.db.Goal
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoCatalog
import com.bambua.app.domain.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Lo que el motor ve del teléfono. Hasta el 2026-12-04 el catálogo llevaba el nombre de cada cuenta y
 * tarjeta y sus ids internos; ahora lleva posiciones (`acc_1`) y solo el tipo de cuenta. Los nombres
 * reales se quedan en el teléfono para la hoja de confirmación (`SalditoLocal.names`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoCatalogMinimizationTest {

    private val snap = Snapshot(
        accounts = listOf(
            Account(id = 40, name = "Bancolombia de mamá", type = AccountType.CHECKING, color = 0, sortOrder = 1),
            Account(id = 7, name = "Efectivo personal", type = AccountType.CASH, color = 0, sortOrder = 0),
            Account(id = 99, name = "Cuenta vieja archivada", type = AccountType.SAVINGS, color = 0, archived = true),
        ),
        cards = listOf(CreditCard(id = 23, name = "Visa Gold", limitAmount = 5_000_000, closingDay = 1, dueDay = 20, color = 0)),
        categories = listOf(Category(id = 12, name = "Transporte", kind = CategoryKind.EXPENSE, icon = "more", color = 0)),
        goals = listOf(Goal(id = 3, name = "Viaje a San Andrés", target = 2_000_000, color = 0)),
        budgets = listOf(Budget(categoryId = 12, limitAmount = 300_000)),
    )

    @Before fun setUp() {
        SalditoConfig.clear(ApplicationProvider.getApplicationContext())
    }

    /** Exactamente lo que se pone en el cuerpo de `POST /v1/propose`. */
    private fun loQueSale(catalog: SalditoCatalog) = SalditoProtocol.catalogJson(catalog).toString()

    @Test fun noSalenNombresDeCuentasNiTarjetasNiIdsInternos() {
        val texto = loQueSale(SalditoLocal.catalog(snap, mainAccountId = 40))

        listOf("Bancolombia", "mamá", "Efectivo personal", "Visa Gold", "archivada").forEach {
            assertFalse("'$it' no debe salir del teléfono", texto.contains(it))
        }
        for (id in listOf(40, 7, 99, 23)) {
            assertFalse("el id interno $id no viaja", texto.contains("\"$id\""))
        }
        assertTrue("las categorías conservan su nombre: el motor la necesita para entender la frase", texto.contains("Transporte"))
        assertTrue("las metas también", texto.contains("Viaje a San Andrés"))
    }

    @Test fun lasReferenciasSonPosicionesYLaTraduccionQuedaEnElTelefono() {
        val catalog = SalditoLocal.catalog(snap, mainAccountId = 40)

        assertEquals(listOf(1L, 2L), catalog.accounts.map { it.ref })
        assertEquals(mapOf("acc_1" to 7L, "acc_2" to 40L, "card_1" to 23L, "cat_1" to 12L, "goal_1" to 3L, "budget_1" to 12L), catalog.ids)
        assertEquals(40L, catalog.idOf("acc_2"))
        assertNull("una referencia inventada no existe", catalog.idOf("acc_3"))
        assertFalse("la traducción no se serializa", loQueSale(catalog).contains("ids"))
    }

    @Test fun lasCuentasVanPorSuTipoYLasArchivadasNoVan() {
        val catalog = SalditoLocal.catalog(snap, mainAccountId = 40)

        // El número de la etiqueta es la posición, el mismo de la referencia: acc_1 es "Cuenta 1".
        assertEquals("${Res.s(R.string.saldito_cuenta_numero, 1)} (${Res.s(R.string.wallet_dinheiro)})", catalog.accounts[0].label)
        assertEquals("${Res.s(R.string.wallet_conta_principal)} (${Res.s(R.string.wallet_conta_corrente)})", catalog.accounts[1].label)
        assertEquals(Res.s(R.string.saldito_tarjeta_numero, 1), catalog.cards.single().label)
        assertEquals(2, catalog.accounts.size)
    }

    @Test fun sinCuentaPrincipalGuardadaLaPrimeraEnOrdenHaceDePrincipal() {
        val catalog = SalditoLocal.catalog(snap, mainAccountId = null)

        assertTrue(catalog.accounts[0].label.startsWith(Res.s(R.string.wallet_conta_principal)))
        assertTrue(catalog.accounts[1].label.startsWith(Res.s(R.string.saldito_cuenta_numero, 2)))
        assertEquals(7L, catalog.idOf("acc_1"))
    }

    @Test fun losNombresRealesSeQuedanParaLaHojaDeConfirmacion() {
        val nombres = SalditoLocal.names(snap)

        assertEquals("Bancolombia de mamá", nombres.accounts[40L])
        assertEquals("Visa Gold", nombres.cards[23L])
        assertEquals("Transporte", nombres.categories[12L])
        assertEquals("Viaje a San Andrés", nombres.goals[3L])
    }

    @Test fun elMotorVeLoMismoAunqueCambienLosIdsInternos() {
        // Los mismos datos en otro teléfono, insertados en otro orden: ids internos distintos, catálogo idéntico.
        val otroTelefono = snap.copy(
            accounts = snap.accounts.map { if (it.id == 40L) it.copy(id = 5_000) else it },
            categories = snap.categories.map { it.copy(id = 9_000) },
            budgets = snap.budgets.map { it.copy(categoryId = 9_000) },
        )

        assertEquals(
            loQueSale(SalditoLocal.catalog(snap, mainAccountId = 40)),
            loQueSale(SalditoLocal.catalog(otroTelefono, mainAccountId = 5_000)),
        )
        assertEquals(5_000L, SalditoLocal.catalog(otroTelefono, mainAccountId = 5_000).idOf("acc_2"))
    }
}
