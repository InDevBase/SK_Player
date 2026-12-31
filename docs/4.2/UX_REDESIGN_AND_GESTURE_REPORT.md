# SK Player 4.2 — Complete Professional UX Redesign & Gesture Optimization Report

**Branch:** `design/4.2-ux-sprint`  
**Verified Final Code Commit:** `f8e262b21a92bc212fbdf9adbe7dde5e69004a27` (core redesign & gesture re-engineering in `f5ca718a557aee0c3a1924da8a1f1d49e39b01bc`; final 3-point polish in `f8e262b21a92bc212fbdf9adbe7dde5e69004a27`)  
**CircleCI Verification:** Pipeline **#16** — `job #29 (build-and-unit-test)`: **PASS**, `job #30 (emulator-qa)`: **PASS (222/222 PASS, 0 FAIL, 32 Android 14 screenshots, 0 FATAL/FGS/CacheException across 63,632 logcat lines)**  
**Android 11 Real-UI E2E:** `tools/real_ui_e2e_42.sh` on `localhost:5555`: **56/56 PASS** (completed in 6m30s, down from 8m56s)

---

## 1. Reference Research & Benchmarking Summary
- **VLC for Android (`VideoTouchDelegate.kt`):** Strict vertical separation cone (`|dy/dx| > 2.0`), lock-point anchor reset preventing start jumps, 750 ms cumulative multi-tap seek timeout.
- **mpv-android (`TouchGestures.kt`):** Defers `PropertyChange.Init` until drag actually locks (zero IPC latency on taps), `min(w, h) / 30` slop, ~67% height vertical span for one-thumb comfort.
- **Android Media3 (`DefaultTimeBar.java` & ExoPlayer scrubbing docs):** Immediate 0-slop `SeekBar` grab, `FINE_SCRUB_RATIO = 3` when sliding vertically above the timeline, `SeekParameters.CLOSEST_SYNC` during scrubbing + `EXACT` on commit.
- **MX Player (publicly documented behavior):** Left/right vertical brightness/volume, horizontal swipe seek, cumulative double-tap ±10 s, pinch zoom/pan.
- **YouTube Mobile Web (`playwright-cli` check on `m.youtube.com/watch?v=aqz-KE-bpKQ`):** Returned `"Sign in to confirm you're not a bot"` on this datacenter IP; per safety policy, we did not bypass the anti-bot gate and closed the browser cleanly, referencing YouTube's documented mobile UX interaction patterns instead.

---

## 2. Before vs After Gesture Benchmark (Live Android 11, `SK42_Clip1.mp4` 120s, `1920×1080`)

| Interaction Test | BEFORE (`4cc5732`) | AFTER (`f5ca718` / `f8e262b`) | Root Cause Fixed |
|---|---|---|---|
| Micro horizontal drag (`48 px` / `18 dp`) | Jumped `+1.4 s` net (`1984 ms` incl. wall time) | Smooth `+0.7 s` net (`1348 ms` incl. wall time; starts at `0.0 s`) | Subtracted lock-point `lockX` and froze `seekBaseMs` instead of adding onto ticking `positionMs` |
| Top-edge notification pull-down (`28 dp`) | **Wiped brightness `40% → 2%`** | **`85% → 85%` (0% change)** | Raised `EDGE_EXCLUSION_DP` from `24 dp` → `40 dp` |
| 35° ambiguous diagonal swipe (right half) | **Misfired `+7.5 s` seek** | **0 seek / 0 volume change** | Tightened `AXIS_LOCK_RATIO` from `1.15×` → `1.65×` (~31° cone) |
| `SeekBar` drag frame latency (`gfxinfo`) | P50 `121 ms`, P90 `300 ms`, P95/P99 `450 ms` (82.6% jank) | P50 `97 ms` (-20%), P90 `200 ms` (-33%), P95/P99 `250 ms` (-44%) | Isolated `PlayerVideoStage` (GPU lambda `.graphicsLayer`), `PlayerBrightnessEffect` (32 ms throttle), `PlayerChromeHost`, and `PlayerGestureHuds`; hardware-only `SeekBar` live preview (`220 ms` cadence) |
| Tap IPC overhead (`ACTION_DOWN`) | 3+ synchronous Binder IPCs on every tap | **0 Binder IPCs on tap** | Deferred `onBrightnessBegin()` / `onVolumeBegin()` until vertical drag locks; skipped redundant `setStreamVolume` & `applyBoostDb` IPCs |
| Post-seek thumb snap-back & rapid multi-tap | Stale `exo.currentPosition` overwrote thumb & dropped steps | `450 ms` ticker hold-off + pending-anchor cumulative target + `300 ms` double-tap acceptance | `GestureMath.resolveCumulativeSeekTargetMs` + `seekHoldUntilMs` |
| Fine precision scrubbing & Center button guard | Unavailable; hold-to-2× could fire on Center buttons | `3×` slide-up fine scrubbing (`FINE 3×` HUD badge) + `hitRegistry` hold guard + haptic cue + `6%` pinch deadzone | `GestureMath.seekBarTargetMs` / `horizontalSeekDeltaSeconds` + `PlayerGestures.kt` |

---

## 3. Complete Visual Redesign Summary
- **Classic White & Soft-Neutral Light Theme (`B2Theme.kt`):** Clean `#FFFFFF` cards on `#F6F7F9` neutral canvas, refined `#111827` / `#6B7280` typography, subtle 8% hairlines, zero noisy borders.
- **Balanced Graphite Dark Theme (`B2Theme.kt` & `Theme.kt`):** Elevated `#16181D` graphite canvas and `#20232A` tonal surfaces (replacing heavy near-black `#0B0F14` / `#131920`), with balanced graphite studio variants (`gold`, `sapphire`, `signature`).
- **Retained Pure-Black AMOLED (`palette == "amoled"`):** Preserved `#000000` pure black canvas with crisp `0.75 dp` subtle card hairlines.
- **De-Cluttered Screens (`B2Components.kt`, `B2HomeScreens.kt`, `B2NetworkScreen.kt`, `B2SettingsScreens.kt`, `B2App.kt`):** Borderless top bar, borderless tonal cards, direct clean icons (removed colored square icon boxes), uncluttered Home thumbnails, lightweight inline Network empty rows, clean 4-row Premium benefit list (replacing 4 bordered mini-cards), and clean Settings root footer clearance.
- **Three Simplified Player Styles & Balanced Graphite Dialogs (`PlayerStylePower.kt`, `PlayerStyleModern.kt`, `PlayerStyleMinimal.kt`, `PlayerChromeShared.kt`, `Dialogs.kt`):**
  - **Professional Power (Free / Default):** Matte graphite studio deck (`16 dp` radius, borderless), crisp Audio/Decoder badges, dead-center circular Play/Pause.
  - **Premium Modern (Premium):** Calm floating graphite capsules without full-screen dim wash or harsh borders, soft-halo Play/Pause.
  - **Cinematic Minimal (Premium):** Borderless feathered scrims and hairline ring Play/Pause.
  - **All Playback Dialogs:** Unified calm rounded balanced-graphite sheets (`#20232A`) with immediate single-tap Audio, Subtitle, and Decoder selectors.

---

## 4. Verification Summary & External Blockers
- **PASS:** `515/515` Preview & `515/515` Release JVM unit tests (incl. `GestureAndUxRedesignTest.kt`), `:app:lintRelease` (`0 errors`), Robolectric `22` renders + `PremiumHostTest`, `check_release_security.py` (`0` debug symbols in Release DEX), `16 KB` + `zipalign -P 16` + merged manifests, CircleCI #16 `job #30` Android 14 KVM `emulator-qa` (**222/222 PASS, 0 FAIL, 32 PNGs, 0 FATAL across 63,632 logcat lines**), Android 11 Real-UI E2E (**56/56 PASS**), visual inspection of Light, Graphite Dark, AMOLED, all 3 Player Styles, and Dialogs.
- **BLOCKED (owner / physical hardware required):** Physical-device finger-feel evaluation (60/120 Hz real touchscreen & physical Bluetooth/headphone audio output switching), live Google Play Billing sandbox purchase/refund, production-signed `3.5.2 → 4.2.0` in-place upgrade, and multi-OEM physical thermal/battery soak.

---

## 5. Verified Preview APK (`f8e262b`)
- **File:** `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`24,860,711 bytes`)
- **Package ID:** `com.skplayer.app.preview` (`versionCode=29`, `versionName=4.2.0-preview`; isolated side-by-side install; `com.skplayer.app` untouched)
- **Persistent Preview Signer SHA-256:** `044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2`
- **Preview APK SHA-256:** `7353ffe427d834eec730567351d60a1f6121261f8d4e1853d83bbb16ed2d823b`
- **Release Unsigned APK SHA-256 (`job #29`):** `06727f258bb2e5ca6b6eab8f48ae6f606f127c408af565778be64cea03b50adc`
