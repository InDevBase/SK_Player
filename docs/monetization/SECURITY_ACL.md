# Security and access-control design (Ad-Free entitlement)

This document is normative: the implementation is correct only if it satisfies every row here.
Companion to `MASTER_PLAN_V1.md` §5 and `ARCHITECTURE.md` §6.

---

## 1. What is being protected

One bit: **"may this installation skip ads?"** It is worth USD 1 and nothing else. It must not be
possible to obtain it by editing a preference, replaying another user's token, replaying one's own
token on a different account, or by a pending/cancelled/failed purchase. Equally, a paying user must
not lose it because the network is down.

## 2. Trust boundaries

| # | Boundary | What crosses it | Trusted? |
|---|---|---|---|
| TB1 | Google Play Billing → app | purchase JSON, signature, purchase state, acknowledgement result | **trusted only after local signature verification and state rules** |
| TB2 | app → Google Mobile Ads | ad request (no user media data) | outbound, no trust needed |
| TB3 | UMP → app | consent status, `canRequestAds` | trusted (it is the legal gate) |
| TB4 | user → UI | taps | never proof of ownership |
| TB5 | app storage (`SharedPreferences`) | cached entitlement | **not authoritative**, advisory only |
| TB6 | APK itself | all of the above code | attacker-controlled on a rooted device; out of scope to defend fully (see §6) |
| TB7 | (future) backend ↔ Play Developer API | purchase verification | the only tier that can resist a patched APK |

## 3. Entitlement states

```
UNKNOWN ──connect/query──▶ CHECKING ──┬─▶ NONE       (no purchase)
                                      ├─▶ PENDING    (Play says payment pending)
                                      ├─▶ ACTIVE     (verified purchase)
                                      ├─▶ REVOKED    (authoritative "not owned")
                                      └─▶ ERROR      (transport/API failure)
ACTIVE ──authoritative not-owned──▶ REVOKED
ACTIVE ──offline, cache fresh─────▶ ACTIVE (grace, cached=true)
PENDING ──Play confirms───────────▶ ACTIVE
ERROR ──retry─────────────────────▶ CHECKING
```

Invariant: **`ACTIVE` is only reachable from a verified Play purchase or from a cache entry that was
itself written by a verified Play purchase within the grace window.** Never from a user action.

## 4. Access control table (each row becomes a unit test)

| # | Scenario | Entitlement | Ads | Sheet copy |
|---|---|---|---|---|
| ACL-01 | free user, no purchase | `NONE` | shown | Go Ad-Free, price |
| ACL-02 | purchase completed + verified (acknowledged or acknowledgement still pending) | `ACTIVE` | **none, no requests** | Active |
| ACL-03 | purchase `PENDING` | `PENDING` | shown | "Payment pending" |
| ACL-04 | user cancelled the purchase sheet | `NONE` | shown | Go Ad-Free |
| ACL-05 | purchase failed (card declined) | `ERROR`→`NONE` | shown | message from `BillingMessages` |
| ACL-06 | purchase verified, acknowledgement not yet done or failing | `ACTIVE` | none | Active + acknowledge retried in the background |
| ACL-07 | purchase JSON signature invalid | `NONE` (+ log) | shown | Go Ad-Free |
| ACL-08 | product ID mismatch in purchase | `NONE` | shown | Go Ad-Free |
| ACL-09 | purchase state `UNSPECIFIED` | `NONE` | shown | Go Ad-Free |
| ACL-10 | refund issued (Play no longer reports it) | `REVOKED` | shown again | "No active purchase" |
| ACL-11 | reinstall, Play account has the purchase | `ACTIVE` after query | none | Active |
| ACL-12 | reinstall, different account without the purchase | `REVOKED`/`NONE` | shown | Go Ad-Free |
| ACL-13 | offline, sealed cache `ACTIVE` (any age) | `ACTIVE` (cached) | none | Active (offline) |
| ACL-14 | offline, no cache | `UNKNOWN` | shown | "Can't reach Google Play" |
| ACL-15 | Billing service unavailable (no Play Store) | `ERROR` | shown | "Google Play isn't available" |
| ACL-16 | duplicate purchase (Play returns the same token twice) | `ACTIVE`, single acknowledge | none | Active |
| ACL-17 | user edits the cache file to `ACTIVE` | `NONE` (no token/signature binding) | shown | Go Ad-Free |
| ACL-18 | user replays a foreign token | `NONE` (product↔token binding + signature) | shown | Go Ad-Free |
| ACL-19 | ads mode OFF in release | — | none | Go Ad-Free still offered |
| ACL-20 | ad-free user with mode TEST or LIVE | `ACTIVE` | **no request is made at all** | Active |

Row ACL-20 is the important negative one, and it must be stated with the right precision. What is
guaranteed:

- an app that starts with an active entitlement never calls `MobileAds.initialize` and never creates an
  `AdView`, so there is **zero ad-network traffic for the whole session**;
- a user who buys while the SDK is already initialised in this process gets the banner destroyed and
  `AdsPolicy` returns `Hidden` before every subsequent request, so **no further request is made**.

What is *not* guaranteed: the process-global initialisation cannot be undone after the fact. Claiming
otherwise would be a false statement about the SDK, and the tests assert the two guarantees above, not
"the SDK is never initialised".

## 5. Verification tiers

### T1 — client-side verification (implemented in this branch)

What it does:

1. Reads purchases from Play (`queryPurchasesAsync`, type `INAPP`) on every start and every resume
   (throttled 5 min).
2. Requires `purchase.products.contains("skplayer_ad_free_lifetime")`.
3. Requires `purchase.purchaseState == PURCHASED`.
4. Verifies `purchase.signature` over `purchase.originalJson` with the Play **public** RSA key
   (`Security.verifyPurchase`, SHA1withRSA, key from the Play Console — public by design).
5. Acknowledges if `!purchase.isAcknowledged`, retrying on later launches. Acknowledgement is an
   obligation, not a gate: the user is ACTIVE as soon as step 4 passes, and the retry exists so Play
   does not refund after three days.

### 5.1 Cache integrity

A cached purchase is not accepted because it exists. The storage layer seals the payload with an
HMAC-SHA256 key generated inside Android Keystore (`KeystoreEntitlementSeal`), and the decision layer
only consumes an entry whose seal verifies:

| Attack on the cache | Result |
|---|---|
| Edit the SharedPreferences value | MAC fails, entry deleted, state falls back to NONE/UNKNOWN |
| Copy the file from another device or a restored backup | the key is per-install, so the MAC fails |
| Replay an old payload | MAC binds the whole payload, including the timestamp and token hash |
| Truncate or reformat the MAC | fails closed |
| Keystore unavailable | nothing is written, so there is nothing to forge |

This raises the bar from "a boolean anyone can flip" to "an attacker must run code inside the app
process", which is the same bar every client-side check has. A rooted device with a patched APK defeats
it; that is stated, not hidden, and T2 is the only real answer.

What it cannot do (documented, not hidden):

| Limitation | Consequence | Mitigation in 4.1 |
|---|---|---|
| The public key ships in the APK | an attacker can patch out the check | none client-side; T2 is the real fix |
| No revocation push | a refund is noticed only on the next online query (next app start/resume, ≤ 5 min throttle) | short reconciliation interval + resume hook |
| Token is per-account | a shared token from another account only works if signature + product match **and** Play returns it for this account — it cannot | Play scopes tokens to the signed-in account |
| Offline lifetime access | a refunded user who never goes online again keeps Ad-Free | accepted product decision: the product is a lifetime purchase and losing it offline would punish honest users; reconciliation happens on the next successful query |

### T2 — server-side verification (designed, not implemented)

Design, for the owner to accept or defer:

| Aspect | Detail |
|---|---|
| Shape | HTTPS endpoint, e.g. `POST /verify {purchaseToken, productId}` → `{status: ACTIVE|REVOKED|PENDING, ts}` |
| Backend auth to Google | service-account JSON held **server-side only** (never in the APK), `androidpublisher.purchases.products.get` |
| Client auth | none required (no registration): the purchase token is the proof; optionally a per-install random ID to rate-limit |
| Replay protection | server records `(token, obfuscatedAccountId)` and refuses a token presented by a second account/install; Play's own response includes `purchaseState` and `acknowledgementState` |
| Refund reconciliation | Google Real-time Developer Notifications (`SUBSCRIPTION_REVOKED`/`PURCHASE_VOIDED`) → server marks revoked → next launch the app asks the server |
| Offline | client keeps a signed server verdict (JWT with `exp`) → offline until it expires, then ads return unless the device can reach the server |
| Costs | a small always-on HTTPS service + Cloud Pub/Sub for RTDN; realistically a free-tier Cloud Run instance + Firestore for thousands of users |
| Complexity | one endpoint, one webhook, a key store; ~1–2 days of work + hosting |
| Risks | becomes a single point of failure for entitlement; needs its own uptime story, logging and privacy policy entry (purchase tokens are personal data) |

**Recommendation:** ship T1 in 4.1, keep T2 as an owner decision for 4.2. T1's residual risk is
"someone who can patch an APK gets a USD 1 feature for free", which is proportionate for this product.
It must be written in `PLAY_STORE_SETUP.md` and in the release notes so nobody believes the app is
tamper-proof.

## 6. Attack scenarios and the design response

| Attack | Result | Why |
|---|---|---|
| Edit `SharedPreferences` to `ACTIVE` | denied | cache entry without a token hash + verified timestamp is discarded; policy never trusts a bare state |
| Restore a full app backup from another device | denied (new install re-queries Play) | cache is device-local and advisory; first launch always re-queries |
| Copy the token from a friend's device | denied | signature verifies, but Play will not return that purchase for this account, and the cached token hash will not match a purchase Play reports |
| Patch `EntitlementPolicy` to return ACTIVE | succeeds | unavoidable client-side (TB6); T2 is the fix, accepted risk |
| Block Play responses with a firewall | ads return after the grace window | fail-closed by design |
| Buy, then refund | ads return at the next online query | ACL-10 |
| Duplicate purchase (double tap) | one token, one acknowledge | Play deduplicates by product; app is idempotent (ACL-16) |
| Tamper the ad SDK to request ads for ad-free users | n/a | they control their own device; no revenue impact on us |

## 7. Manifest and dependency permissions

The ad SDK adds permissions at merge time. The implementation must publish the merged list and
justify each addition; expected delta versus RC1:

| Permission (expected) | Source | Justification | Action |
|---|---|---|---|
| `com.google.android.gms.permission.AD_ID` | play-services-ads | advertising ID for ad delivery | **declare Advertising ID in Play Console**; honour UMP consent |
| `ACCESS_ADSERVICES_ATTRIBUTION`, `ACCESS_ADSERVICES_AD_ID` | play-services-ads | Privacy Sandbox attribution | review at merge; keep if the SDK requires them |
| `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE` | play-services-ads | install attribution | keep (SDK-internal) |
| `WAKE_LOCK`, `INTERNET`, `ACCESS_NETWORK_STATE` | already present | unchanged | — |

Rules: no permission may be added that the SDK does not itself declare; no `tools:node="remove"` may
be used to hide a permission from the audit; the merged manifest is diffed against RC1 and recorded in
`docs/store/PERMISSIONS_DECLARATION_4.1_ADS.md`.

## 8. Privacy invariants (enforced by review, and by `ReleaseIsolationCheck` for the code shape)

1. No ad request carries a media filename, folder path, `content://` URI, stream URL, playback
   position, history entry, queue content or device file path.
2. No targeting beyond what the SDK does by default; no `setContentUrl`, no keywords, no custom
   audience.
3. Consent is checked before every request (`canRequestAds`), not once per install.
4. The app itself never reads the advertising ID; only the SDK does.
5. Nothing is sent to a server we control (there is none in 4.1).

## 9. Failure and unavailability matrix

| Condition | Entitlement | Ads | UI |
|---|---|---|---|
| Play Store app missing / Billing unsupported | `ERROR` | shown (mode-dependent) | "Google Play isn't available on this device" |
| No network, cache `ACTIVE` | `ACTIVE` cached | none | Active |
| No network, no cache | `UNKNOWN` | shown | "Can't check your purchase offline" |
| Play returns `SERVICE_DISCONNECTED` | stays previous state, retry with backoff (3 attempts) | unchanged | subtle retry row |
| Play returns `OK` with an **empty** purchase list | `REVOKED` (authoritative) | shown again | "No active purchase" |
| Play **fails** to answer (error/disconnected) with a cached `ACTIVE` | stays `ACTIVE` (never revoked by a failure) | none | Active |
| UMP error | consent false | none | — |
| Ad SDK init failure | — | none | — |
| Account switched while app running | re-query on resume → re-evaluate | follows entitlement | follows entitlement |

## 10. Signing and identity

No signing key is created, rotated or read by this work. The release identity stays
`com.skplayer.app`, the upload key stays `~/.sk-keys/sk-upload.jks`, and the Play-signed 3.5.1
remains untouched. Billing only ever transacts under the Play-listed identity, so the debug build
(`com.skplayer.app.debug`) is deliberately incapable of a real purchase — the fake gateway is the only
billing provider reachable there.
