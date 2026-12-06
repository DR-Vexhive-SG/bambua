// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
package com.bambua.app.data

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.text.format.DateFormat
import com.bambua.app.domain.AppLanguage
import com.bambua.app.domain.AppLocale
import com.bambua.app.domain.Res
import com.bambua.app.domain.SupportedCurrencies
import com.bambua.app.domain.defaultCurrencyFor
import java.util.Locale

/**
 * Língua e moeda do app (PRD: RF-LNG-02, RF-MOE-02).
 *
 * Ficam num arquivo próprio, lido na hora de abrir o app (antes de qualquer tela), e fora do backup e da transferência para
 * outro celular: no celular novo, o padrão vem do país dele. Vazio = seguir o celular.
 */
object LocaleSettings {
    private const val FILE = "bambua_locale"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_CURRENCY = "currency"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Língua escolhida em Ajustes, ou null = a do celular. */
    fun chosenLanguage(ctx: Context): AppLanguage? = AppLanguage.forTag(prefs(ctx).getString(KEY_LANGUAGE, null))

    fun setLanguage(ctx: Context, language: AppLanguage?) {
        prefs(ctx).edit().putString(KEY_LANGUAGE, language?.tag.orEmpty()).commit()
    }

    /** Moeda escolhida em Ajustes, ou null = a do país do celular. */
    fun chosenCurrency(ctx: Context): String? = prefs(ctx).getString(KEY_CURRENCY, null)?.takeIf { it in SupportedCurrencies }

    fun setCurrency(ctx: Context, code: String?) {
        prefs(ctx).edit().putString(KEY_CURRENCY, code.orEmpty()).commit()
    }

    /** O que vale agora: a língua do app, o locale para valores e datas, a moeda e o locale das traduções. */
    data class Effective(val language: AppLanguage, val locale: Locale, val currency: String, val resources: Locale)

    /**
     * [system]: o locale do celular (ou o idioma do app escolhido no Android 13+, que o sistema já aplica no contexto).
     * Valores e datas usam o país do celular quando a língua é a mesma (inglês dos EUA ou do Reino Unido, espanhol do México
     * ou da Espanha); as traduções usam a pasta da língua (`values-zh-rCN` para o chinês, `values/` para o português).
     */
    fun effective(ctx: Context, system: Locale): Effective {
        val language = chosenLanguage(ctx) ?: AppLanguage.forLocale(system)
        val sameLanguage = system.language == language.code
        val chip = simCountry(ctx)
        val chosen = chosenCurrency(ctx)
        val currency = chosen ?: defaultCurrencyFor(system, language, chip)
        // Medido 2026-12-05: es-US + chip colombiano mostraba «$800,000» (formato de EE. UU.) para COP.
        // Si la moneda sale del país del chip, los números también: un importe en COP se lee «$800.000».
        val region = if (chosen == null && !chip.isNullOrBlank() && chip != system.country) chip else system.country
        val locale = if (sameLanguage) {
            if (region.isNotBlank()) Locale(system.language, region) else system
        } else {
            language.locale
        }
        val resources = when (language) {
            AppLanguage.PT_BR -> if (sameLanguage) system else language.locale
            AppLanguage.ZH -> language.locale
            else -> locale
        }
        return Effective(language, locale, currency, resources)
    }

    /**
     * País do chip (o de la red si no hay SIM). Es la región que el usuario siente como “su” país:
     * un teléfono en es-US con chip colombiano arranca en COP y no en USD (medido 2026-12-05).
     * `simCountryIso` no pide permiso; si el servicio no existe o falla, se usa el locale.
     */
    private fun simCountry(ctx: Context): String? {
        // En un contexto de configuración (createConfigurationContext) Samsung lanza NPE al construir
        // TelephonyManager; el contexto de la aplicación sí sirve.
        val app = runCatching { ctx.applicationContext ?: ctx }.getOrNull() ?: return null
        val tm = runCatching {
            app.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
        }.getOrNull() ?: return null
        // Cada consulta por su lado: si el chip falla (permiso u OEM), la red todavía puede decir el país.
        val sim = runCatching { tm.simCountryIso }.getOrNull()
        val net = runCatching { tm.networkCountryIso }.getOrNull()
        return (sim?.takeIf { it.isNotBlank() } ?: net?.takeIf { it.isNotBlank() })?.uppercase()
    }

    /** O locale do celular, como o Android entrega neste contexto (antes de o Bambua trocar a língua). */
    fun systemLocale(base: Context): Locale = base.resources.configuration.locales[0] ?: Locale.getDefault()

    /** Um contexto com a língua do app: usado pela Application e pela Activity ao serem criadas. */
    fun wrap(base: Context): Context {
        val e = effective(base, systemLocale(base))
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(e.resources))
        return base.createConfigurationContext(config)
    }

    /**
     * Aplica a língua e a moeda às regras sem Android (valores, datas e textos por [Res]) e devolve um contexto com a língua do
     * app. Ao abrir o app e quando a pessoa troca nos Ajustes.
     */
    fun install(base: Context): Context {
        val e = effective(base, systemLocale(base))
        AppLocale.set(e.language, e.locale, e.currency)
        val ctx = wrap(base)
        Res.text = { id, args -> if (args.isEmpty()) ctx.getString(id) else ctx.getString(id, *args) }
        Res.plural = { id, n, args -> if (args.isEmpty()) ctx.resources.getQuantityString(id, n) else ctx.resources.getQuantityString(id, n, *args) }
        AppLocale.datePattern = { skeleton, locale -> DateFormat.getBestDateTimePattern(locale, skeleton) }
        return ctx
    }
}
