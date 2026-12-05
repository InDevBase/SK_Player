package com.skplayer.app.monetization

import android.app.Activity
import android.content.Context
import androidx.core.content.edit
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import java.security.PublicKey
import java.security.Signature

/**
 * Real Google Play Billing. Compiled only into the debug build type for this mission; production
 * wiring is a reviewed change (see `IMPLEMENTATION_ROADMAP.md`).
 *
 * It is written against Play Billing 9.2.0 and never consumes the product: [acknowledge] uses
 * `acknowledgePurchase`, and `consumeAsync` does not appear anywhere in the app.
 */
class PlayBillingGateway(context: Context) : BillingGateway {

    private val appContext = context.applicationContext
    private var client: BillingClient? = null
    private var connected = false
    private var pendingLaunch: ((PurchaseLaunch) -> Unit)? = null

    private val purchasesListener = com.android.billingclient.api.PurchasesUpdatedListener { result, _ ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK) return@PurchasesUpdatedListener
        when (result.responseCode) {
            BillingClient.BillingResponseCode.USER_CANCELED ->
                pendingLaunch?.invoke(PurchaseLaunch.FAILED)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED ->
                pendingLaunch?.invoke(PurchaseLaunch.ALREADY_OWNED)
            else -> pendingLaunch?.invoke(PurchaseLaunch.FAILED)
        }
        pendingLaunch = null
    }

    private fun ensureClient(): BillingClient? {
        client?.let { return it }
        val created = runCatching {
            BillingClient.newBuilder(appContext)
                .setListener(purchasesListener)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().build())
                .build()
        }.getOrNull() ?: return null
        client = created
        return created
    }

    override fun connect(onResult: (BillingGateway.Connection) -> Unit) {
        val billing = ensureClient() ?: run {
            onResult(BillingGateway.Connection.UNAVAILABLE)
            return
        }
        if (connected) {
            onResult(BillingGateway.Connection.READY)
            return
        }
        runCatching {
            billing.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    connected = result.responseCode == BillingClient.BillingResponseCode.OK
                    onResult(
                        if (connected) BillingGateway.Connection.READY
                        else BillingGateway.Connection.UNAVAILABLE
                    )
                }

                override fun onBillingServiceDisconnected() {
                    connected = false
                }
            })
        }.onFailure { onResult(BillingGateway.Connection.ERROR) }
    }

    override fun queryPrice(onResult: (String?) -> Unit) {
        val billing = ensureClient() ?: return onResult(null)
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(MonetizationConfig.PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        runCatching {
            billing.queryProductDetailsAsync(params) { result, details ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    onResult(null)
                    return@queryProductDetailsAsync
                }
                onResult(price(details.productDetailsList))
            }
        }.onFailure { onResult(null) }
    }

    private fun price(list: List<ProductDetails>): String? =
        list.firstOrNull()?.oneTimePurchaseOfferDetails?.formattedPrice

    override fun queryOwnerships(onResult: (BillingGateway.Ownerships) -> Unit) {
        val billing = ensureClient()
        if (billing == null || !connected) {
            onResult(BillingGateway.Ownerships(reachable = false, purchases = null))
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        runCatching {
            billing.queryPurchasesAsync(params) { result, purchases ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    onResult(BillingGateway.Ownerships(reachable = false, purchases = null))
                    return@queryPurchasesAsync
                }
                onResult(
                    BillingGateway.Ownerships(
                        reachable = true,
                        purchases = purchases.map { it.toOwned() },
                    )
                )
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
        // Verified against the Play licensing key when one is configured for the build. With no
        // key the answer is "not verified", which fails closed rather than trusting the JSON.
        signatureValid = PurchaseSignatureVerifier.verify(originalJson, signature),
    )

    override fun launchPurchase(activity: Activity, onResult: (PurchaseLaunch) -> Unit) {
        val billing = ensureClient()
        if (billing == null || !connected) {
            onResult(PurchaseLaunch.UNAVAILABLE)
            return
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(MonetizationConfig.PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        runCatching {
            billing.queryProductDetailsAsync(params) { result, details ->
                val product = details.productDetailsList.firstOrNull()
                if (result.responseCode != BillingClient.BillingResponseCode.OK || product == null) {
                    onResult(PurchaseLaunch.UNAVAILABLE)
                    return@queryProductDetailsAsync
                }
                pendingLaunch = onResult
                val flow = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(
                        listOf(
                            BillingFlowParams.ProductDetailsParams.newBuilder()
                                .setProductDetails(product)
                                .build()
                        )
                    )
                    .build()
                val launch = billing.launchBillingFlow(activity, flow)
                if (launch.responseCode != BillingClient.BillingResponseCode.OK) {
                    pendingLaunch = null
                    onResult(PurchaseLaunch.FAILED)
                } else {
                    onResult(PurchaseLaunch.STARTED)
                }
            }
        }.onFailure { onResult(PurchaseLaunch.FAILED) }
    }

    override fun acknowledge(token: String, onResult: (Boolean) -> Unit) {
        val billing = ensureClient() ?: return onResult(false)
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()
        runCatching {
            billing.acknowledgePurchase(params) { result ->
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

/**
 * Client-side verification of Play's purchase signature.
 *
 * The Play licensing **public** key is not secret; it is configured per build. When it is absent the
 * result is `false`, so an unverified purchase never grants Ad-Free. This is tier T1 from
 * `SECURITY_ACL.md`: it defends against a file being hand-edited and against a purchase JSON being
 * copied from elsewhere, not against a patched APK.
 */
object PurchaseSignatureVerifier {

    fun verify(json: String, signature: String): Boolean {
        val keyBase64 = BuildConfigPlayKey.value
        if (keyBase64.isBlank() || signature.isBlank() || json.isBlank()) return false
        return runCatching {
            val key: PublicKey = java.security.KeyFactory.getInstance("RSA")
                .generatePublic(
                    java.security.spec.X509EncodedKeySpec(
                        android.util.Base64.decode(keyBase64, android.util.Base64.DEFAULT)
                    )
                )
            val verifier = Signature.getInstance("SHA1withRSA")
            verifier.initVerify(key)
            verifier.update(json.toByteArray(Charsets.UTF_8))
            verifier.verify(android.util.Base64.decode(signature, android.util.Base64.DEFAULT))
        }.getOrDefault(false)
    }
}

/** Supplies the Play licensing key for the build; empty until the owner provides it. */
object BuildConfigPlayKey {
    val value: String = com.skplayer.app.BuildConfig.PLAY_PUBLIC_KEY
}

/**
 * Development-only billing provider.
 *
 * It never contacts Google Play and can only exist in the debug source set. It models the states the
 * real provider can report (success, pending, cancel, failure) so the ACL and UI tests can drive
 * every one of them without a Play account, a product or money.
 */
class FakeBillingGateway(context: Context) : BillingGateway {

    private val prefs = context.applicationContext
        .getSharedPreferences("sk_player_fake_billing", Context.MODE_PRIVATE)

    /** Behaviour for the next launch; tests and QA switch it through debug prefs. */
    private fun nextOutcome(): String = prefs.getString(KEY_OUTCOME, "success") ?: "success"

    override fun connect(onResult: (BillingGateway.Connection) -> Unit) =
        onResult(BillingGateway.Connection.READY)

    override fun queryPrice(onResult: (String?) -> Unit) =
        onResult(if (prefs.getBoolean(KEY_OWNED, false)) null else TEST_PRICE)

    override fun queryOwnerships(onResult: (BillingGateway.Ownerships) -> Unit) {
        if (nextOutcome() == "offline") {
            onResult(BillingGateway.Ownerships(reachable = false, purchases = null))
            return
        }
        val owned = prefs.getBoolean(KEY_OWNED, false)
        onResult(
            BillingGateway.Ownerships(
                reachable = true,
                purchases = if (owned) {
                    listOf(
                        BillingGateway.Owned(
                            productId = MonetizationConfig.PRODUCT_ID,
                            token = "fake-token-" + prefs.getLong(KEY_OWNED_AT, 0L),
                            state = PurchaseState.PURCHASED,
                            acknowledged = prefs.getBoolean(KEY_ACKED, false),
                            signatureValid = true,
                        )
                    )
                } else {
                    emptyList()
                },
            )
        )
    }

    override fun launchPurchase(activity: Activity, onResult: (PurchaseLaunch) -> Unit) {
        when (nextOutcome()) {
            "cancel" -> onResult(PurchaseLaunch.FAILED)
            "pending" -> {
                prefs.edit { putString(KEY_OUTCOME, "success") }
                onResult(PurchaseLaunch.STARTED)
            }
            "fail" -> onResult(PurchaseLaunch.FAILED)
            else -> {
                prefs.edit {
                    putBoolean(KEY_OWNED, true)
                    putLong(KEY_OWNED_AT, System.currentTimeMillis())
                    putString(KEY_OUTCOME, "success")
                }
                onResult(PurchaseLaunch.STARTED)
            }
        }
    }

    override fun acknowledge(token: String, onResult: (Boolean) -> Unit) {
        prefs.edit { putBoolean(KEY_ACKED, true) }
        onResult(true)
    }

    override fun close() = Unit

    companion object {
        const val TEST_PRICE = "\$1.00 · test"
        private const val KEY_OWNED = "owned"
        private const val KEY_OWNED_AT = "owned_at"
        private const val KEY_ACKED = "acked"
        private const val KEY_OUTCOME = "next_outcome"
    }
}
