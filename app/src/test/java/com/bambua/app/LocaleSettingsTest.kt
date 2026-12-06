// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: moneda y formato salen del país del chip (medido 2026-12-05).
package com.bambua.app

import android.content.Context
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.bambua.app.data.LocaleSettings
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class LocaleSettingsTest {

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun withSim(country: String) {
        val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        Shadows.shadowOf(tm).setSimCountryIso(country)
    }

    @Test
    fun `es-US con chip CO usa COP y separador de miles colombiano`() {
        LocaleSettings.setCurrency(ctx, null)
        withSim("co")
        val e = LocaleSettings.effective(ctx, Locale.forLanguageTag("es-US"))
        assertEquals("COP", e.currency)
        assertEquals("CO", e.locale.country)
        val fmt = NumberFormat.getCurrencyInstance(e.locale)
        fmt.currency = Currency.getInstance("COP")
        val texto = fmt.format(800_000).replace('\u00A0', ' ')
        assertTrue("se lee como en Colombia: $texto", texto.contains("800.000"))
        assertFalse("no se lee como en EE. UU.: $texto", texto.contains("800,000"))
    }

    @Test
    fun `una moneda elegida a mano manda sobre el chip`() {
        LocaleSettings.setCurrency(ctx, "USD")
        withSim("co")
        val e = LocaleSettings.effective(ctx, Locale.forLanguageTag("es-US"))
        assertEquals("USD", e.currency)
        assertEquals("el formato sigue al país del teléfono cuando la moneda fue elegida", "US", e.locale.country)
        LocaleSettings.setCurrency(ctx, null)
    }
}
