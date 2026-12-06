// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests del perfil inferido (R6): umbrales, ventana y `unknown`.
package com.bambua.app

import com.bambua.app.data.db.Budget
import com.bambua.app.data.db.DebtAdjustment
import com.bambua.app.data.db.Debt
import com.bambua.app.data.db.Goal
import com.bambua.app.data.db.Tx
import com.bambua.app.data.db.TxType
import com.bambua.app.domain.SalditoProfileField
import com.bambua.app.domain.SalditoProfileInference
import com.bambua.app.domain.SalditoTone
import com.bambua.app.domain.Snapshot
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Cada regla de `TEORIA-PERFIL-R6.md` §4 con un test de los dos lados del umbral:
 * 5 eventos / 14 días, ventana de 30, silencio de 21 para la deuda y de 14 para las metas.
 */
class SalditoProfileInferenceTest {

    private val today = LocalDate.of(2026, 12, 4)
    private val zone = ZoneId.systemDefault()

    private fun tx(
        id: Long,
        date: LocalDate,
        registered: LocalDate = date,
        type: TxType = TxType.EXPENSE,
        goalId: Long? = null,
        categoryId: Long? = null,
        debtId: Long? = null,
    ) = Tx(
        id = id,
        type = type,
        amount = 100_00,
        date = date,
        categoryId = categoryId,
        goalId = goalId,
        debtId = debtId,
        createdAt = registered.atStartOfDay(zone).toInstant().toEpochMilli(),
    )

    private fun debt(id: Long, created: LocalDate, archived: Boolean = false) = Debt(
        id = id,
        name = "Moto",
        color = 0,
        initialBalance = 1_000_00,
        startYm = 2026_10,
        archived = archived,
        createdAt = created.atStartOfDay(zone).toInstant().toEpochMilli(),
    )

    private fun goal(id: Long, name: String) = Goal(id = id, name = name, target = 1_000_00, color = 0)

    /** Cinco gastos repartidos en 20 días, registrados con [delay] días de retraso. */
    private fun spread(delay: Long, type: TxType = TxType.EXPENSE): List<Tx> =
        (0 until 5).map { i ->
            val date = today.minusDays(20L - i * 4L)
            tx(i + 1L, date, date.plusDays(delay), type)
        }

    @Test
    fun `sin datos no hay perfil y no se inventa ningun rasgo`() {
        assertNull(SalditoProfileInference.infer(Snapshot(), today))
    }

    @Test
    fun `cuatro movimientos no bastan para marcar el sesgo temporal`() {
        val s = Snapshot(txs = spread(delay = 4).take(4))
        assertNull(SalditoProfileInference.timeBias(s, today))
    }

    @Test
    fun `ventana menor a 14 dias no basta aunque haya cinco movimientos`() {
        val s = Snapshot(txs = (0 until 5).map { i -> tx(i + 1L, today.minusDays(2L), today.minusDays(2L).plusDays(3)) })
        assertNull(SalditoProfileInference.timeBias(s, today))
    }

    @Test
    fun `mediana de mas de dos dias de retraso es sesgo presente`() {
        assertEquals("present", SalditoProfileInference.timeBias(Snapshot(txs = spread(delay = 4)), today))
    }

    @Test
    fun `registrar el mismo dia de forma sostenida es sesgo futuro`() {
        assertEquals("future", SalditoProfileInference.timeBias(Snapshot(txs = spread(delay = 0)), today))
    }

    @Test
    fun `un dia de retraso queda en el medio y es neutral`() {
        assertEquals("neutral", SalditoProfileInference.timeBias(Snapshot(txs = spread(delay = 1)), today))
    }

    @Test
    fun `un movimiento con fecha futura no cuenta como retraso`() {
        val s = Snapshot(txs = spread(delay = 0) + tx(9, today.plusDays(3), today))
        assertEquals("future", SalditoProfileInference.timeBias(s, today))
    }

    @Test
    fun `una deuda vieja sin abonos ni ajustes es evitacion selectiva`() {
        val s = Snapshot(debts = listOf(debt(1, today.minusDays(40))))
        assertEquals("selective", SalditoProfileInference.debtAvoidance(s, today))
    }

    @Test
    fun `un abono reciente quita la evitacion`() {
        val s = Snapshot(
            debts = listOf(debt(1, today.minusDays(40))),
            txs = listOf(tx(1, today.minusDays(3), debtId = 1)),
        )
        assertNull(SalditoProfileInference.debtAvoidance(s, today))
    }

    @Test
    fun `un ajuste reciente tambien cuenta como tocarla`() {
        val s = Snapshot(
            debts = listOf(debt(1, today.minusDays(40))),
            debtAdjustments = listOf(DebtAdjustment(debtId = 1, date = today.minusDays(2), amount = 5_00)),
        )
        assertNull(SalditoProfileInference.debtAvoidance(s, today))
    }

    @Test
    fun `una deuda recien creada no es evitacion`() {
        val s = Snapshot(debts = listOf(debt(1, today.minusDays(10))))
        assertNull(SalditoProfileInference.debtAvoidance(s, today))
    }

    @Test
    fun `una deuda archivada no cuenta`() {
        val s = Snapshot(debts = listOf(debt(1, today.minusDays(40), archived = true)))
        assertNull(SalditoProfileInference.debtAvoidance(s, today))
    }

    @Test
    fun `una meta con tres registros y catorce dias de silencio es watch`() {
        val txs = (0 until 3).map { i -> tx(i + 1L, today.minusDays(20L - i), goalId = 7) }
        val s = Snapshot(goals = listOf(goal(7, "Viaje")), txs = txs)
        assertEquals("watch", SalditoProfileInference.abandonmentSignal(s, today))
    }

    @Test
    fun `una meta activa esta semana no es abandono`() {
        val txs = (0 until 3).map { i -> tx(i + 1L, today.minusDays(3L - i), goalId = 7) }
        val s = Snapshot(goals = listOf(goal(7, "Viaje")), txs = txs)
        assertNull(SalditoProfileInference.abandonmentSignal(s, today))
    }

    @Test
    fun `dos frentes silenciados son abandono activo`() {
        val goalTxs = (0 until 3).map { i -> tx(i + 1L, today.minusDays(20L - i), goalId = 7) }
        val budgetTxs = (0 until 3).map { i -> tx(i + 10L, today.minusDays(18L - i), categoryId = 3) }
        val s = Snapshot(
            goals = listOf(goal(7, "Viaje")),
            budgets = listOf(Budget(categoryId = 3, limitAmount = 200_00)),
            txs = goalTxs + budgetTxs,
        )
        assertEquals("active", SalditoProfileInference.abandonmentSignal(s, today))
    }

    @Test
    fun `un presupuesto con menos de tres registros no es abandono`() {
        val txs = (0 until 2).map { i -> tx(i + 1L, today.minusDays(20L - i), categoryId = 3) }
        val s = Snapshot(budgets = listOf(Budget(categoryId = 3, limitAmount = 200_00)), txs = txs)
        assertNull(SalditoProfileInference.abandonmentSignal(s, today))
    }

    @Test
    fun `el perfil lleva version y tono y deja en null lo que no se puede medir`() {
        val s = Snapshot(txs = spread(delay = 4))
        val p = SalditoProfileInference.infer(s, today, SalditoTone.COLOMBIAN)!!
        assertEquals(SalditoProfileInference.VERSION, p.profileVersion)
        assertEquals(SalditoTone.COLOMBIAN, p.tone)
        assertEquals("present", p.timeBias)
        // Sin deudas ni metas silenciadas, esos dos campos no viajan.
        assertNull(p.debtAvoidance)
        assertNull(p.abandonmentSignal)
        // Rasgos sin señal en los datos del teléfono: `unknown`, no inventados.
        assertNull(p.moneyScript)
        assertNull(p.cushionRule)
        assertNull(p.riskGap)
    }

    @Test fun `un rasgo apagado por el usuario no viaja`() {
        val s = Snapshot(debts = listOf(debt(1, today.minusDays(40))), txs = spread(delay = 4))
        val completo = SalditoProfileInference.infer(s, today)!!
        assertEquals("present", completo.timeBias)
        assertEquals("selective", completo.debtAvoidance)

        val apagado = SalditoProfileInference.infer(
            s, today, muted = setOf(SalditoProfileField.TIME_BIAS, SalditoProfileField.DEBT_AVOIDANCE),
        )
        // Sin ningún rasgo vivo el perfil no se envía (ni siquiera con tone).
        assertNull(apagado)
    }

    @Test fun `apagar un solo rasgo deja los otros`() {
        val s = Snapshot(debts = listOf(debt(1, today.minusDays(40))), txs = spread(delay = 4))
        val p = SalditoProfileInference.infer(s, today, muted = setOf(SalditoProfileField.TIME_BIAS))!!
        assertNull(p.timeBias)
        assertEquals("selective", p.debtAvoidance)
    }

    @Test fun `la brecha de riesgo cuenta solo ingreso y gasto variable`() {
        val income = tx(1, today.minusDays(5), type = TxType.INCOME).copy(amount = 100_000)
        val variable = (2..5).map {
            tx(it.toLong(), today.minusDays(it.toLong()), type = TxType.EXPENSE).copy(amount = 10_000)
        }
        val internos = (10..14).map { tx(it.toLong(), today.minusDays(3), type = TxType.TRANSFER) }
        val p = SalditoProfileInference.infer(
            Snapshot(txs = listOf(income) + variable + internos), today,
            declared = mapOf(SalditoProfileField.RISK_TOLERANCE to "balanced"),
        )!!
        // 40.000 de gasto variable sobre 100.000 de ingreso = 40 %, con balanced es `over`.
        assertEquals("over", p.riskGap)
        assertEquals("declared", p.origins["riskTolerance"])
        assertEquals("inferred", p.origins["riskGap"])
    }

    @Test fun `los traspasos no rellenan el minimo de cinco registros`() {
        val income = tx(1, today.minusDays(5), type = TxType.INCOME).copy(amount = 100_000)
        val variable = (2..3).map {
            tx(it.toLong(), today.minusDays(4), type = TxType.EXPENSE).copy(amount = 40_000)
        }
        val internos = (10..16).map { tx(it.toLong(), today.minusDays(2), type = TxType.TRANSFER) }
        val p = SalditoProfileInference.infer(
            Snapshot(txs = listOf(income) + variable + internos), today,
            declared = mapOf(SalditoProfileField.RISK_TOLERANCE to "balanced"),
        )!!
        assertEquals("tres registros reales no bastan", null, p.riskGap)
        assertEquals("balanced", p.riskTolerance)
    }

    @Test fun `lo declarado en el test viaja marcado como declarado y no lo apaga el mute`() {
        val s = Snapshot(txs = spread(delay = 4))
        val p = SalditoProfileInference.infer(
            s, today,
            muted = setOf(SalditoProfileField.MONEY_SCRIPT),
            declared = mapOf(SalditoProfileField.MONEY_SCRIPT to "vigilance"),
        )!!
        assertEquals("vigilance", p.moneyScript)
        assertEquals("present", p.timeBias)
        assertEquals("declared", p.origins["moneyScript"])
        assertEquals("inferred", p.origins["timeBias"])
        assertEquals("solo viaja el origen de lo que viaja", 2, p.origins.size)
    }
}
