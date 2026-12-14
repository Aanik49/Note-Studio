package com.notestudio.app.billing

import android.app.Activity
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.notestudio.app.data.prefs.dataStore
import com.notestudio.app.domain.Owned
import com.notestudio.app.domain.PREMIUM_PRODUCT
import com.notestudio.app.domain.Phase
import com.notestudio.app.domain.Plan
import com.notestudio.app.domain.offerLabel
import com.notestudio.app.domain.planOf
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** A way to subscribe, as shown on the Premium page. */
data class Offer(val token: String, val label: String, val product: ProductDetails)

/**
 * Google Play Billing. The last plan Play reported is kept on the device, so Premium works offline.
 *
 * shortcut: purchases are trusted as the device reports them; check them on a server once there is one.
 */
class Billing(private val context: Context, private val scope: CoroutineScope) : PurchasesUpdatedListener {
    private val key = stringPreferencesKey("plan")

    /** Null until read, so a subscriber is never shown an ad while the app starts. */
    val plan: StateFlow<Plan?> = context.dataStore.data
        .map { saved -> Plan.entries.firstOrNull { it.name == saved[key] } ?: Plan.FREE }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val offerState = MutableStateFlow(emptyList<Offer>())
    val offers: StateFlow<List<Offer>> = offerState.asStateFlow()

    private val messageState = MutableStateFlow<String?>(null)
    /** Why the last store action failed, or what it is waiting for. */
    val message: StateFlow<String?> = messageState.asStateFlow()

    private val client = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    /** Asks Play what is owned and what is on sale. A failure keeps the saved plan. */
    fun refresh(announce: Boolean = false) {
        scope.launch {
            if (!connect()) return@launch
            if (!loadPurchases()) return@launch
            val found = loadOffers()
            if (announce) {
                messageState.value = if (plan.value?.isPremium == true) "Premium restored" else "No subscription found"
            } else if (found) {
                messageState.value = null
            }
        }
    }

    fun buy(activity: Activity, offer: Offer) {
        messageState.value = null
        val product = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(offer.product)
            .setOfferToken(offer.token)
            .build()
        report(client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(product)).build()))
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        if (report(result)) refresh()
    }

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        val result = suspendCancellableCoroutine { waiting ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    // Also called after a reconnect, when nobody is waiting any more.
                    if (waiting.isActive) waiting.resume(result)
                }

                override fun onBillingServiceDisconnected() = Unit
            })
        }
        return report(result)
    }

    private suspend fun loadPurchases(): Boolean {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        val found = client.queryPurchasesAsync(params)
        if (!report(found.billingResult)) return false
        val purchases = found.purchasesList
        // shortcut: the per-product replacements are not proven on older Play Store versions; move when these go.
        @Suppress("DEPRECATION")
        val plan = planOf(purchases.map {
            Owned(it.products, it.purchaseState == Purchase.PurchaseState.PURCHASED, it.isAutoRenewing)
        })
        context.dataStore.edit { it[key] = plan.name }
        // Play refunds a purchase that is not acknowledged within three days.
        purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }.forEach {
            report(client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(it.purchaseToken).build()))
        }
        return true
    }

    private suspend fun loadOffers(): Boolean {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PREMIUM_PRODUCT)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val found = client.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build())
        if (!report(found.billingResult)) return false
        offerState.value = found.productDetailsList.orEmpty().flatMap { details ->
            details.subscriptionOfferDetails.orEmpty().map { offer ->
                val phases = offer.pricingPhases.pricingPhaseList.map {
                    Phase(it.formattedPrice, it.priceAmountMicros, it.billingPeriod)
                }
                Offer(offer.offerToken, offerLabel(phases), details)
            }
        }
        if (offerState.value.isEmpty()) messageState.value = "Premium is not on sale yet"
        return offerState.value.isNotEmpty()
    }

    /** True if Play said yes; otherwise keeps a message the user can act on. */
    private fun report(result: BillingResult): Boolean {
        messageState.value = when (result.responseCode) {
            BillingResponseCode.OK -> return true
            BillingResponseCode.USER_CANCELED -> null
            BillingResponseCode.BILLING_UNAVAILABLE -> "Google Play billing is not available on this device"
            BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingResponseCode.SERVICE_DISCONNECTED,
            BillingResponseCode.NETWORK_ERROR -> "Cannot reach Google Play. Check your connection and try again."
            BillingResponseCode.ITEM_ALREADY_OWNED -> "You already have Premium. Tap Restore purchases."
            else -> "Google Play could not finish that (code ${result.responseCode})"
        }
        return false
    }
}
