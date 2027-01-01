package com.skplayer.app.monetization

/**
 * What the app is allowed to believe about the Ad-Free product.
 *
 * Only [ACTIVE] suppresses advertising. Every other value keeps the banner eligible, because the
 * cost of showing an ad to a paying user (a refund request) is bounded, while the cost of granting a
 * product nobody bought is not.
 */
enum class Entitlement {
    /** No answer yet: still checking, or Play could not be reached on a fresh install. */
    UNKNOWN,

    /** Checked and there is no purchase for this account. */
    NONE,

    /** Google Play reports a purchase that is still being processed. */
    PENDING,

    /** A verified, owned purchase. */
    ACTIVE,

    /** A purchase existed and Play no longer reports it (refund, chargeback, cancellation). */
    REVOKED,

    /** The billing service could not be used at all. */
    ERROR,
}

/** True only for a verified purchase; used by the ad policy and by the UI. */
val Entitlement.isAdFree: Boolean
    get() = this == Entitlement.ACTIVE

/** Purchase states that matter to entitlement decisions (mirrors Play's own enum semantics). */
enum class PurchaseState { PURCHASED, PENDING, UNSPECIFIED }

/**
 * One purchase as reported by Google Play, already reduced to what the decision needs.
 *
 * [signatureValid] is the result of verifying Play's signature over the purchase JSON; a record with
 * `false` is never evidence of anything.
 */
data class PurchaseRecord(
    val productId: String,
    val token: String,
    val state: PurchaseState,
    val acknowledged: Boolean,
    val signatureValid: Boolean,
)

/**
 * The cached Verified entitlement, as decoded from storage.
 *
 * A cache entry only exists after a Play-reported purchase was verified; [tokenHash] binds it to the
 * exact purchase token and the storage layer additionally seals it (see `EntitlementStore`). It is
 * advisory: whenever Play answers authoritatively, the answer wins.
 */
data class CachedEntitlement(
    val entitlement: Entitlement,
    val productId: String,
    val tokenHash: String,
    val verifiedAtMs: Long,
)

/** Result of an evaluation, including the follow-up obligation Play imposes. */
data class EntitlementOutcome(
    val entitlement: Entitlement,
    val needsAcknowledge: Boolean = false,
    val tokenToAcknowledge: String? = null,
) {
    val isAdFree: Boolean get() = entitlement.isAdFree
}

/**
 * The complete entitlement decision, as a pure function.
 *
 * Rules (each is a test in `EntitlementPolicyTest`, named after the ACL row it proves):
 *
 * 1. A purchase is evidence only when its product id matches, its state is PURCHASED and Play's
 *    signature over it verifies.
 * 2. PENDING never grants. UNSPECIFIED never grants.
 * 3. Acknowledgement is an obligation, not a gate: a verified PURCHASED purchase is ACTIVE
 *    immediately and `needsAcknowledge` asks the caller to acknowledge it (Play refunds after three
 *    days, so the caller retries until it succeeds). This is one rule in every document.
 * 4. When Play answers authoritatively and the product is absent, the state is REVOKED — a refund
 *    takes effect at the next successful query.
 * 5. When Play cannot answer, a sealed cache of a previously verified purchase still grants ACTIVE
 *    indefinitely: the product is a lifetime purchase, so an offline user must not lose it. A cache
 *    entry is never used unless [cacheVerified] is true.
 * 6. A cache entry is never consulted to *upgrade* a state that Play reported as pending.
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

        // Play could not be asked (no service, no network, transport error).
        if (!playReachable || purchases == null) {
            return when {
                cache?.entitlement == Entitlement.ACTIVE ->
                    EntitlementOutcome(Entitlement.ACTIVE)
                cache != null ->
                    EntitlementOutcome(cache.entitlement)
                else ->
                    EntitlementOutcome(Entitlement.UNKNOWN)
            }
        }

        val owned = purchases.filter { it.productId == productId && it.signatureValid }

        val purchased = owned.firstOrNull { it.state == PurchaseState.PURCHASED }
        if (purchased != null) {
            return EntitlementOutcome(
                entitlement = Entitlement.ACTIVE,
                needsAcknowledge = !purchased.acknowledged,
                tokenToAcknowledge = purchased.token.takeIf { !purchased.acknowledged },
            )
        }

        val pending = owned.firstOrNull { it.state == PurchaseState.PENDING }
        if (pending != null) {
            // A stale pending record for the SAME already-verified purchase token must not take
            // the product away; a different account's new pending purchase token must NEVER inherit
            // another account's cached ACTIVE state (SEC-05).
            if (cache?.entitlement == Entitlement.ACTIVE &&
                EntitlementCodec.tokenHash(pending.token) == cache.tokenHash
            ) {
                return EntitlementOutcome(Entitlement.ACTIVE)
            }
            return EntitlementOutcome(Entitlement.PENDING)
        }

        // Play answered and reports nothing owned: authoritative, so a previous grant is revoked.
        return EntitlementOutcome(if (cache?.entitlement == Entitlement.ACTIVE) Entitlement.REVOKED else Entitlement.NONE)
    }
}
