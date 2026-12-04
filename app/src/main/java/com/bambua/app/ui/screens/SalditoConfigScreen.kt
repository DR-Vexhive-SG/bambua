// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: conectar el asistente con el servidor (D10). El teléfono solo
// conoce la dirección del servidor; la clave del proveedor del modelo nunca está en el teléfono.
package com.bambua.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.SalditoLocal
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoProbe
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar
import com.bambua.app.ui.components.FieldLabel
import com.bambua.app.ui.components.LocalContainer

/**
 * La puerta que ve cualquier usuario en Ajustes (no hace falta el modo desarrollador): escribe la
 * **dirección del servidor** del asistente y comprueba que responde.
 *
 * El teléfono abre una sesión anónima en el servidor y este habla con el proveedor; la clave del
 * modelo nunca está en el teléfono. Todo escribe en el `SalditoConfig` que lee `SalditoLocal.gateway`.
 */
@Composable
fun SalditoConfigScreen(
    onSaved: (() -> Unit)? = null,
    probe: (suspend () -> SalditoProbe)? = null,
    deleteAccount: (suspend () -> Boolean)? = null,
) {
    val ctx = LocalContext.current
    val c = LocalContainer.current
    val nav = LocalNav.current

    var url by rememberSaveable { mutableStateOf(SalditoConfig.serverUrl(ctx)) }
    var configurado by remember { mutableStateOf(SalditoConfig.isConfigured(ctx)) }
    var revisando by remember { mutableStateOf(false) }
    var verificacion by remember { mutableStateOf<SalditoProbe?>(null) }
    var borrando by remember { mutableStateOf(false) }

    fun guardar() {
        SalditoConfig.setServerUrl(ctx, url)
        configurado = SalditoConfig.isConfigured(ctx)
        c.message(Res.s(R.string.saldito_config_guardada))
        // Comprobación real del servidor (GET /health): no bloquea guardar, solo informa.
        revisando = true
        c.launch {
            verificacion = probe?.invoke() ?: SalditoLocal.gateway(ctx)?.probe() ?: SalditoProbe.UNCHECKED
            revisando = false
            if (verificacion == SalditoProbe.OK) onSaved?.invoke()
        }
    }

    fun borrar() {
        // Derecho de supresión: antes de olvidar la dirección se le pide al servidor que borre la cuenta
        // anónima de este teléfono. Si no contesta se desconecta igual, y esa cuenta se purga sola a los
        // 30 días sin uso. Solo se dice "borrada" si el servidor lo confirmó.
        val gateway = SalditoLocal.gateway(ctx)
        borrando = true
        c.launch {
            val enElServidor = gateway?.let { gw -> runCatching { deleteAccount?.invoke() ?: gw.deleteAccount() }.getOrDefault(false) } ?: false
            SalditoConfig.clear(ctx)
            url = SalditoConfig.serverUrl(ctx)
            configurado = SalditoConfig.isConfigured(ctx)
            borrando = false
            c.message(
                Res.s(
                    if (enElServidor) {
                        R.string.saldito_config_borrada_servidor
                    } else {
                        R.string.saldito_config_borrada_sin_servidor
                    },
                ),
            )
        }
    }

    Scaffold(
        topBar = { BambuaTopBar(Res.s(R.string.saldito_config_titulo), onBack = nav::back) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Text(
                Res.s(R.string.saldito_config_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (configurado) Res.s(R.string.saldito_config_estado_si) else Res.s(R.string.saldito_config_estado_no),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            when {
                revisando -> Text(
                    Res.s(R.string.saldito_config_revisando),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                verificacion == SalditoProbe.OK -> Text(
                    Res.s(R.string.saldito_config_probe_ok),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                verificacion == SalditoProbe.REJECTED -> Text(
                    Res.s(R.string.saldito_config_probe_bad),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp),
                )
                verificacion == SalditoProbe.UNREACHABLE -> Text(
                    Res.s(R.string.saldito_config_probe_unknown),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Spacer(Modifier.height(16.dp))
            FieldLabel(Res.s(R.string.saldito_config_url))
            OutlinedTextField(
                url, { url = it },
                singleLine = true,
                placeholder = { Text(Res.s(R.string.saldito_config_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                Res.s(R.string.saldito_config_privacidad),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { guardar() },
                enabled = url.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(Res.s(R.string.saldito_config_guardar)) }

            if (configurado) {
                TextButton(onClick = { borrar() }, enabled = !borrando, modifier = Modifier.fillMaxWidth()) {
                    Text(Res.s(R.string.saldito_config_borrar), color = MaterialTheme.colorScheme.error)
                }
                Text(
                    Res.s(R.string.saldito_config_borrar_aviso),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
            BambuaCard {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        Res.s(R.string.saldito_config_opcional),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
