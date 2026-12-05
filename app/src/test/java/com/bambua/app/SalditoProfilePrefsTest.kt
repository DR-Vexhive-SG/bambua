// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: «no soy así» se guarda solo en el teléfono.
package com.bambua.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoProfilePrefs
import com.bambua.app.domain.SalditoProfileField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SalditoProfilePrefsTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun limpio() = SalditoProfilePrefs.clear(ctx)

    @Test fun `sin nada apagado no hay rasgos apagados`() {
        assertTrue(SalditoProfilePrefs.muted(ctx).isEmpty())
    }

    @Test fun `apagar un rasgo lo recuerda`() {
        SalditoProfilePrefs.mute(ctx, SalditoProfileField.TIME_BIAS)
        assertTrue(SalditoProfilePrefs.muted(ctx, SalditoProfileField.TIME_BIAS))
        assertEquals(setOf(SalditoProfileField.TIME_BIAS), SalditoProfilePrefs.muted(ctx))
    }

    @Test fun `volver a calcular borra las correcciones`() {
        SalditoProfilePrefs.mute(ctx, SalditoProfileField.DEBT_AVOIDANCE)
        SalditoProfilePrefs.clear(ctx)
        assertFalse(SalditoProfilePrefs.muted(ctx, SalditoProfileField.DEBT_AVOIDANCE))
        assertTrue(SalditoProfilePrefs.muted(ctx).isEmpty())
    }

    @Test fun `un valor guardado desconocido no rompe nada`() {
        ctx.getSharedPreferences("bambua_saldito_profile", Context.MODE_PRIVATE)
            .edit().putStringSet("muted", setOf("campoQueYaNoExiste")).apply()
        assertTrue(SalditoProfilePrefs.muted(ctx).isEmpty())
    }
}
