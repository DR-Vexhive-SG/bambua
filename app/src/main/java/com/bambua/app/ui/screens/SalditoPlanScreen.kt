// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: paywall de Saldito (Play Billing, 14.900 COP/mes o 149.000 COP/año).
// El teléfono se pone en Pro solo cuando el servidor valida el recibo, y vuelve a FREE cuando vence.
package com.bambua.app.ui.screens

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.PlayBilling
import com.bambua.app.data.SalditoLocal
import com.bambua.app.data.SalditoPlan
import com.bambua.app.data.SalditoPlanSync
import com.bambua.app.data.SalditoSubscription
import com.bambua.app.data.findActivity
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoBilling
import com.bambua.app.domain.SalditoBillingResult
import com.bambua.app.domain.SalditoBillingUnavailable
import com.bambua.app.domain.SalditoGateway
import com.bambua.app.domain.SalditoPaidPlan
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.rememberToday

/**
 * Paywall de Saldito. Gratis: 2 propuestas al día. Pro: 10 al día por 14.900 COP/mes o 149.000 COP/año.
 *
 * La compra pasa por [SalditoBilling] (en la app real es [PlayBilling]; en los tests se inyecta una
 * puerta falsa). El plan **no** cambia porque Play cobre: cambia cuando el servidor valida el recibo
 * (`SalditoPlanSync`). Al entrar, la pantalla relee Play: si la suscripción ya no está activa, el
 * teléfono vuelve al plan gratuito. Los datos financieros y el perfil no se mueven: la cuenta es
 * anónima por dispositivo y el servidor guarda únicamente contadores de uso por 30 días.
 */
@Composable
fun SalditoPlanScreen(billing: SalditoBilling? = null, gateway: SalditoGateway? = null) {
    val ctx = LocalContext.current
    val c = LocalContainer.current
    val nav = LocalNav.current
    val today = rememberToday()

    // Con Activity se usa Play de verdad; sin ella (tests, preview) se informa que no está disponible.
    val puerta: SalditoBilling = billing ?: remember(ctx) {
        val activity = ctx.findActivity()
        if (activity != null) PlayBilling(activity) else SalditoBillingUnavailable
    }
    // Sin servidor guardado no hay quien valide el recibo: el plan no puede ser Pro (ARQUITECTURA §15).
    val gateway: SalditoGateway? = gateway ?: remember(ctx) { SalditoLocal.gateway(ctx) }

    var plan by remember { mutableStateOf(SalditoSubscription.plan(ctx)) }
    var cupos by remember(today, plan) { mutableStateOf(SalditoSubscription.cupos(ctx, today)) }
    var busy by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf(false) }
    var comprobando by remember { mutableStateOf(false) }

    fun reflejar() {
        plan = SalditoSubscription.plan(ctx)
        cupos = SalditoSubscription.cupos(ctx, today)
    }

    fun explicar(outcome: SalditoPlanSync.Outcome, iniciadoPorElUsuario: Boolean) {
        when (outcome) {
            is SalditoPlanSync.Outcome.Activated -> if (iniciadoPorElUsuario) c.message(Res.s(R.string.saldito_plan_gracias))
            SalditoPlanSync.Outcome.StillFree -> if (iniciadoPorElUsuario) c.message(Res.s(R.string.saldito_plan_sin_compra))
            SalditoPlanSync.Outcome.Unavailable -> if (iniciadoPorElUsuario) aviso = true
            SalditoPlanSync.Outcome.Pending -> c.message(Res.s(R.string.saldito_plan_pendiente_servidor))
            // Si el servidor no dijo por qué, se le dice al usuario que no hay compra válida.
            is SalditoPlanSync.Outcome.Rejected -> c.message(
                Res.s(
                    R.string.saldito_plan_rechazada,
                    outcome.message.ifBlank { Res.s(R.string.saldito_plan_sin_compra) },
                ),
            )
        }
    }

    // Al entrar, el teléfono se pone de acuerdo con Play y con el servidor, pero solo si hay algo que
    // poner de acuerdo (ver SalditoPlanSync.needsRefresh). Solo habla si hay algo que decir (compra
    // pendiente de validar o rechazada); si Play no está disponible, no cambia nada.
    LaunchedEffect(puerta, gateway) {
        if (!SalditoPlanSync.needsRefresh(ctx)) return@LaunchedEffect
        comprobando = true
        val outcome = SalditoPlanSync.refresh(ctx, puerta, gateway)
        reflejar()
        comprobando = false
        explicar(outcome, iniciadoPorElUsuario = false)
    }

    fun comprar(opcion: SalditoPaidPlan) {
        busy = true
        c.launch {
            when (puerta.buy(opcion)) {
                SalditoBillingResult.PURCHASED -> {
                    // Play cobró. Ahora el servidor tiene que validar el recibo.
                    val compras = puerta.activePurchases()
                    val outcome = if (compras == null) {
                        // Play cobró pero no entrega el recibo ahora: se vuelve a intentar al entrar.
                        SalditoSubscription.markPurchaseSeen(ctx)
                        SalditoPlanSync.Outcome.Pending
                    } else {
                        SalditoPlanSync.confirm(ctx, gateway, compras)
                    }
                    reflejar()
                    explicar(outcome, iniciadoPorElUsuario = true)
                }
                SalditoBillingResult.PENDING -> c.message(Res.s(R.string.saldito_plan_pendiente))
                SalditoBillingResult.UNAVAILABLE -> aviso = true
                SalditoBillingResult.CANCELLED -> c.message(Res.s(R.string.saldito_plan_cancelada))
                SalditoBillingResult.FAILED -> c.message(Res.s(R.string.saldito_plan_error))
            }
            busy = false
        }
    }

    fun restaurar() {
        busy = true
        c.launch {
            val outcome = SalditoPlanSync.refresh(ctx, puerta, gateway)
            reflejar()
            explicar(outcome, iniciadoPorElUsuario = true)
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
            if (comprobando) {
                Text(
                    Res.s(R.string.saldito_plan_verificando),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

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
                    // Play pide decir junto al precio que la suscripción se renueva y dónde se cancela.
                    Text(
                        Res.s(R.string.saldito_plan_condiciones),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    onClick = { restaurar() },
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

