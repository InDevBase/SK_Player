package com.skplayer.app.monetization

/**
 * The seam between the entitlement logic and whichever billing provider a build uses.
 *
 * The real Play implementation and the development provider both implement it, and both live in the
 * debug source set; the release build type compiles neither. Nothing above this interface knows about
 * `BillingClient`, which is what lets `EntitlementPolicy` and the ACL table be tested on the JVM.
 */
interface BillingGateway {

    /** Human readable result of a connection attempt. */
    enum class Connection { READY, UNAVAILABLE, OFFLINE, ERROR }

    /** One purchase as reported by the provider, reduced to what the decision needs. */
    data class Owned(
        val productId: String,
        val token: String,
        val state: PurchaseState,
        val acknowledged: Boolean,
        val signatureValid: Boolean,
    )

    /** Result of asking for ownership. Null list = the provider could not answer (not "owns nothing"). */
    data class Ownerships(val reachable: Boolean, val purchases: List<Owned>?)

    fun connect(onResult: (Connection) -> Unit)

    fun queryOwnerships(onResult: (Ownerships) -> Unit)

    /** Localized price from the store, or null when unknown. Never a constant. */
    fun queryPrice(onResult: (String?) -> Unit)

    fun launchPurchase(activity: android.app.Activity, onResult: (PurchaseLaunch) -> Unit)

    fun acknowledge(token: String, onResult: (Boolean) -> Unit)

    fun close()
}

/** Outcome of asking the store to start the purchase flow. */
enum class PurchaseLaunch { STARTED, UNAVAILABLE, ALREADY_OWNED, FAILED }
