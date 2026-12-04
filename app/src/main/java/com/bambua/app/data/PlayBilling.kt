// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: Google Play Billing real (D8/D9), mensual y anual.
// Play Billing Library 9.1.0 (2026-12-04): Play ya no acepta apps nuevas con la 7.x (plazo agotado el
// 2026-11-01), así que se migró siguiendo la guía oficial de la 9.
package com.bambua.app.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryProductDetailsResult
import com.android.billingclient.api.QueryPurchasesParams
import com.bambua.app.domain.SalditoBilling
import com.bambua.app.domain.SalditoBillingResult
import com.bambua.app.domain.SalditoPaidPlan
import com.bambua.app.domain.SalditoPurchase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import kotlin.coroutines.resume

/** Actividad que envuelve un Context (Compose entrega un ContextWrapper, no la Activity). */
fun Context.findActivity(): Activity? =
    generateSequence<Context>(this) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>()
        .firstOrNull()

/**
 * Google Play Billing para la suscripción Pro (mensual `saldito_pro_mensual`, anual
 * `saldito_pro_anual`). El plan solo cambia cuando Play confirma la compra: acá no se decide nada.
 *
 * No se identifica al usuario: `setObfuscatedAccountId` lleva un seudónimo estable derivado del
 * `deviceId` anónimo, que Play usa para detectar compras duplicadas, no datos personales.
 */
class PlayBilling(
    private val activity: Activity,
    private val deviceId: String = SalditoConfig.deviceId(activity),
) : SalditoBilling {

    private val lock = Mutex()
    private var pending: CompletableDeferred<Pair<BillingResult, List<Purchase>>>? = null

    private val listener = PurchasesUpdatedListener { result, purchases ->
        pending?.complete(result to (purchases ?: emptyList()))
    }

    private fun newClient(): BillingClient = BillingClient.newBuilder(activity)
        .setListener(listener)
        // Bambua solo vende suscripciones (no hay productos únicos cuyas compras pendientes atender).
        // Esto equivale a lo que hacía enablePendingPurchases() sin argumentos en la 7.x y es la forma
        // que pide la guía de integración de la 9.
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        // Si se cae la conexión con Play, la propia librería la restablece antes de la siguiente llamada.
        .enableAutoServiceReconnection()
        .build()

    override suspend fun buy(plan: SalditoPaidPlan): SalditoBillingResult = lock.withLock {
        val client = newClient()
        var conectado = false
        try {
            conectado = connect(client)
            if (!conectado) return@withLock SalditoBillingResult.UNAVAILABLE
            val details = query(client, plan.productId) ?: return@withLock SalditoBillingResult.UNAVAILABLE

            val deferred = CompletableDeferred<Pair<BillingResult, List<Purchase>>>()
            pending = deferred
            val params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(details)
                            .build(),
                    ),
                )
                .setObfuscatedAccountId(pseudonym())
                .build()

            // La hoja de pago tiene que abrirse desde el hilo principal (guía de integración).
            val launched = withContext(Dispatchers.Main.immediate) { client.launchBillingFlow(activity, params) }
            if (launched.responseCode != BillingClient.BillingResponseCode.OK) {
                pending = null
                return@withLock when (launched.responseCode) {
                    BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
                    BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
                    BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
                    -> SalditoBillingResult.UNAVAILABLE
                    else -> SalditoBillingResult.FAILED
                }
            }

            // Play puede tardar (hoja de pago, aprobación familiar); 2 minutos es el límite sano.
            val (result, purchases) = withTimeoutOrNull(120_000) { deferred.await() }
                ?: return@withLock SalditoBillingResult.FAILED
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    val purchase = purchases.firstOrNull { p -> p.products.contains(plan.productId) }
                        ?: purchases.firstOrNull()
                        ?: return@withLock SalditoBillingResult.FAILED
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PURCHASED -> {
                            acknowledge(client, purchase)
                            SalditoBillingResult.PURCHASED
                        }
                        Purchase.PurchaseState.PENDING -> SalditoBillingResult.PENDING
                        else -> SalditoBillingResult.CANCELLED
                    }
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> SalditoBillingResult.CANCELLED
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                    purchases.forEach { acknowledge(client, it) }
                    SalditoBillingResult.PURCHASED
                }
                BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
                BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
                BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
                -> SalditoBillingResult.UNAVAILABLE
                else -> SalditoBillingResult.FAILED
            }
        } finally {
            pending = null
            // Cerrar lo que se abrió: si Play no llegó a conectar, no hay servicio del que desenlazar.
            if (conectado) client.endConnection()
        }
    }

    override suspend fun restore(): SalditoBillingResult = lock.withLock {
        val client = newClient()
        var conectado = false
        try {
            conectado = connect(client)
            if (!conectado) return@withLock SalditoBillingResult.UNAVAILABLE
            val purchases = queryPurchases(client) ?: return@withLock SalditoBillingResult.FAILED
            val active = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            active.forEach { acknowledge(client, it) }
            if (active.isEmpty()) SalditoBillingResult.CANCELLED else SalditoBillingResult.PURCHASED
        } finally {
            if (conectado) client.endConnection()
        }
    }

    /**
     * Lo que Play sigue dando por comprado de este paquete, con su recibo. El recibo es lo que el
     * servidor valida: el teléfono nunca decide el plan con esta lista.
     */
    override suspend fun activePurchases(): List<SalditoPurchase>? = lock.withLock {
        val client = newClient()
        var conectado = false
        try {
            conectado = connect(client)
            if (!conectado) return@withLock null
            val purchases = queryPurchases(client) ?: return@withLock null
            val proProducts = SalditoPaidPlan.entries.map { it.productId }.toSet()
            purchases
                .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && it.products.any(proProducts::contains) }
                .map { p -> SalditoPurchase(p.purchaseToken, p.products.first(proProducts::contains)) }
        } finally {
            if (conectado) client.endConnection()
        }
    }

    private suspend fun connect(client: BillingClient): Boolean = suspendCancellableCoroutine { cont ->
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
            }

            override fun onBillingServiceDisconnected() {
                if (cont.isActive) cont.resume(false)
            }
        })
    }

    private suspend fun query(client: BillingClient, productId: String): ProductDetails? =
        suspendCancellableCoroutine { cont ->
            val params = QueryProductDetailsParams.newBuilder()
                .setProductList(
                    listOf(
                        QueryProductDetailsParams.Product.newBuilder()
                            .setProductId(productId)
                            .setProductType(BillingClient.ProductType.SUBS)
                            .build(),
                    ),
                )
                .build()
            client.queryProductDetailsAsync(params) { result, details: QueryProductDetailsResult ->
                // Desde la 8 la respuesta trae dos listas: lo que se pudo consultar y lo que no
                // (producto inexistente, sin oferta aplicable). Solo sirve lo primero.
                val consulted = if (result.responseCode == BillingClient.BillingResponseCode.OK) details.productDetailsList else emptyList()
                if (cont.isActive) cont.resume(consulted.firstOrNull { it.productId == productId })
            }
        }

    private suspend fun queryPurchases(client: BillingClient): List<Purchase>? =
        suspendCancellableCoroutine { cont ->
            val params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
            client.queryPurchasesAsync(params) { result, purchases ->
                if (cont.isActive) {
                    cont.resume(if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases else null)
                }
            }
        }

    /** Play exige reconocer la compra; sin esto la reembolsa a los 3 días. */
    private suspend fun acknowledge(client: BillingClient, purchase: Purchase) {
        if (purchase.isAcknowledged) return
        suspendCancellableCoroutine { cont ->
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            client.acknowledgePurchase(params) { if (cont.isActive) cont.resume(Unit) }
        }
    }

    /** Seudónimo estable del dispositivo para Play, nunca el `deviceId` en claro. */
    private fun pseudonym(): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(deviceId.toByteArray())
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }
}
