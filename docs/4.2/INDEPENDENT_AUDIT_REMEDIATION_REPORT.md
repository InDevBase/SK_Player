# SK Player 4.2 — Independent Audit Remediation Report

- **Branch:** `design/4.2-ux-sprint` (isolated; PR #12 and `develop/4.2` untouched; nothing merged or released)
- **Verified Code Commit SHA:** `200a000f2738e3bd2f0660736c657a2988f0f82b` (`200a000`)
- **CircleCI Pipeline Evidence (Free Tier):** Pipeline #9 (`id=8223df5d-ffbd-4bac-96bd-364f8acea09a`, workflow `a3eb0162-a16b-41a5-bfeb-51b5e1c19b75`)
  - **Job #15 `build-and-unit-test`:** **PASS** (494/494 Preview & Release JVM tests, 5/5 Robolectric host/render tests, 0 Release lint errors, 3/3 manifests, 16 KB ELF + native allow-list + `zipalign -P 16`, **0 debug symbols in Release DEX**)
  - **Job #16 `emulator-qa` (Android 14 / API 34 KVM x86_64):** **PASS** (**169/169 assertions, 0 FAIL, 0 FATAL/FGS/CacheException across 62,433 logcat lines**)

---

## 1. Root-Cause Analysis

### 1.1 Live Premium Entitlement Not Observed During Active Playback
- **Root Cause:** `PremiumEntitlement` (`StreamBoostRuntime.kt`) only exposed a synchronous boolean getter `isActive(context)` without an observable flow or change notifier. `Player4Activity` only called `Player4Palette.apply(...)` in `onCreate()` and `onStart()`, and `Player4Activity.onResume()` never triggered `Premium.refresh()`.
- **Impact:** Delayed Play cache initialization (`Premium.init()` IO coroutine), live in-session purchases/restores, or live Play refunds/revocations while `Player4Activity` was playing did not update `Player4Palette.activeStyle`, palette colors, or `PremiumTools` until activity restart or process kill.

### 1.2 Premium Preview Isolation Leaks & Global Mutation
- **Root Cause A (Stale `onNewIntent`):** `Player4Activity.onNewIntent()` updated the media queue via `openQueue()` without clearing/re-applying `Player4Palette` or separating preview sessions from real playback. Opening a real video via `onNewIntent` while in a free preview left the free user on a Premium style.
- **Root Cause B (Unrestricted `EXTRA_PREVIEW_STYLE`):** `Player4Activity` honored `EXTRA_PREVIEW_STYLE` on any intent instead of restricting it to an explicitly authorized demo preview session (`EXTRA_PREVIEW_SESSION == true && EXTRA_DEMO == true`).
- **Root Cause C (Background / PiP / Process Death Persistence):** Leaving a demo preview to background (`onStop`), entering PiP, or restoring a process-killed preview (`savedInstanceState != null`) did not terminate or strip the transient preview.
- **Root Cause D (Real Queue / History / Prefs Pollution):** Demo previews attached to the process-owned `PlaybackEngineHolder` when Background Audio was enabled (overwriting the user's real background queue!), persisted `demo_16x9` into `sk_player_queue.xml`, wrote resume/watched checkpoints to `PlaybackHistory`, and mutated global `Player4Prefs` / `BackgroundPlayback` / `SleepTimer` when the user tapped settings during preview.

### 1.3 Main Settings ↔ Player Settings Synchronization Drift
- **Root Cause A (One-Time Initialization in `B2App`):** `B2App` initialized `resumeEnabled`, `autoPlayNext`, `backgroundAudio`, `keepScreenOn`, `seekStepS`, `autoHideMs`, `orientationLock`, and `preferSoftwareDecoder` once inside `remember { ... }`. Returning from `Player4Activity` (`ON_RESUME`) never reloaded preferences, leaving Main Settings stale after in-player edits.
- **Root Cause B (No Live Sync Into Running Player):** `Player4Activity` only called `applyPreferences()` in `onCreate()`, never re-syncing on `onStart()`/`onNewIntent()` or `SharedPreferences` change events.
- **Root Cause C (Asymmetric Controls & Idle Holder Drift):** `SettingsTabContent` lacked `Auto play next` and read `prefs.resumeEnabled` non-reactively; `B2PlaybackSettingsContent` lacked subtitle defaults; changing `preferSoftwareDecoder` in Main Settings did not release an idle `PlaybackEngineHolder`.
- **Root Cause D (Missing 3.5.2 → 4.2.0 Legacy Pref Migration):** 3.5.2/4.1 `sk_player_settings.xml` (`orientation_mode`) and `sk_player_subtitle_style.xml` (`size`, `color`, `background`, `bottom`) were not migrated into 4.2's `sk_player_p4.xml`.

### 1.4 Security & Credential Exposure Findings
- **Root Cause A (Unsanitized URL in `VideoInfoDialog`):** `PlayerDialogsExtra.kt` rendered `"Source" to state.clip.uri`, exposing signed URL query tokens (`?token=...`) and inline URL credentials (`user:pass@host`) in plaintext.
- **Root Cause B (Unsanitized External Provider Display Name):** `MediaEntry.ofUri()` displayed raw provider `DISPLAY_NAME` / URL path segments without `UriSafety.safeLabel(...)`.
- **Root Cause C (Missing Defense-in-Depth Guards & Backup Exclusions):** `Player4State.debug*` methods relied solely on `Player4Activity`'s `BuildConfig.DEBUG` guard around `registerDebugBridge`; `backup_rules.xml` and `data_extraction_rules.xml` omitted `sk_test_entitlement.xml` and `sk_stream_boost_diag.xml`.

---

## 2. File-by-File Change Summary

| File | Changes Made |
|---|---|
| `app/src/main/java/com/skplayer/app/playback/StreamBoostRuntime.kt` | Added reactive `PremiumEntitlement.revisionFlow`, `activeFlow`, `notifyChanged()`, and `BuildConfig.DEBUG`-gated `setDebugOverride()` for live entitlement observation. |
| `app/src/main/java/com/skplayer/app/monetization/Premium.kt` | Routed every `owned` transition (init cache load, Play query grant/restore/pending/revocation) through `updateOwned()` calling `PremiumEntitlement.notifyChanged(app)`. |
| `app/src/main/java/com/skplayer/app/ui/player4/PlayerStyle.kt` | Added pure, JVM-testable `PreviewSessionPolicy` (`authorizePreviewStyleId`, `shouldClosePreviewOnStop`, `shouldRecreateOnIntentTransition`). |
| `app/src/main/java/com/skplayer/app/ui/player4/Theme.kt` | Added `allowPreview` gate to `Player4Palette.apply(...)` and returned `ResolvedPlayerStyle` for live fallback detection. |
| `app/src/main/java/com/skplayer/app/ui/player4/PipPolicy.kt` | Added `isPreviewSession: Boolean = false` parameter to `PipPolicy.shouldEnter(...)` blocking PiP during demo style previews. |
| `app/src/main/java/com/skplayer/app/playback/PlaybackQueueManager.kt` | Added `persistQueue: Boolean = true` parameter so ephemeral demo previews never read or overwrite `sk_player_queue.xml`. |
| `app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt` | Observed `PremiumEntitlement.revisionFlow` live during playback; added `Premium.refresh()` in `onResume()`; enforced `EXTRA_PREVIEW_SESSION` + `EXTRA_DEMO` authorization, ephemeral screen-owned engine for previews, process-death preview strip, `onNewIntent` mode-boundary recreation, PiP block & `onStop` preview closure, and live `Player4Prefs.observeSharedSettings`. |
| `app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt` | Added `ephemeralSession` mode guarding all writes to `PlaybackHistory`, `Player4Prefs`, `PlaybackQueueManager`, `BackgroundPlayback`, `SleepTimer`, and `PremiumTools`; added `onEntitlementChanged()` (uninterrupted mid-playback fallback), reactive `resumeEnabled`/`autoPlayNext`/`preferSoftwareDecoder`, `syncPreferencesFromStore()`, and `BuildConfig.DEBUG` guards on all `debug*` methods. |
| `app/src/main/java/com/skplayer/app/ui/player4/Player4Prefs.kt` | Added `PlayerSettingsSnapshot`, `observeSharedSettings()`, and non-destructive `LegacySettingsMigration` (`sk_player_settings` + `sk_player_subtitle_style` → `sk_player_p4`). |
| `app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt` | Bound `SettingsTabContent`, `DecoderTabContent`, and `AspectTabContent` to reactive `Player4State` properties; added `Auto play next`, `Decoder engine`, and `Subtitles & styling` links. |
| `app/src/main/java/com/skplayer/app/ui/b2/B2App.kt` | Collected `PremiumEntitlement.revisionFlow` live; registered `observeSharedSettings` + `ON_RESUME` full settings sync; wired subtitle defaults; released idle `PlaybackEngineHolder` on decoder change. |
| `app/src/main/java/com/skplayer/app/ui/b2/B2SettingsScreens.kt` | Added `Subtitle defaults` card (`Text size`, `Subtitle colour`, `Subtitle background`, `Lift subtitles above controls`) to Settings → Playback backed by `Player4Prefs`. |
| `app/src/main/java/com/skplayer/app/MainActivity.kt` | Observed `PremiumEntitlement.revisionFlow` on `PermissionScreen` for live theme updates. |
| `app/src/main/java/com/skplayer/app/ui/player4/PlayerDialogsExtra.kt` | Sanitized `VideoInfoDialog` `"Source"` via `UriSafety.sanitizeUrl()` and `"Clip"` via `UriSafety.safeLabel()`. |
| `app/src/main/java/com/skplayer/app/ui/player4/MediaEntry.kt` | Sanitized external provider display names via `UriSafety.safeLabel()`. |
| `app/src/main/java/com/skplayer/app/ui/player4/DebugBridge.kt` | Added `BuildConfig.DEBUG` defense-in-depth checks plus `entitlement:` & `speed:` debug commands and extended `SKSTATE` telemetry (`ephemeral`, `speed`, `autoHide`, `autoNext`, `keepOn`, `swPref`). |
| `app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml` | Excluded `sk_test_entitlement.xml` and `sk_stream_boost_diag.xml` from cloud backup and device transfer. |
| `app/src/test/java/com/skplayer/app/ui/player4/AuditRemediationTest.kt` | New JVM regression suite (6 tests) for live entitlement flow, preview isolation policy, 3.5.2 migration mapping, and URI sanitization. |
| `tools/render/PremiumHostTest.kt` | Expanded Robolectric integration tests proving real `SharedPreferences` 3.5.2 migration, live `observeSharedSettings`, live `setDebugOverride`, and `intentForPreview` isolation. |
| `tools/check_release_security.py`, `.circleci/config.yml` | Added automated Release APK DEX scan asserting zero debug entitlement/bridge symbols in `app-release-unsigned.apk`. |
| `tools/emulator_qa_42.sh` | Added live mid-playback entitlement revocation on same PID, isolated demo preview + `onNewIntent` cleanup + zero global prefs mutation, forged preview extra rejection, rapid style switching, hold-to-2x, loop/shuffle, and sleep timer checks. |

---

## 3. Reproduction Steps & Fixes Verified

1. **Live Mid-Playback Entitlement Revocation:**
   - *Before (`d5d2237`):* Play multilingual video in `power_player` → revoke entitlement while playing → chrome remained stuck on `power_player` until process kill / restart.
   - *After (`200a000`):* Verified on Android 14 KVM emulator in **same PID `7779`** (`entitlement:off` mid-playback without restart): `style` switched live `power_player → cinematic_minimal`, `stylePreview=false`, `playing=true` uninterrupted, position advanced `111543 ms → 121154 ms`, `audLang=ta`, `subOff=true`, `speed=1.5`, `q=0/2`, real touch Pause/Play worked immediately (`04m-live-revocation-fallback.png`).
2. **Stale Preview in `onNewIntent()` & Global Prefs Pollution:**
   - *Before (`d5d2237`):* Free user opened preview → received real video via `onNewIntent` → retained `premium_modern`, and preview writes modified `sk_player_p4.xml` / `sk_positions.xml` / `sk_player_queue.xml`.
   - *After (`200a000`):* Verified on Android 14 KVM emulator: demo preview ran with `ephemeral=true`, `pipSup=false`, `stylePreview=true`, changed `seekstep:30` in-memory, then transitioned via `onNewIntent` to real video → `style=cinematic_minimal`, `stylePreview=false`, `ephemeral=false`, global `seekStep=10` untouched, Tamil audio & subtitle-off preserved.
3. **Forged Preview Extras on Real Media:**
   - *Before (`d5d2237`):* Passing `EXTRA_PREVIEW_STYLE=power_player` on a real video intent rendered `power_player` for a free user.
   - *After (`200a000`):* Verified on Android 14 KVM emulator: launching real media with `--ez previewSession true --es previewStyle power_player` (without `demo=true`) rejected preview → `style=cinematic_minimal`, `stylePreview=false`, `ephemeral=false`.
4. **Main Settings ↔ Player Settings Drift:**
   - *Before (`d5d2237`):* Changing `seekStep`, `autoHideMs`, `orientationLock`, `keepScreenOn`, `resumeEnabled`, or `preferSoftwareDecoder` in Player Settings left Main Settings displaying stale values until app restart.
   - *After (`200a000`):* Verified via `PremiumHostTest` (`legacy352SettingsMigrateNonDestructivelyAndSharedSettingsSyncLive`) and `B2App` `observeSharedSettings` + `ON_RESUME` sync.

---

## 4. Before / After Test Evidence

| Verification Gate | Before (`d5d2237` / Pipeline #8) | After (`200a000` / Pipeline #9) |
|---|---|---|
| `:app:testPreviewUnitTest` | 39 suites, 488 tests, 0 failures | **40 suites, 494 tests, 0 failures, 0 skipped** |
| `:app:testReleaseUnitTest` | 39 suites, 488 tests, 0 failures | **40 suites, 494 tests, 0 failures, 0 skipped** |
| Robolectric `PremiumRenderTest` + `PremiumHostTest` | 3 tests (21 PNGs), 0 failures | **5 tests (21 PNGs), 0 failures** |
| `:app:lintRelease` | 0 errors (31 warnings) | **0 errors** (32 warnings) |
| Merged Manifest Gate (`check_42_manifest.py`) | 3/3 PASS | **3/3 PASS** |
| 16 KB ELF + Native Allow-List + `zipalign -P 16` | PASS | **PASS** |
| Release DEX Security Scan (`check_release_security.py`) | *Not automated* | **PASS (1 DEX scanned, 0 debug entitlement/bridge symbols)** |
| Android 14 KVM Emulator QA (`emulator_qa_42.sh`) | 135 PASS / 0 FAIL (force-stop revocation only) | **169 PASS / 0 FAIL** (explicitly separates **LIVE same-PID revocation** vs **cold-restart revocation**, plus preview isolation & forged-intent rejection) |
| Full-Run Logcat Crash/FGS/CacheException Scan | 0 errors (55,157 lines) | **0 errors (62,433 lines)** |

---

## 5. Security Findings & Hardening Status

| Security Area | Finding / Verification | Status |
|---|---|---|
| **Premium Entitlement Validation** | `EntitlementPolicy` (20 ACL rows tested in `EntitlementPolicyTest`), RSA SHA1withRSA Google Play signature verification (`PlaySignature.kt`), hardware-backed Android Keystore HMAC seal (`KeystoreEntitlementSeal`), lifetime SKU `skplayer_ad_free_lifetime` preserved untouched. | **PASS** |
| **Release Build Debug Isolation** | `BuildConfig.DEBUG` gates `registerDebugBridge`, `DebugBridge.handleDebug`, `Player4State.debug*`, and `PremiumEntitlement.setDebugOverride` / `sk_test_entitlement`. **Verified via `check_release_security.py` on R8 `app-release-unsigned.apk`: 0 forbidden debug symbols in DEX.** | **PASS** |
| **Preview Bypass Prevention** | `PreviewSessionPolicy.authorizePreviewStyleId` requires `previewSession=true && demo=true && !restoredFromSavedState`. Forged preview extras on real media rejected on emulator (`S_FORGED`). | **PASS** |
| **Exported Components & Intents** | Release manifest: `Player4Activity` `exported="false"`, `Player4NotificationService` `exported="false"`, `FileProvider` `exported="false"`. `PlaybackService` (`exported="true"` required by Media3) enforces `controller.isTrusted || controller.packageName == packageName` in `SessionCallback.onConnect`. `MainActivity` `ACTION_VIEW` validates all schemes/URLs via `StreamLinks.acceptsExternal`. | **PASS** |
| **URI & Display Label Sanitization** | Fixed plaintext URL token/credential leak in `VideoInfoDialog` (`UriSafety.sanitizeUrl`) and untrusted provider `DISPLAY_NAME` in `MediaEntry.ofUri` (`UriSafety.safeLabel`). | **FIXED & PASS** |
| **Backup / Device Transfer Exclusion** | Excluded `sk_positions.xml`, `skplayer_library.xml`, `sk_session.xml`, `sk_player_queue.xml`, `sk_player_sync.xml`, `sk_player_ab_repeat.xml`, `sk_b2_streams.xml`, `sk_player_entitlement.xml`, `sk_premium_tools.xml`, plus newly excluded `sk_test_entitlement.xml` and `sk_stream_boost_diag.xml`. | **PASS** |
| **Storage Access & Scoped Storage** | `B2Files` and `Player4State` use `MediaStore.createWriteRequest`/`createDeleteRequest` and `RecoverableSecurityException`; no `requestLegacyExternalStorage` or `MANAGE_EXTERNAL_STORAGE`. | **PASS** |
| **Network Security** | `network_security_config.xml` trusts system CAs only (no user CAs); cleartext HTTP permitted solely for user-pasted stream URLs with explicit `StreamLinks.isInsecure` warning; app makes zero backend/telemetry requests. | **PASS** |
| **Repository & Build Artifacts Credentials** | Scanned `app/`, `gradle*`, `.circleci/`, `tools/` for private keys, API keys, passwords, keystores: **0 exposed credentials** (only test fixture strings in `DataPolicyTest.kt` and regex patterns in `UriSafety.kt`/`audit_13_layers.py`). | **PASS** |
| **Dependency Vulnerabilities** | Pinned official Google/JetBrains artifacts (`billing:8.3.0`, `media3:1.4.1`, `compose-bom:2024.09.03`, `core-ktx:1.13.1`, `activity-compose:1.9.2`, `coroutines:1.8.1`). No third-party ad/analytics SDKs or experimental native libraries (`check_no_experimental_native.py` PASS). Offline vulnerability DB check not connected to external CVE feed in CI. | **PASS (pinned official set)** |

---

## 6. Migration Safety Report (Production 3.5.2 → 4.2.0)

| User Data Store | 3.5.2 Location | 4.2.0 Path & Non-Destructive Rule | Verification Status |
|---|---|---|---|
| **Playback History & Resume** | `sk_positions.xml` (`pos_<uri>`/`ts_<uri>`) & early 4.2 `sk_player_p4.xml` (`pos:`/`dur:`) | `PlaybackHistory` + `ResumeMigration` migrates commit-safely into SHA-256 hashed keys (`h_`, `ht_`, `hd_`), preserving dirty-key retry safety. | **PASS (JVM + Emulator)** |
| **Multilingual Audio & Subtitles** | `sk_player_p4.xml` (`aud_sel:`, `sub_sel:`) | SHA-256 per-media keys preserved across rotation, decoder rebuilds, cold restarts, style switches, and entitlement revocation. | **PASS (JVM + Emulator)** |
| **Subtitle Styling** | `sk_player_subtitle_style.xml` (`size`, `color`, `background`, `bottom`) | **NEW** `LegacySettingsMigration` maps non-destructively into `sk_player_p4.xml` once without overwriting explicit 4.2 values or deleting legacy XML. | **PASS (JVM + Robolectric)** |
| **Orientation Preference** | `sk_player_settings.xml` (`orientation_mode`) | **NEW** `LegacySettingsMigration` maps `AUTO`/`PORTRAIT`/`LANDSCAPE` → `0`/`1`/`2` non-destructively once without deleting legacy XML. | **PASS (JVM + Robolectric)** |
| **Hidden Folders** | `skplayer_library.xml` (`hidden_folders` / `hidden_folder_keys`) | `HiddenFoldersStore.planMigration` resolves legacy display names to stable `BUCKET_ID` keys only on non-empty scans; unresolved names retained. | **PASS (JVM)** |
| **Network Streams & Favourites** | `sk_b2_streams.xml` (`entries`) | JSON entries re-validated and preserved; favourites retained across recents clear. | **PASS (JVM)** |
| **Background Audio & Sync Offsets** | `sk_player_background.xml`, `sk_player_sync.xml` | Keys unchanged; read directly by 4.2. | **PASS (JVM + Emulator)** |
| **Premium Ownership** | `sk_player_entitlement.xml` + Play Billing (`skplayer_ad_free_lifetime`) | Keystore-sealed cache + authoritative Play `queryPurchasesAsync` restore. | **PASS (JVM policy + Robolectric offline)** |
| **Production-Signed `3.5.2 → 4.2.0` In-Place Upgrade** | Production `com.skplayer.app` signed with release keystore | **Cannot be proved by `.preview` or debug builds.** | **BLOCKED — requires production release signing keystore + physical Android device** |

---

## 7. Regression Coverage Matrix

| Area | Style 1 (Minimal) | Style 2 (Modern) | Style 3 (Power) | Evidence Source |
|---|---|---|---|---|
| **Real Touch Chrome Toggle & Play/Pause** | **PASS** | **PASS** | **PASS** | Job #16 Android 14 KVM (`input tap` on measured `playBtn`) |
| **Volume, Brightness, Horizontal Seek Swipes** | **PASS** | Shared `PlayerGestures` | Shared `PlayerGestures` | Job #16 Android 14 KVM (`input swipe`, chrome stays hidden) |
| **Double-Tap, Pinch Zoom & Hold-to-2x** | **PASS** (Hold-to-2x live; Double-Tap/Pinch JVM) | Shared `PlayerGestures` | Shared `PlayerGestures` | `GestureClassifierTest` + Job #16 (`hold2x`/`release2x`) |
| **Portrait, Landscape, Auto-Orientation, Rotate Lock, Fullscreen** | **PASS** | **PASS** | **PASS** (incl. 2×3 deck) | Job #16 (`02b`, `02c`, `04b`, `04b2`, `04g`, `04h`, `04j`, `04k`) |
| **PiP & Background Playback (`bg:on/off`)** | **PASS** | Shared `Player4Activity` | Shared `Player4Activity` | Job #16 (real pinned PiP `Rect(294,652-688,874)` + `owner=process/screen`) |
| **Tamil & Multilingual Audio Persistence** | **PASS** | **PASS** | **PASS** | Job #16 (`audLang=ta` across rotate, `swdec`, cold restart, all 3 styles, live & cold revocation) |
| **HW/SW Decoder Switching & Truthful Reporting** | **PASS** | Shared engine | **PASS** (`04l` Decoder sheet) | Job #16 (`c2.goldfish.h264.decoder` ↔ `c2.android.avc.decoder`) |
| **Embedded & External SRT Subtitles + Lift + Styling** | **PASS** | Shared engine | Shared engine | Job #16 (`sbSubCfg=1`, `pad 0.327→0.394`, `subOff=true`, Subtitle Style sheet) |
| **Resume, Queue, Shuffle, Repeat, Sleep Timer** | **PASS** | Shared engine | Shared engine | Job #16 (`q=0/2`, `loop ONE/ALL/OFF`, `shuffle`, `sleepRemainMs=898040→0`) |
| **Rapid Style Switching & LIVE Same-PID Revocation** | **PASS** | **PASS** | **PASS** | Job #16 (PID `7779`: `power_player → cinematic_minimal`, `playing=true`, `1.5×`, `ta`, `q=0/2`) |
| **Cold-Restart / Process-Death Entitlement Fallback** | **PASS** | **PASS** | **PASS** | Job #16 (`am force-stop` + remove `sk_test_entitlement.xml`, separate from live revocation) |
| **Preview Isolation (`onNewIntent`, PiP, Forged Extra, Zero Pref Mutation)** | **PASS** | **PASS** (`04f`) | **PASS** (`S_FORGED`) | Job #16 + `AuditRemediationTest` + `PremiumHostTest` |
| **Settings Sync (Main ↔ Player)** | **PASS** | **PASS** | **PASS** | `PremiumHostTest` + `B2App` `observeSharedSettings` + `Player4Activity` |
| **StreamBoost Pro Disk Cache (>16 MiB Eviction & Gen 2)** | Shared engine | Shared engine | **PASS** | Job #16 (`24.16 MiB → 12.95 MiB`, `SimpleCache gen=2`, `cacheclear → 0 B`) |
| **Accessibility, RTL, Compact/Tablet & Physical Low-Memory** | **PARTIAL** | **PARTIAL** | **PARTIAL** | 48 dp targets, TalkBack semantics, `AutoMirrored`, `PlayerResponsivePolicy` verified in code/tests; physical TalkBack, 200% font, RTL locale, cutouts & real low-RAM OOM kill **BLOCKED (no physical device)** |
| **Play Billing Sandbox Live Purchase / Restore / Refund** | **BLOCKED** | **BLOCKED** | **BLOCKED** | Requires Google Play Console Internal Testing + physical device |
| **Production-Signed `3.5.2 → 4.2.0` In-Place Upgrade** | **BLOCKED** | **BLOCKED** | **BLOCKED** | Requires owner production signing keystore + physical device |

---

## 8. Remaining Blockers (Require Owner Access / Hardware)
1. **Production-Signed `3.5.2 → 4.2.0` Upgrade Test (BLOCKED):** Requires the owner's production signing keystore and a physical Android device with Play Store `3.5.2` installed.
2. **Google Play Billing Sandbox Verification (BLOCKED):** Requires Play Console Internal Testing upload + licensed tester account on a physical Android device to verify live purchase, restore, and Play refund revocation of `skplayer_ad_free_lifetime`.
3. **Physical Device Hardware & Accessibility Sign-Off (BLOCKED):** Real 4K/HEVC/HDR hardware decoding, Bluetooth disconnect / phone-call audio focus, pinch-to-zoom ergonomics, live TalkBack traversal, 200% font scale, RTL locale mirroring, display cutouts, and low-end ARM device frame/thermal profiling.

---

## 9. Preview APK & Checksums (Commit `200a000`)
- **Installable Preview APK (`com.skplayer.app.preview`):**
  - Path: `artifacts/4.2/preview-3styles/sk-player-4.2-3styles-preview.apk` (also `.circleci-artifacts/200a000/artifacts/job-15/apks/app-preview.apk`)
  - `SHA-256`: `c2b511adbefe5bf247fe6fd3167b55f3d67a1e1df03443ee7775bf0bac053d3f`
- **Release Unsigned APK (`com.skplayer.app`, R8 + 16 KB ELF + Security DEX Verified):**
  - Path: `.circleci-artifacts/200a000/artifacts/job-15/apks/app-release-unsigned.apk`
  - `SHA-256`: `9e756e652362df5d5519cc55ab59c6cabad271654073afeea67deef02f3b61bc`

---

## 10. Final Release Readiness Recommendation

- **Engineering & Automated QA Verdict:** **READY FOR OWNER PHYSICAL-DEVICE & PLAY INTERNAL TESTING** (all independent audit findings remediated, 494/494 unit tests, 5/5 Robolectric host/render tests, 169/169 Android 14 KVM emulator assertions including true live same-PID revocation and preview isolation, 0 lint errors, 0 release DEX debug symbols, 0 logcat crashes).
- **Production Play Store Release Verdict:** **HOLD (DO NOT RELEASE YET)** until the 3 genuine owner-gated blockers above (physical device hardware/accessibility QA, Play Billing Sandbox purchase/restore/refund verification, and production-signed `3.5.2 → 4.2.0` in-place upgrade test) are executed and explicitly approved by the owner.
