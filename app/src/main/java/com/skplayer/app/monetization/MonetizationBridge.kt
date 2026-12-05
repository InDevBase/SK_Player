package com.skplayer.app.monetization

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/**
 * Exactly what the UI is allowed to know about monetization.
 *
 * The library screen talks to this interface only. Every implementation detail — the ad SDK, the
 * consent SDK, Play Billing, the fake provider, the keystore seal — lives behind it in a build-type
 * source set, so the release build type can ship a no-op implementation and no SDK at all.
 */
interface MonetizationBridge {

    /** Whether the Go Ad-Free entry point is shown (false when this build cannot transact). */
    val offerAvailable: Boolean

    val state: StateFlow<MonetizationState>

    /**
     * The library became visible: start consent, billing reconciliation and the banner once.
     * The activity is passed in (never stored statically) so consent forms can be shown.
     */
    fun onLibraryShown(activity: android.app.Activity?)

    /** The app came to the foreground: reconcile ownership with Play (throttled inside). */
    fun onForeground()

    /** The app went to the background: pause ad refresh. */
    fun onBackground()

    /** Ask Play for the localized price again (cheap; called when the sheet opens). */
    fun requestPrice()

    /** Re-query ownership and re-apply it. Also used by the "Restore purchase" row. */
    fun restore()

    fun startPurchase(activity: Activity)

    fun showPrivacyOptions(activity: Activity)

    /** Release everything; called when the library leaves composition for good. */
    fun close()
}

/**
 * Everything the monetization UI renders from. One immutable snapshot, so the sheet and the banner
 * can never disagree about whether the user is ad-free.
 */
data class MonetizationState(
    val entitlement: Entitlement = Entitlement.UNKNOWN,
    val adState: AdLoadState = AdLoadState.IDLE,
    val price: String? = null,
    val failure: BillingFailure? = null,
    val checking: Boolean = false,
    val privacyOptionsRequired: Boolean = false,
    /** True when the entitlement came from the sealed cache while Play was unreachable. */
    val cached: Boolean = false,
) {
    val adFree: Boolean get() = entitlement.isAdFree

    /** The sheet's primary line; never blank. */
    val statusLine: String get() = when {
        cached && entitlement.isAdFree -> "Ad-Free is active on this account (offline)."
        else -> BillingMessages.statusLine(entitlement)
    }
}

/**
 * The per-build-type factory. Declared here as a contract only: `src/debug` supplies the real
 * implementation (ad SDK + UMP + billing/fake provider) and `src/release` supplies a no-op one, so
 * the release APK contains neither SDK.
 *
 * Main-source code calls `MonetizationFactory.create(context)` and `MonetizationFactory.Banner(...)`.
 */
// Implemented as a plain `object MonetizationFactory` in
// app/src/debug/java/com/skplayer/app/monetization/MonetizationFactory.kt (real) and
// app/src/release/java/com/skplayer/app/monetization/MonetizationFactory.kt (no-op), so each build
// type compiles its own implementation and the release APK links no SDK.

/** A bridge that does nothing, used by builds without monetization. */
object NoOpMonetizationBridge : MonetizationBridge {
    override val offerAvailable: Boolean = false
    override val state: StateFlow<MonetizationState> =
        kotlinx.coroutines.flow.MutableStateFlow(MonetizationState(entitlement = Entitlement.NONE))
    override fun onLibraryShown(activity: android.app.Activity?) = Unit
    override fun onForeground() = Unit
    override fun onBackground() = Unit
    override fun requestPrice() = Unit
    override fun restore() = Unit
    override fun startPurchase(activity: Activity) = Unit
    override fun showPrivacyOptions(activity: Activity) = Unit
    override fun close() = Unit
}

/** Builds the [AdsContext] for the current state; shared by both implementations. */
fun MonetizationState.adsContext(surface: Surface, online: Boolean, consent: Boolean): AdsContext =
    AdsContext(
        mode = MonetizationConfig.adsMode,
        entitlement = entitlement,
        consentForAds = consent,
        online = online,
        surface = surface,
        unitId = MonetizationConfig.bannerUnitId,
        adLoadState = adState,
    )

/** Marker used by the tests to prove the release source set can never reach the debug provider. */
object MonetizationBuildType {
    const val DEBUG_IMPLEMENTATION = false
}

