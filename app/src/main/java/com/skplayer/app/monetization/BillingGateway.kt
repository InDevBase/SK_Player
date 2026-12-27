package com.skplayer.app.monetization

/** Outcome of asking the store to start the purchase flow. */
enum class PurchaseLaunch { STARTED, UNAVAILABLE, ALREADY_OWNED, FAILED }

/**
 * The seam between the entitlement logic and Google Play Billing.
 *
 * The decision logic (`EntitlementPolicy`) and the UI depend only on this interface, so they
 * are JVM-testable and the billing client stays in one file.
 */
interface BillingGateway {

    enum class Connection { READY, UNAVAILABLE, OFFLINE, ERROR }

    data class Owned(
        val productId: String,
        val token: String,
        val state: PurchaseState,
        val acknowledged: Boolean,
        val verified: Boolean,
    )

    /** `purchases == null` means the provider could not answer (not "owns nothing"). */
    data class Ownerships(val reachable: Boolean, val purchases: List<Owned>?)

    fun connect(onResult: (Connection) -> Unit)

    fun queryOwnerships(onResult: (Ownerships) -> Unit)

    /** Localized price from the store, or null when unknown. Never a hard-coded number. */
    fun queryPrice(onResult: (String?) -> Unit)

    fun launchPurchase(activity: android.app.Activity, onResult: (PurchaseLaunch) -> Unit)

    fun acknowledge(token: String, onResult: (Boolean) -> Unit)

    fun close()
}
