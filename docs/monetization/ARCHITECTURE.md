# Monetization architecture

Companion to `MASTER_PLAN_V1.md`. This file defines **what will be built, where, and why**, with the
exact integration points that exist in the RC1 tree today.

---

## 1. Package layout

New code lives in one package with four sub-packages, plus debug-only sources:

```
app/src/main/java/com/skplayer/app/monetization/
├── config/
│   ├── AdsMode.kt                 enum OFF / TEST / LIVE
│   ├── MonetizationConfig.kt      the single source of truth (IDs, modes, flags)
│   └── AdsModeResolver.kt         pure: (buildIsDebug, requested, appId, unitId) -> AdsMode
├── ads/
│   ├── AdsPolicy.kt               pure: (mode, entitlement, consent, online, route) -> AdsDecision
│   ├── BannerSlot.kt              Compose: AndroidView(AdView) + lifecycle + destroy
│   └── AdManager.kt               init / load / pause / resume / destroy, one AdView per host
├── consent/
│   └── ConsentManager.kt          UMP wrapper: status, canRequestAds, privacy options
├── billing/
│   ├── BillingGateway.kt          interface: connect, queryProducts, launch, queryPurchases, acknowledge
│   ├── PlayBillingGateway.kt      PBL 9.1.0 implementation
│   ├── BillingState.kt            sealed state for the UI
│   └── BillingMessages.kt         pure: BillingResponseCode -> user-visible sentence
├── entitlement/
│   ├── Entitlement.kt             enum UNKNOWN / NONE / PENDING / ACTIVE / REVOKED / ERROR
│   ├── EntitlementPolicy.kt       pure: purchases + cache -> Entitlement
│   ├── EntitlementStore.kt        SharedPreferences cache (hashed token, timestamps, state)
│   └── PurchaseVerifier.kt        RSA signature check against the Play public key
└── ui/
    ├── GoAdFreeSheet.kt           the Settings section + sheet
    └── MonetizationStatus.kt      small state holder shared by the sheet and the banner

app/src/debug/java/com/skplayer/app/monetization/debug/
└── FakeBillingGateway.kt          debug source set only (see §8)
```

`app/src/main` never references `FakeBillingGateway`; the debug flavour swaps the gateway through a
provider function whose release implementation throws.

## 2. Configuration object

```kotlin
object MonetizationConfig {
    // Set by Gradle BuildConfig fields; empty in release unless the owner supplies real IDs.
    val appId: String        = BuildConfig.ADMOB_APP_ID
    val bannerUnitId: String = BuildConfig.ADMOB_BANNER_UNIT_ID
    val requestedAdsMode: AdsMode = AdsMode.valueOf(BuildConfig.ADS_MODE)   // "OFF" | "TEST" | "LIVE"
    val requestedBillingMode: BillingMode = BillingMode.valueOf(BuildConfig.BILLING_MODE)

    const val PRODUCT_ID = "skplayer_ad_free_lifetime"

    // Google's published demo publisher id; the only value treated as "demo".
    const val DEMO_PUBLISHER_PREFIX = "ca-app-pub-3940256099942544"

    val adsMode: AdsMode = AdsModeResolver.resolve(
        buildIsDebug = BuildConfig.DEBUG,
        requested = requestedAdsMode,
        appId = appId,
        unitId = bannerUnitId,
        billingMode = requestedBillingMode,
    )
}
```

Gradle supplies the fields; **nothing is hardcoded in Kotlin** except the product ID and the demo
prefix. `BuildConfig` fields are generated from Gradle properties (defaults below), so a release build
without properties is provably OFF.

The AdMob **Application ID must exist in the merged manifest** or the SDK refuses to initialise, so it
is a manifest placeholder, not a Kotlin constant:

```xml
<meta-data android:name="com.google.android.gms.ads.APPLICATION_ID"
           android:value="${adsApplicationId}" />
```

with `manifestPlaceholders["adsApplicationId"]` = the demo ID in `debug` and a **non-demo placeholder**
in `release` until the owner supplies the real one. Consequences, all deliberate:

- release + no real ID ⇒ `AdsMode.OFF` ⇒ `MobileAds.initialize` is never called, so the placeholder is
  never used;
- the demo publisher ID never appears in a release manifest, which `ReleaseIsolationCheck` enforces;
- `LIVE` in release refuses to resolve unless both the App ID and the banner unit are non-demo.

```kotlin
android {
    defaultConfig {
        buildConfigField("String", "ADS_MODE",      "\"OFF\"")
        buildConfigField("String", "ADMOB_APP_ID",  "\"\"")
        buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"\"")
        buildConfigField("String", "BILLING_MODE",  "\"DISABLED\"")
    }
}
buildFeatures { buildConfig = true }
```

## 3. Advertising

### 3.1 The one integration point

`LibraryScreen.kt:414` today:

```kotlin
bottomBar = { NowPlayingBar(onOpenPlayer = onResumePlayback) },
```

after implementation:

```kotlin
bottomBar = {
    Column {
        BannerSlot(modifier = Modifier.fillMaxWidth())   // renders nothing when hidden
        NowPlayingBar(onOpenPlayer = onResumePlayback)
    }
},
```

Why this is safe:

- `Scaffold` measures the `bottomBar` and passes its height into `PaddingValues` for the screen body,
  so both `LazyColumn`s that already accept `contentPadding` keep their last item reachable.
- The slot's height is `0.dp` while hidden, so the layout is byte-identical to RC1 when ads are off,
  when the user is ad-free, or when the ad fails.
- The banner is **not** inside any list, so it never scrolls away and never repeats.
- `NavigationBar`/gesture insets are already handled by the existing scaffold + `NowPlayingBar`
  behaviour; the new slot draws above it and adds no inset of its own (checked at implementation on a
  320 dp device profile, listed as a UI test).

### 3.2 BannerSlot lifecycle

| Event | Action |
|---|---|
| first composition with `AdsDecision.Show` | create `AdView` (background thread), set `adUnitId`, `adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)`, listener, `loadAd` once |
| recomposition | nothing; the `AdView` is `remember`ed and immutable |
| rotation / size change | width change → recompute adaptive size, `destroy()` the old view, create one new view, one new request. Bounded by a width-equality guard so a 1 dp layout jitter does not re-request |
| `ON_PAUSE` | `adView.pause()` (stops refresh) |
| `ON_RESUME` | `adView.resume()` |
| ad-free became ACTIVE | decision flips to `Hidden` → slot leaves composition → `destroy()` |
| screen destroyed | `AndroidView(..., onRelease = { it.destroy() })` (ordering-safe) plus a `DisposableEffect` safety net |
| no fill / error | state `Failed(code)` → slot collapses to `0.dp`, **no retry loop**, one retry at most on the next `ON_RESUME` after 60 s |
| `MobileAds.initialize` fails | one retry per process; then mode is treated as OFF for the session |

### 3.3 Request hygiene

- Exactly one request per `AdView` creation; SDK refresh handles the rest.
- No `RequestConfiguration` targeting, no `contentUrl`, no keywords, no per-user tags.
- `MobileAds.setRequestConfiguration` sets only `testDeviceIds` (debug builds, emulator hash) and
  `maxAdContentRating` if policy requires it.
- Requests are gated by `AdsPolicy` → offline (`NET_CAPABILITY_INTERNET` absent) never requests.
- Initialisation is **explicit only**: `MobileAds.initialize` is called from `AdManager` behind the
  policy, never at `Application` level. If the SDK's own init provider still wakes because the library
  is linked, the guarantee that matters is unchanged and stated precisely: with `AdsMode.OFF` or an
  active entitlement, **no ad request is ever made** and no `AdView` is created. The manifest audit
  (L13) records what the provider does.

### 3.4 Where ads can never appear

`AdsPolicy.decide()` receives the current route and returns `Hidden(RouteNotEligible)` for anything
other than the library root. The player route is a different branch of `MainActivity`'s `when`, so in
practice the banner is simply not composed; the policy is the second line of defence for future
refactors. `PlaybackService` and `playback/*` contain no imports of `monetization.*`.

## 4. Consent

`ConsentManager` wraps UMP 4.0.0:

1. `requestConsentInfoUpdate(activity, params, onSuccess, onFailure)` at first library composition,
   never blocking the UI.
2. On success: `loadAndShowConsentFormIfRequired(activity)` when `ConsentInformation.consentStatus`
   is `REQUIRED`.
3. `canRequestAds()` is re-read **before every** banner decision (cheap local read).
4. If `privacyOptionsRequirementStatus == REQUIRED`, the Go Ad-Free sheet and the Settings row expose
   "Privacy options" → `showPrivacyOptionsForm`.
5. Debug geography testing: UMP's `ConsentDebugSettings` with `DEBUG_GEOGRAPHY_EEA` only in debug
   builds, so the flow can be exercised on the emulator.

Failure handling: any UMP error sets `canRequestAds = false` for the session (no ads) but never blocks
the library or the player.

## 5. Billing

### 5.1 Gateway abstraction

```kotlin
interface BillingGateway {
    suspend fun connect(): BillingState
    suspend fun queryProduct(productId: String): ProductQuote?      // formattedPrice + id
    suspend fun launchPurchase(activity: Activity, productId: String): BillingState
    suspend fun queryOwnedPurchases(): List<OwnedPurchase>          // id, token, state, acknowledged, json, signature
    suspend fun acknowledge(token: String): Boolean
    fun close()
}
```

`PlayBillingGateway` is the only implementation in `src/main`; `FakeBillingGateway` exists only in
`src/debug` and only in `src/test` (JVM). The composition root chooses:

```kotlin
fun billingGateway(context: Context): BillingGateway =
    if (BuildConfig.DEBUG && BuildConfig.BILLING_MODE == "FAKE") DebugBilling.factory(context)
    else PlayBillingGateway(context)
```

`DebugBilling.factory` is the only symbol in `src/main` that mentions the debug package, and it is
generated per source set: `src/release/.../DebugBilling.kt` returns `error("fake billing not in
release")`. `ReleaseIsolationCheck` (§8) asserts this.

### 5.2 Purchase flow

1. On library open: `connect()`; on `OK` → `queryOwnedPurchases()` → entitlement evaluation.
2. Sheet opens → `queryProduct()` for price display (no price constant anywhere).
3. Tap "Remove ads": `launchPurchase(activity, PRODUCT_ID)`.
4. `PurchasesUpdatedListener`:
   - `PURCHASED` → verify (signature, product, token) → `acknowledge` if `!isAcknowledged` →
     entitlement `ACTIVE` → notify banner (ads disappear immediately) → cache.
   - `PENDING` → entitlement `PENDING`, UI explains Google will confirm, **no ads removed yet**.
   - `USER_CANCELED` → back to `NONE` with a non-error toast.
   - anything else → `ERROR` + `BillingMessages` text.
5. On every `ON_RESUME` (throttled to 5 min): re-query owned purchases → reconcile.

### 5.3 Never consumed

`acknowledgePurchase` only. `consumeAsync` is never called; a `ReleaseIsolationCheck` grep forbids
`consumeAsync` in the tree.

## 6. Entitlement

`EntitlementPolicy` is pure and total (unit-tested exhaustively):

| Purchases observed | Cache | Result |
|---|---|---|
| matching product, `PURCHASED`, signature valid (acknowledged or not) | any | `ACTIVE`; acknowledge is requested when missing and retried until it succeeds |
| matching product, `PENDING` | any | `PENDING` (ads stay) |
| empty list, cache `ACTIVE` | any age, while Play cannot answer | `ACTIVE` (a lifetime product does not expire offline) |
| empty list with Play reachable and authoritative | any | `REVOKED` — reconciled at the next successful query |
| empty list, cache `ACTIVE`, Play reachable and authoritative | any | `REVOKED` → ads return |
| signature invalid / product mismatch | any | `NONE` + log, never `ACTIVE` |
| gateway unreachable, no cache | — | `UNKNOWN` (ads stay, sheet shows "can't reach Google Play") |

`EntitlementStore` persists `state`, `productId`, SHA-256 of the purchase token, `verifiedAtMs`,
`schemaVersion`. It never stores a raw boolean, and the store is never the sole source of truth.

## 7. UI

`GoAdFreeSheet` (from `LibrarySettingsSheet`) with the exact states required by the brief:

| State | Title | Body | Action |
|---|---|---|---|
| `NONE` / `ERROR` | Go Ad-Free | "One-time payment · No subscription" + localized price | Remove ads – {price} |
| `PENDING` | Payment pending | "Google Play is still confirming your payment." | Check again |
| `ACTIVE` | Ad-Free active | "Thanks — ads are removed on this account." | Restore purchase (diagnostic) |
| `REVOKED` | Ad-Free not active | "No active purchase was found for this account." | Restore purchase |
| `UNKNOWN` | Checking… | "Contacting Google Play…" | Retry |

Always visible: "Restore purchase", and "Privacy options" when UMP requires it. The settings entry row
shows the current state as its subtitle so the user never has to open the sheet to know.

## 8. Test and production isolation

Three mechanisms, each independently sufficient:

1. **Source-set separation** — the fake provider is compiled only into `debug` and `test`.
2. **`ReleaseIsolationCheck`** (a `check`-phase task wired into `assembleRelease`):
   - fails if `ca-app-pub-3940256099942544` appears in `src/main` or `src/release` or in the release
     `BuildConfig`;
   - fails if `FakeBillingGateway`, `DebugBilling`, `consumeAsync`, `InterstitialAd`, `RewardedAd`,
     `AppOpenAd` appear in `src/main`;
   - fails if a release build resolves `ADS_MODE=LIVE` with a demo ID.
3. **Runtime refusal** — `AdsModeResolver` returns OFF and logs for every illegal combination, so a
   mis-signed config cannot show demo ads in production.

## 9. Failure isolation (the hard rule)

Every monetization call site is wrapped so a throw becomes a UI state, never a crash and never a
playback event:

- `runCatching` around `MobileAds.initialize`, `loadAd`, `BillingClient` construction and each query.
- `MonetizationStatus` exposes a single `StateFlow`; the banner observes it; the player does not.
- No monetization code is registered as a playback listener; no `awaitClose` on the player.
- The service and the player have no dependency on this package (asserted by the isolation check).

## 10. Sequence — first library frame with TEST ads

```
MainActivity → LibraryScreen
  ├─ ConsentManager.update()            (background; on success sets canRequestAds)
  ├─ EntitlementController.start()       (background; connect → query → evaluate)
  └─ Scaffold.bottomBar
       ├─ BannerSlot → AdsPolicy.decide(mode=TEST, entitlement=NONE, consent=true, online=true)
       │     → Show → AdManager.ensureInitialized() → AdView.loadAd()   (demo unit)
       └─ NowPlayingBar (unchanged)
```

Every arrow is non-blocking; the first frame never waits for ads, consent or billing.
