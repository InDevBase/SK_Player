# SK Player 4.2 — Requirements-to-Implementation Traceability Audit & Release Readiness

Date: 2026-12-28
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
| TA-14 | Nested `SimpleCache` eviction preserving metadata | Missing | Ported (`walkTopDown()` excluding `uid`, `*.exi`, `*.db*`; lock-safe + generation-tracked `StreamBoostCache`) |
| TA-15 | Dynamic `Player4Palette.colorScheme()` + `SkDemoTheme` + dark player preview | Missing | Ported (`ui/player4/Theme.kt`, `Player4Activity.kt`, `B2SettingsScreens.kt`) |
| TA-16 | Resume reconciliation for active users | Present | Retained (`MainActivity.onResume()` calls `Premium.refresh()`) |
| TA-17 | App icon alias namespace resolution | Present | Retained (`LauncherIcon.kt` uses `com.skplayer.app.*`) |
| TA-18 | Accessibility on custom chips/icon rows | N/A | `01dbab4` uses 48 dp `B2Button` rows in `ProInfoSheet` |

## 2. Full Engineering Audit Defects Fixed on `reconcile/4.2-ta-fixes`

| ID | Severity | Area | Defect Found | Fix | File(s) |
|---|---|---|---|---|---|
| OA-01 / H-1 | High | Foreground service lifecycle & crash safety | `Player4NotificationService.onCreate()` eagerly created an ownerless `ExoPlayer` via `get()`; after switching to `peek()`, a `startForegroundService()` race with `holder.release()` could exit `onStartCommand()` via `stopSelf()` without calling `startForeground()` (`ForegroundServiceDidNotStartInTimeException` on Android 8+) | `onCreate()` uses `peek()` + tracked `attachedHolder`; `show()` guards `peek() != null`; `onStartCommand()` satisfies Android 8+ `startForeground()` + `stopForeground(STOP_FOREGROUND_REMOVE)` before `stopSelf()` via pure `NotificationServicePolicy` | `Player4NotificationService.kt` |
| H-2 | High | Cache-limit concurrency & active streaming | Rapid cache-limit taps in `ProInfoSheet` raced unserialized on the UI `scope` (and cancelled on sheet dismiss); releasing `SimpleCache` left active `CacheRoutingDataSource` pointing at a released cache | Serialized `applyStreamCacheLimit()` on `StreamBoostRuntime.ioExecutor` reading the latest persisted `prefs.cacheMiB`, added `StreamBoostCache` generation invalidation in `CacheRoutingDataSource`, and disabled overlapping buttons while applying | `StreamBoostRuntime.kt`, `B2App.kt` |
| H-3 | High | Player adopt & engine-rebuild lifecycle | `Player4Activity.onNewIntent()` called `setIntent(intent)` before checking `EXTRA_ADOPT`, overwriting the original queue/URI intent with an adopt-only intent; any subsequent `recreate()` (background audio `bg:on`/`bg:off` or decoder switch) hit the `adoptOnly` guard with `PlaybackEngineHolder.peek() == null` and called `finish()`, killing the player (caught live by CI `emulator-qa` run `52264679143`) | Kept original intent intact on live adopt via `Player4MediaPolicy.shouldReplaceIntentOnNewIntent()`; preserved active queue/index/URI-read-grant without `EXTRA_ADOPT` before `recreate()` in `LaunchedEffect(playerState.recreateForPrefs)` | `Player4Activity.kt`, `Player4MediaPolicy.kt` |
| OA-02 | Medium | Player theme consistency | `Player4Palette.apply()` only ran in `onCreate()`, missing theme/entitlement changes on return from background/PiP | Also call `Player4Palette.apply(applicationContext)` in `Player4Activity.onStart()` | `Player4Activity.kt` |
| UX-01..09 | Medium | Playback UI/UX & accessibility | Missing buffering spinner; hardcoded `"2× speed"` hold pill; HUD/toast ignored status/nav bar insets; remaining-time clock froze during scrubbing; `SeekBar` thumb never highlighted while scrubbing & TalkBack `setProgress` multiplied ms×ms and sought on 0-duration items; hardcoded `"10 seconds"` TalkBack labels; `UnlockChip` stuck at 46 dp; stale `"prototype"` drawer copy; Sound Boost & Subtitle Style chips < 48 dp | Added `isBuffering` + `adopt()` sync + centered `CircularProgressIndicator`; dynamic `formatHoldSpeedLabel`; inset-aware HUDs/toast; live `shownMs` clock; active `SeekBar` thumb + pure `SeekBarAccessibility.resolveTargetMs`; dynamic rewind/forward labels; 48 dp `UnlockChip` & dialog chips with `Role.RadioButton` & `onCyan`; production 4.2 Help/Open copy | `Player4State.kt`, `PlayerScreen.kt`, `SeekBar.kt`, `Dialogs.kt`, `PlayerDialogsExtra.kt` |
| UX-10 / M-2 | Medium | PiP & portrait transport layout | Overflow drawer remained visible inside PiP; portrait `+10` button clipped off right edge on 320–360 dp screens; `TransportRow` and `ChromeTap` hit boxes diverged; compact buttons fell below 48 dp width | Gated drawer/dialogs/HUDs/toast on `!pipActive` + closed drawer/dialog on `onPictureInPictureModeChanged(true)`; unified `TransportLayout.compute()` across `TransportRow` and `ChromeTap` keeping all 6 controls `>= 48 dp` wide with zero clipping/overlap from `320 dp` to landscape | `PlayerScreen.kt`, `Player4Activity.kt`, `ChromeTap.kt` |
| M-1 / L-1 | Medium | Premium theme preview UX | Tapping "Light" during Midnight AMOLED preview silently saved `themeLight = true` with no visual change; footer said `"Selected"` while previewing | Tapping Light exits AMOLED preview immediately so visual state matches persisted pref; footer reads `"Previewing · …"` during preview | `B2App.kt`, `B2SettingsScreens.kt` |
| OA-03 / L-2 | Low | Lint & code hygiene | 3 `ObsoleteSdkInt` (`minSdk = 26`) checks and unused imports in `SeekBar.kt` | Removed obsolete SDK checks (`lintRelease` warnings 31 → 28) and unused imports | `Player4Activity.kt`, `Player4NotificationService.kt`, `SeekBar.kt` |
| CI-01 / M-4 / M-5 | Medium | CI & emulator QA integrity | `android-verify.yml` ran legacy 4.1 `:playerdemo:lintDebug`, silently hid missing APK artifact copy (`|| true`), and overwrote `testPreviewUnitTest` report during `-PrenderQa`; `emulator_qa_42.sh` had silent no-op debug commands and no assertions | Updated `android-verify.yml` for 4.2 Preview/Release + manifest check + preserved `testPreviewUnitTest-full` + x86_64 `-PrenderQa` renders + 16 KB alignment + KVM Android 14 emulator QA with hard assertions (playback progress, seek, lock/unlock, drawer, dialogs, PiP entry/exit/restore, sidecar `.srt`, `bg:on`/`bg:off`, zero crashes) | `.github/workflows/android-verify.yml`, `tools/emulator_qa_42.sh`, `DebugBridge.kt` |

## 3. Automated Verification Evidence (Local + GitHub Actions CI)

| Check | Command / Environment | Verdict | Evidence |
|---|---|---|---|
| Preview JVM unit tests | `./gradlew :app:testPreviewUnitTest` | **PASS** | 38 suites, **466 tests**, 0 failures, 0 errors, 0 skipped |
| Release JVM unit tests | `./gradlew :app:testReleaseUnitTest` | **PASS** | 38 suites, **466 tests**, 0 failures, 0 errors, 0 skipped |
| Release lint | `./gradlew :app:lintRelease` | **PASS** | **0 errors, 28 warnings** (24 `UseKtx`, 2 intentional `ApplySharedPref`, 1 intentional `DiscouragedApi`, 1 false-positive `ImplicitSamInstance`) |
| Preview APK | `./gradlew :app:assemblePreview` | **PASS** | `app-preview.apk` (`30,916,010 B`, SHA-256 `4424cd62cbfdaccc3ffe3a677e481c680cfc15dbd302b21eb565c0815bc851b5`) |
| Release APK (R8) | `./gradlew :app:assembleRelease` | **PASS** | `app-release-unsigned.apk` (`8,283,375 B`, SHA-256 `bb16496fb4f92d4d8ee4d2b10944c158706de660e0c90e1773edc40d8a84cd4d`) |
| Release AAB (R8) | `./gradlew :app:bundleRelease` | **PASS** | `app-release.aab` (`12,279,883 B`, SHA-256 `b72e12bfe25aa0579a28af7a2166c2cc49cc99c03719d54cfeba416e6d4f7683`) |
| Manifest verification | `tools/check_42_manifest.py` (source + preview + release) | **PASS** | 3/3 manifests verified (`ClassicLauncher=true`, `EmeraldLauncher=false`, `PlaybackService` present) |
| Host Robolectric renders (`-PrenderQa`) | GitHub Actions `ubuntu-24.04` (x86_64, run `52272592122`) | **PASS** | 3/3 tests PASS, 18 Android 14 native PNG renders generated (`aarch64` local host remains N/A for x86_64 `.so`) |
| 16 KB ELF & zipalign | GitHub Actions `ubuntu-24.04` (run `52272592122`: `check_16kb.py`, `check_no_experimental_native.py`, `zipalign -P 16`) | **PASS** | Verified on `app-release-unsigned.apk` |
| Automated Emulator QA | GitHub Actions KVM Android 14 API 34 (`tools/emulator_qa_42.sh`, run `52272592122`) | **PASS** | Real H.264 playback progress (`2997→7566 ms`), seek (`31799 ms`), lock/unlock, drawer, SoundBoost/SubtitleStyle/Stereo dialogs, PiP entry/exit/restore (`+3553 ms`), sidecar `.srt` (`sbSubCfg=1`), `bg:on` (`owner=process`, `playing=true`, `livePos=83378 ms`), `bg:off` (`owner=screen`, `playing=true`, `livePos=88926 ms`), zero `FATAL EXCEPTION`s |

## 4. BLOCKED Gates (Separated from Automated Emulator Verification)

1. **Physical-Device Verification (BLOCKED — no connected physical phone; Emuly `phone-vivid-whale` blocked by GitHub Codespaces billing 409):**
   - Audible stereo separation (`Original`/`Mono`/`Left`/`Right`/`Swap`), Bluetooth routing & becoming-noisy pause, physical notification shade buttons, TalkBack speech & `SeekBar` accessibility gesture, live `SimpleCache` SQLite eviction under real network streaming, OEM launcher icon switch (`ClassicLauncher` ↔ `EmeraldLauncher`), hardware notch/foldable/rotation, API 31+ auto-PiP, API 33+ `POST_NOTIFICATIONS` prompt, thermal & low-RAM behavior.
2. **Play Billing Sandbox Verification (BLOCKED — requires Play Console access, `SK_PLAY_PUBLIC_KEY`, and licensed test accounts):**
   - Confirm product ID `skplayer_ad_free_lifetime` and US $0.99 base price in Play Console.
   - Build signed test-track artifact with `-PSK_PLAY_PUBLIC_KEY=<Base64_RSA_Public_Key>`.
   - Verify localized price, purchase + acknowledgement, `ALREADY_OWNED`, restore after reinstall, refund revocation, account switch revocation, and offline sealed-cache persistence.
3. **Production Signing & In-Place Upgrade Validation (BLOCKED — no production keystore in repo, BUG18):**
   - Sign release AAB/APK with production upload key / Play App Signing.
   - Verify in-place `3.5.2 → 4.2.0` (`versionCode = 29`) upgrade data preservation (playback history, hidden folders, preferences) and reinstall/restore.

## 5. Release Readiness Assessment

- **PR #12 Merge into `develop/4.2`:** **READY TO MERGE** (awaiting owner approval) — all automated unit-test (466/466 × 2), release-lint (0 errors), manifest (3/3), 16 KB alignment, x86_64 native render (18 PNGs), R8 APK/AAB, and KVM Android 14 emulator QA (run `52272592122`) gates pass.
- **Production Play Store Release:** **CONDITIONALLY READY** — gated on the owner-dependent physical-device, Play Billing sandbox (`SK_PLAY_PUBLIC_KEY`), and production-signed `3.5.2 → 4.2` upgrade checks in §4.
