// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: borrador reanudable del TX-1.
package com.bambua.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoProfilePrefs
import com.bambua.app.domain.SalditoProfileField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SalditoDraftTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun limpio() {
        SalditoProfilePrefs.clear(ctx)
    }

    @Test
    fun `lo contestado y el bloque sobreviven a salir del test`() {
        SalditoProfilePrefs.saveDraft(ctx, mapOf(1 to 5, 2 to 3, 43 to 1), 'I')
        assertEquals(mapOf(1 to 5, 2 to 3, 43 to 1), SalditoProfilePrefs.draft(ctx))
        assertEquals('I', SalditoProfilePrefs.draftBlock(ctx))
    }

    @Test
    fun `guardar el perfil borra el borrador`() {
        SalditoProfilePrefs.saveDraft(ctx, mapOf(1 to 5), 'A')
        SalditoProfilePrefs.saveTest(ctx, mapOf(SalditoProfileField.RISK_TOLERANCE to "risk_taking"), "")
        SalditoProfilePrefs.clearDraft(ctx)
        assertEquals(emptyMap<Int, Int>(), SalditoProfilePrefs.draft(ctx))
        assertNull(SalditoProfilePrefs.draftBlock(ctx))
    }

    @Test
    fun `un borrador corrupto no rompe la pantalla`() {
        ctx.getSharedPreferences("bambua_saldito_profile", Context.MODE_PRIVATE)
            .edit().putString("draft_answers", "{no es json").apply()
        assertEquals(emptyMap<Int, Int>(), SalditoProfilePrefs.draft(ctx))
    }
}
