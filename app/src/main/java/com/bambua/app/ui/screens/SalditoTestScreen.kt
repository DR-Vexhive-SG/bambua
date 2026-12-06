// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: test corto de perfil declarado y meta inicial.
package com.bambua.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.SalditoProfilePrefs
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoPersonalTest
import com.bambua.app.domain.SalditoPersonalTest.TestOption
import com.bambua.app.domain.SalditoProfileField
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar

private data class Pregunta(val id: String, val texto: Int, val opciones: List<Int>, val votos: List<TestOption>)

/**
 * Las seis preguntas del instrumento corto. Los textos viven acá (no en `domain/`) porque son recursos de
 * interfaz; `domain/SalditoPersonalTest` solo cuenta los votos.
 *
 * Cuando el Coach entregue el TX-1 (R6 §8) esta lista se cambia por la suya y sube
 * [SalditoPersonalTest.VERSION].
 */
private val preguntas: List<Pregunta> = listOf(
    Pregunta(
        "entrada", R.string.saldito_test_q1,
        listOf(
            R.string.saldito_test_q1_a, R.string.saldito_test_q1_b, R.string.saldito_test_q1_c,
            R.string.saldito_test_q1_d, R.string.saldito_test_q1_e,
        ),
        listOf(
            TestOption(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "freedom"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "status"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "avoidance"),
        ),
    ),
    Pregunta(
        "fin-de-mes", R.string.saldito_test_q2,
        listOf(
            R.string.saldito_test_q2_a, R.string.saldito_test_q2_b, R.string.saldito_test_q2_c,
            R.string.saldito_test_q2_d, R.string.saldito_test_q2_e,
        ),
        listOf(
            TestOption(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "worship"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "status"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "avoidance"),
        ),
    ),
    Pregunta(
        "compra-grande", R.string.saldito_test_q3,
        listOf(
            R.string.saldito_test_q3_a, R.string.saldito_test_q3_b, R.string.saldito_test_q3_c,
            R.string.saldito_test_q3_d, R.string.saldito_test_q3_e,
        ),
        listOf(
            TestOption(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "worship"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "status"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "avoidance"),
        ),
    ),
    Pregunta(
        "hablar-de-plata", R.string.saldito_test_q4,
        listOf(
            R.string.saldito_test_q4_a, R.string.saldito_test_q4_b, R.string.saldito_test_q4_c,
            R.string.saldito_test_q4_d, R.string.saldito_test_q4_e,
        ),
        listOf(
            TestOption(SalditoProfileField.MONEY_SCRIPT, "vigilance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "freedom"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "avoidance"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "status"),
            TestOption(SalditoProfileField.MONEY_SCRIPT, "avoidance"),
        ),
    ),
    Pregunta(
        "apartar", R.string.saldito_test_q5,
        listOf(R.string.saldito_test_q5_a, R.string.saldito_test_q5_b),
        listOf(
            TestOption(SalditoProfileField.CUSHION_RULE, "capture_first"),
            TestOption(SalditoProfileField.CUSHION_RULE, "none"),
        ),
    ),
    Pregunta(
        "mes-ajustado", R.string.saldito_test_q6,
        listOf(R.string.saldito_test_q6_a, R.string.saldito_test_q6_b),
        listOf(
            TestOption(SalditoProfileField.CUSHION_RULE, "capture_first"),
            TestOption(SalditoProfileField.CUSHION_RULE, "none"),
        ),
    ),
)

/**
 * «El test de Saldito»: la puerta del perfilamiento (decisión del operador, 2026-12-05). Seis preguntas
 * cerradas que declaran `moneyScript` y `cushionRule`, más la meta en palabras del usuario (hasta
 * [SalditoPersonalTest.GOALS_MAX] caracteres, que se quedan en el teléfono).
 *
 * El test **no consume cupo**: no llama al motor. Solo cambia lo que viaja en cada consulta (códigos),
 * y cada consulta sigue costando 1 (2 al día gratis, 10 en Pro).
 */
@Composable
fun SalditoTestScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current

    var consentido by remember { mutableStateOf(SalditoProfilePrefs.consentAt(ctx) > 0) }
    var empezado by remember { mutableStateOf(consentido) }
    val respuestas = remember { mutableStateMapOf<String, Int>() }
    var meta by remember { mutableStateOf(SalditoProfilePrefs.goalsNote(ctx)) }
    var guardado by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { BambuaTopBar(Res.s(R.string.saldito_test_titulo), onBack = nav::back) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            Text(Res.s(R.string.saldito_test_intro), style = MaterialTheme.typography.bodyMedium)
            Text(
                Res.s(R.string.saldito_test_privacidad),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )

            if (!empezado) {
                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { consentido = !consentido }.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Checkbox(checked = consentido, onCheckedChange = { consentido = it })
                        Text(
                            Res.s(R.string.saldito_test_consent),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 12.dp, top = 12.dp),
                        )
                    }
                }
            }

            if (!empezado) {
                Button(
                    onClick = {
                        SalditoProfilePrefs.accept(ctx)
                        empezado = true
                    },
                    enabled = consentido,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) { Text(Res.s(R.string.saldito_test_empezar)) }
            } else {
                preguntas.forEach { q ->
                    BambuaCard(Modifier.padding(top = 16.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(Res.s(q.texto), style = MaterialTheme.typography.titleSmall)
                            q.opciones.forEachIndexed { i, texto ->
                                val elegida = respuestas[q.id] == i
                                Row(
                                    Modifier.fillMaxWidth()
                                        .selectable(selected = elegida, role = Role.RadioButton) { respuestas[q.id] = i }
                                        .padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = elegida, onClick = null)
                                    Text(
                                        Res.s(texto),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(Res.s(R.string.saldito_test_meta_pregunta), style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = meta,
                            onValueChange = { if (it.length <= SalditoPersonalTest.GOALS_MAX) meta = it },
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            minLines = 3,
                            maxLines = 6,
                            supportingText = {
                                Text(
                                    Res.s(
                                        R.string.saldito_test_meta_contador,
                                        meta.length, SalditoPersonalTest.GOALS_MAX,
                                    ),
                                )
                            },
                        )
                    }
                }

                // Si no contestó nada, vino solo a cambiar su meta: se respetan los rasgos que ya
                // tenía. Con respuestas, se cuenta lo contestado (aunque falte alguna): guardar en
                // silencio un perfil vacío es peor que declarar con las respuestas que hay.
                if (guardado) {
                    Text(
                        Res.s(R.string.saldito_test_guardado),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 18.dp),
                    )
                } else {
                    Button(
                        onClick = {
                            val votos = respuestas.mapNotNull { (id, i) ->
                                preguntas.firstOrNull { it.id == id }?.votos?.getOrNull(i)
                            }
                            val valores = if (respuestas.isEmpty()) {
                                SalditoProfilePrefs.declared(ctx)
                            } else {
                                SalditoPersonalTest.tally(votos)
                            }
                            SalditoProfilePrefs.saveTest(ctx, valores, meta.trim())
                            guardado = true
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    ) { Text(Res.s(R.string.saldito_test_guardar)) }
                }
            }

            TextButton(onClick = { nav.back() }, modifier = Modifier.padding(top = 4.dp)) {
                Text(Res.s(R.string.saldito_test_ahora_no))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
