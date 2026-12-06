// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: contexto local que se envía al motor (D5 b: efímero) y nombres
// locales para la hoja de confirmación. Minimización (ARQUITECTURA-SALDITO §6): del teléfono solo salen
// cifras agregadas, nombres de categorías, metas y presupuestos, y el TIPO de cada cuenta — nunca
// nombres de cuentas o tarjetas, ni ids internos de la base.
package com.bambua.app.data

import com.bambua.app.BuildConfig
import com.bambua.app.R
import com.bambua.app.data.db.Account
import com.bambua.app.data.db.AccountType
import com.bambua.app.domain.Snapshot
import com.bambua.app.domain.AppLocale
import com.bambua.app.domain.HabitStreak
import com.bambua.app.domain.Ledger
import com.bambua.app.domain.Res
import com.bambua.app.domain.SalditoCatalog
import com.bambua.app.domain.SalditoCatalogEntry
import com.bambua.app.domain.SalditoChannel
import com.bambua.app.domain.SalditoFacts
import com.bambua.app.domain.SalditoMetricsCalculator
import com.bambua.app.domain.SalditoProfile
import com.bambua.app.domain.SalditoProposeRequest
import com.bambua.app.domain.SalditoStateEvaluator
import com.bambua.app.domain.SalditoThresholds
import com.bambua.app.domain.SalditoTone

/**
 * Lo que sale del teléfono cuando se habla con el motor, armado en un solo lugar para que todas las
 * pantallas digan lo mismo. Nunca descripciones ni notas de movimientos, ni saldos por cuenta.
 */
object SalditoLocal {

    /** Nombre visible de cada entidad del teléfono. Es para la hoja de confirmación: nunca sale del teléfono. */
    data class Names(
        val accounts: Map<Long, String> = emptyMap(),
        val cards: Map<Long, String> = emptyMap(),
        val categories: Map<Long, String> = emptyMap(),
        val goals: Map<Long, String> = emptyMap(),
        val debts: Map<Long, String> = emptyMap(),
        val transactions: Map<Long, String> = emptyMap(),
    )

    fun facts(snapshot: Snapshot, ledger: Ledger, thresholds: SalditoThresholds): SalditoFacts {
        val metrics = SalditoMetricsCalculator.of(snapshot, ledger.today)
        return SalditoFacts(
            asOf = ledger.today,
            currency = AppLocale.currency.currencyCode,
            locale = AppLocale.locale.toLanguageTag(),
            state = SalditoStateEvaluator.evaluate(metrics, thresholds),
            runwayMonths = metrics.runwayMonths,
            weeklyBalanceCents = metrics.weeklyBalance,
            weeklyIncomeCents = metrics.weeklyIncome,
            streakDays = HabitStreak.streakOf(snapshot.txs, ledger.today),
        )
    }

    /**
     * Cuenta que la app considera principal: la elegida en Ajustes o, si no hay, la primera del
     * catálogo (mismo orden que [catalog]). Sirve para completar el `accountRef` que el motor omite
     * (`Proposal.conCuentaPorDefecto`); no se envía al servidor.
     */
    fun defaultAccountId(snapshot: Snapshot, configured: Long?): Long? =
        configured?.takeIf { id -> snapshot.accounts.any { it.id == id && !it.archived } }
            ?: snapshot.accounts.filter { !it.archived }
                .sortedWith(compareBy({ it.sortOrder }, { it.id })).firstOrNull()?.id

    /**
     * Catálogo minimizado (ARQUITECTURA-SALDITO §6, D2 y D5):
     * - las referencias son **posiciones** (`acc_1`, `cat_2`…); la traducción a ids reales queda en
     *   [SalditoCatalog.ids], que no viaja;
     * - cuentas y tarjetas van **sin su nombre**: solo el tipo de cuenta y si es la principal;
     * - categorías, metas y presupuestos conservan el nombre: el motor los necesita para entender la
     *   frase (decidido en D5 b), y no se guardan en el servidor.
     *
     * El orden es estable (orden de la app y luego id) para que `acc_1` sea siempre la misma cuenta.
     */
    fun catalog(snapshot: Snapshot, mainAccountId: Long? = null): SalditoCatalog {
        val ids = HashMap<String, Long>()
        fun <T> refs(items: List<T>, prefix: String, id: (T) -> Long, label: (T) -> String): List<SalditoCatalogEntry> =
            items.mapIndexed { i, item ->
                ids["${prefix}_${i + 1}"] = id(item)
                SalditoCatalogEntry((i + 1).toLong(), label(item))
            }

        val accounts = snapshot.accounts.filter { !it.archived }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val cards = snapshot.cards.filter { !it.archived }.sortedBy { it.id }
        val categories = snapshot.categories.filter { !it.archived }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val goals = snapshot.goals.filter { !it.archived }.sortedBy { it.id }
        val budgets = snapshot.budgets.mapNotNull { b -> snapshot.categories.firstOrNull { it.id == b.categoryId } }

        return SalditoCatalog(
            accounts = refs(accounts, "acc", { it.id }) { accountLabel(it, accounts, mainAccountId) },
            cards = refs(cards, "card", { it.id }) { Res.s(R.string.saldito_tarjeta_numero, cards.indexOf(it) + 1) },
            categories = refs(categories, "cat", { it.id }) { it.name },
            goals = refs(goals, "goal", { it.id }) { it.name },
            budgets = refs(budgets, "budget", { it.id }) { it.name },
            ids = ids,
        )
    }

    /** `«cuenta principal» (efectivo)` o `«cuenta 2» (ahorros)`: el tipo y el rol, nunca el nombre. */
    private fun accountLabel(account: Account, order: List<Account>, mainAccountId: Long?): String {
        val type = when (account.type) {
            AccountType.CHECKING -> Res.s(R.string.wallet_conta_corrente)
            AccountType.SAVINGS -> Res.s(R.string.wallet_poupanca)
            AccountType.CASH -> Res.s(R.string.wallet_dinheiro)
            AccountType.BENEFIT -> Res.s(R.string.wallet_vale_refeicao_alimentacao)
            AccountType.OTHER -> Res.s(R.string.wallet_outra)
        }
        val principal = (mainAccountId ?: order.first().id) == account.id
        val rol = if (principal) Res.s(R.string.wallet_conta_principal) else Res.s(R.string.saldito_cuenta_numero, order.indexOf(account) + 1)
        return "$rol ($type)"
    }

    /** Nombres reales para la hoja de confirmación: el usuario ve a qué cuenta, categoría o meta va cada op. */
    fun names(snapshot: Snapshot): Names = Names(
        accounts = snapshot.accounts.associate { it.id to it.name },
        cards = snapshot.cards.associate { it.id to it.name },
        categories = snapshot.categories.associate { it.id to it.name },
        goals = snapshot.goals.associate { it.id to it.name },
        debts = snapshot.debts.associate { it.id to it.name },
        transactions = snapshot.txs.associate { t ->
            t.id to listOf(t.description.takeIf { it.isNotBlank() }, t.date.toString()).filterNotNull().joinToString(" · ")
        },
    )

    fun request(
        intent: String,
        facts: SalditoFacts,
        catalog: SalditoCatalog,
        tone: SalditoTone,
        profile: SalditoProfile? = null,
    ): SalditoProposeRequest = SalditoProposeRequest(
        contextVersion = "${facts.asOf}-${facts.hashCode().toUInt().toString(16)}",
        intent = intent,
        channel = SalditoChannel.TEXT,
        locale = facts.locale,
        tone = tone,
        catalog = catalog,
        facts = facts,
        profile = profile,
    )

    /**
     * Gateway real, o `null` si este teléfono todavía no está conectado (estado de degradación).
     *
     * Un único camino: el backend del operador (`SalditoBackendGateway`), que es el único que conoce
     * al proveedor del modelo. Sin dirección de servidor no hay motor, y el registro a mano sigue igual.
     */
    fun gateway(ctx: android.content.Context): com.bambua.app.domain.SalditoGateway? =
        SalditoConfig.serverUrl(ctx).takeIf { it.isNotBlank() }?.let {
            SalditoBackendGateway(
                serverUrl = it,
                deviceId = SalditoConfig.deviceId(ctx),
                // Vacía en release: la clave de arranque del Worker solo existe en la compilación de
                // depuración que se usa para probar el despliegue.
                bootstrapKey = BuildConfig.SALDITO_BOOTSTRAP_KEY,
                secret = SalditoConfig.deviceSecret(ctx),
                saveSecret = { value -> SalditoConfig.setDeviceSecret(ctx, value) },
            )
        }
}
