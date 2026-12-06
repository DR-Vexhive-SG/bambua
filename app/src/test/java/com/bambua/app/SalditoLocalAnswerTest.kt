// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: «¿cuánto tengo?» se contesta sin gastar consulta.
package com.bambua.app

import com.bambua.app.domain.LocalAsk
import com.bambua.app.domain.SalditoLocalAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SalditoLocalAnswerTest {

    @Test
    fun `saldo racha y fin de mes se reconocen en espanol`() {
        assertEquals(LocalAsk.BALANCE, SalditoLocalAnswer.of("¿Cuánto tengo?"))
        assertEquals(LocalAsk.BALANCE, SalditoLocalAnswer.of("mi saldo"))
        assertEquals(LocalAsk.STREAK, SalditoLocalAnswer.of("¿Cómo va mi racha?"))
        assertEquals(LocalAsk.END_OF_MONTH, SalditoLocalAnswer.of("¿Me alcanza para fin de mes?"))
    }

    @Test
    fun `tambien en ingles portugues y japones`() {
        assertEquals(LocalAsk.BALANCE, SalditoLocalAnswer.of("how much do I have?"))
        assertEquals(LocalAsk.BALANCE, SalditoLocalAnswer.of("quanto tenho"))
        assertEquals(LocalAsk.END_OF_MONTH, SalditoLocalAnswer.of("end of month"))
        assertEquals(LocalAsk.STREAK, SalditoLocalAnswer.of("連続記録"))
    }

    @Test
    fun `una frase con cifras o una accion van al motor`() {
        assertNull(SalditoLocalAnswer.of("pagué 50.000 de taxi, ¿cuánto tengo?"))
        assertNull(SalditoLocalAnswer.of("registra un gasto de 23.000"))
        assertNull(SalditoLocalAnswer.of(""))
    }
}
