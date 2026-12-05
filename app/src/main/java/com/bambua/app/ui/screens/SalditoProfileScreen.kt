// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: el usuario ve el perfil que Saldito usa y puede apagar un rasgo.
package com.bambua.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.SalditoProfilePrefs
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoProfile
import com.bambua.app.domain.SalditoProfileField
import com.bambua.app.domain.SalditoProfileInference
import com.bambua.app.domain.SalditoTone
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.components.rememberLedger
import com.bambua.app.ui.tx.LoadingBox

/**
 * «Tu perfil» (ARQUITECTURA-SALDITO §7.2 reglas 3 y 8): el usuario ve los rasgos que Saldito infiere de su
 * conducta y puede apagar cualquiera con «no soy así». Apagado, el rasgo vuelve a `unknown` y deja de viajar
 * en la propuesta, sin discutir y sin dejar de funcionar.
 *
 * No hay campos declarados: `moneyScript`, `cushionRule` y `riskGap` piden el instrumento TX-1 del Coach
 * (teoría R6 §8), que es una decisión de producto y no se improvisa desde acá.
 */
@Composable
fun SalditoProfileScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val settings = LocalSettings.current
    val l = rememberLedger() ?: return LoadingBox()

    var muted by remember { mutableStateOf(SalditoProfilePrefs.muted(ctx)) }
    val tone = if (settings.colombianTone) SalditoTone.COLOMBIAN else SalditoTone.NEUTRAL
    val perfil = SalditoProfileInference.infer(l.s, l.today, tone, muted)

    Scaffold(
        topBar = { BambuaTopBar(Res.s(R.string.saldito_perfil_titulo), onBack = nav::back) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            Text(Res.s(R.string.saldito_perfil_intro), style = MaterialTheme.typography.bodyMedium)

            Rasgo(
                titulo = R.string.saldito_perfil_time_bias,
                perfil = perfil, campo = SalditoProfileField.TIME_BIAS, muted = muted,
                valor = when (perfil?.timeBias) {
                    "present" -> R.string.saldito_perfil_time_present
                    "future" -> R.string.saldito_perfil_time_future
                    "neutral" -> R.string.saldito_perfil_time_neutral
                    else -> null
                },
                onMute = { SalditoProfilePrefs.mute(ctx, SalditoProfileField.TIME_BIAS); muted = muted + SalditoProfileField.TIME_BIAS },
            )
            Rasgo(
                titulo = R.string.saldito_perfil_deuda,
                perfil = perfil, campo = SalditoProfileField.DEBT_AVOIDANCE, muted = muted,
                valor = when (perfil?.debtAvoidance) {
                    "selective", "chronic" -> R.string.saldito_perfil_deuda_selective
                    else -> null
                },
                onMute = { SalditoProfilePrefs.mute(ctx, SalditoProfileField.DEBT_AVOIDANCE); muted = muted + SalditoProfileField.DEBT_AVOIDANCE },
            )
            Rasgo(
                titulo = R.string.saldito_perfil_abandono,
                perfil = perfil, campo = SalditoProfileField.ABANDONMENT_SIGNAL, muted = muted,
                valor = when (perfil?.abandonmentSignal) {
                    "watch" -> R.string.saldito_perfil_abandono_watch
                    "active" -> R.string.saldito_perfil_abandono_active
                    else -> null
                },
                onMute = { SalditoProfilePrefs.mute(ctx, SalditoProfileField.ABANDONMENT_SIGNAL); muted = muted + SalditoProfileField.ABANDONMENT_SIGNAL },
            )

            if (muted.isNotEmpty()) {
                TextButton(onClick = {
                    SalditoProfilePrefs.clear(ctx)
                    muted = emptySet()
                }) { Text(Res.s(R.string.saldito_perfil_recalcular)) }
            }

            Text(
                Res.s(R.string.saldito_perfil_nota),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun Rasgo(
    titulo: Int,
    perfil: SalditoProfile?,
    campo: SalditoProfileField,
    muted: Set<SalditoProfileField>,
    valor: Int?,
    onMute: () -> Unit,
) {
    val apagado = campo in muted
    BambuaCard(Modifier.padding(top = 14.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(Res.s(titulo), style = MaterialTheme.typography.titleSmall)
            Text(
                text = when {
                    apagado -> Res.s(R.string.saldito_perfil_apagado)
                    valor != null -> Res.s(valor)
                    else -> Res.s(R.string.saldito_perfil_desconocido)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (perfil != null && valor != null && !apagado) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onMute, modifier = Modifier.align(Alignment.CenterVertically)) {
                        Text(Res.s(R.string.saldito_perfil_no_soy_asi))
                    }
                }
            }
        }
    }
}
