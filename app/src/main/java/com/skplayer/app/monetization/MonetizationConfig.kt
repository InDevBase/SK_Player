package com.skplayer.app.monetization

import com.skplayer.app.BuildConfig

/**
 * The single source of truth for monetization settings.
 *
 * Nothing else in the app reads `BuildConfig` for ads or billing. The two modes are *resolved*
 * rather than trusted: [AdsModeResolver] refuses illegal combinations, and [billingMode] collapses
 * to [BillingMode.DISABLED] whenever the build cannot legally transact.
 */
object MonetizationConfig {

    /** One-time, non-consumable. Never consumed; only ever acknowledged. */
    const val PRODUCT_ID = "skplayer_ad_free_lifetime"

    val buildIsDebug: Boolean = BuildConfig.DEBUG

    val requestedAdsMode: AdsMode = runCatching { AdsMode.valueOf(BuildConfig.ADS_MODE) }
        .getOrDefault(AdsMode.OFF)

    val appId: String = BuildConfig.ADMOB_APP_ID
    val bannerUnitId: String = BuildConfig.ADMOB_BANNER_UNIT_ID

    /**
     * Whether this build declares an AdMob application id in its manifest. Only the debug build
     * does; the release build does not link the SDK at all, so there is nothing to initialise and
     * no id to get wrong.
     */
    val appIdDeclared: Boolean = buildIsDebug && appId.isNotBlank()

    val adsMode: AdsMode = AdsModeResolver.resolve(
        buildIsDebug = buildIsDebug,
        requested = requestedAdsMode,
        appId = appId,
        unitId = bannerUnitId,
        appIdInManifest = appIdDeclared,
    )

    val billingMode: BillingMode = runCatching { BillingMode.valueOf(BuildConfig.BILLING_MODE) }
        .getOrDefault(BillingMode.DISABLED)
        .let { if (buildIsDebug) it else BillingMode.DISABLED }

    /**
     * True when the Go Ad-Free entry point may be shown.
     *
     * Requirement: the purchase option stays unavailable in builds that cannot transact. A release
     * build with billing disabled therefore shows no "Go Ad-Free" row at all rather than a button
     * that fails when tapped.
     */
    val offerAvailable: Boolean = billingMode != BillingMode.DISABLED

    /** True when anything at all may do work: no point starting SDKs otherwise. */
    val active: Boolean = adsMode != AdsMode.OFF || offerAvailable
}

/** Billing availability for this build. */
enum class BillingMode {
    /** No billing code is reachable (production default). */
    DISABLED,

    /** Development: the fake provider. Cannot reach Google Play. */
    FAKE,

    /** Production: Play Billing. Requires the Play-listed identity and an active product. */
    LIVE,
}

/** The humans-readable strings for billing outcomes; no raw error codes in the UI. */
enum class BillingFailure {
    SERVICE_UNAVAILABLE,
    NETWORK,
    USER_CANCELLED,
    ITEM_UNAVAILABLE,
    ALREADY_OWNED,
    DEVELOPER_ERROR,
    UNKNOWN,
}

object BillingMessages {

    /** Short, actionable sentence for each failure. Never empty, never a raw code. */
    fun message(failure: BillingFailure): String = when (failure) {
        BillingFailure.SERVICE_UNAVAILABLE ->
            "Google Play isn't available on this device, so the purchase can't be completed."
        BillingFailure.NETWORK ->
            "No connection to Google Play. Check your internet and try again."
        BillingFailure.USER_CANCELLED ->
            "Purchase cancelled. You can try again any time."
        BillingFailure.ITEM_UNAVAILABLE ->
            "The Ad-Free purchase isn't available right now. Please try again later."
        BillingFailure.ALREADY_OWNED ->
            "You already own Ad-Free. Restore purchase to apply it to this account."
        BillingFailure.DEVELOPER_ERROR ->
            "The purchase couldn't be started. Please try again later."
        BillingFailure.UNKNOWN ->
            "The purchase couldn't be completed. Please try again."
    }

    /** Copy for the transient states, so the sheet never renders a blank line. */
    fun statusLine(entitlement: Entitlement): String = when (entitlement) {
        Entitlement.ACTIVE -> "Ad-Free is active on this account."
        Entitlement.PENDING -> "Google Play is still confirming your payment."
        Entitlement.REVOKED -> "No active purchase was found for this account."
        Entitlement.NONE -> "Remove the banner with a one-time purchase."
        Entitlement.ERROR -> "Google Play couldn't be reached. Check your connection."
        Entitlement.UNKNOWN -> "Checking your purchase…"
    }
}
