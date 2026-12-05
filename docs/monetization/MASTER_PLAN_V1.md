# SK Player 4.1 — Monetization Master Plan (V1)

**Status:** planning approved for review. **No application code has been changed.**
**Repository:** `officialfoneerp-tech/SK_Player` · **Base:** `develop/4.1` @ `6b441ac`
**Planning branch:** `feat/4.1-monetization` · **Stable tag in force:** `v4.1.0-rc1` (untouched)
**Production branches untouched:** `main` (`2d60862`), `release/3.5.1-playstore` (`b9f21a2`)

---

## 1. Owner-approved scope

| # | Requirement | Where it lands in this plan |
|---|---|---|
| 1 | Exactly one adaptive banner on the **library** screen | §4.1, `ARCHITECTURE.md` §3 |
| 2 | No ads in playback, folders, settings, search, PiP, notification, background, startup or exit | §4.2, `ARCHITECTURE.md` §3.4 |
| 3 | No interstitial, rewarded, app-open, forced video, full-screen | §4.3 (mechanically enforced) |
| 4 | One-time lifetime Ad-Free at **USD 1** target | §5, `PLAY_STORE_SETUP.md` §2 |
| 5 | No subscription, no feature gating | §5.4 |
| 6 | Offline playback and existing player preserved | §7, layer L01/L05/L18 |
| 7 | Google test ads only during development | §4.4 |
| 8 | Production advertising **OFF** until real IDs + approval | §4.5, `SECURITY_ACL.md` §2 |
| 9 | Product ID `skplayer_ad_free_lifetime`, non-consumable | §5.1 |

The owner's separate Phase 1–5 implementation brief is **not executed here**: this plan is the
gate that brief asks the owner to approve. §10 lists exactly where implementation starts.

## 2. What exists today (measured, not assumed)

Inspected in this session — see §11 for the file list.

| Fact | Value | Consequence for monetization |
|---|---|---|
| Modules | single `:app` module, no version catalog, versions pinned inline | new SDKs are added in `app/build.gradle.kts` only; no dependency upgrades elsewhere |
| `applicationId` | `com.skplayer.app` (release), `com.skplayer.app.debug` (debug) | real billing only possible under the release identity |
| versionCode / versionName | 28 / 4.1.0 | 4.1 with ads must be ≥ 29 if it ships after 4.1.0 |
| minSdk / target / compile | 26 / 36 / 36 | AdMob 25.x needs 24, UMP 4.x needs 23, PBL 9 needs 35 — all satisfied |
| Compose | BOM 2024.09.03, Material3 | banner hosted through `AndroidView`; no extra ads-compose dependency |
| Library root | `LibraryScreen.kt:414` `Scaffold(bottomBar = { NowPlayingBar(...) })` | the banner is a second child of the same `bottomBar` slot — the slot reserves its own height, so content cannot be covered |
| Navigation | `MainActivity.kt:182` `when { external != null -> PlayerScreen … else -> LibraryScreen }` | the player is a different branch of the same `when`: no banner composition is reachable there |
| Player | `PlayerScreen.kt` (4 731 lines) | **zero** edits planned in implementation |
| Playback engine | `PlaybackService.kt`, `playback/*` | no reference to monetization code; no ad SDK init in the service |
| Settings | `LibraryScreen.kt:1606` `LibrarySettingsSheet` with `SettingsSectionLabel` / `SettingsClickRow` / `SettingsSwitchRow` | the Go Ad-Free block reuses these exact components |
| Persistence style | small `object` + `SharedPreferences` (`BackgroundPlayback`, `SubtitleStyling`, `AspectMode`) | entitlement cache follows the same pattern for consistency |
| Tests | **335** unit tests, 25 test classes, 3 instrumentation tests | every existing test must keep passing; new pure-Kotlin policy tests are added beside them |
| Audit tooling | `tools/audit_13_layers.py` (L1–L13), `docs/AUDIT_13_LAYERS.md` | extended to L01–L20 for monetization (`TEST_MATRIX.md` §2) |
| Permissions today | INTERNET, ACCESS_NETWORK_STATE, WAKE_LOCK, FOREGROUND_SERVICE(+MEDIA_PLAYBACK), POST_NOTIFICATIONS, READ_MEDIA_* | the ad SDK will add `AD_ID` and Play-services perms; `SECURITY_ACL.md` §7 defines the merge review |

## 3. Dependency decisions

| Dependency | Version | Why this one | Risk accepted |
|---|---|---|---|
| `com.google.android.gms:play-services-ads` | **24.5.0** | newest AdMob release whose Kotlin metadata this toolchain accepts (the project builds with Kotlin 2.0.20; 25.x is compiled with Kotlin 2.3 metadata and is rejected by the compiler). Same support window as 25.x. | a Kotlin upgrade is the prerequisite for 25.x/Next-Gen and is out of scope |
| `com.google.android.ump:user-messaging-platform` | **4.0.0** | required by Google's consent policy for EEA/UK/CH; minSdk 23 | needs an AdMob-console privacy message before it does anything (owner action) |
| `com.android.billingclient:billing` | **9.1.0** | the current version in Google's integration guide and the newest present in Google's Maven metadata (9.2.0 appears in the Play SDK index but is not published there yet — verified in-session against `maven-metadata.xml`); satisfies the owner's "8 or newer"; targetSdk 35 requirement met at 36 | first 9.x integration; fallback 8.3.0 documented |
| anything else | unchanged | owner instruction, and the RC1 tree is verified | — |

No transitive upgrades: `play-services-ads` and `billing-ktx` are added at the leaves; the release
build keeps `isMinifyEnabled = false`, so no ProGuard work is required for either SDK.

## 4. Advertising design

### 4.1 Placement

One adaptive banner, library root only, in the existing `Scaffold` `bottomBar` slot, **above** the
now-playing bar:

```
Scaffold(bottomBar = { Column { BannerSlot(); NowPlayingBar() } }, …)
```

Because it is a `bottomBar`, the scaffold adds the slot's measured height to the content padding of
both library lists (`LibraryScreen.kt:733`, `:1032`). The banner therefore cannot overlap videos,
the toolbar, the sort control, the settings sheet, the now-playing bar, or the FAB. The slot renders
**nothing** when the state is `Hidden`, so no empty gap appears.

### 4.2 Forbidden surfaces (enforced, not just stated)

| Surface | Why it cannot show an ad |
|---|---|
| Player | `MainActivity` renders `PlayerScreen` in a different branch of the same `when`; `LibraryScreen` (and its banner) is not composed |
| PiP | same activity branch; PiP shows the player surface |
| Background playback / notification | the ad lives in a Compose tree owned by the library screen; `PlaybackService` has no ad code and no ad SDK is initialised in it |
| Folders / search / settings sheet | the banner is anchored at the library root and is not re-composed for those states; the settings sheet is a `ModalBottomSheet` above it |
| Splash / exit | no ad object is created outside the library root |

Additional guard: `AdsPolicy` returns `Hidden(reason)` for the player route, so a future refactor that
composed the banner elsewhere still shows nothing.

### 4.3 Formats

Only `AdView` with `AdSize` anchored-adaptive. No `InterstitialAd`, `RewardedAd`,
`RewardedInterstitialAd`, `AppOpenAd`, no `MobileAds` full-screen surface anywhere. A CI/lint-style
check (`ReleaseIsolationCheck`) fails the build if those class names appear in `src/main` or
`src/release`.

### 4.4 Modes

`AdsMode` = `OFF`, `TEST`, `LIVE`, resolved by `MonetizationConfig` at startup:

| Build | Requested | Resolved | App ID / unit ID used |
|---|---|---|---|
| debug | OFF | OFF | — |
| debug | TEST (default) | TEST | Google demo: app `ca-app-pub-3940256099942544~3347511713`, banner `ca-app-pub-3940256099942544/9214589741` |
| debug | LIVE | **TEST** (downgraded, logged) | demo |
| release | OFF (default) | OFF | — |
| release | TEST | **OFF** (refused) | — |
| release | LIVE with demo IDs present | **OFF** (refused) | — |
| release | LIVE with real IDs + owner approval | LIVE | real |

The mapping lives in one pure function (`AdsModeResolver.resolve(buildIsDebug, requested, appId,
unitId)`) so the table above is unit-tested row by row. Demo-ID recognition is prefix-based on
`ca-app-pub-3940256099942544`, the only demo publisher ID Google publishes.

### 4.5 Why production stays OFF

Release builds default to `OFF` in Gradle; turning ads on is a signed-configuration act: a Gradle
property supplies real IDs, and `MonetizationConfig` refuses `LIVE` unless both IDs are non-demo and
the build is release. The plan of record is: 4.1 ships with ads OFF; a later build (versionCode ≥ 29)
turns `LIVE` on only after the owner supplies real AdMob IDs and signs off in writing.

## 5. Billing and entitlement design

### 5.1 Product

`skplayer_ad_free_lifetime` — one-time, non-consumable `INAPP`. Target price USD 1, set in the Play
Console; the app **only** displays `formattedPrice` from `ProductDetails`. No price string exists in
the source tree.

### 5.2 State machine (full detail in `SECURITY_ACL.md` §3)

`UNKNOWN → CHECKING → {NONE | PENDING | ACTIVE | REVOKED | ERROR}`; only `ACTIVE` suppresses ads and
only `ACTIVE` can be produced by a Play-sourced purchase whose state is `PURCHASED`, whose product ID
matches and whose signature verifies. Acknowledgement is a follow-up obligation, not a precondition: the user is ACTIVE immediately and Play is asked to acknowledge so the purchase is not refunded after three days.

### 5.3 Verification

Three tiers, all documented with their limits in `SECURITY_ACL.md` §5:

1. **T0 — none** (no proof, e.g. a preferences boolean): *never* grants.
2. **T1 — client verification (implemented now):** Play response + local RSA signature check against
   the Play **public** licensing key, token hash for cache identity, acknowledgement retried until it succeeds.
   Resists replay of another app's token only partially and cannot resist a patched APK.
3. **T2 — server verification (designed, not implemented):** `purchases.products.get` from a backend
   that holds the service account. Requires hosting and a privacy story; deliberately deferred, and
   optional — never compulsory registration, no service-account credential in the APK.

### 5.4 Entitlement never gates features

Ad-Free removes ads only. Every player feature stays in the free path; there is no `isPro` branch
anywhere except the ad decision.

## 6. Privacy and policy

- Consent: UMP `requestConsentInfoUpdate` → `loadAndShowConsentFormIfRequired` → `canRequestAds()`.
  Ads are requested only when `canRequestAds` is true **and** the mode is not OFF.
- Data minimisation: ad requests carry no content URL, no filename, no folder path, no history, no
  stream URL, and no custom targeting. Documented as an invariant with a code review checklist.
- The existing "no data collected" Data Safety position becomes **invalid** the moment the ad SDK is
  linked; `PLAY_STORE_SETUP.md` §4 rewrites it (Device or other IDs, approximate location from IP,
  diagnostics) and the "Contains ads" declaration.
- `app-ads.txt` guidance: §6 of `PLAY_STORE_SETUP.md`.

## 7. Performance plan (measure, never invent)

Advertising and billing are kept off the playback path: `AdView` creation, `MobileAds.initialize`
and `BillingClient.startConnection` all run on background dispatchers; the playback service never
references them. Metrics and instruments are fixed now; numbers are recorded at implementation:

| Metric | Instrument | Baseline source |
|---|---|---|
| Cold start to first frame | `am start -W`, 10 runs, median | measured at implementation, before/after |
| Library scroll jank | `dumpsys gfxinfo <pkg> framestats` over a fixed 20-swipe script | same |
| Banner first fill latency | timestamp trivially logged by the ad slot (`Loaded` event) | same |
| RSS / PSS on library idle | `dumpsys meminfo` after 60 s idle | same |
| Playback start latency | existing player telemetry (time to `STATE_READY`) | same |
| 60-min playback battery | `dumpsys batterystats` delta with banner visible vs not | same |
| APK/AAB size delta | `artifacts/` byte sizes | before: 25 398 812 / 14 074 967 |

No number is claimed in this document; the table is the protocol, `MONETIZATION_TEST_REPORT.md` will
carry the results.

## 8. 20-layer acceptance matrix (summary)

Full, per-layer requirements, risks, scenarios, acceptance criteria, evidence and blockers:
`TEST_MATRIX.md`. One line each:

| Layer | Baseline | Gate for implementation |
|---|---|---|
| L01 player regression | 335 tests, 42 screenshots green | all existing tests still pass; no player file edited |
| L02 ad placement | n/a | one banner, library only, proven by screenshot + a UI test that fails if an ad node exists on the player |
| L03 ad SDK lifecycle | n/a | init/pause/resume/destroy asserted; no duplicate `loadAd` |
| L04 load failures | n/a | no-fill/offline/init-failure collapse the slot, playback unaffected |
| L05 offline | playback already offline | zero ad requests offline, library usable, no dialogs |
| L06 consent | n/a | no request unless `canRequestAds`; privacy options reachable |
| L07 billing integration | n/a | connect/query/launch/acknowledge proven with fake provider, then Play sandbox |
| L08 verification | n/a | signature check + product-ID match + state rules unit-tested |
| L09 ACL | n/a | table in `SECURITY_ACL.md` §4 implemented as tests, all rows |
| L10 restore | n/a | restore works after cache wipe and on a second install |
| L11 refund/revocation | n/a | revoke on next online query; ads return; documented latency |
| L12 debug/production isolation | n/a | `ReleaseIsolationCheck` fails on demo IDs / fake provider / test entitlements in release |
| L13 privacy | stale docs | new Data Safety, ads declaration, ad-ID declaration, policy text |
| L14 dependency security | OSV 0 advisories | OSV clean with 3 new coordinates; no GPL |
| L15 memory | n/a | `AdView.destroy()` called at least once per screen instance; no retained activity |
| L16 CPU/battery | n/a | ≤ 2 % frame-time and battery change vs baseline, measured |
| L17 a11y/UX | 42 screenshots | Go Ad-Free sheet readable at 320 dp, TalkBack labels, price announced |
| L18 long playback | RC1 stable | 60-min run unaffected with banner live in library |
| L19 build/signing | rc1 signed | identical signing config, versionCode 29, AAB verifies |
| L20 Play policy | n/a | ads policy, billing policy, families, data safety all satisfied |

## 9. External blockers (cannot be closed from this environment)

| # | Blocker | Impact | Owner action |
|---|---|---|---|
| B1 | No real AdMob App ID / banner unit | LIVE mode cannot be enabled or tested | create AdMob account + app + banner unit |
| B2 | No AdMob privacy message configured | UMP has nothing to show; EEA users would be asked nothing | configure Privacy & messaging |
| B3 | Real purchase requires a Play-listed package | `com.skplayer.app.debug` cannot transact; upload-key APK cannot install over the Play-signed 3.5.1 | put 4.1 on an internal testing track, add license testers |
| B4 | No backend | T2 server verification not available; revocation detected only on next online query | decide whether to host (out of 4.1 scope) |
| B5 | No physical device here | every device row stays BLOCKED | owner runs `DEVICE_ACCEPTANCE_CHECKLIST.md` |
| B6 | Vision tool unavailable (HTTP 403) | screenshots cannot be claimed as visually reviewed | owner reviews the PNGs |
| B7 | `app-ads.txt` needs a hosted domain | ad revenue integrity | publish on `sk.vizhi.me` |
| B8 | Play Console declarations | "Contains ads", ad ID, Data Safety are console acts | owner updates console |

## 10. Implementation phases (after approval)

| Phase | Content | Exit gate |
|---|---|---|
| P1 | `monetization/config` + `AdsModeResolver` + isolated `ReleaseIsolationCheck`; tests | unit tests green, release provably OFF |
| P2 | Consent + AdManager + banner composable in the library bottom bar; debug TEST mode | banner visible in debug, absent in release, no player edits |
| P3 | Billing gateway + entitlement store + verification + Go Ad-Free sheet; fake provider in `src/debug` only | entitlement rows pass, fake provider cannot leak |
| P4 | Privacy/Data Safety docs, ad-ID audit, `app-ads.txt` guide | docs merged, manifest delta reviewed |
| P5 | Full regression, instrumentation, 2× clean L01–L20 audits, test APK + pre-release | two consecutive clean audits, assets verified |

## 11. Files inspected for this plan

`app/build.gradle.kts`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`,
`app/src/main/AndroidManifest.xml`, `app/src/main/java/com/skplayer/app/MainActivity.kt`,
`…/ui/LibraryScreen.kt`, `…/ui/NowPlayingBar.kt`, `…/ui/PlayerScreen.kt` (structure only),
`…/ui/LevelGate.kt`, `…/playback/BackgroundPlayback.kt`, `…/service/PlaybackService.kt` (structure),
`tools/audit_13_layers.py`, `docs/AUDIT_13_LAYERS.md`, `docs/RC1_VERIFICATION.md`,
`DEVICE_ACCEPTANCE_CHECKLIST.md`, `WORK_PROGRESS.md`, `THIRD_PARTY_NOTICES.md`, `ARTIFACTS` hashes in
`artifacts/4.1/SHA256SUMS.txt`, plus Google's AdMob 24.5.0+ / UMP 4.0.0 / PBL 9.1.0 documentation
(release notes, test-ad IDs, adaptive-banner guide, Billing integration + migration guides).

## 12. Verdict

The scope is implementable without touching the player, the service, the queue or the storage layer.
The plan is technically complete, the trust boundaries are explicit, and the only unresolved items are
owner- or environment-bound (B1–B8). Two independent review passes are recorded in
`PLAN_AUDIT_REPORT.md`; the second pass found and fixed five planning defects before delivery.

**Readiness: ready for owner approval to implement.** No code, dependency, APK or tag was changed by
this planning mission.

---

# Revision 2 — the owner's ten planning findings, resolved

This revision answers the review of `f4fa6de`. Every finding is closed by a change to the plan *and*,
where the finding described a design rather than a document, by the implementation that now exists in
this branch.

| # | Finding | Resolution | Where |
|---|---|---|---|
| 1 | `AdView` operations and `loadAd` must run on the main thread | `AdView` construction, `loadAd`, `pause`, `resume`, `destroy` all happen in `AndroidView` factory / `onRelease` / a lifecycle observer, which Compose runs on the main thread; `AdManager` has exactly one `loadAd` call site (layer L17 counts it). Initialisation is also main-thread. | `DebugMonetization.kt`, `ARCHITECTURE.md` §3.2 |
| 2 | Release OFF mode must not crash on a missing/invalid AdMob id; prefer excluding the SDK from the no-ads production variant | Done structurally: all three SDKs are `debugImplementation`, the release implementation is a no-op, and the AdMob `<meta-data>` exists only in the debug manifest. The release APK contains **0** ad/billing/UMP classes (verified on the dex, layer L15). There is no id to be wrong. | `app/build.gradle.kts`, `src/release/.../MonetizationFactory.kt`, `src/debug/AndroidManifest.xml` |
| 3 | A token hash and timestamp alone are not proof | The cache payload is sealed with an HMAC whose key lives in Android Keystore (`KeystoreEntitlementSeal`); an unsealed, edited, truncated or foreign-key entry decodes to nothing and is deleted on read. `EntitlementPolicy` also refuses any cache when `cacheVerified` is false. | `EntitlementCodec.kt`, `EntitlementStorage.kt`, `SECURITY_ACL.md` §5.1 |
| 4 | Inconsistent acknowledgement / ACTIVE rules | One rule everywhere: **ACTIVE = matching product + `PURCHASED` + valid signature**; acknowledgement is a follow-up obligation returned as `needsAcknowledge` and retried, never a precondition. | `EntitlementPolicy.kt`, `SECURITY_ACL.md` §4 ACL-02/06, `ARCHITECTURE.md` §6 |
| 5 | Preserve verified lifetime access offline; reconcile when Play returns | A verified lifetime purchase stays ACTIVE while Play cannot answer, with no expiry; every successful query is authoritative and reconciles (a refund flips to REVOKED, an absent purchase on a new account flips to NONE). The 30-day rule is gone from every document. | `EntitlementPolicy.kt`, `ARCHITECTURE.md` §6 |
| 6 | State client verification limits honestly; keep server verification optional | Restated with the exact threat model: T1 stops edited files, copied JSON and foreign tokens, not a patched APK; T2 remains a documented owner decision (D2), with no registration and no service-account credential in the app. | `SECURITY_ACL.md` §5 |
| 7 | Rollback must not pretend a compile-time flag can be flipped remotely | Rewritten: the ads/billing flags are compiled in, so turning them off for an installed app requires a new build. Rollback = halt the staged rollout / ship a new build; the feature flag only helps *before* publishing. | `IMPLEMENTATION_ROADMAP.md` §4 |
| 8 | Verify SDK compatibility, consent, Data Safety and license-tester flows against Google documentation | Versions re-checked against Google Maven metadata and the official guides: AdMob 24.5.0 (25.x is Kotlin-2.3 metadata, rejected by Kotlin 2.0.20), UMP 4.0.0, Billing 9.1.0. Consent flow, Data Safety entries and the license-tester/internal-track flow are recorded with their sources. | `PLAY_STORE_SETUP.md`, `ADMOB_LIVE_SETUP.md`, `GOOGLE_PLAY_BILLING_SETUP.md` |
| 9 | Keep the purchase option unavailable in production while configuration is not ready | `MonetizationConfig.offerAvailable` is false whenever billing is DISABLED, and the release build type links no billing SDK at all; the Go Ad-Free row and sheet therefore do not exist in a production build. | `MonetizationConfig.kt`, `LibraryScreen.kt` |
| 10 | Reconcile inconsistencies, audit counts and version naming | Versions unified (24.5.0 / 4.0.0 / 9.1.0), test counts restated (335 existing + 91 new = **426**), audit numbering fixed at L01–L20 additive to L1–L13, and the version story is explicit: the development test build stays `4.1.0` / versionCode 28 on the `com.skplayer.app.debug` identity; a shipping build with ads or billing becomes `4.2.0` / 29. | this file, `TEST_MATRIX.md`, `IMPLEMENTATION_ROADMAP.md` |

## Scope check (unchanged from V1)

One adaptive banner on the library only · USD 1 lifetime non-consumable · no subscription · no ads in
the player, PiP, notification, background session or settings · no interstitial/rewarded/app-open ·
no feature gating · no change to the playback engine, the queue or the storage layer.
