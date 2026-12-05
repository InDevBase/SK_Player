# Google Play Billing — setup and what this build actually tests

**Nothing in this document has been executed against Google Play.** No real purchase, refund, pending
card flow or license-tester transaction has happened. What exists is a development build with a fake
provider, plus the real client code compiled but unexercised.

---

## 1. What the code does now (development build)

| Item | Value |
|---|---|
| Library | `com.android.billingclient:billing:9.1.0`, debug build type only |
| Product ID | `skplayer_ad_free_lifetime` (one-time, non-consumable, `INAPP`) |
| Price shown | **only** `ProductDetails.oneTimePurchaseOfferDetails.formattedPrice`; no constant anywhere |
| Consumption | never — `consumeAsync` does not appear in the tree (layer L20 enforces it) |
| Acknowledgement | after a verified purchase, retried until it succeeds; a failure never blocks the user's entitlement |
| Provider in debug | **fake** (`BILLING_MODE=FAKE`), so the debug APK cannot transact at all |
| Provider in release | none — the release build type links no billing SDK |

Why 9.1.0 rather than 9.2.0: 9.2.0 is listed in the Play SDK index but is not present in the Google
Maven repository this environment resolves from (`billing-ktx` and `billing` both stop at 9.1.0), and
9.1.0 is the version Google's own integration guide documents. Verified by querying
`dl.google.com/dl/android/maven2/.../maven-metadata.xml`, not from memory.

## 2. Why real purchases cannot be tested here

1. The debug package is `com.skplayer.app.debug`; Play has no product for that package.
2. The release APK is signed with the **upload** key, and the published 3.5.1 is signed by Play's
   app-signing key, so the two cannot replace each other (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
3. Billing requires the app to be installed **by Play** to be entitled to the product.

So real testing needs an internal-testing build: this is blocker B3 in the master plan.

## 3. Owner steps to enable real testing

1. Play Console → **Monetize with Play → Products → In-app products** → create
   `skplayer_ad_free_lifetime`, price USD 1.00 base, status **Inactive**.
2. **Setup → License testing** → add the Google accounts that will test.
3. **Testing → Internal testing** → create a release from the AAB of the billing-enabled build
   (versionCode 29 or later), add the testers, install **from the Play link**.
4. Only then flip the product to Active, and only after a test purchase on the internal track
   succeeds.
5. Play Console → **App content → Data safety** must already declare purchases; the product is a
   non-consumable, no subscription.

## 4. What a real purchase must prove (test matrix rows L07/L08/L10/L11)

| Scenario | Expected |
|---|---|
| Purchase with a test card | banner disappears immediately, state ACTIVE, Play shows the product as owned |
| Purchase cancelled in the sheet | state NONE, banner still shown, no error dialog |
| Purchase declined card | `BillingFailure` message, state NONE |
| Pending payment (slow card) | state PENDING, banner still shown, becomes ACTIVE when Play confirms |
| Acknowledge | `isAcknowledged` true within the same session; no refund after 3 days |
| Restore after reinstall | query returns the purchase, state ACTIVE without paying again |
| Refund issued in Play Console | next launch/resume (≤ 5 min) flips to REVOKED, banner returns |
| Second account on the same device | purchase not visible, state NONE/REVOKED, no entitlement leak |
| Airplane mode after a verified purchase | stays ACTIVE (lifetime product), `cached=true` in the sheet |
| Airplane mode with no cache | state UNKNOWN, banner shown, sheet explains it cannot reach Play |

## 5. Client verification limits (unchanged, restated here)

The signature check uses the Play **public** licensing key. Until the owner supplies it
(`PLAY_PUBLIC_KEY` build config), `PurchaseSignatureVerifier` returns false and a real purchase would
not grant — deliberate fail-closed behaviour. With the key present, T1 resists edited preferences,
copied purchase JSON and foreign tokens; it does **not** resist a patched APK. Server verification
(T2) is designed in `SECURITY_ACL.md` §5 and deferred by owner decision D2.

## 6. Fake provider — what it is for and what it can never do

- Lives only in `app/src/debug/java/.../BillingGateways.kt`; `ReleaseIsolationTest` fails the build if
  the fake is referenced from `src/main` and the release dex is checked for SDK classes (layer L15).
- Models success, pending, cancel, fail and offline so the ACL/UI can be driven without money.
- Cannot reach Google Play: it never constructs a `BillingClient`.
