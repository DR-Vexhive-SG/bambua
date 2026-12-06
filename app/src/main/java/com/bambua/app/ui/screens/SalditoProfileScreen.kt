// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: el usuario ve el perfil que Saldito usa, distingue lo que declaró
// de lo que la app midió, y puede apagar un rasgo inferido.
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
import com.bambua.app.domain.SalditoProfileField
import com.bambua.app.domain.SalditoProfileInference
import com.bambua.app.domain.SalditoTone
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.Routes
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.components.rememberLedger
import com.bambua.app.ui.tx.LoadingBox

/**
 * «Tu perfil» (ARQUITECTURA-SALDITO §7.2 reglas 3 y 8): el usuario ve todo lo que Saldito usa para hablarle,
 * separado por **origen**:
 *
 * - lo que **dijo** en el test (`declared`): se cambia rehaciendo el test, no se apaga;
 * - lo que la app **observó** (`inferred`): se apaga con «no soy así» y vuelve a `unknown`, sin discutir.
 *
 * La meta escrita en el test se muestra acá y **no** viaja al servidor: el contrato manda códigos.
 */
@Composable
fun SalditoProfileScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val settings = LocalSettings.current
    val l = rememberLedger() ?: return LoadingBox()

    var muted by remember { mutableStateOf(SalditoProfilePrefs.muted(ctx)) }
    val declarado = remember { SalditoProfilePrefs.declared(ctx) }
    val meta = remember { SalditoProfilePrefs.goalsNote(ctx) }
    val hizoTest = SalditoProfilePrefs.hasTest(ctx)
    val tone = if (settings.colombianTone) SalditoTone.COLOMBIAN else SalditoTone.NEUTRAL
    val perfil = SalditoProfileInference.infer(l.s, l.today, tone, muted, declarado)

    Scaffold(
        topBar = { BambuaTopBar(Res.s(R.string.saldito_perfil_titulo), onBack = nav::back) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            Text(Res.s(R.string.saldito_perfil_intro), style = MaterialTheme.typography.bodyMedium)

            // ---- lo que el usuario declaró
            Text(
                Res.s(R.string.saldito_perfil_declarado),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 18.dp),
            )
            if (!hizoTest) {
                Text(
                    Res.s(R.string.saldito_perfil_declarado_vacio),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                Declarado(
                    titulo = R.string.saldito_perfil_guion,
                    valor = when (declarado[SalditoProfileField.MONEY_SCRIPT]) {
                        "worship" -> R.string.saldito_perfil_guion_worship
                        "freedom" -> R.string.saldito_perfil_guion_freedom
                        "vigilance" -> R.string.saldito_perfil_guion_vigilance
                        "status" -> R.string.saldito_perfil_guion_status
                        "avoidance" -> R.string.saldito_perfil_guion_avoidance
                        else -> null
                    },
                )
                Declarado(
                    titulo = R.string.saldito_perfil_colchon,
                    valor = when (declarado[SalditoProfileField.CUSHION_RULE]) {
                        "capture_first" -> R.string.saldito_perfil_colchon_si
                        "none" -> R.string.saldito_perfil_colchon_no
                        else -> null
                    },
                )
                Declarado(
                    titulo = R.string.saldito_perfil_riesgo,
                    valor = when (declarado[SalditoProfileField.RISK_TOLERANCE]) {
                        "risk_taking" -> R.string.saldito_perfil_riesgo_risk_taking
                        "balanced" -> R.string.saldito_perfil_riesgo_balanced
                        "conservative" -> R.string.saldito_perfil_riesgo_conservative
                        else -> null
                    },
                )
            }

            if (meta.isNotBlank()) {
                BambuaCard(Modifier.padding(top = 14.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(Res.s(R.string.saldito_perfil_meta), style = MaterialTheme.typography.titleSmall)
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            TextButton(onClick = { nav.go(Routes.SALDITO_TEST) }, modifier = Modifier.padding(top = 2.dp)) {
                Text(Res.s(if (hizoTest) R.string.saldito_perfil_rehacer_test else R.string.saldito_perfil_hacer_test))
            }

            // ---- lo que la app observó
            Text(
                Res.s(R.string.saldito_perfil_inferido),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 18.dp),
            )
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
                    SalditoProfilePrefs.clearMuted(ctx)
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

/** Un rasgo declarado en el test: se muestra sin botón de apagar (se cambia rehaciendo el test). */
@Composable
private fun Declarado(titulo: Int, valor: Int?) {
    BambuaCard(Modifier.padding(top = 14.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(Res.s(titulo), style = MaterialTheme.typography.titleSmall)
            Text(
                text = if (valor != null) Res.s(valor) else Res.s(R.string.saldito_perfil_desconocido),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun Rasgo(
    titulo: Int,
    perfil: com.bambua.app.domain.SalditoProfile?,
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
