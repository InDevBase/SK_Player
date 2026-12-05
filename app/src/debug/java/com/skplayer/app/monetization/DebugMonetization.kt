package com.skplayer.app.monetization

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentForm
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The development implementation behind [MonetizationBridge].
 *
 * It is compiled only into the debug build type, together with the Google Mobile Ads, UMP and Play
 * Billing dependencies, so a release APK contains none of this and cannot show a demo ad, grant a
 * test entitlement or reach Google Play Billing in an unapproved state.
 */
class DebugMonetizationBridge(context: Context) : MonetizationBridge {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(
        MonetizationState(
            entitlement = Entitlement.UNKNOWN,
            checking = MonetizationConfig.billingMode != BillingMode.DISABLED,
        )
    )
    override val state: StateFlow<MonetizationState> = _state

    override val offerAvailable: Boolean = MonetizationConfig.offerAvailable

    private val adsMode: AdsMode = MonetizationConfig.adsMode
    private val billing: BillingGateway? = when (MonetizationConfig.billingMode) {
        BillingMode.FAKE -> FakeBillingGateway(appContext)
        BillingMode.LIVE -> PlayBillingGateway(appContext)
        BillingMode.DISABLED -> null
    }
    private val store = EntitlementStore(appContext)
    private val adManager = AdManager(appContext)

    private var consentInformation: ConsentInformation? = null
    private var canRequestAds = false
    private var privacyOptionsRequired = false
    private var consentRequested = false
    private var hostActivity: java.lang.ref.WeakReference<Activity>? = null

    private var started = false
    private var connected = false
    private var lastReconcileMs = 0L

    // ---------------------------------------------------------------- lifecycle

    override fun onLibraryShown(activity: Activity?) {
        if (activity != null) hostActivity = java.lang.ref.WeakReference(activity)
        if (!started) {
            started = true
            if (adsMode != AdsMode.OFF) requestConsent()
            restoreFromCache()
            if (MonetizationConfig.offerAvailable) connectBilling()
        }
        requestPrice()
    }

    override fun onForeground() {
        if (!MonetizationConfig.offerAvailable) return
        val now = System.currentTimeMillis()
        if (now - lastReconcileMs < RECONCILE_INTERVAL_MS) return
        lastReconcileMs = now
        restore()
    }

    override fun onBackground() {
        adManager.pause()
    }

    override fun requestPrice() {
        val gateway = billing ?: return
        gateway.queryPrice { price ->
            if (price != null) _state.value = _state.value.copy(price = price)
        }
    }

    override fun restore() {
        val gateway = billing ?: run {
            _state.value = _state.value.copy(entitlement = Entitlement.NONE, checking = false)
            return
        }
        _state.value = _state.value.copy(checking = true, failure = null)
        scope.launch {
            if (!connected) {
                gateway.connect { }
                connected = true
            }
            gateway.queryOwnerships { ownerships -> applyOwnerships(ownerships) }
        }
    }

    override fun startPurchase(activity: Activity) {
        val gateway = billing ?: return
        scope.launch {
            if (!connected) {
                gateway.connect { }
                connected = true
            }
            gateway.launchPurchase(activity) { result ->
                when (result) {
                    PurchaseLaunch.STARTED -> Unit
                    PurchaseLaunch.ALREADY_OWNED -> {
                        _state.value = _state.value.copy(failure = BillingFailure.ALREADY_OWNED)
                        restore()
                    }
                    PurchaseLaunch.UNAVAILABLE ->
                        _state.value = _state.value.copy(failure = BillingFailure.SERVICE_UNAVAILABLE)
                    PurchaseLaunch.FAILED ->
                        _state.value = _state.value.copy(failure = BillingFailure.DEVELOPER_ERROR)
                }
            }
        }
    }

    override fun showPrivacyOptions(activity: Activity) {
        val info = consentInformation ?: return
        if (info.privacyOptionsRequirementStatus != ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED) {
            return
        }
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error == null) canRequestAds = info.canRequestAds()
        }
    }

    override fun close() {
        adManager.destroy()
        billing?.close()
        scope.cancel()
    }

    // ---------------------------------------------------------------- consent

    private fun requestConsent() {
        if (consentRequested) return
        consentRequested = true
        val info = runCatching { UserMessagingPlatform.getConsentInformation(appContext) }.getOrNull()
        consentInformation = info
        if (info == null) {
            canRequestAds = false
            return
        }
        val params = ConsentRequestParameters.Builder().build()
        val activity = hostActivity?.get()
        if (activity == null) {
            // No activity: ask only for the information, which is enough to know whether we may
            // request ads; the form itself needs an activity and is shown on the next foreground.
            canRequestAds = info.canRequestAds()
            return
        }
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                val status = info.privacyOptionsRequirementStatus
                privacyOptionsRequired =
                    status == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                _state.value = _state.value.copy(privacyOptionsRequired = privacyOptionsRequired)
                runCatching {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        canRequestAds = formError == null && info.canRequestAds()
                        if (formError != null) canRequestAds = false
                    }
                }.onFailure { canRequestAds = false }
            },
            { canRequestAds = false },
        )
    }

    // ---------------------------------------------------------------- entitlement

    private fun restoreFromCache() {
        val cached = store.load(MonetizationConfig.PRODUCT_ID)
        if (cached != null && cached.entitlement.isAdFree) {
            _state.value = _state.value.copy(
                entitlement = Entitlement.ACTIVE,
                cached = true,
                checking = false,
            )
        }
    }

    private fun connectBilling() {
        val gateway = billing ?: return
        if (connected) return
        connected = true
        gateway.connect { }
        scope.launch { gateway.queryOwnerships { applyOwnerships(it) } }
    }

    private fun applyOwnerships(ownerships: BillingGateway.Ownerships) {
        val purchases = ownerships.purchases
        val cached = store.load(MonetizationConfig.PRODUCT_ID)
        val outcome = EntitlementPolicy.evaluate(
            productId = MonetizationConfig.PRODUCT_ID,
            purchases = purchases?.map {
                PurchaseRecord(
                    productId = it.productId,
                    token = it.token,
                    state = it.state,
                    acknowledged = it.acknowledged,
                    signatureValid = it.signatureValid,
                )
            },
            cached = cached,
            playReachable = ownerships.reachable,
            cacheVerified = cached != null,
        )

        _state.value = _state.value.copy(
            entitlement = outcome.entitlement,
            checking = false,
            cached = outcome.entitlement.isAdFree && cached != null && purchases.isNullOrEmpty(),
            failure = when {
                !ownerships.reachable -> BillingFailure.NETWORK
                else -> null
            },
        )

        // Cache only what Play actually verified.
        if (outcome.entitlement.isAdFree && purchases != null) {
            val token = purchases.firstOrNull { it.productId == MonetizationConfig.PRODUCT_ID }?.token
            if (token != null) {
                store.save(
                    CachedEntitlement(
                        entitlement = Entitlement.ACTIVE,
                        productId = MonetizationConfig.PRODUCT_ID,
                        tokenHash = EntitlementCodec.tokenHash(token),
                        verifiedAtMs = System.currentTimeMillis(),
                    )
                )
            }
        }
        if (outcome.entitlement == Entitlement.REVOKED) store.clear()

        // Acknowledgement is an obligation, not a gate: the user is ACTIVE already, and Play is
        // asked to acknowledge so the purchase is not refunded after three days.
        if (outcome.needsAcknowledge) {
            outcome.tokenToAcknowledge?.let { token -> billing?.acknowledge(token) { } }
        }
    }

    // ---------------------------------------------------------------- ads

    /** The banner decision for the current state, evaluated fresh on every composition. */
    fun bannerDecision(): AdsDecision = AdsPolicy.decide(
        AdsContext(
            mode = adsMode,
            entitlement = _state.value.entitlement,
            consentForAds = canRequestAds,
            online = NetworkState.online(appContext),
            surface = Surface.LIBRARY,
            unitId = MonetizationConfig.bannerUnitId,
            adLoadState = _state.value.adState,
        )
    )

    fun adLoaded() {
        _state.value = _state.value.copy(adState = AdLoadState.LOADED)
    }

    fun adFailed() {
        _state.value = _state.value.copy(adState = AdLoadState.FAILED)
    }

    fun adManager(): AdManager = adManager

    fun resume(): Unit = adManager.resume()

    private companion object {
        const val RECONCILE_INTERVAL_MS = 5 * 60 * 1000L
    }
}

/**
 * Creates and owns exactly one [AdView]. Every call here happens on the main thread: the SDK
 * requires it for `AdView` construction, `loadAd`, `pause`, `resume` and `destroy`, and Compose's
 * `AndroidView` factory/onRelease callbacks already run there.
 */
class AdManager(private val context: Context) {

    private var adView: AdView? = null
    private var initialised = false
    private var initFailed = false

    fun ensureInitialised(onReady: (Boolean) -> Unit) {
        if (initialised) {
            onReady(true)
            return
        }
        if (initFailed) {
            onReady(false)
            return
        }
        MobileAds.initialize(context) {
            initialised = true
            onReady(true)
        }
    }

    /**
     * Builds the anchored adaptive banner for the given width. The caller must be on the main
     * thread (Compose's AndroidView factory is).
     */
    @Suppress("DEPRECATION")
    fun newAdView(widthDp: Int, unitId: String, onLoaded: () -> Unit, onFailed: () -> Unit): AdView {
        val view = AdView(context)
        view.adUnitId = unitId
        view.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
        view.adListener = object : AdListener() {
            override fun onAdLoaded() = onLoaded()
            override fun onAdFailedToLoad(error: LoadAdError) = onFailed()
        }
        adView?.destroy()
        adView = view
        view.loadAd(AdRequest.Builder().build())
        return view
    }

    fun pause() {
        adView?.pause()
    }

    fun resume() {
        adView?.resume()
    }

    fun destroy() {
        adView?.destroy()
        adView = null
    }
}

/**
 * The Compose banner. Renders nothing at all unless [DebugMonetizationBridge.bannerDecision] says
 * an ad may be shown, so an ad-free user or an OFF build produces no view and no request.
 */
@Composable
fun BannerFor(bridge: MonetizationBridge, modifier: Modifier) {
    val impl = bridge as? DebugMonetizationBridge ?: return
    val state by bridge.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> impl.adManager().resume()
                Lifecycle.Event.ON_PAUSE -> impl.adManager().pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val decision = impl.bannerDecision()
    if (decision !is AdsDecision.Show) {
        return
    }

    // The ad slot collapses to zero height on failure: it must never reserve blank space.
    if (state.adState == AdLoadState.FAILED) return

    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(Color.Transparent)
    ) {
        AndroidView(
            factory = { viewContext ->
                impl.adManager().newAdView(
                    widthDp = (viewContext.resources.configuration.screenWidthDp),
                    unitId = decision.unitId,
                    onLoaded = { impl.adLoaded() },
                    onFailed = { impl.adFailed() },
                )
            },
            onRelease = { view: View -> (view as? AdView)?.destroy() },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}


/** The factory the main source set calls. */
object MonetizationFactory {

    fun create(context: Context): MonetizationBridge = DebugMonetizationBridge(context)

    @Composable
    fun Banner(bridge: MonetizationBridge, modifier: Modifier) = BannerFor(bridge, modifier)
}
