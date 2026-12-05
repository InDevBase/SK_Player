# Implementation roadmap

Nothing here is executed yet. This is the work order the owner approves (or amends) after reviewing
`MASTER_PLAN_V1.md`.

---

## 1. Guard rails for every phase

1. `main`, `release/3.5.1-playstore` and tag `v4.1.0-rc1` are never touched.
2. `PlayerScreen.kt`, `PlaybackService.kt`, `playback/**`, `data/**` are **not edited**. A phase that
   seems to need one is a design error and stops for review.
3. Every phase ends with: unit tests green (never fewer than 335 before, 427 target after), lint
   0/0/0, debug+release+androidTest builds, one commit, pushed to `feat/4.1-monetization`.
4. No signing key is created, read or changed. Release signing stays exactly as in RC1.
5. No LIVE mode, no real product activation, no Play upload without written owner approval.

## 2. Phases

### P1 — Configuration and isolation (no visible change)

**Purpose:** make it impossible to ship demo IDs or a test entitlement by construction, before any SDK
is added.

| File | Change |
|---|---|
| `app/build.gradle.kts` | `buildFeatures { buildConfig = true }`; four `buildConfigField`s with safe defaults (`ADS_MODE=OFF`, `ADMOB_APP_ID=""`, `ADMOB_BANNER_UNIT_ID=""`, `BILLING_MODE=DISABLED`); Gradle properties read them, defaults win |
| `app/build.gradle.kts` | `tasks.register("releaseIsolationCheck")` wired into `check` and `assembleRelease` |
| `monetization/config/AdsMode.kt` | new |
| `monetization/config/MonetizationConfig.kt` | new |
| `monetization/config/AdsModeResolver.kt` | new, pure |
| `tools/check_release_isolation.py` | new: greps sources for demo publisher ID, `FakeBilling`, `consumeAsync`, full-screen ad classes; non-zero exit on hit |
| `app/src/test/.../AdsModeResolverTest.kt` | new, 11 tests |
| `app/src/test/.../ReleaseIsolationRulesTest.kt` | new, 5 tests |

Gate: `assembleRelease` fails if a demo ID appears anywhere in `src/main` or `src/release`; all
previously green tests still pass.

### P2 — Consent, ads, banner

| File | Change |
|---|---|
| `app/build.gradle.kts` | `debugImplementation("com.google.android.gms:play-services-ads:24.5.0")`, `debugImplementation("com.google.android.ump:user-messaging-platform:4.0.0")` — debug only, so the release build has no SDK and no application id to get wrong |
| `app/src/main/AndroidManifest.xml` | `<meta-data android:name="com.google.android.gms.ads.APPLICATION_ID" android:value="${adsAppId}">` with a manifest placeholder so the debug build can carry the demo ID and release can carry nothing |
| `monetization/consent/ConsentManager.kt` | new |
| `monetization/ads/AdsPolicy.kt`, `AdManager.kt`, `BannerSlot.kt` | new |
| `monetization/ui/MonetizationStatus.kt` | new (holds ad state + entitlement state) |
| `ui/LibraryScreen.kt` | **one** edit: `bottomBar = { Column { BannerSlot(...); NowPlayingBar(...) } }`, plus wiring the status holder into the settings sheet signature |
| `app/src/test/.../AdsPolicyTest.kt` | new, 14 tests |

Gate: debug build shows one demo banner on the library only; release build shows nothing; the
42-step capture run still passes; player files untouched (`git diff --stat` proves it).

### P3 — Billing, entitlement, Go Ad-Free

| File | Change |
|---|---|
| `app/build.gradle.kts` | `debugImplementation("com.android.billingclient:billing:9.1.0")` |
| `monetization/billing/*` | gateway interface, Play implementation, state, messages |
| `monetization/entitlement/*` | `Entitlement`, `EntitlementPolicy`, `EntitlementStore`, `PurchaseVerifier` |
| `monetization/ui/GoAdFreeSheet.kt` | new sheet with the five states |
| `ui/LibraryScreen.kt` | add the "Go Ad-Free" section (reusing `SettingsSectionLabel`, `SettingsClickRow`) and the sheet host |
| `app/src/debug/.../FakeBillingGateway.kt` | new, debug only |
| `app/src/test/...` | `EntitlementPolicyTest` (26), `PurchaseVerifierTest` (8), `BillingMessagesTest` (10), `BillingStateMachineTest` (12), `EntitlementStoreTest` (6) |
| `app/src/test/resources/` | RSA key fixtures + signed/tampered purchase JSON |

Gate: ACL-01…ACL-20 pass; an ACTIVE entitlement makes `AdsPolicy` return `Hidden` **before** SDK
initialisation (asserted by a test that counts init calls); fake gateway unreachable from release.

### P4 — Privacy, docs, manifest audit

| File | Change |
|---|---|
| `docs/store/PERMISSIONS_DECLARATION_4.1_ADS.md` | new: merged-manifest diff vs RC1 with justification per permission |
| `docs/monetization/PLAY_STORE_SETUP.md` | refresh with measured facts |
| `THIRD_PARTY_NOTICES.md` | add Google Mobile Ads, UMP, Play Billing (Apache-2.0 / proprietary SDK terms — record exactly) |
| `website/` privacy page source (branch `release/3.5.1-playstore` has the live copy) | owner-facing text for ads, ad ID, consent, billing |
| `docs/RELEASE_NOTES_4.2.md` | new (version bump rationale) |

Gate: docs state the previous "no data collected" declaration is void; every permission justified;
no GPL.

### P5 — Full verification and delivery

1. Full regression: unit ≥ 427, lint 0/0/0, `assembleDebug`/`assembleRelease`/`bundleRelease`/
   `assembleDebugAndroidTest`.
2. Instrumentation: the existing 42-step harness + new steps (library banner, ad-free library hidden
   banner, Go Ad-Free states, collapsed banner on failure, consent form under debug EEA geography).
3. 16 KB and native allow-list checks (expected unchanged: neither SDK ships a `.so`).
4. OSV + secret sweep + licence audit (L14).
5. Two consecutive clean L01–L20 audit rounds on the delivered commit.
6. `MONETIZATION_TEST_REPORT.md` with the simulated/real split and blockers.
7. Test APK + signed release APK/AAB + SHA-256, uploaded to a **new** pre-release
   `v4.2.0-monetization-test` — the RC1 release `v4.1.0-rc1` is never modified.
8. Download verification of every uploaded asset.

## 3. Estimated size of the change

| Area | New code | Edited existing files |
|---|---|---|
| Config + isolation | ~250 lines Kotlin, ~120 lines Python | `app/build.gradle.kts` |
| Ads + consent + banner | ~600 lines Kotlin | `AndroidManifest.xml`, `LibraryScreen.kt` (2 hunks) |
| Billing + entitlement + UI | ~1 100 lines Kotlin | `LibraryScreen.kt` (1 hunk), `MainActivity.kt` (possibly zero) |
| Tests | ~1 400 lines Kotlin | — |
| Docs | 6 files | 4 files |

No file in `playback/`, `data/`, `service/` or `ui/PlayerScreen.kt` is expected to change. If one
must, that is an escalation, not a silent edit.

## 4. Rollback plan

| Level | Action |
|---|---|
| Feature rollback (no release) | flip `ADS_MODE=OFF` / `BILLING_MODE=DISABLED` in Gradle defaults: banner and sheet disappear, entitlement code becomes unreachable; no user-visible change, no data loss |
| Release rollback (published build) | halt the staged rollout in Play Console; the previous 3.5.1 (versionCode 26) remains installable; the app has no server component so no data migration is involved |
| Entitlement safety | cache is advisory: clearing app data forces a fresh Play query, so a bad cache can never strand a paying user permanently |
| Code rollback | `git revert` the phase commits on the branch; RC1 tag remains the delivery point |

## 5. Order of owner decisions still required

| # | Decision | Recommended default |
|---|---|---|
| D1 | Approve implementation at all | approve P1+P2 first (ads OFF/TEST), billing later |
| D2 | Server-side verification (T2) yes/no/decide later | later; ship T1 |
| D3 | Offline behaviour for a cached lifetime purchase | keep it while Play is unreachable, reconcile on the next successful query (implemented) |
| D4 | Ship 4.1 with ads OFF, or wait for real IDs and ship LIVE in one step | ship with OFF; LIVE in 4.2 or 4.1.1 |
| D5 | Refund latency acceptance (up to 5 min + next launch/resume) | accept for T1 |
| D6 | Ads on the library only, or also in folder views later | library only, as approved |
