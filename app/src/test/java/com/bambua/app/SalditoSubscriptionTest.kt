// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: tests de cupos diarios y plan (2 gratis / 10 Pro).
package com.bambua.app

import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.SalditoPlan
import com.bambua.app.data.SalditoSubscription
import com.bambua.app.data.VoiceConsent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * El cupo es lo que protege el coste del motor: 2 propuestas al día en el plan gratuito y 10 en Pro.
 * Se reinicia al cambiar el día, y el motor no se llama cuando ya no quedan.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class SalditoSubscriptionTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val today: LocalDate = LocalDate.of(2026, 12, 4)

    @Before fun setUp() {
        SalditoSubscription.clear(ctx)
        VoiceConsent.clear(ctx)
    }

    @Test fun gratisTieneDosCuposYElTerceroNoEntra() {
        assertEquals(2, SalditoSubscription.cupos(ctx, today).left)
        assertNotNull(SalditoSubscription.consumir(ctx, today))
        val segundo = SalditoSubscription.consumir(ctx, today)
        assertEquals(0, segundo!!.left)
        assertTrue(segundo.exhausted)
        assertNull("el tercero ya no gasta", SalditoSubscription.consumir(ctx, today))
    }

    @Test fun proTieneDiezCupos() {
        SalditoSubscription.activate(ctx, dentroDeUnMes())
        repeat(9) { assertNotNull(SalditoSubscription.consumir(ctx, today)) }
        val decimo = SalditoSubscription.consumir(ctx, today)
        assertEquals(0, decimo!!.left)
        assertNull(SalditoSubscription.consumir(ctx, today))
    }

    @Test fun elCupoSeRenuevaAlDiaSiguiente() {
        repeat(2) { SalditoSubscription.consumir(ctx, today) }
        assertTrue(SalditoSubscription.cupos(ctx, today).exhausted)
        assertEquals(2, SalditoSubscription.cupos(ctx, today.plusDays(1)).left)
    }

    @Test fun borrarQuitaPlanYContadores() {
        SalditoSubscription.activate(ctx, dentroDeUnMes())
        SalditoSubscription.consumir(ctx, today)
        SalditoSubscription.clear(ctx)
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
        assertEquals(2, SalditoSubscription.cupos(ctx, today).left)
    }

    @Test fun elPlanProVenceSoloALaFechaQueConfirmoElServidor() {
        val hasta = dentroDeUnMes()
        SalditoSubscription.activate(ctx, hasta)
        assertEquals(SalditoPlan.PAID, SalditoSubscription.plan(ctx, hasta - 1))
        assertEquals("pasado el vencimiento vuelve al plan gratuito", SalditoPlan.FREE, SalditoSubscription.plan(ctx, hasta))
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx, hasta + 1))
        assertEquals("mientras no vence, el límite es el de Pro", 10, SalditoSubscription.cupos(ctx, today).limit)
    }

    @Test fun cuandoPlayYaNoTieneLaCompraElTelefonoVuelveAGratuito() {
        SalditoSubscription.activate(ctx, dentroDeUnMes())
        SalditoSubscription.expire(ctx)
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx, dentroDeUnMes() - 1))
    }

    @Test fun elTelefonoNoSeVuelveProSolo() {
        // Antes existía setPlan(PAID): la app se ponía Pro porque Play cobraba y nunca volvía. Ya no:
        // la única forma de activarlo es con el vencimiento que devuelve el servidor.
        assertEquals(SalditoPlan.FREE, SalditoSubscription.plan(ctx))
    }

    private fun dentroDeUnMes() = System.currentTimeMillis() + 30L * 86_400_000

    @Test fun elPrecioEsElDecididoEnCop() {
        assertEquals("14.900 COP", SalditoSubscription.priceLabel())
        assertEquals(1_490_000L, SalditoSubscription.PRICE_COP_CENTS)
    }

    @Test fun elPrecioAnualEsElDecididoEnCop() {
        assertEquals("149.000 COP", SalditoSubscription.annualPriceLabel())
        assertEquals(14_900_000L, SalditoSubscription.ANNUAL_PRICE_COP_CENTS)
    }

    @Test fun elConsentimientoDeVozArrancaApagado() {
        assertFalse(VoiceConsent.has(ctx))
        VoiceConsent.accept(ctx)
        assertTrue(VoiceConsent.has(ctx))
        VoiceConsent.clear(ctx)
        assertFalse(VoiceConsent.has(ctx))
    }
}
