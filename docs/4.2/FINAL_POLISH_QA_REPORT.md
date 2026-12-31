# SK Player 4.2 — Final Professional UI/UX & Playback Polish Report

- **Branch:** `design/4.2-ux-sprint`
- **Baseline CircleCI Commit SHA:** `6d933049f21417ed52f94f83c61e5c5b504608a0` (`6d93304`, Pipeline #12: `build-and-unit-test` #21 **PASS**, `emulator-qa` #22 **PASS** `215/215`)
- **Final Quality Gate Defect-Fix Commit:** recorded in git history on `design/4.2-ux-sprint` (`[skip ci]` after full local `500/500` Preview + `500/500` Release JVM tests, static checks, and Android 11 live verification)
- **Preview APK (`com.skplayer.app.preview`):** `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk`
  - **Size:** `30,916,096 bytes` (29.5 MiB)
  - **SHA-256:** `71a2182a88d6a26e62dc82d472502052b1f952004feae3ec153ad1c3888c2f9e`
  - **Signing:** APK Signature Scheme v2 (persistent preview keystore `SHA-256: 044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2` — verified in-place upgrade on Android 11 `localhost:5555` without touching `com.skplayer.app`)
  - **16 KB Page Alignment:** PASS (`zipalign -c -P 16 4` + `tools/check_16kb.py` across all 4 ABIs)

### Final Quality Gate Independent Audit Findings & Fixes

During the independent 28-file audit and Android 11 (`1080×1920 @ 420 dpi`) live UI verification:
1. **Memory Trim Logic Defect Fixed (`VideoThumbnail.kt`):** Android's `TRIM_MEMORY_UI_HIDDEN (20)` is numerically higher than `TRIM_MEMORY_RUNNING_LOW (10)`, making the previous `else if` 50% trim branch unreachable dead code (evicting the whole cache on every brief app switch). Replaced with an explicit `when (level)` helper (`ThumbnailCache.trimActionForLevel`) + JVM unit test in `FinalPolishPolicyTest`.
2. **Audio Effect Failure Recovery Defect Fixed (`AudioEnhance.kt`):** `applyBoostDb` previously updated `boostDb` before `LoudnessEnhancer.setTargetGain()` succeeded and kept `boostAvailable = true` on runtime failure. Updated to commit `boostDb` only on success and cleanly reset `boostDb = 0f`, `boostAvailable = false`, and `enhancer.enabled = false` on failure.
3. **Android 11 Multi-Version Real UI Tap & HUD Verification:** Verified all 12 on-screen buttons via real `adb input tap` at TalkBack-measured coordinates (`Audio`, `Subtitle`, `Playlist`, `Settings`, `Decoder chip`, `Speed`, `Pause/Play`, `Forward`, `Rewind`, `Next`, `Prev`, `Fit`, `Lock/Unlock`, `Rotate`), captured live amber `BOOST 175%` and hardware Volume Up `190%` (`readBack=5.39 dB`) HUD screenshots, and confirmed healthy memory usage (`Java Heap 39.4 MiB`, `Native Heap 55.1 MiB`, `Total PSS 230 MiB`).

---

## 1. File-by-File Implementation Summary

| File | Summary of Changes |
|---|---|
| `app/src/main/java/com/skplayer/app/ui/player4/PlayerStyle.kt` | Swapped **Professional Power (`power_player`)** to **Free & Default** (`requiresPremium = false`, `DEFAULT = POWER_PLAYER`). Made **Premium Modern** and **Cinematic Minimal** Premium (`requiresPremium = true`). Safe migration ensures free users resolve to `POWER_PLAYER` while Premium users retain their saved style. |
| `app/src/main/java/com/skplayer/app/ui/player4/PlayerCustomization.kt` | New pure model for `PlaybackControlsPosition` (`BOTTOM`/`CENTER`), `DecoderMode` (`AUTO`/`HARDWARE`/`SOFTWARE`), and `PlayerCustomization` (all 7 visibility toggles + invariants guaranteeing Play/Pause, Lock, Seek Bar, Audio, Subtitles, Playlist, and Settings always stay reachable). |
| `app/src/main/java/com/skplayer/app/ui/player4/AudioEnhance.kt` | Added pure `VolumeBoostPolicy` layering optional 0–200% Volume Boost onto the existing `AudioEnhance` (`LoudnessEnhancer`, capped at `+6 dB` ≈ `2.0×` linear gain). Default OFF; detects and excludes wired headphones, USB headsets, Bluetooth A2DP/SCO/BLE, and hearing aids. |
| `app/src/main/java/com/skplayer/app/ui/player4/Player4Prefs.kt` | Persisted `playerCustomization` (controls position + 7 toggles + `resetPlayerCustomization()`), `decoderMode` (kept synchronized with legacy `prefer_sw`), `volumeBoostEnabled` (default `false`), and `preferredAudioLanguage`. Exposed all fields in `PlayerSettingsSnapshot` for live Main Settings ↔ Player Settings sync. |
| `app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt` | Added reactive `customization`, `decoderMode`, `volumeBoostEnabled`, `preferredAudioLanguage`, `volumePercent` (0–200%), `externalHearingDevice`, `hudVolumePercent`, live vertical volume gesture 0–200% scaling, physical volume key sync (`onHardwareVolumeKey`), automatic pause & toast on headphone/Bluetooth attach, and live entitlement fallback toast updated to `"Premium inactive — switched to Professional Power"`. |
| `app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt` | Updated live entitlement fallback target to `PlayerStyle.POWER_PLAYER`. Added `AudioDeviceCallback` registration (`onStart`/`onStop`) for live headphone/BT safety, public `onKeyDown` hardware volume key sync, and upgraded PiP `RemoteAction`s to `[Rewind, Play/Pause (centered priority), Forward]` with live Play/Pause icon sync, `setSourceRectHint`, and `setSeamlessResizeEnabled(true)` on API 31+. |
| `app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt` | Removed dynamic `portraitDeckReserveTop` / `portraitDeckReserveBottom` padding on `PlayerView` so showing/hiding chrome never resizes, shifts, or crops the video frame. Keyed `ChromeHitRegistry` clear on `state.customization`. |
| `app/src/main/java/com/skplayer/app/ui/player4/PlayerChromeShared.kt` | Built shared customization-aware `ApprovedTopBarContent`, `ApprovedBottomControlsRow`, `ApprovedTransportCluster`, `StyleHeroPlayPauseButton`, and `StatusIndicatorChip` (zero duplicate controls; dead-center Play/Pause; >= 48 dp touch targets; responsive landscape, tablet, and compact portrait). Upgraded `StyledVerticalHud` with amber `BOOST` badge & 0–200% readout. |
| `app/src/main/java/com/skplayer/app/ui/player4/PlayerStylePower.kt`, `PlayerStyleModern.kt`, `PlayerStyleMinimal.kt` | Unified all three Player Styles onto the approved controls arrangement and `PlayerCustomization` engine while preserving each style's unmistakable visual craft (Power = matte studio graphite & hairline deck; Modern = sculpted translucent glass capsules & Aurora halo Play/Pause; Minimal = borderless Obsidian Cinema edge scrims & hairline ring). |
| `app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt`, `PlayerDialogsExtra.kt` | Removed cluttered `TabbedInspectorSheet` and `TabbedPlaybackSheet`. Implemented independent, focused, lightweight dialogs: `AudioTrackDialog`, `AdvancedAudioDialog` (Volume Boost 0–200% + EQ/Stereo/A-V sync), `SubtitleTrackDialog`, `SubtitleStyleDialog` (styling + timing sync), `DecoderDialog` (Auto/Hardware/Software + truthful active readout + Technical codec info link), and 4-section `PlayerSettingsDialog` (`Playback`, `Gestures`, `Player customization`, `Advanced settings`). |
| `app/src/main/java/com/skplayer/app/ui/player4/Player4MediaPolicy.kt` | Added `languageDisplayName(rawLanguage)` helper for preferred audio language formatting. |
| `app/src/main/java/com/skplayer/app/ui/b2/B2SettingsScreens.kt`, `B2App.kt`, `B2Prefs.kt` | Added `Settings → Player customization` (`B2SettingsPage.PLAYER_CUSTOMIZATION`) synchronized live with `Player4Prefs`. Updated Appearance miniature previews & badges (`Professional Power` = `Free · Default`; `Premium Modern` & `Cinematic Minimal` = `Premium`, free-previewable). Added Volume Boost toggle, 3-mode Decoder selector, and Preferred Audio Language picker to `Settings → Playback`. |
| `app/src/main/java/com/skplayer/app/ui/VideoThumbnail.kt`, `app/src/main/java/com/skplayer/app/monetization/Premium.kt` | Replaced fixed 16 MiB `ThumbnailCache` with heap-aware dynamic budget (`8..24 MiB`, `maxHeap / 10`) and wired `ThumbnailCache.trimForMemoryLevel(level)` into `PlayerApplication.onTrimMemory(level)` for low-RAM stability. |
| `app/src/main/java/com/skplayer/app/ui/player4/DebugBridge.kt` | Added debug-only QA commands (`customize:`, `vboost:`, `decmode:`, `preflang:`, new dialog keys) and hit-registry visibility diagnostics (`ctrlPos=`, `custom=`, `hitBtns=`, `volPct=`, `vboost=`, `decMode=`) in `SKSTATE`. Stripped in Release builds. |
| `app/src/test/.../FinalPolishPolicyTest.kt`, `PlayerStylePolicyTest.kt`, `AuditRemediationTest.kt`, `tools/render/PremiumHostTest.kt`, `PremiumRenderTest.kt`, `tools/emulator_qa_42.sh` | Added comprehensive JVM, Robolectric, and Android 14 KVM emulator regression coverage for all new features and verified zero regressions. |

---

## 2. Automated QA Results (CircleCI Pipeline #12 — Commit `6d93304`)

| Suite / Gate | Command / Job | Result | Exact Evidence |
|---|---|---|---|
| Preview JVM Unit Tests | `:app:testPreviewUnitTest` (Local & CI Job #21) | **PASS** | `499 / 499` passed, `0` failed, `0` skipped |
| Release JVM Unit Tests | `:app:testReleaseUnitTest` (Local & CI Job #21) | **PASS** | `499 / 499` passed, `0` failed, `0` skipped |
| Release Android Lint | `:app:lintRelease` (CI Job #21) | **PASS** | `0` errors |
| Release DEX & Manifest Security Audit | `python3 tools/check_release_security.py` (CI Job #21) | **PASS** | Zero debug receivers/hooks/overrides in Release DEX; `debuggable=false`; zero cleartext/exported regressions |
| x86_64 Robolectric Native Renders & Host Startup | `PremiumRenderTest` + `PremiumHostTest` (CI Job #21) | **PASS** | `22` rendered PNGs including `player-customization.png` & `appearance-style-power-default.png`; offline startup & 3.5.2 migration verified |
| Android 14 (API 34) KVM Emulator QA | `tools/emulator_qa_42.sh` (CI Job #22) | **PASS** | `215 / 215` assertions PASS, `0` FAIL; `32` real screenshots; `0` FATAL / FGS / CacheException across `60,639` logcat lines |
| APK Verification & Side-by-Side In-Place Upgrade | `aapt2`, `apksigner`, `zipalign -P 16`, `check_16kb.py`, `adb install -r -g` | **PASS** | `com.skplayer.app.preview` upgraded in-place cleanly; `com.skplayer.app` (`4.2.0`) untouched |

---

## 3. Regression Coverage Matrix

| Feature Area | Status | Evidence |
|---|---|---|
| Professional Power as Free & Default; Modern & Minimal as Premium | **PASS** | `PlayerStylePolicyTest`, `emulator_qa_42.sh` (`style=power_player`, `stylePreview=false`), `appearance-style-power-default.png` |
| Approved landscape & portrait controls across all 3 styles (real touch Play/Pause) | **PASS** | `04b`, `04b2`, `04g`, `04h`, `04j`, `04k`; real `input tap` Pause/Resume PASS in Power, Modern & Minimal |
| Zero video resize/crop on chrome toggle | **PASS** | Dynamic `PlayerView` padding removed; verified visually across portrait & landscape screenshots |
| Player Customization (Bottom & Center, all 7 visibility toggles, persistence, Reset) | **PASS** | `FinalPolishPolicyTest`, `emulator_qa_42.sh` (`04n`, `04o`, `04p`, `04s`, `player-customization.png`), Play/Pause Y moved `634 -> 360`, cold-restart persistence & reset verified |
| Simplified independent dialogs (Audio, Advanced Audio, Subtitles, Decoder, 4-section Settings) | **PASS** | `04c`, `04c2`, `04d`, `04e`, `04r`, `04s` visually inspected — zero multi-tab clutter, zero ellipsis |
| Volume Boost (0–200% scale, default OFF, bounded `+6 dB`, reset, off) | **PASS** | `FinalPolishPolicyTest` + `emulator_qa_42.sh` (`vboost=false` default -> `volPct=200` / `boostDb=6.0` -> `reset` `0.0` -> `off`) |
| Volume Boost headphone / Bluetooth exclusion | **PARTIAL** | Pure `VolumeBoostPolicy` device-type tests PASS (`WIRED_HEADPHONES`, `WIRED_HEADSET`, `BLUETOOTH_A2DP`, `BLUETOOTH_SCO`, `USB_HEADSET`, `HEARING_AID`, `BLE_HEADSET`) & `AudioDeviceCallback` wired; physical Bluetooth/wired headset attach requires physical Android hardware |
| PiP 3-action layout (`Rewind`, centered `Play/Pause`, `Forward`) & restore | **PASS** | `09-player-pip.png`, `10-player-restored.png`, drawer/dialog closed on PiP entry, playback advances after restore |
| Multilingual Tamil audio & subtitle-off persistence (rotation, decoder switch, cold restart) | **PASS** | `emulator_qa_42.sh` Section 4.5 PASS across rotation, HW↔SW rebuild, and force-stop reopen |
| Decoder Auto / Hardware / Software modes & truthful active decoder reporting | **PASS** | `c2.goldfish.h264.decoder` (HW) ↔ `c2.android.avc.decoder` (SW) ↔ Auto verified preserving Tamil audio |
| Live mid-playback Premium revocation fallback -> Professional Power (same PID) | **PASS** | `emulator_qa_42.sh` Section 4.6C (`PID` unchanged, `playing=true`, monotonic `livePos`, `1.5x`, Tamil, queue preserved) + `04m-live-revocation-fallback-power.png` |
| Cold-restart Premium expiry fallback & preview session isolation | **PASS** | `emulator_qa_42.sh` Section 4.6A/B/D PASS; forged `previewStyle` on real media rejected |
| Stress checks (4× repeated rotations, PiP, decoder switch, rapid style switches, StreamBoost >16 MiB eviction) | **PASS** | `emulator_qa_42.sh` PASS with zero crashes/errors in `60,639` logcat lines |
| Physical hardware audio/BT, Play Billing sandbox purchase/refund, production-signed `3.5.2 → 4.2.0` upgrade | **BLOCKED** | Requires owner's physical Android device, Play Console license tester account, and production upload keystore (never emulated or fabricated) |

---

## 4. UI/UX & Performance Findings

1. **Visual Audit Defect Caught & Fixed Before Final CI:**
   - First-pass inspection of CircleCI job `#20` screenshots caught minor 1-line subtitle ellipsis in `DecoderDialog` (`"Recommended · Hardware preferred wit..."`) and `PlayerSettingsDialog` (`"Decoder (Auto (Hardware First)) · Codec inf..."`). Both were refined (`maxLines = 2` + concise `shortLabel`), and re-verified zero-ellipsis in Pipeline #12 (`04d-dialog-decoder.png`, `04r-dialog-settings-root.png`).
2. **Portrait Video Bounce Eliminated:**
   - Audited `PlayerScreen.kt` and removed dynamic chrome padding (`portraitDeckReserveTop` / `portraitDeckReserveBottom`) from the `PlayerView` box so toggling controls no longer shrinks or shifts the video frame.
3. **Memory & Battery Efficiency:**
   - `ThumbnailCache` now scales dynamically (`8..24 MiB`, `maxHeap / 10`) instead of a hardcoded `16 MiB` and trims caches cleanly via `PlayerApplication.onTrimMemory(level)` (`TRIM_MEMORY_UI_HIDDEN` → 50%, `TRIM_MEMORY_RUNNING_LOW` → evict).
   - Shared single `Media3Backend`, single `AudioEnhance` (`LoudnessEnhancer` + `Equalizer`) pipeline, 1 Hz hidden-chrome ticker, and GPU-cheap alpha fills (zero live RenderEffect blur) preserve smooth frame pacing on budget devices.

---

## 5. Screenshot Evidence Paths

- **After (Pipeline #12 Android 14 Emulator):** `artifacts/4.2/final-polish-ci12/emulator-screens/` (`04b`..`04s`, `09-player-pip.png`, `10-player-restored.png`)
- **After (Pipeline #12 Robolectric Renders):** `artifacts/4.2/final-polish-ci12/robolectric-screens/` (`player-customization.png`, `appearance-style-power-default.png`, `appearance-style-modern-preview.png`, `appearance-style-minimal-active.png`, `playback.png`, `settings-b2.png`)
- **Before (Prior `200a000` Baseline):** `artifacts/4.2/audit-ci9/emulator-screens/` (previous cluttered multi-tab sheets & old layout for side-by-side comparison)

---

## 6. Remaining Genuine Blockers (Require Owner Hardware / Signing / Play Console)

1. **Physical Bluetooth & Wired Headphone Volume Boost Safety Test:** Automated unit tests verify `AudioDeviceInfo` classification and `AudioDeviceCallback` hooks, but live acoustic/hardware routing must be confirmed on a physical Android phone.
2. **Google Play Billing Sandbox Purchase / Restore / Refund:** Emulator images without a signed Play Console license-tester account return Play Billing unavailable (tested offline safely); real Play Billing lifecycle must be confirmed via Play Internal Testing track.
3. **Production-Signed `3.5.2 → 4.2.0` In-Place Upgrade:** Non-destructive migration logic (`PlaybackHistory`, `LegacySettingsMigration`) is verified via Robolectric/JVM tests, but true production upgrade testing requires the owner's release signing keystore and a real 3.5.2 install.
4. **Long-Duration Battery / Thermal Soak (>1 hour) & Multi-OEM Android 8–15 Matrix:** Requires physical devices across OEMs.
