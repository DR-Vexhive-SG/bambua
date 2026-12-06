// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests del instrumento TX-1 (43 ítems, 12 escalas, riskGap).
package com.bambua.app

import com.bambua.app.domain.SalditoOrigin
import com.bambua.app.domain.SalditoPersonalTest
import com.bambua.app.domain.SalditoPersonalTest.Scale
import com.bambua.app.domain.SalditoProfileField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reglas de TX-1: el instrumento declara solo `moneyScript`, `cushionRule` y `riskTolerance`;
 * `riskGap` se calcula; una escala incompleta o un empate dejan el campo en `unknown`.
 */
class SalditoPersonalTestTest {

    private fun todos(valor: Int = 3): MutableMap<Int, Int> = (1..43).associateWith { valor }.toMutableMap()

    /** Respuestas completas salvo los ids indicados, que quedan sin contestar. */
    private fun sin(vararg ids: Int): MutableMap<Int, Int> =
        todos().apply { ids.forEach { remove(it) } }

    private fun escala(ids: List<Int>, vararg valores: Int): Map<Int, Int> = todos().apply {
        ids.forEachIndexed { i, id -> put(id, if (valores.size == 1) valores[0] else valores[i]) }
    }

    @Test fun `el instrumento es el del anexo`() {
        assertEquals(2, SalditoPersonalTest.VERSION)
        assertEquals(43, SalditoPersonalTest.ITEMS)
        assertEquals((1..43).toList(), SalditoPersonalTest.items.map { it.id })
        assertEquals(43, SalditoPersonalTest.items.map { it.id }.toSet().size)
        assertEquals(14, Scale.entries.size)
        assertEquals("declared", SalditoOrigin.DECLARED.key)
        assertEquals(1000, SalditoPersonalTest.GOALS_MAX)
    }

    @Test fun `declara solo los campos que la conducta no puede medir`() {
        assertEquals(
            setOf(
                SalditoProfileField.MONEY_SCRIPT,
                SalditoProfileField.CUSHION_RULE,
                SalditoProfileField.RISK_TOLERANCE,
            ),
            SalditoPersonalTest.fields,
        )
        assertTrue(SalditoProfileField.RISK_GAP !in SalditoPersonalTest.fields)
        assertTrue(SalditoProfileField.TIME_BIAS !in SalditoPersonalTest.fields)
        assertTrue(SalditoProfileField.DEBT_AVOIDANCE !in SalditoPersonalTest.fields)
        assertTrue(SalditoProfileField.ABANDONMENT_SIGNAL !in SalditoPersonalTest.fields)
    }

    @Test fun `gana la escala mayor de guion del dinero`() {
        val r = SalditoPersonalTest.declared(escala(listOf(4, 5, 6), 5))
        assertEquals("worship", r[SalditoProfileField.MONEY_SCRIPT])
    }

    @Test fun `sin carga emocional dominante el guion es freedom`() {
        val r = SalditoPersonalTest.declared(todos(2))
        assertEquals("freedom", r[SalditoProfileField.MONEY_SCRIPT])
    }

    @Test fun `el empate de guiones no elige`() {
        val r = SalditoPersonalTest.declared(todos().apply {
            listOf(1, 2, 3).forEach { put(it, 5) }
            listOf(4, 5, 6).forEach { put(it, 5) }
        })
        assertNull(r[SalditoProfileField.MONEY_SCRIPT])
    }

    @Test fun `una escala incompleta no declara`() {
        val r = SalditoPersonalTest.declared(
            sin(6).apply {
                put(4, 5)
                put(5, 5)
            },
        )
        assertNull(r[SalditoProfileField.MONEY_SCRIPT])
    }

    @Test fun `los items invertidos se recodifican`() {
        val answers = todos().apply {
            put(23, 1)
            put(25, 1)
        }
        val locus = SalditoPersonalTest.score(answers)[Scale.D_LOCUS]
        // 22 y 24 valen 3; 23 y 25 se invierten (1 -> 5): media (3+5+3+5)/4.
        assertEquals(4.0, locus!!, 0.001)
    }

    @Test fun `la regla del colchon usa las bandas y la zona media no declara`() {
        assertEquals(
            "capture_first",
            SalditoPersonalTest.declared(todos().apply { put(42, 5); put(43, 1) })
                [SalditoProfileField.CUSHION_RULE],
        )
        assertEquals(
            "none",
            SalditoPersonalTest.declared(todos().apply { put(42, 1); put(43, 5) })
                [SalditoProfileField.CUSHION_RULE],
        )
        assertNull(
            SalditoPersonalTest.declared(todos().apply { put(42, 3); put(43, 3) })
                [SalditoProfileField.CUSHION_RULE],
        )
    }

    @Test fun `una eleccion explicita manda sobre lo medido`() {
        val r = SalditoPersonalTest.declared(todos().apply { put(42, 5); put(43, 1) }, cushionChosen = "none")
        assertEquals("none", r[SalditoProfileField.CUSHION_RULE])
    }

    @Test fun `la tolerancia declarada al riesgo usa sus bandas`() {
        // G-riesgo invierte 34 y 37: responder 1 a los invertidos y 5 a los directos da 5.0.
        assertEquals(
            "risk_taking",
            SalditoPersonalTest.declared(escala(listOf(34, 35, 36, 37), 1, 5, 5, 1))
                [SalditoProfileField.RISK_TOLERANCE],
        )
        assertEquals(
            "balanced",
            SalditoPersonalTest.declared(escala(listOf(34, 35, 36, 37), 3, 3, 3, 3))
                [SalditoProfileField.RISK_TOLERANCE],
        )
        // Responder 5 a los invertidos y 1 a los directos da 1.0.
        assertEquals(
            "conservative",
            SalditoPersonalTest.declared(escala(listOf(34, 35, 36, 37), 5, 1, 1, 5))
                [SalditoProfileField.RISK_TOLERANCE],
        )
    }

    @Test fun `riskGap compara declarado con conducta`() {
        assertEquals(
            "over",
            SalditoPersonalTest.riskGap("balanced", variableCents = 40_000, incomeCents = 100_000, records = 5),
        )
        assertEquals(
            "over",
            SalditoPersonalTest.riskGap("conservative", variableCents = 40_000, incomeCents = 100_000, records = 9),
        )
        assertEquals(
            "under",
            SalditoPersonalTest.riskGap("risk_taking", variableCents = 10_000, incomeCents = 100_000, records = 5),
        )
        assertEquals(
            "aligned",
            SalditoPersonalTest.riskGap("risk_taking", variableCents = 20_000, incomeCents = 100_000, records = 5),
        )
        assertEquals(
            "aligned",
            SalditoPersonalTest.riskGap("conservative", variableCents = 20_000, incomeCents = 100_000, records = 5),
        )
    }

    @Test fun `sin datos suficientes no hay brecha`() {
        assertNull(SalditoPersonalTest.riskGap("balanced", 90_000, 100_000, records = 4))
        assertNull(SalditoPersonalTest.riskGap("balanced", 90_000, incomeCents = 0, records = 9))
        assertNull(SalditoPersonalTest.riskGap(null, 90_000, 100_000, records = 9))
        assertNull(SalditoPersonalTest.riskGap("unknown", 90_000, 100_000, records = 9))
    }

    @Test fun `guardar solo lo contestado no inventa el resto`() {
        val r = SalditoPersonalTest.declared(mapOf(42 to 5, 43 to 1))
        assertEquals(setOf(SalditoProfileField.CUSHION_RULE), r.keys)
    }
}
