// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: el motivo de rechazo se dice en palabras, no con el enum.
package com.bambua.app

import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.Rejection
import com.bambua.app.ui.components.motivoDeRechazo
import com.bambua.app.ui.components.motivoLegible
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MEDIDO en el emulador el 2026-12-05: cuando el motor omitía un dato, la pantalla decía
 * «Motivo: MISSING_FIELD». Un nombre de enum no es una explicación.
 */
class RejectReasonTextTest {

    @Test
    fun `cada motivo tiene su frase`() {
        for (motivo in RejectReason.entries) {
            val texto = motivoLegible(motivo)
            assertTrue("sin texto para $motivo", texto.isNotBlank())
        }
    }

    @Test
    fun `ningun motivo se muestra como nombre de enum`() {
        for (motivo in RejectReason.entries) {
            val texto = motivoLegible(motivo)
            assertFalse("$motivo se muestra crudo: $texto", texto.contains(motivo.name))
            assertFalse("$motivo deja un identificador técnico: $texto", texto.contains("_"))
        }
    }

    @Test
    fun `el motivo de una op se envuelve con la etiqueta localizada`() {
        val texto = motivoDeRechazo(Rejection("op-12345678", RejectReason.UNKNOWN_ACCOUNT))
        assertTrue(texto.isNotBlank())
        assertFalse(texto.contains("UNKNOWN_ACCOUNT"))
    }
}
