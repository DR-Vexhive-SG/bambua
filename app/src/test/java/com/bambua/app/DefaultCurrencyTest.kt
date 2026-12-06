// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: la moneda sale del chip, no del locale es-US (medido 2026-12-05).
package com.bambua.app

import com.bambua.app.domain.AppLanguage
import com.bambua.app.domain.defaultCurrencyFor
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El teléfono de pruebas tenía `persist.sys.locale=es-US` y chip colombiano: onboarding proponía USD y
 * el cable mandaba `currency: "USD"`. Con el país del chip, arranca en COP.
 */
class DefaultCurrencyTest {

    @Test
    fun `el chip colombiano gana sobre un locale es-US`() {
        assertEquals("COP", defaultCurrencyFor(Locale.forLanguageTag("es-US"), AppLanguage.ES, "CO"))
    }

    @Test
    fun `sin chip manda el pais del locale`() {
        assertEquals("USD", defaultCurrencyFor(Locale.forLanguageTag("es-US"), AppLanguage.ES, null))
        assertEquals("EUR", defaultCurrencyFor(Locale.forLanguageTag("es-ES"), AppLanguage.ES, null))
        assertEquals("MXN", defaultCurrencyFor(Locale.forLanguageTag("es-MX"), AppLanguage.ES, null))
    }

    @Test
    fun `un chip de un pais sin moneda soportada cae al locale`() {
        assertEquals("EUR", defaultCurrencyFor(Locale.forLanguageTag("es-ES"), AppLanguage.ES, "ZZ"))
    }
}
