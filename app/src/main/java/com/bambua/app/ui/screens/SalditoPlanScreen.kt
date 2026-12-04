// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: paywall de Saldito (Play Billing, 14.900 COP/mes o 149.000 COP/año).
package com.bambua.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.PlayBilling
import com.bambua.app.data.SalditoPlan
import com.bambua.app.data.SalditoSubscription
import com.bambua.app.data.findActivity
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoBilling
import com.bambua.app.domain.SalditoBillingResult
import com.bambua.app.domain.SalditoBillingUnavailable
import com.bambua.app.domain.SalditoPaidPlan
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.rememberToday

/**
 * Paywall de Saldito. Gratis: 2 propuestas al día. Pro: 10 al día por 14.900 COP/mes o
 * 149.000 COP/año.
 *
 * La compra pasa por [SalditoBilling]. En la app real es [PlayBilling] (Google Play Billing); en los
 * tests se inyecta una puerta falsa. El plan solo cambia cuando Play confirma el pago. Los datos
 * financieros y el perfil **no** se mueven: la cuenta es anónima por dispositivo y el servidor guarda
 * únicamente contadores de uso por 30 días, para evitar abuso.
 */
@Composable
fun SalditoPlanScreen(billing: SalditoBilling? = null) {
    val ctx = LocalContext.current
    val c = LocalContainer.current
    val nav = LocalNav.current
    val today = rememberToday()

    // Con Activity se usa Play de verdad; sin ella (tests, preview) se informa que no está disponible.
    val puerta: SalditoBilling = billing ?: remember(ctx) {
        val activity: Activity? = ctx.findActivity()
        if (activity != null) PlayBilling(activity) else SalditoBillingUnavailable
    }

    var plan by remember { mutableStateOf(SalditoSubscription.plan(ctx)) }
    var cupos by remember(today, plan) { mutableStateOf(SalditoSubscription.cupos(ctx, today)) }
    var busy by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf(false) }

    fun aplicar(resultado: SalditoBillingResult) {
        when (resultado) {
            SalditoBillingResult.PURCHASED -> {
                SalditoSubscription.setPlan(ctx, SalditoPlan.PAID)
                plan = SalditoPlan.PAID
                cupos = SalditoSubscription.cupos(ctx, today)
                c.message(Res.s(R.string.saldito_plan_gracias))
            }
            SalditoBillingResult.CANCELLED -> c.message(Res.s(R.string.saldito_plan_cancelada))
            SalditoBillingResult.PENDING -> c.message(Res.s(R.string.saldito_plan_pendiente))
            SalditoBillingResult.UNAVAILABLE -> aviso = true
            SalditoBillingResult.FAILED -> c.message(Res.s(R.string.saldito_plan_error))
        }
    }

    fun comprar(opcion: SalditoPaidPlan) {
        busy = true
        c.launch {
            val r = puerta.buy(opcion)
            aplicar(r)
            busy = false
        }
    }

    Scaffold(
        topBar = { BambuaTopBar(Res.s(R.string.saldito_plan_titulo), onBack = nav::back) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            Text(
                Res.s(
                    if (plan == SalditoPlan.PAID) R.string.saldito_plan_actual_pago else R.string.saldito_plan_actual_gratis,
                    if (plan == SalditoPlan.PAID) SalditoSubscription.PAID_PER_DAY else SalditoSubscription.FREE_PER_DAY,
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                Res.s(R.string.saldito_cupos_hoy, cupos.left, cupos.limit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(16.dp))
            BambuaCard {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        Res.s(R.string.saldito_plan_precio, SalditoSubscription.priceLabel()),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        Res.s(R.string.saldito_plan_precio_anual, SalditoSubscription.annualPriceLabel()),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        Res.s(R.string.saldito_plan_beneficio_cupos),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        Res.s(R.string.saldito_plan_beneficio_datos),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        Res.s(R.string.saldito_plan_beneficio_retencion),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            if (aviso) {
                Text(
                    Res.s(R.string.saldito_plan_no_disponible),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            if (plan == SalditoPlan.FREE) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { comprar(SalditoPaidPlan.MONTHLY) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(Res.s(R.string.saldito_plan_comprar)) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { comprar(SalditoPaidPlan.YEARLY) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(Res.s(R.string.saldito_plan_comprar_anual)) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        busy = true
                        c.launch { aplicar(puerta.restore()); busy = false }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(Res.s(R.string.saldito_plan_restaurar)) }
            } else {
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Text(
                        Res.s(R.string.saldito_plan_gracias),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
