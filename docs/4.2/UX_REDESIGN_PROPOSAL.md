# SK Player 4.2 — Complete Professional UX Redesign & Gesture Re-Engineering Proposal

**Date:** 2026-12-31  
**Branch:** `design/4.2-ux-sprint`  
**Scope:** Complete visual simplification (Classic Light, Balanced Graphite Dark, retained AMOLED pure-black, all app screens, all 3 Player Styles, all playback dialogs) + ground-up gesture & Media3 playback-sync re-engineering.

---

## 1. Reference Research & Measured Baseline

### External Reference Audit (Actual Source Code & Documented Specs)
1. **VLC for Android (`VideoTouchDelegate.kt`, `code.videolan.org/videolan/vlc-android`):**
   - Strict vertical cone (`|dy/dx| > 2.0`), 5% height activation deadzone, resets anchor (`touchY = event.y`) at activation to prevent start jumps, 750 ms cumulative multi-tap seek timeout, 250 ms hold-to-fastplay inside safe margins.
2. **mpv-android (`TouchGestures.kt`, `github.com/mpv-android/mpv-android`):**
   - Defers `PropertyChange.Init` until a drag actually locks (zero IPC latency on simple taps), `min(w, h) / 30` trigger slop, `28% | 44% | 28%` double-tap zones, `1.5×` vertical height span (~67% screen height covers full 0–100% range comfortably for one thumb).
3. **Android Media3 (`DefaultTimeBar.java` + `ExoPlayer` scrubbing docs, `github.com/androidx/media`):**
   - Starts `SeekBar` scrubbing immediately on `ACTION_DOWN` (zero slop jump), supports **3× vertical fine-scrubbing** when sliding `50 dp` above the timeline (`FINE_SCRUB_RATIO = 3`), and uses keyframe-aligned seeking (`SeekParameters.CLOSEST_SYNC`) coalesced during continuous scrub before committing an exact seek (`SeekParameters.EXACT`) on release.
4. **MX Player (publicly documented gesture behavior):**
   - Left/right vertical brightness/volume, horizontal swipe seek anywhere on video stage, cumulative left/right double-tap ±10 s, pinch zoom/pan, single-tap chrome toggle.
5. **YouTube Mobile Web (`playwright-cli` check on `m.youtube.com/watch?v=aqz-KE-bpKQ`):**
   - Live headless browser inspection on this datacenter IP hit YouTube's `"Sign in to confirm you're not a bot"` gate; per policy, we did not bypass the anti-bot gate and instead used YouTube's documented mobile UX model (snappy single-tap controls, left/right cumulative double-tap, hold-to-2× with haptic cue, slide-up fine scrubbing).

### Measured BEFORE Baseline on Live Android 11 (`com.skplayer.app.preview`, `SK42_Clip1.mp4` 120s, `1920×1080`)
- **SeekBar drag jank (`dumpsys gfxinfo`):** **19 / 23 janky frames (82.61%)**, **P50 = 121 ms**, **P90 = 300 ms**, **P95/P99 = 450 ms** (caused by `PlayerScreen` recomposing `AndroidView` + chrome + HUD on every touch frame!).
- **Micro horizontal drag (48 px / 18 dp):** jumped **+1.4 s** immediately past slop (failed to subtract lock-point deadzone and added delta onto ticking `positionMs`).
- **Top-edge notification pull-down (`27 dp` from top):** accidentally dropped screen brightness from **40% → 2%** (`EDGE_EXCLUSION_DP = 24f` too narrow).
- **35° diagonal swipe on right side:** misfired as a **+7.5 s** seek (`1.15×` hysteresis cone too loose).
- **Single-tap chrome wait:** `320 ms` (`DOUBLE_TAP_MS + 80L`) sluggish delay; synchronous Binder IPCs (`AudioManager` + `Settings.System`) fired on every `ACTION_DOWN` including plain button taps.

---

## 2. Original Visual Design System

| Role | Classic Light | Balanced Graphite Dark (Default) | Midnight AMOLED (Optional Premium) |
|---|---|---|---|
| Canvas (`bg`) | `#F6F7F9` | `#16181D` | `#000000` |
| Primary Surface (`surface`) | `#FFFFFF` | `#20232A` | `#101216` |
| Secondary Control (`surface2`) | `#EEF1F5` | `#2A2E37` | `#1A1D24` |
| Subtle Step (`surface3`) | `#E2E6EC` | `#353A46` | `#262B34` |
| Hairline Divider (`line`) | `rgba(15,23,42,0.08)` | `rgba(255,255,255,0.08)` | `rgba(255,255,255,0.12)` |
| Primary Ink (`text`) | `#111827` | `#F3F4F6` | `#F4F7FB` |
| Muted Ink (`muted`) | `#6B7280` | `#949CA8` | `#94A0B2` |

### Simplification Across All Screens
- **Zero heavy card borders** in Light & Graphite Dark (clean tonal surface contrast; subtle hairline retained only in `#000000` AMOLED).
- **No boxed icon squares** around every Settings row — clean direct icons + generous `16 dp` spacing.
- **Borderless `B2TopBar`** and calm Material-3 `B2NavBar`.
- **Network & Premium:** Remove boxed empty-state cards, redundant `OPTIONAL` badges, and 4-box Premium grid in favor of clean inline lists and calm hierarchy.
- **Three Player Styles:** Consistent simplicity across **Professional Power** (Free Default, matte graphite deck), **Premium Modern** (soft floating graphite capsules without heavy glass outlines or dim screen wash), and **Cinematic Minimal** (borderless feathered scrims + whisper ring Play/Pause), plus unified balanced-graphite playback dialogs.

---

## 3. Re-Engineered Gesture & Media3 Sync Architecture

1. **Zero-Jump Seek Math (`GestureMath`):** Freeze `seekBaseMs` on lock; subtract lock-point `lockX`; duration-aware linear sensitivity with gentle acceleration on long sweeps; **3× fine-scrubbing** when sliding `48 dp` vertically up.
2. **Immediate `SeekBar` Scrub + Throttled Keyframe Preview:** 0-slop grab on `SeekBar`, `SeekParameters.CLOSEST_SYNC` throttled at `130 ms` during continuous drag, `SeekParameters.EXACT` on commit, plus `450 ms` post-seek ticker hold-off eliminating backward thumb snaps.
3. **Strict Gesture Separation:** `1.65×` directional axis lock (~31°), `40 dp` top/bottom system-bar edge exclusion, `28% | 44% | 28%` double-tap zones anchored to `pendingSeekTargetMs`, snappy `200 ms` single-tap wait, and Center-controls hit-guard preventing hold-to-2× over buttons.
4. **Zero-Jank Recomposition Isolation:** Defer `AudioManager`/`Settings.System` IPCs off `ACTION_DOWN` until vertical drag locks; isolate `PlayerVideoStage` (GPU draw-phase `.graphicsLayer { }`), `PlayerChromeLayer`, and `PlayerGestureHuds` into independent restartable composables; throttle `window.attributes.screenBrightness` IPCs (`>= 32 ms`, `>= 0.02f` delta); smooth `420 ms` post-release HUD hold-off.
