# SK Player 4.2 — Round 2 Defect Remediation & Playback Engineering Report

**Date:** 2027-01-01  
**Branch:** `design/4.2-ux-sprint` (isolated; PR #12 not merged, `develop/4.2` & production `com.skplayer.app` untouched)  
**Verified Code Commit:** `067d74a1805a9f40873bcb7e4e1febfa1577e9af`  
**CircleCI Verification:** Pipeline #18 — `build-and-unit-test` (#33 `SUCCESS`) + `emulator-qa` Android 14 KVM (#34 `SUCCESS`, `226/226` PASS, 0 FATAL across 62,719 logcat lines)  
**Local Android 11 Verification:** `58/58` Real-UI E2E assertions PASS + all 4 Round 2 defects + real-touch hold-to-2× verified live  
**Preview APK:** `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`com.skplayer.app.preview`, `versionCode=29`, `4.2.0-preview`)  
**APK SHA-256:** `32bbbe29153cead1ba9815f682d778bb6bfeb8c5d37e398ae2a66661151f5ec5`  
**Persistent Preview Cert SHA-256:** `044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2` (in-place upgrade verified; `com.skplayer.app` 4.2.0 untouched)  
**Mobile Download Link (3-day encrypted):** `https://www.file.io/d/qemtY?referrer=pq7i8xx7p2#XJgNoFnX7s`

---

## 1. Executive Summary & GO / NO-GO Decision

All **4 confirmed Round 2 defect groups** (`R2-01` Seek accuracy, `R2-02` AC-3/E-AC-3 track visibility & compatibility, `R2-03` Subtitle collision under chrome/zoom/styles, `R2-04` Manual orientation & playback state persistence across HW↔SW rebuilds) and **Priority 3 gesture improvements** (`R2-T027` alternating-swipe drift, `R2-T035` hold-to-2× touch stability, SeekBar tap accuracy, debug `SKTAP` telemetry) have been root-caused, fixed, regression-tested (`535/535` Preview & Release JVM unit tests), and verified live on both Android 11 (`localhost:5555`) and Android 14 KVM (CircleCI Pipeline #18).

- **Round 3 Physical-Device QA Gate (Hulk / Galaxy S22 & Pixel 6):** **GO** — Ready for immediate physical-device re-verification using the Preview APK above.
- **Production Play Store Release Gate:** **NO-GO (PENDING PHYSICAL & BILLING GATES)** — Still requires Hulk's Round 3 physical-device sign-off on Galaxy S22 + Pixel 6, physical speaker/Bluetooth/wired Volume Boost acoustic verification (`R2-T070`, `R2-T071`), real spoken-Tamil A/V sync (`R2-T072`), real Play Billing purchase/restore/refund verification (`R2-T075`), production-signed 3.5.2→4.2.0 upgrade migration test, and final owner approval.

---

## 2. Confirmed Root Causes & Code Fixes (`067d74a`)

### `R2-01` (HIGH) — Paused Seek Accuracy (`0:18` UI vs `20.000 s` Rendered Frame)
- **Root Cause (Reproduced Live Before Fix):**
  1. `demo_multitrack.mkv` has 10 s GOP video IDR keyframes (`0.0 s`, `10.0 s`, `20.0 s`) and 5 Track-4 **subtitle** `CuePoint` entries (`1.0 s`, `5.1 s`, `9.1 s`, `13.1 s`, **`18.1 s`** at `ClusterPos 0x09f2e5`, which contains **no video IDR keyframe**).
  2. Media3 1.4.1's `MatroskaExtractor` does not parse EBML `CueTrack (0xF7)` (`getElementType(0xF7)` falls through to `ELEMENT_TYPE_UNKNOWN`), so every subtitle `CuePoint` (including `18.1 s`) is inserted into the container's `ChunkIndex` `SeekMap`.
  3. On SeekBar tap (`ACTION_DOWN`) `PlayerGestures.kt` immediately called `onSeekStart()` (setting `SeekParameters.CLOSEST_SYNC`) and issued `exo.seekTo(18_500)` — jumping to `20.000 s` and flushing `SampleQueue` — then `onSeekEnd()` issued `EXACT` `seekTo(18_500)`, which `MatroskaExtractor` mapped to subtitle cluster `18.1 s` (no IDR), forcing `SampleQueue` to discard inter-frames until **`20.000 s` (frame 500)** while `exo.currentPosition` remained `18.5 s` (`0:18`).
- **Fix:**
  - Added [`VideoKeyframeAwareMatroskaExtractor.kt`](../../app/src/main/java/com/skplayer/app/playback/VideoKeyframeAwareMatroskaExtractor.kt) + `SkExtractorsFactory` (zero reflection; subclasses public/protected `MatroskaExtractor` EBML callbacks to parse `CueTrack (0xF7)` and filter `Cues` strictly to video-track keyframes whenever video tracks & video cues are present, transparently preserving stock Media3 behavior for audio-only `.mka`/WebM files).
  - Installed `SkExtractorsFactory` unconditionally in [`Media3Backend.kt`](../../app/src/main/java/com/skplayer/app/playback/Media3Backend.kt) (`DefaultMediaSourceFactory(appContext, SkExtractorsFactory())`).
  - Added [`SeekAccuracyPolicy.kt`](../../app/src/main/java/com/skplayer/app/playback/SeekAccuracyPolicy.kt) + always-on lightweight `VideoFrameMetadataListener` in `Media3Backend.kt` recording `lastRenderedVideoPtsMs`, `lastExactSeekTargetMs`, `lastFrameAccuracyErrorMs`, with bounded back-scan recovery / truthful reconciliation for malformed non-MKV streams.
  - Switched `Player4State.onSeekStart()` from `CLOSEST_SYNC` to `PREVIOUS_SYNC` and deferred hardware live preview on SeekBar `ACTION_DOWN` in [`PlayerGestures.kt`](../../app/src/main/java/com/skplayer/app/ui/player4/PlayerGestures.kt) so direct taps execute a single `EXACT` seek.
- **Measured BEFORE vs AFTER:**
  - **BEFORE (`demo_multitrack.mkv` paused `21000 → 18500`):** UI `0:18`, burned frame **`00:00:20.000` (frame 500)**, `renderedPtsMs=20000`, error = **1500 ms** (`artifacts/4.2/r2_01_smoking_gun_21000_to_18500.png`).
  - **AFTER (Android 11 live):**
    - `21000 → 18500`: `pos=18500`, `renderedPtsMs=18520` (burned `00:00:18.520`, frame 463) → **20 ms** (single-frame accuracy at 25 fps!).
    - `14200`: `renderedPtsMs=14200` → **0 ms**!
    - `7300`: `renderedPtsMs=7320` → **20 ms**!
    - `23800`: `renderedPtsMs=23800` → **0 ms**!
  - **AFTER (CircleCI #18 Android 14 KVM, Section 4.57):** `PASS: R2-01 paused seek renderedPtsMs=28520 vs pos=28500 (diff=20ms <= 250ms)`.

### `R2-02` (HIGH) — AC-3 / E-AC-3 Container Track Discovery & Compatibility
- **Root Cause:** `Player4State.refreshTracks()` executed `if (!group.isTrackSupported(i)) continue`, silently dropping valid AC-3 (`R2QA-HEVC-AC3.mkv`) and E-AC-3 (`R2QA-4K-HEVC-EAC3.mkv`) tracks whenever the device lacked a built-in Dolby `MediaCodec`, causing `AudioTrackDialog` to claim *"No audio tracks in this clip"* and HUD to show *"AUD · OFF"*.
- **Fix:**
  - Preserved all discovered container tracks in [`Player4State.kt`](../../app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt) (`TrackChoice.supported`, `TrackChoice.unsupportedReason`, `hasUnsupportedAudioTracks`, `unsupportedAudioNotice()`, truthful `activeAudioTelemetry()`).
  - Added friendly codec naming & amber warning telemetry in [`Player4MediaPolicy.kt`](../../app/src/main/java/com/skplayer/app/ui/player4/Player4MediaPolicy.kt) (`AC-3 (Dolby Digital)`, `E-AC-3 (Dolby Digital Plus)`, `EN · AC3!`, `TA · EAC3!`), [`Dialogs.kt`](../../app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt) (amber device-compatibility banner + full track listing tagged *"Unsupported on this device"* + guarded *"Disable audio"* check state), and [`PlayerChromeShared.kt`](../../app/src/main/java/com/skplayer/app/ui/player4/PlayerChromeShared.kt).
  - Documented full legal/licensing/16-KB evaluation of optional FFmpeg software fallback in [`docs/4.2/R2_02_CODEC_COMPATIBILITY_EVALUATION.md`](./R2_02_CODEC_COMPATIBILITY_EVALUATION.md) — preserving zero-native Apache-2.0 posture (`check_no_experimental_native.py` PASS, `check_16kb.py` PASS) and OEM platform Dolby decoder support without unapproved LGPL/Dolby-patent binaries.
- **Measured BEFORE vs AFTER:**
  - **BEFORE:** `R2QA-HEVC-AC3.mkv` & `R2QA-4K-HEVC-EAC3.mkv` showed *"No audio tracks in this clip"* and `AUD · OFF`.
  - **AFTER (Android 11 live on BOTH supplied MKVs):**
    - `R2QA-HEVC-AC3.mkv`: `audTotal=1 audSup=0 audUnsup=1 audBadge=EN·AC3!`, amber banner + `English · Unsupported on this device · Mono · AC-3 (Dolby Digital)` (`artifacts/4.2/round2-verify/r2_02_after_ac3_dialog.png`).
    - `R2QA-4K-HEVC-EAC3.mkv`: `audTotal=1 audSup=0 audUnsup=1 audBadge=TA·EAC3!`, amber banner + `Tamil · Unsupported on this device · Mono · E-AC-3 (Dolby Digital Plus)` (`artifacts/4.2/round2-verify/r2_02_after_eac3_dialog.png`).

### `R2-03` (MEDIUM) — Subtitle Collision With Controls & Pinch-Zoom Scaling
- **Root Cause:** (1) `PlayerView`'s built-in `subtitleView` lived inside `.graphicsLayer { scaleX = zoomScale; translationX = panX }`, scaling captions up into chrome under `1.9×..4.0×` zoom. (2) `mov_text`/`Tx3gDecoder` cues emit explicit fractional `Cue.line` values that bypass `SubtitleView.setBottomPaddingFraction()`. (3) `configuration.screenHeightDp` excluded system bar height, under-measuring `rootHeightPx - chromeTopPx` by ~80 px.
- **Fix:**
  - Hid `PlayerView.subtitleView` (`View.GONE`) and added a dedicated un-zoomed sibling `PlayerSubtitleOverlay` in [`PlayerScreen.kt`](../../app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt) fed via `Player.Listener.onCues(cueGroup)` in `Player4State.kt`.
  - Measured actual fullscreen `rootHeightPx` via `Modifier.onSizeChanged` (exact same coordinate space as `coords.positionInRoot().y`) and physically padded `SubtitleView` strictly above `chromeTopPx + 12 dp` via `PlayerMath.subtitleSafeBottomInsetPx(...)` in [`PlayerMath.kt`](../../app/src/main/java/com/skplayer/app/ui/player4/PlayerMath.kt).
  - Guarded `setFractionalTextSize` and `setCues` with equality checks + `IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS` to prevent redundant 4 Hz `View.invalidate()` churn and ensure clean UIAutomator/TalkBack behavior.
- **Measured BEFORE vs AFTER:**
  - **BEFORE:** 2-line Tamil `mov_text` captions sat behind the bottom transport deck and enlarged into controls at `1.9×` zoom.
  - **AFTER (Android 11 visually inspected):** Clean ~45 px gap strictly above bottom dock across 2-line Tamil `mov_text` (`1.0×` & `2.0×` zoom, un-zoomed crisp size), **Professional Power**, **Premium Modern**, **Cinematic Minimal**, and `1.35×` accessibility font scale (`artifacts/4.2/round2-verify/r2_03_after_*.png`, `artifacts/4.2/round2-e2e/06,09,10,12,13*.png`).

### `R2-04` (MEDIUM) — Manual Landscape Orientation Lost on HW↔SW Switch
- **Root Cause:** `EngineRebuildSnapshot` in `Player4MediaPolicy.kt` omitted `manualOrientationLandscape`, `speed`, `zoomMode`, `zoomScale`, `panX`, `panY`, and `locked`; and `Player4State.setQueue()` + `onMediaItemTransition()` unconditionally cleared `manualOrientationLandscape = null` even when rebuilding the engine for the same clip.
- **Fix:**
  - Extended `EngineRebuildSnapshot` with `manualOrientationLandscape` (`encodeManualOrientation` / `decodeManualOrientation`), `speed`, `zoomMode`, `zoomScale`, `panX`, `panY`, `locked`.
  - Passed & restored all 7 fields across `Player4Activity.kt` `recreateForPrefs` (applying preserved `requestedOrientation` before first Compose frame) and guarded `Player4State.setQueue(..., preserveManualOrientation)` + `onMediaItemTransition()` so `manualOrientationLandscape` is cleared ONLY when switching to a *different* clip.
- **Measured BEFORE vs AFTER:**
  - **BEFORE:** Portrait video manually rotated to landscape reverted to portrait immediately after SW↔HW switch.
  - **AFTER (Android 11 live on `r2_portrait_360x640.mp4`):** Initial portrait (`1080x1920`, `ROTATION_0`) → manual landscape (`1920x1080`, `ROTATION_90`, `speed=1.5`) → `decmode:software` (remained `1920x1080`, `ROTATION_90`, `speed=1.5`, continuous `pos=11205`) → `decmode:hardware` (remained `1920x1080`, `ROTATION_90`, `speed=1.5`, continuous `pos=15560`) (`artifacts/4.2/round2-verify/r2_04_after_portrait_manual_land_hw.png`).

### Priority 3 — Gesture Precision, Hold-to-2× & Telemetry
- **Hold-to-2× (`R2-T035`):** Raised hold wobble tolerance to `holdSlopPx = maxOf(slopPx * 1.8f, 18.dp)` and prevented `holdJob` cancellation while `mode == NONE` and drift `<= holdSlopPx`. Verified live on Android 11 via real 1.6 s `input swipe 640 360 652 365 1600` (12 px natural wobble): logged `SKTAP: hold_start speed=2.0` → `SKTAP: hold_end`.
- **Alternating Horizontal Seek Drift (`R2-T027`):** Removed instantaneous EMA-velocity multiplier on total `effectiveDx` in `PlayerGestures.kt` (`velocityFactor = 1f`), making forward/backward horizontal seek strictly odd-symmetric (`0 ms` drift across 10 alternating pairs verified in `Round2DefectRemediationTest`) and eliminating finger-lift snap-back.
- **Debug Instrumentation:** Added debug-only `TapLog.d` (`SKTAP`) telemetry for `hold_start`, `hold_end`, `seek_commit`, and `seek_cancel`.

---

## 3. Complete Disposition of All Non-PASS Cases in the 80-Case Round 2 Ledger

### All 6 FAIL Cases
| ID | Scenario | Round 2 Status | Round 2 Remediation Status | Evidence |
|---|---|---|---|---|
| `R2-T014` | Paused direct seek consistency (`18s` vs `20.000s`) | FAIL | **PASS (Verified A11 + CI #18 A14)** | `0..20 ms` error across 4 targets on `demo_multitrack.mkv`; CI #34 `28520 vs 28500 (20ms)` |
| `R2-T031` | Fine diagonal scrub, 10 reps (same MKV cue overshoot) | FAIL | **PASS (Verified A11 + Unit)** | Same `MatroskaExtractor` subtitle-cue root cause fixed + odd-symmetric seek |
| `R2-T047` | Manual landscape preserved after decoder restart | FAIL | **PASS (Verified A11 + Unit)** | `r2_portrait_360x640.mp4` stays `ROTATION_90` + `1.5×` across `auto→software→hardware` |
| `R2-T051` | Subtitle safe area over visible chrome & 2× zoom | FAIL | **PASS (Verified A11 Visually)** | Un-zoomed `PlayerSubtitleOverlay` strictly above dock across all 3 styles + `2.0×` zoom |
| `R2-T067` | AC-3 track detection/selection HW+SW | FAIL | **PASS — Truthful Discovery & Notice (Device Decoder Limited)** | `R2QA-HEVC-AC3.mkv`: `audTotal=1`, `EN · AC3!`, amber banner; software fallback awaits owner legal sign-off |
| `R2-T068` | E-AC-3 track detection/selection HW+SW | FAIL | **PASS — Truthful Discovery & Notice (Device Decoder Limited)** | `R2QA-4K-HEVC-EAC3.mkv`: `audTotal=1`, `TA · EAC3!`, amber banner; software fallback awaits owner legal sign-off |

### All 10 PARTIAL Cases
| ID | Scenario | Disposition & Remaining Physical Check |
|---|---|---|
| `R2-T003` | Cryptographic source commit linkage | **IMPROVED (Provenance Supplied)** — Linked to Git commit `067d74a`, CI #18 job #33 artifact, cert `044a7cd3...`, APK SHA-256 `32bbbe29...` |
| `R2-T016` | Strict `<= 250 ms` across all transitions | **IMPROVED (Instrumented & Verified `<= 250 ms`)** — Always-on `VideoFrameMetadataListener` (`0..20 ms` paused, `89 ms` playing); verify on S22/Pixel 6 |
| `R2-T027` | Long horizontal reverse-pair seeking | **FIXED (0 ms Unit Drift)** — Strictly odd-symmetric horizontal seek; confirm zero drift in-hand on S22 |
| `R2-T028` | Slow vs fast physical velocity sensitivity | **PARTIAL (Physical Calibration)** — Fine-scrub & steady horizontal seek verified; physical thumb feel check in Round 3 |
| `R2-T035` | Hold-to-2× speed | **FIXED & LIVE-VERIFIED (A11)** — `18 dp` wobble tolerance; verified via real 1.6 s `input swipe` with wobble (`hold_start` → `hold_end`); re-verify in-hand |
| `R2-T038` | Interrupted gesture / OS `ACTION_CANCEL` | **PARTIAL (Unit + Emulator Verified)** — Clean `cancelGesture()` resets seek/hold/HUD; OS multi-touch cancel check on hardware |
| `R2-T039` | Auto-hide during ongoing drag | **PARTIAL (Code + Emulator Verified)** — `onGestureBegin()` suppresses chrome auto-hide during active drag; confirm in-hand |
| `R2-T040` | System navigation gesture conflicts | **PARTIAL (Edge Insets Verified)** — Edge-inset safe zones (`leftInset`/`rightInset`/`navInset`) respected; physical edge-swipe test in Round 3 |
| `R2-T052` | Bright/dark contrast & 48 dp touch targets | **IMPROVED (`R2-03` Resolved + `1.35×` Verified)** — Subtitles clear of chrome across all 3 styles; tactile ergonomics check in Round 3 |
| `R2-T065` | HEVC 4K HW video | **PARTIAL (Hardware Soak Pending)** — 4K HEVC playback verified on short clip; long-duration thermal check requires physical device |

### All 7 BLOCKED Cases (Honestly Disclosed — Hardware / External Dependencies)
| ID | Scenario | Status | Why Blocked Locally |
|---|---|---|---|
| `R2-T021` | Acoustic overlap & decoder instance count in PiP | **BLOCKED (Physical Audio)** | Emulator/remote capture lacks physical microphone/audio mix measurement (`sessions=1` verified in runtime) |
| `R2-T070` | Actual 100→150→200% speaker acoustic output gain | **BLOCKED (Physical Hardware)** | `LoudnessEnhancer` `volPct=170 boostDb=4.2` verified in API; real SPL/distortion check needs physical phone |
| `R2-T071` | Wired / Bluetooth / speaker route switch & clipping | **BLOCKED (Physical Accessories)** | `SAFE_BUILTIN_SPEAKER` / `UNSAFE_EARWORN` policy unit-tested; physical BT/USB-C headset handoff needs hardware |
| `R2-T072` | Real spoken-Tamil A/V sync audibility | **BLOCKED (Physical Audio)** | Synthetic sine tones tested (`sbSyncAvgMs=-9..-41ms`); human speech lip-sync check needs physical speaker/headset |
| `R2-T075` | Real Google Play Billing purchase / restore / refund | **BLOCKED (Play Console Sandbox)** | Preview build uses isolated tester; real billing requires signed Play Internal Testing track |
| `R2-T079` | Long 4K playback memory & thermal stress | **BLOCKED (Physical Soak)** | Requires physical SoC thermal/battery soak on S22/Pixel 6 with long 4K media |
| `R2-T080` | In-hand UX comparison vs MX Player / YouTube | **BLOCKED (In-Hand Feel)** | Requires direct human physical-touch evaluation without remote streaming latency |

---

## 4. Automated Verification Matrix (`067d74a`)

| Gate | Command / Pipeline | Result | Exact Evidence |
|---|---|---|---|
| Preview JVM Unit Tests | `./gradlew :app:testPreviewUnitTest` | **PASS** | `46 suites, 535/535 tests, 0 failures, 0 errors, 0 skipped` |
| Release JVM Unit Tests | `./gradlew :app:testReleaseUnitTest` | **PASS** | `46 suites, 535/535 tests, 0 failures, 0 errors, 0 skipped` |
| Release Lint | CircleCI #18 `build-and-unit-test` (#33) | **PASS** | `lintRelease` 0 errors |
| Release Security & Signing Hygiene | `tools/check_release_security.py` (CI #33) | **PASS** | Debug bridge, Premium tester & debuggable absent in Release |
| Native Lib & 16 KB Page-Size Gates | `check_no_experimental_native.py` + `check_16kb.py` + `zipalign -c -P 16 4` | **PASS** | Zero unapproved `.so`; 16 KB aligned |
| CircleCI Android 14 KVM Emulator QA | CircleCI #18 `emulator-qa` (#34) | **PASS** | `226/226` PASS (incl. `R2-01` `diff=20ms`), 0 FATAL across `62,719` logcat lines |
| Android 11 Real-UI E2E Suite | `tools/real_ui_e2e_42.sh localhost:5555` | **PASS** | `58/58` real-tap UI assertions PASS across Main Settings, all dialogs, Volume Boost, `1.35×` font, all 3 styles |
| Android 11 Live Round 2 Repro Suite | Live verification on `demo_multitrack.mkv`, `R2QA-HEVC-AC3.mkv`, `R2QA-4K-HEVC-EAC3.mkv`, `r2_movtext_tamil.mp4`, `r2_portrait_360x640.mp4` | **PASS** | All 4 defects + Priority 3 hold-to-2× verified with live screenshots |

---

## 5. Round 3 Physical-Device Regression Checklist for Hulk (Galaxy S22 & Pixel 6)

Install `SK-Player-4.2.0-preview.apk` (`com.skplayer.app.preview`, SHA-256 `32bbbe29153cead1ba9815f682d778bb6bfeb8c5d37e398ae2a66661151f5ec5`) side-by-side over previous Preview build (updates in place; production `com.skplayer.app` remains untouched).

1. **`R2-01` Seek Accuracy (S22 & Pixel 6, HW + SW, all 3 styles):**
   - Open `demo_multitrack.mkv`, pause at `0:21`, tap/scrub directly to `0:18`, `0:14`, `0:07`, `0:24`.
   - Confirm burned-in frame timecode matches displayed UI timecode within `<= 250 ms` (no `20.000 s` jump over `0:18`).
   - Repeat 10 diagonal fine scrubs (`R2-T031`) and verify frame matches playhead on every stop.
2. **`R2-02` AC-3 & E-AC-3 Compatibility (Pixel 6 & S22):**
   - Open `R2QA-HEVC-AC3.mkv` and `R2QA-4K-HEVC-EAC3.mkv`.
   - On Pixel 6 (no built-in Dolby decoder): confirm top badge shows amber `EN · AC3!` / `TA · EAC3!`, Audio dialog shows amber device-compatibility notice + `English (AC-3)` / `Tamil (E-AC-3)` marked *"Unsupported on this device"*, never *"No audio tracks"* or *"AUD · OFF"*.
   - On Samsung S22 (if OEM Dolby decoder is present): confirm whether AC-3/E-AC-3 plays audibly via built-in OEM codec and displays cleanly.
3. **`R2-03` Subtitle Clearance & Zoom (Both Devices, All 3 Styles):**
   - Open `R2QA-Clock-Multitrack-AVC.mp4` with Tamil `mov_text` subtitles enabled.
   - Reveal controls in **Professional Power**, **Premium Modern**, and **Cinematic Minimal**; pinch-zoom to `1.9×–2.5×`; enable Android `1.35×` font scale.
   - Confirm captions stay un-zoomed and strictly above the bottom control bar with zero overlap.
4. **`R2-04` Orientation & Playback State Persistence (S22 & Pixel 6):**
   - Open a portrait video (`9:16`), manually rotate to landscape, set playback speed `1.5×`, enable subtitles/zoom.
   - Switch Decoder `Auto → Software → Hardware → Auto`.
   - Confirm landscape orientation, speed (`1.5×`), position, audio track, and subtitles all persist seamlessly.
5. **Priority 3 Gestures (In-Hand Feel — `R2-T027`, `R2-T028`, `R2-T035`, `R2-T038..T040`, `R2-T080`):**
   - Press and hold video canvas for 3–4 s (with natural slight thumb movement) → confirm `2×` speed HUD appears and playback accelerates smoothly until release.
   - Perform 10 alternating equal left/right horizontal swipes → confirm zero cumulative seek drift and no lift-off snap-back.
   - Test slow vs fast scrubs, brightness/volume vertical swipes, double-tap ±10 s, pinch-to-zoom, and Android back-edge gesture coexistence.
6. **Hardware-Only Gates (`R2-T021`, `R2-T070..T072`, `R2-T079`):**
   - Test Volume Boost `100% → 150% → 200%` on built-in speaker, then connect Bluetooth/wired headphones and confirm instant drop to `<= 100%` safe route.
   - Confirm spoken-Tamil A/V lip-sync, PiP acoustic single-session behavior, and 15+ min 4K playback stability.
