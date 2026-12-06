// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: cierre de semana local, sin red y sin gastar consulta.
package com.bambua.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bambua.app.BambuaApp
import com.bambua.app.MainActivity
import com.bambua.app.R
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.Money
import com.bambua.app.domain.Res
import com.bambua.app.domain.weekOf
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/**
 * Resumen del domingo: qué entró, qué salió y una frase de tendencia. Todo se calcula en el teléfono
 * con los movimientos de Room; no hay red ni cupo de por medio. El aviso es opcional y se apaga solo
 * si el usuario lo desactiva.
 */
object WeeklyCloseWork {
    const val CHANNEL = "weekly-close"
    private const val WORK = "weekly-close"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(
                CHANNEL,
                Res.s(R.string.saldito_semana_titulo),
                NotificationManager.IMPORTANCE_DEFAULT,
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    fun sync(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(WORK)
            return
        }
        createChannel(context)
        val next = LocalDateTime.of(LocalDate.now().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)), LocalTime.of(10, 0))
        val delay = Duration.between(LocalDateTime.now(), next).toMinutes().coerceAtLeast(1)
        val req = PeriodicWorkRequestBuilder<WeeklyCloseWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.REPLACE, req)
    }
}

class WeeklyCloseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Reminders.canNotify(applicationContext)) return Result.success()
        val c = (applicationContext as BambuaApp).real
        val ledger = Ledger(c.repo.loadOnce(), LocalDate.now())
        val week = weekOf(ledger.s, ledger.today)
        // Sin movimientos no hay nada que contar; mejor no molestar.
        if (week.incomeCents == 0L && week.expenseCents == 0L) return Result.success()
        val open = Intent(applicationContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            applicationContext, 3, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(applicationContext, WeeklyCloseWork.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Res.s(R.string.saldito_semana_titulo))
            .setContentText(
                Res.s(
                    R.string.saldito_semana_notificacion,
                    Money.format(week.incomeCents),
                    Money.format(week.expenseCents),
                ),
            )
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(900_010, n)
        } catch (_: SecurityException) {
        }
        return Result.success()
    }
}
