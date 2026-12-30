package com.skplayer.app.monetization

import android.app.Activity
import android.app.Application
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.*
import com.skplayer.app.BuildConfig
import com.skplayer.app.playback.PremiumEntitlement
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import kotlinx.coroutines.*

object MonetizationConfig {
    const val PRODUCT_ID = "skplayer_ad_free_lifetime"
}

class PlayerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Premium.init(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.skplayer.app.ui.ThumbnailCache.trimForMemoryLevel(level)
    }
}

/** One process client. Only a successful, current inventory query can replace sealed ownership. */
object Premium {
    private const val SKU = MonetizationConfig.PRODUCT_ID
    private const val OK = BillingClient.BillingResponseCode.OK
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var client: BillingClient
    private lateinit var app: Application
    private lateinit var store: EntitlementStore
    private var connecting = false
    private var initialized = false
    private var generation = 0
    private var product by mutableStateOf<ProductDetails?>(null)
    private var verified: CachedEntitlement? = null
    private var owned by mutableStateOf(false)
    private var canBuy by mutableStateOf(false)
    var message by mutableStateOf("Checking Google Play…")
        private set
    var ownerNotice by mutableStateOf("")
        private set
    val price get() = product?.oneTimePurchaseOfferDetails?.formattedPrice
    val available get() = canBuy && price != null && !owned
    private val key by lazy {
        runCatching {
            KeyFactory.getInstance("RSA").generatePublic(
                X509EncodedKeySpec(Base64.decode(BuildConfig.PLAY_PUBLIC_KEY, Base64.DEFAULT))
            )
        }.getOrNull()
    }

    fun init(application: Application) {
        app = application
        store = EntitlementStore(app)
        PremiumEntitlement.installSource { owned }
        PremiumEntitlement.notifyChanged(app)
        scope.launch {
            verified = withContext(Dispatchers.IO) { store.load(SKU) }
            updateOwned(verified?.entitlement == Entitlement.ACTIVE)
            client = BillingClient.newBuilder(app)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .setListener { _, _ -> scope.launch { refresh() } }
                .build()
            initialized = true
            refresh()
        }
    }

    private fun updateOwned(active: Boolean) {
        owned = active
        if (::app.isInitialized) {
            PremiumEntitlement.notifyChanged(app)
        } else {
            PremiumEntitlement.notifyChanged()
        }
    }

    fun refresh() {
        if (!initialized || connecting) return
        canBuy = false
        message = "Checking Google Play…"
        ownerNotice = ""
        if (client.isReady) return query()
        connecting = true
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connecting = false
                if (result.responseCode == OK) query() else offline()
            }
            override fun onBillingServiceDisconnected() {
                connecting = false
                offline()
            }
        })
    }

    private fun offline() {
        generation++
        canBuy = false
        product = null
        message = "Google Play unavailable. Try restoring again when connected."
        ownerNotice = message
    }

    private fun query() {
        val request = ++generation
        product = null
        val item = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(SKU).setProductType(BillingClient.ProductType.INAPP).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(item)).build()) { result, details ->
            scope.launch {
                if (request == generation && result.responseCode == OK) {
                    product = details.productDetailsList.singleOrNull { it.productId == SKU }
                }
            }
        }
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            scope.launch {
                if (request != generation) return@launch
                if (result.responseCode != OK) return@launch offline()
                val records = withContext(Dispatchers.IO) {
                    purchases.filter { SKU in it.products }.map { it.record() }
                }
                if (request != generation) return@launch
                val outcome = EntitlementPolicy.evaluate(SKU, records, verified, true, verified != null)
                updateOwned(outcome.isAdFree)
                canBuy = key != null && records.isEmpty()
                message = when {
                    owned -> "Lifetime Premium active"
                    key == null -> "Purchase verification unavailable in this build."
                    outcome.entitlement == Entitlement.PENDING -> "Payment pending in Google Play."
                    records.isNotEmpty() -> "Purchase could not be verified."
                    else -> "No active purchase found."
                }
                if (!owned) {
                    verified = null
                    store.clear()
                    if (LauncherIcon.emerald(app)) LauncherIcon.select(app, false)
                    return@launch
                }
                val record = records.firstOrNull { it.signatureValid && it.state == PurchaseState.PURCHASED } ?: return@launch
                outcome.tokenToAcknowledge?.let { acknowledge(it, request, 0) }
                val entry = CachedEntitlement(Entitlement.ACTIVE, SKU, EntitlementCodec.tokenHash(record.token), System.currentTimeMillis())
                verified = entry
                val payload = EntitlementCodec.encode(entry)
                val sealed = withContext(Dispatchers.IO) { store.sealEntry(payload) }
                if (request == generation && sealed != null) store.saveSealed(sealed)
            }
        }
    }

    private fun Purchase.record(): PurchaseRecord {
        val valid = packageName == app.packageName && purchaseToken.isNotBlank() &&
            validPlaySignature(key, originalJson, signature)
        val state = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> PurchaseState.PURCHASED
            Purchase.PurchaseState.PENDING -> PurchaseState.PENDING
            else -> PurchaseState.UNSPECIFIED
        }
        return PurchaseRecord(SKU, purchaseToken, state, isAcknowledged, valid)
    }

    private fun acknowledge(token: String, request: Int, attempt: Int) {
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()
        client.acknowledgePurchase(params) { result ->
            if (result.responseCode != OK) scope.launch {
                delay(2000L shl attempt)
                if (request != generation) return@launch
                if (attempt < 2) acknowledge(token, request, attempt + 1)
                else ownerNotice = "Confirmation pending. Restore purchases to retry."
            }
        }
    }

    fun buy(activity: Activity) {
        val details = product ?: return
        if (!available || !client.isReady || activity.isFinishing) return
        val item = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).apply {
            details.oneTimePurchaseOfferDetails?.offerToken?.let { setOfferToken(it) }
        }.build()
        canBuy = false
        val result = client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item)).build())
        if (result.responseCode != OK) refresh()
    }
}
