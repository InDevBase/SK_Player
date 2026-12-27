package com.skplayer.app.monetization

/**
 * Unified Premium entitlement for SK Player 4.2.
 *
 * One one-time, lifetime product ("Go Premium", USD 0.99 in Play Console) unlocks every
 * premium capability: the ad-free experience, StreamBoost Pro, the premium colour themes
 * (Emerald Signature, Midnight AMOLED, Royal Sapphire, Obsidian Gold — and any theme added
 * later with `premium = true`) and the advanced premium tools (gesture settings, custom
 * equalizer presets, per-video playback profiles, cache controls, app icon and diagnostics).
 *
 * This file holds the pure decision logic so it can be unit tested on the JVM exactly like
 * the rest of the policy layer.
 */

/** What the app is allowed to believe about the Premium product. */
enum class Entitlement {
    /** No answer yet (fresh install, not checked). */
    UNKNOWN,

    /** Play answered and this account owns nothing. */
    NONE,

    /** Play reports a purchase that is still being processed. Never grants. */
    PENDING,

    /** A verified, owned purchase (or its sealed offline cache). Grants everything. */
    ACTIVE,

    /** A purchase existed and Play no longer reports it (refund / chargeback). */
    REVOKED,

    /** Billing could not be reached at all and there is no cache. */
    ERROR,
}

val Entitlement.isPremium: Boolean get() = this == Entitlement.ACTIVE

enum class PurchaseState { PURCHASED, PENDING, UNSPECIFIED }

/** One purchase as reported by Google Play, reduced to what the decision needs. */
data class PurchaseRecord(
    val productId: String,
    val token: String,
    val state: PurchaseState,
    val acknowledged: Boolean,
    /** True when the record came from a verified Play response (see PlayBillingGateway). */
    val verified: Boolean,
)

/** Cached verified entitlement, bound to the purchase token hash. */
data class CachedEntitlement(
    val entitlement: Entitlement,
    val productId: String,
    val tokenHash: String,
    val verifiedAtMs: Long,
)

data class EntitlementOutcome(
    val entitlement: Entitlement,
    val needsAcknowledge: Boolean = false,
    val tokenToAcknowledge: String? = null,
) {
    val isPremium: Boolean get() = entitlement.isPremium
}

/**
 * The complete entitlement decision, pure.
 *
 * 1. A purchase is evidence only when its product id matches, its state is PURCHASED and the
 *    record is verified. PENDING / UNSPECIFIED never grant.
 * 2. A verified PURCHASED purchase is ACTIVE immediately; `needsAcknowledge` asks the caller to
 *    acknowledge it (Play refunds unacknowledged purchases after three days).
 * 3. When Play answers authoritatively and reports nothing owned, a previously cached grant is
 *    REVOKED — refunds take effect at the next successful query.
 * 4. When Play cannot answer, a cached verified purchase still grants ACTIVE: the product is
 *    lifetime, so an offline owner never loses Premium.
 * 5. A pending purchase never revokes an already active cached entitlement (that is what a
 *    duplicate purchase attempt for an owned product looks like).
 */
object EntitlementPolicy {

    fun evaluate(
        productId: String,
        purchases: List<PurchaseRecord>?,
        cached: CachedEntitlement?,
        playReachable: Boolean,
        cacheVerified: Boolean,
    ): EntitlementOutcome {
        val cache = cached?.takeIf { cacheVerified && it.productId == productId }

        if (!playReachable || purchases == null) {
            return when {
                cache?.entitlement == Entitlement.ACTIVE -> EntitlementOutcome(Entitlement.ACTIVE)
                cache != null -> EntitlementOutcome(cache.entitlement)
                else -> EntitlementOutcome(Entitlement.UNKNOWN)
            }
        }

        val owned = purchases.filter { it.productId == productId && it.verified }

        val purchased = owned.firstOrNull { it.state == PurchaseState.PURCHASED }
        if (purchased != null) {
            val ack = purchased.token
            return EntitlementOutcome(
                entitlement = Entitlement.ACTIVE,
                needsAcknowledge = !purchased.acknowledged,
                tokenToAcknowledge = if (!purchased.acknowledged) ack else null,
            )
        }

        val pending = owned.firstOrNull { it.state == PurchaseState.PENDING }
        if (pending != null) {
            if (cache?.entitlement == Entitlement.ACTIVE) return EntitlementOutcome(Entitlement.ACTIVE)
            return EntitlementOutcome(Entitlement.PENDING)
        }

        return EntitlementOutcome(
            if (cache?.entitlement == Entitlement.ACTIVE) Entitlement.REVOKED else Entitlement.NONE,
        )
    }
}

/** Everything the premium UI reads. One immutable snapshot. */
data class PremiumState(
    val entitlement: Entitlement = Entitlement.UNKNOWN,
    /** Localized price string from Google Play, e.g. "$0.99" / "0,99 €". Null until loaded. */
    val price: String? = null,
    val checking: Boolean = false,
    /** True when the active entitlement came from the offline cache while Play was unreachable. */
    val cached: Boolean = false,
    /** Human-readable result of the last purchase/restore action. */
    val message: String? = null,
) {
    val premium: Boolean get() = entitlement.isPremium

    val statusLine: String
        get() = when {
            cached && premium -> "Premium is active on this account (offline)."
            entitlement == Entitlement.ACTIVE -> "Premium is active on this account."
            entitlement == Entitlement.PENDING -> "Google Play is still confirming your payment."
            entitlement == Entitlement.REVOKED -> "No active purchase was found for this account."
            entitlement == Entitlement.NONE -> "One-time purchase. Yours for life."
            entitlement == Entitlement.ERROR -> "Google Play couldn't be reached. Check your connection."
            else -> "Checking your purchase…"
        }
}

/** The premium feature catalogue shown in the sheet and used by policy tests. */
object PremiumCatalog {
    const val PRODUCT_ID = "skplayer_premium_lifetime"
    const val DEFAULT_PRICE_USD = "$0.99"

    val benefits: List<Pair<String, String>> = listOf(
        "Ad-free experience" to "No banners or promotions anywhere in the app.",
        "StreamBoost Pro" to "Extended adaptive buffering and bounded disk cache.",
        "Emerald Signature theme" to "Signature deep-green accent with the tuned palette.",
        "Midnight AMOLED" to "True-black OLED background with a cool accent.",
        "Royal Sapphire" to "Deep sapphire accent for dark and light modes.",
        "Obsidian Gold" to "Black glass and warm gold accent.",
        "Custom gesture settings" to "Choose double-tap seek step and hold-to-speed.",
        "Custom equalizer presets" to "Save your own EQ curves and recall them.",
        "Per-video playback profiles" to "Remember speed, aspect, boost and stereo mode per video.",
        "Advanced cache controls" to "Pick the disk cache size and clear it.",
        "App icon customization" to "Choose your launcher icon.",
        "Advanced diagnostics" to "Live playback and stream telemetry.",
    )
}
