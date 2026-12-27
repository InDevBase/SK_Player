# SK Player 4.2 — Requirements-to-Implementation Traceability Audit & Release Readiness

Date: 2026-12-27
Branch: `reconcile/4.2-ta-fixes` (PR #12 targeting `develop/4.2`, based on `01dbab4`)
Application: `com.skplayer.app`, `versionCode = 29`, `versionName = 4.2.0`, `minSdk = 26`, `targetSdk = 36`

## 1. Reconciliation Summary (`01dbab4` vs `5822e2d`)

| ID | Area | Status in `01dbab4` | Resolution on `reconcile/4.2-ta-fixes` |
|---|---|---|---|
| TA-01 | Allocator release on `onReleased` | Missing | Ported with TA-13 (`StreamBoostRuntime.kt`) |
| TA-02 | Legacy Premium flag resurrection | N/A | `01dbab4` uses only Keystore-sealed `verified_purchase` (`EntitlementStore`) |
| TA-03 | Free `emerald` theme preserved | Present | Retained (`B2Theme.kt`: `freePalettes` + separate `"signature"`) |
| TA-04 | Player chrome/dialog theme consistency | Missing | Ported with TA-15 (`ui/player4/Theme.kt`, `Player4Activity.kt`) |
| TA-05 | Full Premium theme preview before purchase | Missing | Ported (`B2App.kt`, `B2SettingsScreens.kt`) |
| TA-06 | Immediate cache-limit change & eviction | Missing | Ported with TA-14 (`StreamBoostPolicy.kt`, `StreamBoostRuntime.kt`, `B2App.kt`) |
| TA-07 | Refund/account-switch disables paid tools | Present | Retained (`PremiumTools.kt`, `Premium.kt`, `B2App.kt`) |
| TA-08 | Post-purchase / restore refresh not throttled | Present | Retained (`Premium.kt`) |
| TA-09 | Low-end perf: no Keystore read per `isActive()` | Present | Retained (`PremiumEntitlement.installSource { owned }`) |
| TA-10 | Low-end perf: no 2 s UI-thread diagnostics write | Present | Retained (on-demand diagnostics in `Player4State`) |
| TA-11 | Device-local backup/transfer exclusions | Present | Retained (`backup_rules.xml`, `data_extraction_rules.xml`) |
| TA-12 | Accessibility (48 dp targets & locked semantics) | Partial | Ported (`ThemeModeButton` 48 dp + `PaletteCard` lock/preview semantics) |
| TA-13 | Single shared `DefaultAllocator` in `AdaptiveLoadControl` | Missing | Ported (`DefaultLoadControl.Builder().setAllocator(allocator).build()`) |
| TA-14 | Nested `SimpleCache` eviction preserving metadata | Missing | Ported (`walkTopDown()` excluding `uid`, `*.exi`, `*.db*`; lock-safe `get`/`applyLimit`) |
| TA-15 | Dynamic `Player4Palette.colorScheme()` + `SkDemoTheme` + dark player preview | Missing | Ported (`ui/player4/Theme.kt`, `Player4Activity.kt`, `B2SettingsScreens.kt`) |
| TA-16 | Resume reconciliation for active users | Present | Retained (`MainActivity.onResume()` calls `Premium.refresh()`) |
| TA-17 | App icon alias namespace resolution | Present | Retained (`LauncherIcon.kt` uses `com.skplayer.app.*`) |
| TA-18 | Accessibility on custom chips/icon rows | N/A | `01dbab4` uses 48 dp `B2Button` rows in `ProInfoSheet` |

## 2. Additional Confirmed Defects Fixed in Full Code Audit (Phase 2 & 3)

| ID | Area | Defect Found | Fix | File |
|---|---|---|---|---|
| OA-01 | Background service lifecycle & memory leak | `Player4NotificationService.onCreate()` accessed `holder` (`PlaybackEngineHolder.get()`), defeating `onStartCommand()`'s `peek()` guard and creating an ownerless `ExoPlayer` on empty restarts | Replaced `holder` with `PlaybackEngineHolder.peek()` + tracked `attachedHolder` listener registration/teardown | `ui/player4/Player4NotificationService.kt` |
| OA-02 | Player theme consistency across background/PiP | `Player4Palette.apply()` only ran in `Player4Activity.onCreate()`, so theme or entitlement changes while backgrounded/in PiP were not reflected on return | Added `Player4Palette.apply(applicationContext)` in `Player4Activity.onStart()` | `ui/player4/Player4Activity.kt` |
| OA-03 | Release lint hygiene | 3 redundant `SDK_INT >= 26` / `< 26` checks (`minSdk = 26`) | Removed the 3 `ObsoleteSdkInt` checks (`lintRelease` warnings 31 → 28) | `Player4Activity.kt`, `Player4NotificationService.kt` |

## 3. Automated Verification Evidence

| Check | Command | Verdict | Evidence |
|---|---|---|---|
| Preview JVM unit tests | `./gradlew :app:testPreviewUnitTest` | **PASS** | 38 suites, **460 tests**, 0 failures, 0 errors, 0 skipped |
| Release JVM unit tests | `./gradlew :app:testReleaseUnitTest` | **PASS** | 38 suites, **460 tests**, 0 failures, 0 errors, 0 skipped |
| Release lint | `./gradlew :app:lintRelease` | **PASS** | **0 errors, 28 warnings** (24 `UseKtx`, 2 intentional `ApplySharedPref`, 1 intentional `DiscouragedApi`, 1 false-positive `ImplicitSamInstance`) |
| Preview APK | `./gradlew :app:assemblePreview` | **PASS** | `app-preview.apk` (30,916,010 B, SHA-256 `e9f01d72c6708d7163e5f9ea726f8bc68ee6dc4a13696be6b5fd8fcd536ae219`) |
| Release APK (R8) | `./gradlew :app:assembleRelease` | **PASS** | `app-release-unsigned.apk` (8,266,991 B, SHA-256 `721783c8bbea7bafc4404bfd4590c68d4075d05e278d07cf922e01bb05cd4bd9`) |
| Release AAB (R8) | `./gradlew :app:bundleRelease` | **PASS** | `app-release.aab` (12,272,840 B, SHA-256 `9844f83a855d7e1995f394921da287642143afccc41a347e8297cc9434a57b02`) |
| Manifest verification | `python3 tools/check_42_manifest.py app/src/main/AndroidManifest.xml app/build/intermediates/merged_manifests/{preview/processPreviewManifest,release/processReleaseManifest}/AndroidManifest.xml` | **PASS** | 3/3 manifests verified (`ClassicLauncher=true`, `EmeraldLauncher=false`, `PlaybackService` present) |
| Host Robolectric renders (`-PrenderQa`) | `./gradlew -PrenderQa :app:testPreviewUnitTest --tests '*PremiumRenderTest' --tests '*PremiumHostTest'` | **BLOCKED (runtime)** | Compiles cleanly; runtime fails with `UnsatisfiedLinkError` because host architecture is `aarch64` (Robolectric 4.14.1 native graphics ships x86_64 Linux `.so` only) |

## 4. BLOCKED Gates & Required Owner Actions

1. **Physical Device Verification (Phase 4 — BLOCKED: no `adb` device, no emulator, no `/dev/kvm`):**
   - Playback/seeking, audible stereo separation (`Original`/`Mono`/`Left`/`Right`/`Swap`), Bluetooth routing & becoming-noisy pause, background audio notification controls, subtitle & audio-track switching, theme switching & transient preview visual capture, live `SimpleCache` eviction on disk, rotation/fullscreen, PiP (API 30 & API 31+ auto-enter), TalkBack speech, and process-death lifecycle recovery.
2. **Play Billing Sandbox Verification (Phase 5 — BLOCKED: no Play Console access, no `SK_PLAY_PUBLIC_KEY`, no licensed test accounts):**
   - Confirm product ID `skplayer_ad_free_lifetime` and US $0.99 base price in Play Console.
   - Build signed test track artifact with `-PSK_PLAY_PUBLIC_KEY=<Base64_RSA_Public_Key>`.
   - Verify with licensed test accounts: localized price display, purchase + acknowledgement, restore after reinstall, `ALREADY_OWNED`, refund revocation, account switch revocation, and offline sealed-cache persistence.
3. **Signed Upgrade & Release Validation (Phase 6 — BLOCKED: no production keystore in repo, BUG18):**
   - Sign release APK/AAB with production upload key / Play App Signing.
   - Verify in-place upgrade from `3.5.2` (`com.skplayer.app`) → `4.2.0` (`versionCode = 29`): playback history, hidden folders, preferences, and reinstall/restore behavior.

## 5. Release Readiness Assessment

**CONDITIONALLY READY** — All automated code, unit-test (460/460 × 2 variants), release-lint (0 errors), manifest (3/3), and R8 APK/AAB build gates **PASS**. Final release sign-off requires completing the owner-gated physical device, Play Billing sandbox (`SK_PLAY_PUBLIC_KEY`), and signed 3.5.2 → 4.2 upgrade checks above.
