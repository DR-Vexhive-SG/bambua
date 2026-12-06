// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: instrumento TX-1 (43 ítems) y meta inicial.
package com.bambua.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bambua.app.R
import com.bambua.app.data.SalditoProfilePrefs
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoPersonalTest
import com.bambua.app.domain.SalditoPersonalTest.Item
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar

/**
 * Texto de cada ítem, en el orden del anexo (id 1 → índice 0). Los textos viven acá y no en `domain/`
 * porque son recursos de interfaz; el dominio solo conoce ids, escalas e inversiones.
 */
private val textos: List<Int> = listOf(
    R.string.saldito_tx1_i1, R.string.saldito_tx1_i2, R.string.saldito_tx1_i3, R.string.saldito_tx1_i4,
    R.string.saldito_tx1_i5, R.string.saldito_tx1_i6, R.string.saldito_tx1_i7, R.string.saldito_tx1_i8,
    R.string.saldito_tx1_i9, R.string.saldito_tx1_i10, R.string.saldito_tx1_i11, R.string.saldito_tx1_i12,
    R.string.saldito_tx1_i13, R.string.saldito_tx1_i14, R.string.saldito_tx1_i15, R.string.saldito_tx1_i16,
    R.string.saldito_tx1_i17, R.string.saldito_tx1_i18, R.string.saldito_tx1_i19, R.string.saldito_tx1_i20,
    R.string.saldito_tx1_i21, R.string.saldito_tx1_i22, R.string.saldito_tx1_i23, R.string.saldito_tx1_i24,
    R.string.saldito_tx1_i25, R.string.saldito_tx1_i26, R.string.saldito_tx1_i27, R.string.saldito_tx1_i28,
    R.string.saldito_tx1_i29, R.string.saldito_tx1_i30, R.string.saldito_tx1_i31, R.string.saldito_tx1_i32,
    R.string.saldito_tx1_i33, R.string.saldito_tx1_i34, R.string.saldito_tx1_i35, R.string.saldito_tx1_i36,
    R.string.saldito_tx1_i37, R.string.saldito_tx1_i38, R.string.saldito_tx1_i39, R.string.saldito_tx1_i40,
    R.string.saldito_tx1_i41, R.string.saldito_tx1_i42, R.string.saldito_tx1_i43,
)

/** Título de cada bloque del instrumento (A…I). */
private val bloques: Map<Char, Int> = mapOf(
    'A' to R.string.saldito_tx1_bloque_a,
    'B' to R.string.saldito_tx1_bloque_b,
    'C' to R.string.saldito_tx1_bloque_c,
    'D' to R.string.saldito_tx1_bloque_d,
    'E' to R.string.saldito_tx1_bloque_e,
    'F' to R.string.saldito_tx1_bloque_f,
    'G' to R.string.saldito_tx1_bloque_g,
    'H' to R.string.saldito_tx1_bloque_h,
    'I' to R.string.saldito_tx1_bloque_i,
)

/**
 * «El test de Saldito»: la calibración opcional del perfil declarado (TX-1). 43 ítems Likert 1–5
 * agrupados en nueve bloques, más la meta en palabras del usuario (hasta
 * [SalditoPersonalTest.GOALS_MAX] caracteres, que se quedan en el teléfono).
 *
 * El test **no consume consulta**: no llama al motor. Solo cambia los códigos que viajan en cada
 * consulta (y cada consulta sigue costando 1: 2 al día gratis, 10 en Pro). Ningún puntaje se le
 * muestra al usuario: las respuestas se convierten en frases de conducta en «Tu perfil».
 */
@Composable
fun SalditoTestScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current

    var consentido by remember { mutableStateOf(SalditoProfilePrefs.consentAt(ctx) > 0) }
    var empezado by remember { mutableStateOf(consentido) }
    val respuestas = remember { mutableStateMapOf<Int, Int>() }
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
                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            Res.s(R.string.saldito_tx1_escala),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            Res.s(
                                R.string.saldito_test_progreso,
                                respuestas.size, SalditoPersonalTest.ITEMS,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }

                SalditoPersonalTest.items.groupBy { it.block }.forEach { (bloque, items) ->
                    Text(
                        Res.s(bloques.getValue(bloque)),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 22.dp),
                    )
                    items.forEach { item ->
                        ItemRow(item = item, elegida = respuestas[item.id]) { n -> respuestas[item.id] = n }
                    }
                }

                BambuaCard(Modifier.padding(top = 20.dp)) {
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
                // tenía. Con respuestas, se cuenta lo contestado (aunque falte algún ítem): guardar en
                // silencio un perfil vacío es peor que declarar con lo que hay.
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
                            val valores = if (respuestas.isEmpty()) {
                                SalditoProfilePrefs.declared(ctx)
                            } else {
                                SalditoPersonalTest.declared(respuestas)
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

/** Un ítem con su escala 1–5. Sin texto hardcodeado: el número no es una palabra. */
@Composable
private fun ItemRow(item: Item, elegida: Int?, onPick: (Int) -> Unit) {
    Column(Modifier.padding(top = 16.dp)) {
        Text(Res.s(textos[item.id - 1]), style = MaterialTheme.typography.bodyMedium)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (n in SalditoPersonalTest.MIN_ANSWER..SalditoPersonalTest.MAX_ANSWER) {
                val sel = elegida == n
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (sel) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .selectable(selected = sel, role = Role.RadioButton) { onPick(n) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$n",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
