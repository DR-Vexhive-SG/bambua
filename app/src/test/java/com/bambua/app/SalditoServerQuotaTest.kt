// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: cupo con el día del servidor (medido 2026-12-05).
package com.bambua.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoSubscription
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * El teléfono iba un día atrás (5-dic) y su contador local bloqueaba antes de llamar. Ahora el día y
 * el usado salen de la respuesta del servidor.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoServerQuotaTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val phoneDay = LocalDate.of(2026, 12, 5)

    @Before fun limpio() = SalditoSubscription.clear(ctx)

    @Test
    fun `el dia del servidor manda sobre el reloj del telefono`() {
        SalditoSubscription.adoptServer(ctx, "2026-12-06", 1)
        val c = SalditoSubscription.cupos(ctx, phoneDay)
        assertEquals(LocalDate.of(2026, 12, 6), c.day)
        assertEquals(1, c.used)
        assertEquals(1, c.left)
    }

    @Test
    fun `un dia invalido no cambia nada`() {
        SalditoSubscription.adoptServer(ctx, "no-es-fecha", 1)
        assertEquals(phoneDay, SalditoSubscription.cupos(ctx, phoneDay).day)
        assertEquals(0, SalditoSubscription.cupos(ctx, phoneDay).used)
    }

    @Test
    fun `dos consultas del servidor dejan el cupo agotado sin mirar el reloj`() {
        SalditoSubscription.adoptServer(ctx, "2026-12-06", 2)
        val c = SalditoSubscription.cupos(ctx, phoneDay)
        assertTrue(c.exhausted)
        assertEquals(0, c.left)
    }
}
