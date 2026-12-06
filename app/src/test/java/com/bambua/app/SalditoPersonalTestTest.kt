// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests del test corto de rasgos declarados (temporal, hasta TX-1).
package com.bambua.app

import com.bambua.app.domain.SalditoOrigin
import com.bambua.app.domain.SalditoPersonalTest
import com.bambua.app.domain.SalditoPersonalTest.TestOption
import com.bambua.app.domain.SalditoProfileField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reglas del recuento de `SalditoPersonalTest`: gana la mayoría única con al menos `MIN_VOTES`
 * votos; el empate y la respuesta suelta dejan el rasgo sin declarar, porque `unknown` es honesto.
 */
class SalditoPersonalTestTest {

    private fun vote(field: SalditoProfileField, value: String) = TestOption(field, value)

    @Test fun `la mayoria unica declara el rasgo`() {
        val r = SalditoPersonalTest.tally(
            listOf(
                vote(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
                vote(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
                vote(SalditoProfileField.MONEY_SCRIPT, "freedom"),
            ),
        )
        assertEquals("vigilance", r[SalditoProfileField.MONEY_SCRIPT])
    }

    @Test fun `un solo voto no alcanza`() {
        val r = SalditoPersonalTest.tally(listOf(vote(SalditoProfileField.CUSHION_RULE, "capture_first")))
        assertTrue(r.isEmpty())
        assertNull(r[SalditoProfileField.CUSHION_RULE])
    }

    @Test fun `el empate no elige por desempate`() {
        val r = SalditoPersonalTest.tally(
            listOf(
                vote(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
                vote(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
                vote(SalditoProfileField.MONEY_SCRIPT, "avoidance"),
                vote(SalditoProfileField.MONEY_SCRIPT, "avoidance"),
            ),
        )
        assertNull(r[SalditoProfileField.MONEY_SCRIPT])
    }

    @Test fun `cada rasgo se cuenta aparte`() {
        val r = SalditoPersonalTest.tally(
            listOf(
                vote(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
                vote(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
                vote(SalditoProfileField.CUSHION_RULE, "none"),
            ),
        )
        assertEquals("vigilance", r[SalditoProfileField.MONEY_SCRIPT])
        assertNull("la regla del colchón quedó con un voto", r[SalditoProfileField.CUSHION_RULE])
    }

    @Test fun `el test declara solo lo que la conducta no puede medir`() {
        assertEquals(
            setOf(SalditoProfileField.MONEY_SCRIPT, SalditoProfileField.CUSHION_RULE),
            SalditoPersonalTest.fields,
        )
        // La brecha declarado/inferido necesita la tolerancia medida del TX-1: no se declara acá.
        assertTrue(SalditoProfileField.RISK_GAP !in SalditoPersonalTest.fields)
        assertEquals(1000, SalditoPersonalTest.GOALS_MAX)
        assertEquals("declared", SalditoOrigin.DECLARED.key)
    }
}
