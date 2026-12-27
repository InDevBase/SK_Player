package com.skplayer.app.monetization

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.MessageDigest

/**
 * Single coordinator for the unified Premium entitlement.
 *
 * Owns the [PlayBillingGateway], the sealed offline cache and the observable [PremiumState].
 * Every UI surface (Appearance themes, StreamBoost Pro, the premium tools, the Premium sheet)
 * reads this one state, so they can never disagree about whether Premium is active.
 */
class PremiumManager private constructor(appContext: Context) {

    private val app = appContext.applicationContext
    private val store = PremiumStore(app)
    private val gateway = PlayBillingGateway(app)

    private val _state = MutableStateFlow(PremiumState())
    val state: StateFlow<PremiumState> = _state.asStateFlow()

    private var lastRefreshAtMs = 0L
    @Volatile
    private var pendingForcedRefresh = false

    init {
        gateway.setOnPurchaseUpdated { refresh(force = true) }
        // Seed from the sealed cache so a lifetime owner keeps Premium offline and at launch.
        val cached = runCatching { store.migrateLegacy() ?: store.load() }.getOrNull()
        val cachedPrice = runCatching { store.price() }.getOrNull()
        _state.value = PremiumState(
            entitlement = cached?.entitlement ?: Entitlement.UNKNOWN,
            price = cachedPrice,
            cached = cached?.entitlement?.isPremium == true,
        )
    }

    /** Reconciles ownership with Google Play and loads the localized price. */
    fun refresh(force: Boolean = false) {
        if (_state.value.checking) {
            // A forced refresh (purchase completed / restore tapped) must not be lost while a
            // resume-driven check is still in flight: retry it right after the throttle window.
            if (force) pendingForcedRefresh = true
            return
        }
        // Throttle repeated resume-driven refreshes so returning to the app does not reconnect
        // to Play Billing on every lifecycle transition (low-end device / battery friendly).
        // Forced refreshes (purchase, restore) are never dropped.
        val now = System.currentTimeMillis()
        if (!force && now - lastRefreshAtMs < REFRESH_MIN_INTERVAL_MS) return
        lastRefreshAtMs = now
        _state.update { it.copy(checking = true) }
        gateway.connect { connection ->
            if (connection != BillingGateway.Connection.READY) {
                pendingForcedRefresh = false
                val cached = runCatching { store.load() }.getOrNull()
                _state.update {
                    it.copy(
                        checking = false,
                        entitlement = cached?.entitlement ?: it.entitlement.takeIf { e -> e != Entitlement.UNKNOWN }
                            ?: Entitlement.ERROR,
                        cached = cached?.entitlement?.isPremium == true,
                        message = if (cached?.entitlement?.isPremium == true) null else "Google Play isn't available right now.",
                    )
                }
                return@connect
            }
            gateway.queryPrice { price ->
                _state.update { it.copy(price = price ?: it.price) }
                price?.let { runCatching { store.savePrice(it) } }
            }
            gateway.queryOwnerships { ownerships ->
                val cached = runCatching { store.load() }.getOrNull()
                val records = ownerships.purchases?.map {
                    PurchaseRecord(
                        productId = it.productId,
                        token = it.token,
                        state = it.state,
                        acknowledged = it.acknowledged,
                        verified = it.verified,
                    )
                }
                val outcome = EntitlementPolicy.evaluate(
                    productId = PremiumCatalog.PRODUCT_ID,
                    purchases = records,
                    cached = cached,
                    playReachable = ownerships.reachable,
                    cacheVerified = cached != null,
                )
                applyOutcome(outcome, records)
            }
        }
    }

    private fun applyOutcome(outcome: EntitlementOutcome, records: List<PurchaseRecord>?) {
        when (outcome.entitlement) {
            Entitlement.ACTIVE -> {
                val record = records?.firstOrNull {
                    it.productId == PremiumCatalog.PRODUCT_ID && it.state == PurchaseState.PURCHASED
                }
                if (record != null) {
                    runCatching {
                        store.save(
                            CachedEntitlement(
                                entitlement = Entitlement.ACTIVE,
                                productId = PremiumCatalog.PRODUCT_ID,
                                tokenHash = tokenHash(record.token),
                                verifiedAtMs = System.currentTimeMillis(),
                            ),
                        )
                    }
                    if (outcome.needsAcknowledge) {
                        outcome.tokenToAcknowledge?.let { token ->
                            gateway.acknowledge(token) { ok ->
                                _state.update { s ->
                                    s.copy(message = if (ok) "Premium is active on this account." else "Premium is active.")
                                }
                                if (!ok) refresh(force = true)
                            }
                        }
                    }
                }
                _state.update {
                    it.copy(
                        checking = false,
                        entitlement = Entitlement.ACTIVE,
                        cached = record == null,
                        message = it.message ?: "Premium is active on this account.",
                    )
                }
            }
            Entitlement.REVOKED -> {
                runCatching { store.clear() }
                // Refund / account switch: every Premium surface must leave the paid state.
                // Reset the launcher icon too, not only the in-app theme/tools.
                runCatching {
                    if (PremiumFeaturePrefs(app).iconVariant != "classic") {
                        AppIconManager.apply(app, "classic")
                    }
                }
                _state.update {
                    it.copy(
                        checking = false,
                        entitlement = Entitlement.REVOKED,
                        cached = false,
                        message = "No active purchase was found for this account.",
                    )
                }
            }
            else -> _state.update {
                it.copy(checking = false, entitlement = outcome.entitlement, cached = false)
            }
        }
        // A forced refresh requested while this check was running now gets to run.
        if (pendingForcedRefresh) {
            pendingForcedRefresh = false
            refresh(force = true)
        }
    }

    /** Starts the Play purchase flow for the one-time Premium product. */
    fun purchase(activity: Activity) {
        _state.update { it.copy(message = null) }
        gateway.connect { connection ->
            if (connection != BillingGateway.Connection.READY) {
                _state.update { it.copy(message = "Google Play isn't available on this device.") }
                return@connect
            }
            gateway.queryPrice { price ->
                _state.update { it.copy(price = price ?: it.price) }
                gateway.launchPurchase(activity) { result ->
                    val message = when (result) {
                        PurchaseLaunch.STARTED -> "Complete the purchase in Google Play."
                        PurchaseLaunch.ALREADY_OWNED -> "You already own Premium — restoring it now."
                        PurchaseLaunch.UNAVAILABLE -> "The Premium purchase isn't available right now."
                        PurchaseLaunch.FAILED -> "The purchase couldn't be started. Please try again."
                    }
                    _state.update { it.copy(message = message) }
                    if (result == PurchaseLaunch.ALREADY_OWNED) refresh(force = true)
                }
            }
        }
    }

    /** The "Restore purchase" action. */
    fun restore() {
        _state.update { it.copy(message = null) }
        refresh(force = true)
    }

    companion object {
        /** Minimum spacing between Play reconciliation attempts. */
        private const val REFRESH_MIN_INTERVAL_MS = 15_000L

        @Volatile
        private var instance: PremiumManager? = null

        fun get(context: Context): PremiumManager =
            instance ?: synchronized(this) {
                instance ?: PremiumManager(context.applicationContext).also { instance = it }
            }

        /** Stable, non-reversible identity for a purchase token (never stores the token itself). */
        fun tokenHash(token: String): String {
            if (token.isEmpty()) return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(32)
        }
    }
}
