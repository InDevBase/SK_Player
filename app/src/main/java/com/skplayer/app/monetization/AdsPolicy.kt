package com.skplayer.app.monetization

/**
 * Advertising mode.
 *
 * Only [TEST] and [LIVE] can ever request an ad, and only [LIVE] is allowed to use production
 * inventory. [AdsModeResolver] is the single place that decides which of the three a build may use.
 */
enum class AdsMode { OFF, TEST, LIVE }

/**
 * Why the banner is not shown. Kept explicit so the UI (and the tests) never have to guess, and so
 * a support question ("why is there no ad?") has an answer in the log.
 */
enum class AdsHiddenReason {
    MODE_OFF,
    AD_FREE,
    NO_CONSENT,
    OFFLINE,
    NOT_LIBRARY_ROUTE,
    LOADING,
    FAILED,
    SDK_UNAVAILABLE,
}

/** The banner decision. `Show` carries the ad unit that may be requested. */
sealed interface AdsDecision {
    data class Show(val unitId: String) : AdsDecision
    data class Hidden(val reason: AdsHiddenReason) : AdsDecision
}

/** Where the app currently is; the banner is legal only on the library root. */
enum class Surface { LIBRARY, PLAYER, OTHER }

/** Everything [AdsPolicy] needs; all of it is observable without an Android dependency. */
data class AdsContext(
    val mode: AdsMode,
    val entitlement: Entitlement,
    val consentForAds: Boolean,
    val online: Boolean,
    val surface: Surface,
    val unitId: String,
    val adLoadState: AdLoadState,
)

/** Loading state of the banner itself. */
enum class AdLoadState { IDLE, LOADED, FAILED }

/**
 * The only place that decides whether an ad may be requested.
 *
 * Order matters: mode, then entitlement, then consent, then connectivity, then route, then the
 * unit id. A user with an active entitlement is rejected at step two, before any SDK call, so an
 * ad-free session performs no ad request at all.
 */
object AdsPolicy {

    fun decide(context: AdsContext): AdsDecision = when {
        context.mode == AdsMode.OFF -> AdsDecision.Hidden(AdsHiddenReason.MODE_OFF)
        context.entitlement.isAdFree -> AdsDecision.Hidden(AdsHiddenReason.AD_FREE)
        !context.consentForAds -> AdsDecision.Hidden(AdsHiddenReason.NO_CONSENT)
        !context.online -> AdsDecision.Hidden(AdsHiddenReason.OFFLINE)
        context.surface != Surface.LIBRARY -> AdsDecision.Hidden(AdsHiddenReason.NOT_LIBRARY_ROUTE)
        context.unitId.isBlank() -> AdsDecision.Hidden(AdsHiddenReason.SDK_UNAVAILABLE)
        else -> AdsDecision.Show(context.unitId)
    }

    /**
     * True when a *new* ad request is allowed for this state. `LOADED` means the SDK already has a
     * creative on screen; requesting again would be a duplicate.
     */
    fun shouldRequest(context: AdsContext): Boolean =
        decide(context) is AdsDecision.Show && context.adLoadState != AdLoadState.LOADED
}

/**
 * Resolves the mode a build is allowed to run.
 *
 * The rules exist because a wrong answer here is expensive: shipping demo inventory to production
 * risks the AdMob account, and shipping a request while ads are meant to be off breaks the promise
 * to the user. Every illegal combination fails closed to [AdsMode.OFF].
 */
object AdsModeResolver {

    /**
     * The only demo publisher id Google publishes; anything under it is test inventory.
     *
     * Only the prefix lives in main - the concrete demo app id and ad unit are configured by the
     * debug build type (manifest + BuildConfig) and asserted by tests, so no demo inventory string
     * exists in code that a release build could ever compile.
     */
    const val DEMO_PUBLISHER_PREFIX = "ca-app-pub-3940256099942544"

    fun isDemoId(id: String): Boolean =
        id.isNotBlank() && id.startsWith(DEMO_PUBLISHER_PREFIX)

    /**
     * @param buildIsDebug true for the development build type.
     * @param requested the mode compiled into the build.
     * @param appId the AdMob application id compiled into the build ("" when absent).
     * @param unitId the banner unit compiled into the build ("" when absent).
     * @param appIdInManifest whether the build actually declared an AdMob application id.
     */
    fun resolve(
        buildIsDebug: Boolean,
        requested: AdsMode,
        appId: String,
        unitId: String,
        appIdInManifest: Boolean,
    ): AdsMode {
        if (requested == AdsMode.OFF) return AdsMode.OFF
        if (unitId.isBlank() || appId.isBlank() || !appIdInManifest) return AdsMode.OFF

        return if (buildIsDebug) {
            // A debug build may ask for LIVE, but it must never carry production traffic: the
            // build is not reviewed, not signed for release and usually on a test device.
            if (requested == AdsMode.LIVE && !isDemoId(appId) && !isDemoId(unitId)) AdsMode.TEST
            else AdsMode.TEST
        } else {
            // Release: demo inventory is refused, real inventory is allowed.
            if (isDemoId(appId) || isDemoId(unitId)) AdsMode.OFF else AdsMode.LIVE
        }
    }
}
