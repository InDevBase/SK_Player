package com.skplayer.app.monetization

import android.app.Activity
import android.content.Context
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
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Google Play Billing implementation of [BillingGateway] for the one-time Premium product.
 *
 * The product id and the USD 0.99 base price are configured in Play Console (owner action);
 * the price shown in the app is always the localized string Play returns in [ProductDetails]
 * (`oneTimePurchaseOfferDetails.formattedPrice`), never a hard-coded currency amount.
 *
 * Client-side verification limit: Play Billing only returns purchases owned by the signed-in
 * account, so the purchase record it returns is treated as verified. Server-side receipt
 * verification would need a backend and is out of scope for this offline app (documented in
 * docs/4.2/PREMIUM_IMPLEMENTATION.md).
 */
class PlayBillingGateway(context: Context) : BillingGateway {

    private val app = context.applicationContext
    private var client: BillingClient? = null
    private var connected = false
    private var purchaseDetails: ProductDetails? = null
    private var price: String? = null

    @Volatile
    private var onExternalPurchase: (() -> Unit)? = null

    /** Installed by the manager so purchases completed outside launchPurchase are noticed. */
    fun setOnPurchaseUpdated(listener: () -> Unit) {
        onExternalPurchase = listener
    }

    private val purchasesUpdatedListener = PurchasesUpdatedListener { result, purchases ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK && !purchases.isNullOrEmpty()) {
            onExternalPurchase?.invoke()
        }
    }

    private fun ensureClient(): BillingClient {
        client?.let { return it }
        val created = BillingClient.newBuilder(app)
            .setListener(purchasesUpdatedListener)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
            )
            .build()
        client = created
        return created
    }

    override fun connect(onResult: (BillingGateway.Connection) -> Unit) {
        val billing = ensureClient()
        if (connected && billing.isReady) {
            onResult(BillingGateway.Connection.READY)
            return
        }
        billing.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connected = result.responseCode == BillingClient.BillingResponseCode.OK
                onResult(
                    when (result.responseCode) {
                        BillingClient.BillingResponseCode.OK -> BillingGateway.Connection.READY
                        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
                        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> BillingGateway.Connection.UNAVAILABLE
                        BillingClient.BillingResponseCode.SERVICE_DISCONNECTED -> BillingGateway.Connection.OFFLINE
                        else -> BillingGateway.Connection.ERROR
                    },
                )
            }

            override fun onBillingServiceDisconnected() {
                connected = false
            }
        })
    }

    override fun queryOwnerships(onResult: (BillingGateway.Ownerships) -> Unit) {
        val billing = ensureClient()
        runCatching {
            billing.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
            ) { result, purchases ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    onResult(
                        BillingGateway.Ownerships(
                            reachable = true,
                            purchases = purchases.map { it.toOwned() },
                        ),
                    )
                } else {
                    onResult(BillingGateway.Ownerships(reachable = false, purchases = null))
                }
            }
        }.onFailure { onResult(BillingGateway.Ownerships(reachable = false, purchases = null)) }
    }

    private fun Purchase.toOwned(): BillingGateway.Owned = BillingGateway.Owned(
        productId = products.firstOrNull().orEmpty(),
        token = purchaseToken,
        state = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> PurchaseState.PURCHASED
            Purchase.PurchaseState.PENDING -> PurchaseState.PENDING
            else -> PurchaseState.UNSPECIFIED
        },
        acknowledged = isAcknowledged,
        // A Play-returned record with a token is evidence of ownership for this account.
        verified = purchaseToken.isNotBlank(),
    )

    override fun queryPrice(onResult: (String?) -> Unit) {
        val cached = price
        if (cached != null) {
            onResult(cached)
            return
        }
        val billing = ensureClient()
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PremiumCatalog.PRODUCT_ID)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        runCatching {
            billing.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build(),
            ) { result, detailsList ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    val details = detailsList.firstOrNull()
                    purchaseDetails = details
                    price = details?.oneTimePurchaseOfferDetails?.formattedPrice
                    onResult(price)
                } else {
                    onResult(null)
                }
            }
        }.onFailure { onResult(null) }
    }

    override fun launchPurchase(activity: Activity, onResult: (PurchaseLaunch) -> Unit) {
        val billing = ensureClient()
        val details = purchaseDetails
        if (details == null) {
            onResult(PurchaseLaunch.UNAVAILABLE)
            return
        }
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build(),
                ),
            )
            .build()
        runCatching {
            val result = billing.launchBillingFlow(activity, flowParams)
            onResult(
                when (result.responseCode) {
                    BillingClient.BillingResponseCode.OK -> PurchaseLaunch.STARTED
                    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> PurchaseLaunch.ALREADY_OWNED
                    BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
                    BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE -> PurchaseLaunch.UNAVAILABLE
                    else -> PurchaseLaunch.FAILED
                },
            )
        }.onFailure { onResult(PurchaseLaunch.FAILED) }
    }

    override fun acknowledge(token: String, onResult: (Boolean) -> Unit) {
        val billing = ensureClient()
        runCatching {
            billing.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build(),
            ) { result ->
                onResult(result.responseCode == BillingClient.BillingResponseCode.OK)
            }
        }.onFailure { onResult(false) }
    }

    override fun close() {
        runCatching { client?.endConnection() }
        client = null
        connected = false
    }
}
