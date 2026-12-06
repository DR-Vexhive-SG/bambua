// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: asistente Saldito real (D1). Intención → motor → validador →
// hoja de confirmación → Room. Sin clave, sin red o con 402 se degrada y el resto sigue funcionando.
package com.bambua.app.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bambua.app.R
import com.bambua.app.data.SalditoConfig
import com.bambua.app.data.SalditoException
import com.bambua.app.data.PlayBilling
import com.bambua.app.data.ProposalApplier
import com.bambua.app.data.SalditoApplyLog
import com.bambua.app.data.SalditoUndo
import com.bambua.app.data.SalditoLocal
import com.bambua.app.data.SalditoPlanSync
import com.bambua.app.data.SalditoProfilePrefs
import com.bambua.app.data.SalditoSessionStore
import com.bambua.app.data.findActivity
import com.bambua.app.data.SalditoSubscription
import com.bambua.app.data.SalditoTimeoutException
import com.bambua.app.domain.HabitStreak
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.LocalAsk
import com.bambua.app.domain.Money
import com.bambua.app.domain.Proposal
import com.bambua.app.domain.ProposalValidator
import com.bambua.app.domain.RejectReason
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoBilling
import com.bambua.app.domain.SalditoGateway
import com.bambua.app.domain.SalditoLocalAnswer
import com.bambua.app.domain.SalditoMetricsCalculator
import com.bambua.app.domain.SalditoProfileInference
import com.bambua.app.domain.SalditoState
import com.bambua.app.domain.SalditoStateEvaluator
import com.bambua.app.domain.SalditoTone
import com.bambua.app.domain.ValidationResult
import com.bambua.app.domain.conCuentaPorDefecto
import com.bambua.app.domain.forecast
import com.bambua.app.domain.weekOf
import com.bambua.app.notify.Reminders
import com.bambua.app.notify.WeeklyCloseWork
import com.bambua.app.ui.LocalNav
import com.bambua.app.ui.Routes
import com.bambua.app.ui.components.BambuaCard
import com.bambua.app.ui.components.BambuaTopBar
import com.bambua.app.ui.components.LocalContainer
import com.bambua.app.ui.components.LocalSettings
import com.bambua.app.ui.components.QuickConfirmSheet
import com.bambua.app.ui.components.motivoDeRechazo
import com.bambua.app.ui.components.filaDeRechazo
import com.bambua.app.ui.components.motivoLegible
import com.bambua.app.ui.components.rememberLedger
import com.bambua.app.ui.tx.LoadingBox
import java.io.IOException

/**
 * Saldito para el usuario normal. No es un chat libre: es el ciclo del protocolo —
 * intención escrita → motor → `Proposal` → validador en el teléfono → hoja → Room.
 *
 * Degradación explícita y sin crash: sin clave, sin red o con 402 la pantalla lo dice y el registro
 * manual sigue intacto (Saldito nunca es requisito para anotar un gasto).
 */
@Composable
fun SalditoScreen(gateway: SalditoGateway? = null, billing: SalditoBilling? = null) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val c = LocalContainer.current
    val settings = LocalSettings.current
    val l = rememberLedger() ?: return LoadingBox()

    var intent by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<SalditoProblem?>(null) }
    var proposal by remember { mutableStateOf<Proposal?>(null) }
    var result by remember { mutableStateOf<ValidationResult?>(null) }
    // Respuesta del motor cuando no propone cambios: preguntas («¿me alcanza para…?») se contestan con
    // el resumen y los datos del teléfono. Antes ese texto se tiraba y solo salía «nada que aplicar».
    var answer by remember { mutableStateOf<String?>(null) }
    var cupos by remember { mutableStateOf(SalditoSubscription.cupos(ctx)) }
    // El test de Saldito es la puerta del perfilamiento (2026-12-05): sin consentimiento, la pantalla
    // lo ofrece; el test es local y no gasta cupo.
    var consentido by remember { mutableStateOf(SalditoProfilePrefs.consentAt(ctx) > 0) }
    // Cierre de semana local, activación en frío, trazabilidad y «deshacer» de la última tanda.
    val week = remember(l.s, l.today) { weekOf(l.s, l.today) }
    val weekKey = remember(l.today) {
        val year = l.today.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR)
        val n = l.today.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        "$year-W$n"
    }
    var weekClosed by remember { mutableStateOf(SalditoProfilePrefs.weekDismissed(ctx) == weekKey) }
    var weekNotice by remember { mutableStateOf(SalditoProfilePrefs.weeklyNotice(ctx)) }
    var activation by remember { mutableStateOf(SalditoProfilePrefs.activation(ctx)) }
    var actIncome by remember { mutableStateOf("") }
    var actExpense by remember { mutableStateOf("") }
    var actProblem by remember { mutableStateOf(false) }
    var lastApplied by remember { mutableStateOf<ProposalApplier.Outcome?>(null) }
    var canUndo by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf(false) }
    val metrics = remember(l.s, l.today) { SalditoMetricsCalculator.of(l.s, l.today) }

    // Dictado del sistema: el texto se llena en la intención; Bambua no guarda ni manda el audio.
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val said = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!said.isNullOrBlank()) intent = said
    }
    fun dictar() {
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, Res.s(R.string.saldito_voz))
        try {
            voice.launch(ask)
        } catch (_: ActivityNotFoundException) {
            c.message(Res.s(R.string.saldito_voz_no))
        }
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) dictar() else c.message(Res.s(R.string.saldito_voz_permiso))
    }
    val askWeekNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            SalditoProfilePrefs.setWeeklyNotice(ctx, true)
            weekNotice = true
            WeeklyCloseWork.sync(ctx, true)
        } else {
            c.message(Res.s(R.string.saldito_semana_sin_permiso))
        }
    }

    // Al entrar, el teléfono se pone de acuerdo con Play: si la suscripción ya venció, el plan (y sus
    // cupos) vuelven al gratuito. Solo se consulta a Play cuando hay algo que consultar (este teléfono
    // ya vio una compra, o el Pro vence pronto): quien nunca compró no abre conexión con Google Play.
    // Sin Activity delante no hay Play que consultar y no se cambia nada.
    LaunchedEffect(billing, gateway) {
        if (!SalditoPlanSync.needsRefresh(ctx)) return@LaunchedEffect
        val puerta: SalditoBilling = billing ?: ctx.findActivity()?.let { PlayBilling(it) } ?: return@LaunchedEffect
        SalditoPlanSync.refresh(ctx, puerta, gateway ?: SalditoLocal.gateway(ctx))
        cupos = SalditoSubscription.cupos(ctx)
    }

    val state = remember(l, settings.celebrateUntil) {
        when {
            settings.celebrateUntil > System.currentTimeMillis() -> SalditoState.CELEBRA
            else -> SalditoStateEvaluator.evaluate(
                SalditoMetricsCalculator.of(l.s, l.today), settings.salditoThresholds,
            )
        }
    }

    fun enviar() {
        val texto = intent.trim()
        if (texto.isEmpty() || busy) return
        // Preguntas triviales (saldo, racha, fin de mes): las contesta el teléfono, sin red y sin
        // gastar una de las dos consultas del día. Medido 2026-12-05: «¿cuánto tengo?» gastaba cupo.
        SalditoLocalAnswer.of(texto)?.let { local ->
            answer = when (local) {
                LocalAsk.BALANCE -> Res.s(R.string.saldito_local_saldo, Money.format(l.totalBalance))
                LocalAsk.STREAK -> Res.s(
                    R.string.saldito_local_racha,
                    HabitStreak.streakOf(l.s.txs, l.today),
                )
                LocalAsk.END_OF_MONTH -> Res.s(R.string.saldito_local_fin_mes, Money.format(l.forecast().projectedResult))
            }
            problem = null
            proposal = null
            result = null
            intent = ""
            return
        }
        // Compuerta explícita: sin clave guardada en este teléfono no se llama al motor.
        if (!SalditoConfig.isConfigured(ctx)) {
            problem = SalditoProblem.NO_KEY
            return
        }
        val gw = gateway ?: SalditoLocal.gateway(ctx)
        if (gw == null) {
            problem = SalditoProblem.NO_KEY
            return
        }
        // El cupo lo decide el servidor: no se bloquea con el contador local (que puede estar en otro
        // día). Si no queda, el servidor responde 429 y la pantalla lo explica.
        busy = true
        problem = null
        proposal = null
        result = null
        answer = null
        c.launch {
            try {
                val snap = c.repo.loadOnce()
                val ledger = Ledger(snap, l.today)
                val facts = SalditoLocal.facts(snap, ledger, settings.salditoThresholds)
                val tone = if (settings.colombianTone) SalditoTone.COLOMBIAN else SalditoTone.NEUTRAL
                // Perfil inferido de la conducta local (R6, D5 b): viaja efímero y es `null` mientras
                // no haya datos suficientes. Nunca se inventa un rasgo para tener algo que mandar.
                val perfil = SalditoProfileInference.infer(
                    snap, l.today, tone,
                    muted = SalditoProfilePrefs.muted(ctx),
                    declared = SalditoProfilePrefs.declared(ctx),
                )
                val p = gw.propose(
                    SalditoLocal.request(
                        intent = texto,
                        facts = facts,
                        catalog = SalditoLocal.catalog(snap, settings.defaultAccountId),
                        tone = tone,
                        profile = perfil,
                    ),
                ).conCuentaPorDefecto(SalditoLocal.defaultAccountId(snap, settings.defaultAccountId))
                // La propuesta queda atada a la sesión que la emitió. Si el nonce falta, venció o es
                // de otra sesión, el aplicador la rechaza antes de escribir.
                SalditoSessionStore.remember(ctx, p.sessionId, p.nonce, p.nonceExpiresAt)
                val quota = p.serverQuota
                if (quota != null) {
                    SalditoSubscription.adoptServer(ctx, quota.day, quota.used)
                    cupos = SalditoSubscription.cupos(ctx)
                } else {
                    // Servidor viejo sin `cupos` en la respuesta: se cuenta local, pero no se bloquea.
                    SalditoSubscription.consumir(ctx)?.let { cupos = it }
                }
                val validado = ProposalValidator(ledger).validate(p)
                // Una pregunta no trae ops: el motor la contesta en `summary` con los datos del
                // teléfono. Eso no es una propuesta descartada y no se muestra como error.
                val dicho = p.summary?.trim().orEmpty()
                if (p.ops.isEmpty() && dicho.isNotEmpty()) {
                    answer = dicho
                } else {
                    result = validado
                    // El validador puede descartar la propuesta entera (p. ej. sin confirmación
                    // humana): la hoja no se abre vacía, se dice el motivo.
                    val rechazo = validado.proposalRejected
                    when {
                        rechazo != null -> problem = SalditoProblem.REJECTED(rechazo)
                        p.ops.isEmpty() -> problem = SalditoProblem.NOTHING_TO_DO
                        else -> proposal = p
                    }
                }
            } catch (e: SalditoException) {
                problem = when (e.status) {
                    402 -> SalditoProblem.SUBSCRIPTION
                    429 -> SalditoProblem.SERVER_QUOTA
                    else -> SalditoProblem.FAILED(e.message.orEmpty())
                }
            } catch (e: SalditoTimeoutException) {
                // Había conexión, pero no llegó la respuesta a tiempo: no es lo mismo que estar sin red.
                problem = SalditoProblem.TIMEOUT
            } catch (e: IOException) {
                problem = SalditoProblem.OFFLINE
            } catch (e: Exception) {
                problem = SalditoProblem.FAILED(e.message ?: e::class.java.simpleName)
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        topBar = { BambuaTopBar(Res.s(R.string.saldito_titulo), onBack = nav::back) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(R.drawable.saldito_furry_neutral), null, Modifier.size(120.dp))
            Text(
                Res.s(R.string.saldito_estado, Res.s(estadoName(state))),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (state == SalditoState.CRISIS) {
                Text(
                    Res.s(R.string.saldito_dignidad),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            // Cierre de semana: la cuenta se hace acá, sin red y sin gastar consulta.
            if (!weekClosed && (week.incomeCents > 0 || week.expenseCents > 0)) {
                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(Res.s(R.string.saldito_semana_titulo), style = MaterialTheme.typography.titleSmall)
                        Text(
                            Res.s(R.string.saldito_semana_rango, week.from.toString(), week.to.toString()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            Res.s(R.string.saldito_semana_entradas, Money.format(week.incomeCents)),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        Text(
                            Res.s(R.string.saldito_semana_salidas, Money.format(week.expenseCents)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            Res.s(R.string.saldito_semana_balance, Money.format(week.balanceCents)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            Res.s(
                                when (week.trend) {
                                    -1 -> R.string.saldito_semana_menos
                                    1 -> R.string.saldito_semana_mas
                                    else -> R.string.saldito_semana_parecido
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                SalditoProfilePrefs.dismissWeek(ctx, weekKey)
                                weekClosed = true
                            }) { Text(Res.s(R.string.saldito_semana_cerrar)) }
                            TextButton(onClick = {
                                if (weekNotice) {
                                    SalditoProfilePrefs.setWeeklyNotice(ctx, false)
                                    weekNotice = false
                                    WeeklyCloseWork.sync(ctx, false)
                                } else {
                                    val permiso = Manifest.permission.POST_NOTIFICATIONS
                                    if (Reminders.canNotify(ctx)) {
                                        SalditoProfilePrefs.setWeeklyNotice(ctx, true)
                                        weekNotice = true
                                        WeeklyCloseWork.sync(ctx, true)
                                    } else {
                                        askWeekNotify.launch(permiso)
                                    }
                                }
                            }) {
                                Text(Res.s(if (weekNotice) R.string.saldito_semana_aviso_activo else R.string.saldito_semana_avisar))
                            }
                        }
                    }
                }
            }

            // Arranque en frío: dos preguntas dan la primera lectura mientras no hay movimientos.
            if (activation == null && l.s.txs.size < 5) {
                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(Res.s(R.string.saldito_activacion_titulo), style = MaterialTheme.typography.titleSmall)
                        Text(
                            Res.s(R.string.saldito_activacion_texto),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        OutlinedTextField(
                            value = actIncome,
                            onValueChange = { actIncome = it.filter(Char::isDigit).take(12) },
                            label = { Text(Res.s(R.string.saldito_activacion_ingreso)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = actExpense,
                            onValueChange = { actExpense = it.filter(Char::isDigit).take(12) },
                            label = { Text(Res.s(R.string.saldito_activacion_gasto)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                        if (actProblem) {
                            Text(
                                Res.s(R.string.saldito_activacion_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        Button(
                            onClick = {
                                val income = actIncome.toLongOrNull()?.times(100)
                                val expense = actExpense.toLongOrNull()?.times(100)
                                if (income == null || income <= 0 || expense == null || expense < 0) {
                                    actProblem = true
                                } else {
                                    SalditoProfilePrefs.saveActivation(ctx, income, expense)
                                    activation = income to expense
                                    actProblem = false
                                }
                            },
                            modifier = Modifier.padding(top = 10.dp),
                        ) { Text(Res.s(R.string.saldito_activacion_ver)) }
                        Row {
                            TextButton(onClick = { nav.go(Routes.import()) }) {
                                Text(Res.s(R.string.saldito_activacion_importar))
                            }
                            TextButton(onClick = { nav.go(Routes.txNew()) }) {
                                Text(Res.s(R.string.saldito_activacion_registrar))
                            }
                        }
                    }
                }
            }
            activation?.let { (income, expense) ->
                if (l.s.txs.size < 5) {
                    val left = income - expense
                    BambuaCard(Modifier.padding(top = 16.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                Res.s(
                                    R.string.saldito_activacion_resultado,
                                    Money.format(income),
                                    Money.format(expense),
                                    Money.format(left),
                                    Money.format(left / 4),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Row {
                                TextButton(onClick = { nav.go(Routes.import()) }) {
                                    Text(Res.s(R.string.saldito_activacion_importar))
                                }
                                TextButton(onClick = { nav.go(Routes.txNew()) }) {
                                    Text(Res.s(R.string.saldito_activacion_registrar))
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = intent,
                onValueChange = { intent = it },
                label = { Text(Res.s(R.string.saldito_pedido_hint)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            dictar()
                        } else {
                            askMic.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    enabled = !busy,
                ) { Icon(Icons.Rounded.Mic, contentDescription = Res.s(R.string.saldito_voz)) }
                Button(onClick = { enviar() }, enabled = intent.isNotBlank() && !busy) {
                    Text(Res.s(R.string.saldito_enviar))
                }
            }
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
                Text(
                    Res.s(R.string.saldito_pensando),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            proposal?.let { p ->
                Text(
                    Res.p(R.plurals.saldito_propuesta_lista, p.ops.size, p.ops.size),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                // Si el validador descartó algo, el motivo se ve acá aunque la hoja se cierre.
                result?.rejected?.forEach { r ->
                    Text(
                        filaDeRechazo(r, p.ops),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            answer?.let { texto ->
                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(texto, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            Res.s(R.string.saldito_respuesta_nota),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            // Trazabilidad: qué datos del teléfono sostienen lo que Saldito acaba de decir.
            if (answer != null) {
                TextButton(onClick = { why = !why }) {
                    Text(Res.s(R.string.saldito_porque))
                }
                if (why) {
                    BambuaCard {
                        Column(Modifier.padding(14.dp)) {
                            Text(Res.s(R.string.saldito_porque_saldo, Money.format(l.totalBalance)), style = MaterialTheme.typography.bodySmall)
                            Text(
                                Res.s(
                                    R.string.saldito_porque_semana,
                                    Money.format(week.incomeCents - week.expenseCents),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                Res.s(R.string.saldito_porque_racha, week.streakDays),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                Res.s(R.string.saldito_porque_colchon, metrics.runwayMonths.toInt()),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                Res.s(
                                    R.string.saldito_porque_perfil,
                                    Res.s(
                                        if (SalditoProfilePrefs.declared(ctx).isNotEmpty()) R.string.saldito_porque_perfil_declarado
                                        else R.string.saldito_porque_perfil_sin,
                                    ),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            TextButton(onClick = { nav.go(Routes.SALDITO_PROFILE) }) {
                                Text(Res.s(R.string.saldito_porque_corregir))
                            }
                        }
                    }
                }
            }

            problem?.let { p ->
                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(mensaje(p, cupos), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            Res.s(R.string.saldito_estado_local),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        if (p == SalditoProblem.NO_KEY) {
                            Button(
                                onClick = { nav.go(Routes.SALDITO_CONFIG) },
                                modifier = Modifier.padding(top = 10.dp),
                            ) { Text(Res.s(R.string.saldito_config_ir)) }
                        }
                        if (p == SalditoProblem.QUOTA || p == SalditoProblem.SERVER_QUOTA) {
                            Button(
                                onClick = { nav.go(Routes.SALDITO_PLAN) },
                                modifier = Modifier.padding(top = 10.dp),
                            ) { Text(Res.s(R.string.saldito_plan_ver)) }
                        }
                    }
                }
            }

            if (!consentido) {
                BambuaCard(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(Res.s(R.string.saldito_activar_titulo), style = MaterialTheme.typography.titleSmall)
                        Text(
                            Res.s(R.string.saldito_activar_texto),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Button(
                            onClick = {
                                nav.go(Routes.SALDITO_TEST)
                                consentido = true
                            },
                            modifier = Modifier.padding(top = 10.dp),
                        ) { Text(Res.s(R.string.saldito_activar_boton)) }
                    }
                }
            }

            lastApplied?.let { out ->
                if (out.appliedCount > 0) {
                    BambuaCard(Modifier.padding(top = 16.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                Res.s(R.string.saldito_aplicado_deshacer, out.appliedCount),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (canUndo) {
                                TextButton(onClick = {
                                    c.launch {
                                        val ok = SalditoUndo.undo(ctx, c.repo)
                                        c.message(Res.s(if (ok) R.string.saldito_deshacer_hecho else R.string.saldito_deshacer_no))
                                        lastApplied = null
                                        canUndo = false
                                    }
                                }) { Text(Res.s(R.string.saldito_deshacer)) }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                Res.s(R.string.saldito_cupos_hoy, cupos.left, cupos.limit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { nav.go(Routes.SALDITO_PLAN) }) {
                    Text(Res.s(R.string.saldito_plan_ver))
                }
                TextButton(onClick = { nav.go(Routes.SALDITO_PROFILE) }) {
                    Text(Res.s(R.string.saldito_perfil_ver))
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                Res.s(R.string.saldito_estado_local),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }

    proposal?.let { p ->
        result?.let { r ->
            QuickConfirmSheet(
                proposal = p,
                result = r,
                names = SalditoLocal.names(l.s),
                onDismiss = { proposal = null; result = null },
                onApplied = { out ->
                    proposal = null
                    result = null
                    intent = ""
                    lastApplied = out
                    canUndo = out.appliedCount > 0 && SalditoApplyLog.last(ctx)?.undoable == true
                    c.message(
                        when {
                            out.alreadyApplied -> Res.s(R.string.saldito_ya_aplicada)
                            out.proposalRejected != null -> motivoLegible(out.proposalRejected)
                            out.appliedCount > 0 -> Res.s(R.string.saldito_dev_aplicada, out.appliedCount)
                            else -> Res.s(R.string.saldito_dev_nada)
                        },
                    )
                },
            )
        }
    }
}

/** Por qué Saldito no puede responder ahora. Cada uno tiene su frase, no un error técnico. */
private sealed interface SalditoProblem {
    data object NO_KEY : SalditoProblem
    data object OFFLINE : SalditoProblem

    /** El servidor no contestó a tiempo (el cupo no se gastó). */
    data object TIMEOUT : SalditoProblem
    data object SUBSCRIPTION : SalditoProblem
    data object NOTHING_TO_DO : SalditoProblem
    data object QUOTA : SalditoProblem

    /** El servidor rechazó la propuesta por su propio cupo: no se promete el límite del plan local. */
    data object SERVER_QUOTA : SalditoProblem

    /** El validador descartó la propuesta completa: se explica el código, no se abre la hoja. */
    data class REJECTED(val reason: RejectReason) : SalditoProblem
    data class FAILED(val detail: String) : SalditoProblem
}

@Composable
private fun mensaje(p: SalditoProblem, cupos: com.bambua.app.data.SalditoCupos): String = when (p) {
    SalditoProblem.NO_KEY -> Res.s(R.string.saldito_sin_clave)
    SalditoProblem.OFFLINE -> Res.s(R.string.saldito_sin_red)
    SalditoProblem.TIMEOUT -> Res.s(R.string.saldito_tardo)
    SalditoProblem.SUBSCRIPTION -> Res.s(R.string.saldito_sin_suscripcion)
    SalditoProblem.NOTHING_TO_DO -> Res.s(R.string.saldito_nada_que_hacer)
    SalditoProblem.QUOTA -> Res.s(R.string.saldito_cupos_agotados, cupos.limit)
    SalditoProblem.SERVER_QUOTA -> Res.s(R.string.saldito_cupos_servidor)
    is SalditoProblem.REJECTED ->
        Res.s(R.string.saldito_propuesta_descartada, motivoLegible(p.reason))
    is SalditoProblem.FAILED -> Res.s(R.string.saldito_error, p.detail.ifBlank { "?" })
}

/** Nombre localizado del estado para la UI. */
fun estadoName(s: SalditoState): Int = when (s) {
    SalditoState.PODEROSO -> R.string.estado_poderoso
    SalditoState.SALUDABLE -> R.string.estado_saludable
    SalditoState.NEUTRAL -> R.string.estado_neutral
    SalditoState.PREOCUPADO -> R.string.estado_preocupado
    SalditoState.CRISIS -> R.string.estado_crisis
    SalditoState.CELEBRA -> R.string.estado_celebra
}
