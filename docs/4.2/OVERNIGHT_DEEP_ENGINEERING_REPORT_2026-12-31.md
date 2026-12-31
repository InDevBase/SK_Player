# SK Player 4.2 — Overnight Deep Engineering & Quality Mission Report

- **Date:** 2026-12-31
- **Branch:** `design/4.2-ux-sprint` (strictly isolated; PR #12, `develop/4.2`, and production `com.skplayer.app` untouched)
- **Baseline Commit:** `4a76be3` (prior verified code commit `f8e262b`, CircleCI Pipeline #16)
- **Final Verified Code Commit:** `1ba3367` (3 atomic commits: `b847a05` → `f5a3e0e` → `1ba3367`)
- **CircleCI Verification:** Pipeline **#17** (`build-and-unit-test #31` **SUCCESS** + Android 14 KVM `emulator-qa #32` **SUCCESS, 225/225 PASS**)

---

## 1. Complete Independent Source Audit

### External QA Zip Disclosure
- Searched the workspace, `/home/ubuntu`, `/tmp`, and all git branches/tags for `SK_PLAYER_REAL_DEVICE_QA_2026-12-31.zip` and its four real-device screenshots. **The zip file is NOT present on this machine or on GitHub.** Rather than fabricating assumptions, every playback, PiP, gesture, audio/decoder, MediaStore library, UI/UX, and security code path was audited directly from source and reproduced live on Android 11 before writing fixes.

### Architectural Baseline Audited
- **Playback Stack:** Single shared `Media3Backend` (`ExoPlayer 1.4.1`, `SyncAwareRenderersFactory`, `DecoderSelectorFactory`, `PlaybackRescuePolicy`, `StreamBoostRuntime`) + process-owned `PlaybackEngineHolder` (when background audio enabled) + single `Player4State` owner + single `Modifier.playerGestures` surface across all 3 Player Styles (`Professional Power` Free/Default, `Premium Modern` Premium, `Cinematic Minimal` Premium).
- **Monetization & Migration:** `Premium.kt` + `EntitlementPolicy.kt` + `KeystoreEntitlementSeal` (Android Keystore HMAC-SHA256) + `PremiumEntitlement` (`BuildConfig.DEBUG`-gated test override stripped by R8 in release) + atomic `PlaybackHistory` SHA-256 key migration + non-destructive `LegacySettingsMigration` + `backup_rules.xml` / `data_extraction_rules.xml`.
- **Media Library:** `VideoRepository.kt` + `B2App.kt` + `B2Files.kt` + `ThumbnailCache` (`8–24 MiB` heap-bounded LRU + `onTrimMemory`).

---

## 2. Confirmed Issues, Severity & Root Causes

| ID | Severity | Root Cause |
|---|---|---|
| **`P1-TIMELINE-01`** | **P1 (Critical)** | In `Player4State.kt`, when controls auto-hid (`chromeVisible = false`), `ticker` slept for `1000 ms` and skipped updating `positionMs` (`if (!visible) continue`). Calling `showChrome()`, `onResume()`, `onPictureInPictureModeChanged(false)`, `onPlaybackStateChanged(READY)`, or `onIsPlayingChanged()` neither read `exo.currentPosition` nor woke the sleeping `ticker`. Live Android 11 reproduction BEFORE fix measured **`5,061 ms` stale timeline lag** (`pos=2289` vs `livePos=7350`) immediately when controls reappeared. |
| **`P1-PIP-01`** | **P1 (Critical)** | `AndroidManifest.xml` declared `Player4Activity` as `launchMode="singleTop"`. Entering PiP reparented `Player4Activity` into a separate `PinnedRootTask`, uncovering `MainActivity`. Opening another video from `MainActivity.launchPlayer4()` spawned a **second concurrent `Player4Activity`** + second `ExoPlayer` while the first kept playing in PiP (reproduced live BEFORE fix: **`Player4Activity count: 2`** in tasks `#1410` and `#1409`). Additionally, dismissing PiP did not `finish()` the stopped activity, and expanding PiP to fullscreen did not re-apply immersive fullscreen or force timeline sync. |
| **`P1-AUDIO-01`** | **P1 (High)** | (a) `Player4MediaPolicy.normalizeLanguage()` did not canonicalize ISO-639-2 3-letter container codes (`"tam"` ≠ `"ta"`, `"hin"` ≠ `"hi"`, `"tel"` ≠ `"te"`, `"mal"` ≠ `"ml"`, `"kan"` ≠ `"kn"`, `"eng"` ≠ `"en"`). (b) `restoreSavedTracksIfNeeded()` latched `audioRestoredForKey = key` on the first `onTracksChanged` callback even before tracks settled or `resolveGroup()` succeeded. (c) `adopt()` did not restore saved per-media audio/subtitles when re-attaching a `STATE_IDLE` background engine. |
| **`P1-GESTURE-01`** | **P1/P2** | (a) `PlayerGestures.kt` lacked `try/finally` coroutine-cancellation cleanup, risking stuck `2×` hold-speed or `SeekParameters.CLOSEST_SYNC` if lock/PiP/rotation interrupted a gesture. (b) System pointer cancellations (`ACTION_CANCEL` / consumed release) exited with `pressed.isEmpty()` and unconditionally committed seeks (`commit = true`). (c) `onSeekEnd(false)` did not roll back `exo.seekTo(seekBasePositionMs)` if a hardware SeekBar preview had already moved the playhead. (d) Horizontal swipe lacked smooth velocity assist for brisk sweeps while keeping slow drags 1:1. |
| **`P1-LIBRARY-01`** | **P1/P2** | Zero `ContentObserver` registrations existed anywhere in `app/src/main/java`. Newly downloaded, recorded, or deleted videos did not appear automatically while `MainActivity` was open until manual refresh or a pause/resume cycle. |
| **`P2-UI-01`** | **P2** | `PlayerCustomization.showRotate` defaulted to `true`, placing an unnecessary Rotate button next to Fit & PiP in landscape and unbalancing Bottom-Left (`Lock · Speed`) vs Bottom-Right (`Rotate · Fit · PiP`), and forcing compact 544 dp cutout landscape screens into 2 rows by default. Edge scrims & player title/timecode text also benefited from stronger contrast over bright white/daylight video frames. |
| **`P2-PERF-01`** | **P2** | `SeekBar` read `positionMs`/`previewMs`/`bufferedMs` at composition scope rather than deferring live progress reads into the `Canvas` draw phase, causing extra Compose work during scrubbing and clock ticks. |

---

## 3. All Fixes with Exact File & Commit References

### Commit 1 — `b847a05`: `fix(player): sync timeline immediately on reveal and enforce single active PiP session`
- [`TimelineSyncPolicy.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/TimelineSyncPolicy.kt): Pure timeline cadence (`160 ms` visible / `1000 ms` hidden) and seek-hold acceptance policy.
- [`ActivePlaybackSession.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/ActivePlaybackSession.kt): Pure `PipLifecyclePolicy` (distinguishes PiP expand vs user dismiss) + thread-safe, identity-safe process-wide `ActivePlaybackSession` single-session coordinator.
- [`AndroidManifest.xml`](file:///home/ubuntu/SK-4.2/app/src/main/AndroidManifest.xml#L115-L128): Changed `Player4Activity` to `android:launchMode="singleTask"` (kept `exported="false"`).
- [`Player4State.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt): Added `tickerWakeup` conflated channel, `syncClockNow(force)`, `wakeTicker()`, `onPositionDiscontinuity`, `onExitedPipToFullscreen()`, `pauseForPipDismiss()`, and synchronous clock sync inside `showChrome()`, `onIsPlayingChanged()`, `onPlaybackStateChanged()`, and `onMediaItemTransition()`.
- [`Player4Activity.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt): Wired `ActivePlaybackSession.claim`/`release` + `yieldToNewSession()`, clean PiP expand vs PiP dismiss `finish()`, `onNewIntent` fullscreen/clock sync, `onResume`/`onConfigurationChanged` clock sync, `exitToLibrary` `REORDER_TO_FRONT | SINGLE_TOP`, and complete receiver/callback teardown in `onDestroy()`.
- [`DebugBridge.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/DebugBridge.kt): Exposed live `clockLagMs` and `sessions` telemetry in debug-only `report`.
- [`TimelineAndPipLifecycleTest.kt`](file:///home/ubuntu/SK-4.2/app/src/test/java/com/skplayer/app/ui/player4/TimelineAndPipLifecycleTest.kt): Unit regression tests for `P1-TIMELINE-01` and `P1-PIP-01`.

### Commit 2 — `f5a3e0e`: `perf(gestures): add gesture cancellation rollback, velocity-aware seek, and draw-phase SeekBar`
- [`PlayerGestures.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/PlayerGestures.kt): Added `try/finally` cancellation cleanup, system pointer cancellation detection (`commit = !gestureCancelled`), EMA-smoothed horizontal speed tracking, and bounded `GestureMath.velocityAssistFactor()` (`1.0×` at `<= 120 dp/s`, smoothly capped at `1.45×`, disabled during `3×` fine-scrub).
- [`Player4State.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt): Added `seekBasePositionMs` & `livePreviewMovedPlayhead` rollback on cancelled SeekBar drags + `wakeTicker()` on seek completion.
- [`SeekBar.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/SeekBar.kt) & [`PlayerChromeShared.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/PlayerChromeShared.kt): Converted `SeekBar` to draw-phase lambda providers (`positionMsProvider`, `durationMsProvider`, `bufferedMsProvider`, `previewMsProvider`).
- [`GestureAndUxRedesignTest.kt`](file:///home/ubuntu/SK-4.2/app/src/test/java/com/skplayer/app/ui/player4/GestureAndUxRedesignTest.kt): Added velocity-assist slow/brisk/fine-scrub boundary unit tests.

### Commit 3 — `1ba3367`: `fix(player,library): harden Tamil audio persistence, add MediaStore ContentObserver, and polish landscape controls`
- [`Player4MediaPolicy.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/Player4MediaPolicy.kt): Added canonical ISO-639-2/T, ISO-639-2/B, and name aliasing (`tam`/`ta-IN`/`Tamil` → `ta`, plus Indian & global languages).
- [`Player4State.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt): Fixed premature `audioRestoredForKey`/`subtitleRestoredForKey` latch and added `prepareTrackRestoreForClip` on `STATE_IDLE` background `adopt()`.
- [`MediaLibraryObserver.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/data/MediaLibraryObserver.kt) & [`B2App.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/b2/B2App.kt): Added debounced (`450 ms` quiet / `1500 ms` max-coalesce) lifecycle-aware MediaStore `ContentObserver` on video & sidecar URIs with `VideoRepository.invalidate()`.
- [`PlayerCustomization.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/PlayerCustomization.kt), [`Player4Prefs.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/Player4Prefs.kt), [`Theme.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/Theme.kt), [`PlayerChromeShared.kt`](file:///home/ubuntu/SK-4.2/app/src/main/java/com/skplayer/app/ui/player4/PlayerChromeShared.kt): Defaulted optional `showRotate = false` for balanced `Lock · Speed` / `Fit · PiP` landscape symmetry (still 1-tap toggleable in Player Customization), upgraded neutral edge scrims (`#0A0C10` 85%→40%→0%) and subtle text drop shadow for bright & dark video legibility.
- [`OvernightAudioAndLibraryTest.kt`](file:///home/ubuntu/SK-4.2/app/src/test/java/com/skplayer/app/ui/player4/OvernightAudioAndLibraryTest.kt), [`FinalPolishPolicyTest.kt`](file:///home/ubuntu/SK-4.2/app/src/test/java/com/skplayer/app/ui/player4/FinalPolishPolicyTest.kt), [`DeepAuditRemediationTest.kt`](file:///home/ubuntu/SK-4.2/app/src/test/java/com/skplayer/app/ui/player4/DeepAuditRemediationTest.kt), [`tools/emulator_qa_42.sh`](file:///home/ubuntu/SK-4.2/tools/emulator_qa_42.sh), [`tools/real_ui_e2e_42.sh`](file:///home/ubuntu/SK-4.2/tools/real_ui_e2e_42.sh).

---

## 4. Measured BEFORE vs AFTER Performance & Reliability Evidence

All measurements below are **genuine runtime measurements** captured on `localhost:5555` (ARM64 Android 11 container, software GPU) and CircleCI Android 14 (API 34) KVM x86_64 emulator — zero fabricated estimates.

| Metric | BEFORE (`f8e262b`) | AFTER (`1ba3367`) | Delta / Verdict |
|---|---|---|---|
| **Timeline lag immediately after hide → play → reveal (Android 11)** | **`5,061 ms`** (`pos=2289`, `livePos=7350`) | **`30–196 ms`** across 5/5 cycles (`196, 144, 90, 123, 30 ms`; `103 ms` in E2E) | **-96.1% to -99.4% (`<= 250 ms` SLA PASS)** |
| **Timeline lag immediately after reveal (Android 14 CI #17)** | Not guarded | **`185 ms`** | **PASS (`<= 250 ms` SLA)** |
| **Distinct `Player4Activity` instances when launching 2nd video from `MainActivity` while PiP active (Android 11)** | **`2`** (`t1410` pinned + `t1409` main) | **`1`** (`t1413` reused seamlessly, `sessions=1`) | **PASS (Zero parallel sessions)** |
| **MediaStore auto-refresh while `MainActivity` open (Android 11)** | No auto-refresh (`0` ContentObservers) | Add: `8 videos · 230 MB` → `9 videos · 276 MB`; Delete: → `8 videos · 230 MB` | **PASS (Automatic, zero manual tap)** |
| **Cold startup time (`am start -W`, Android 11)** | `3,977 ms` | **`3,456 ms`** | **-521 ms (-13.1%)** |
| **Gesture benchmark P95 frame time (software GPU Android 11)** | `450 ms` | **`300 ms`** | **-150 ms (-33.3%)** |
| **Gesture benchmark P99 frame time (software GPU Android 11)** | `650 ms` | **`450 ms`** | **-200 ms (-30.8%)** |
| **Player `TOTAL PSS` / Dalvik Heap (Android 11)** | `220,849 KB` / `15,806 KB` | **`217,146 KB`** / **`14,491 KB`** | **-3.7 MB PSS / -1.3 MB Dalvik** |
| **10-cycle stability stress (hide/show + seek + rotate, Android 11)** | — | `213,562` → `224,458 KB` PSS, `0` crashes, `sessions=1`, `clockLagMs=152 ms` | **PASS** |

---

## 5. Complete Regression Test Results (`1ba3367`)

| Suite / Gate | Environment | Result | Exact Evidence |
|---|---|---|---|
| `:app:testPreviewUnitTest` | Local ARM64 + CircleCI #31 | **PASS** | **525 / 525 passed**, 0 failed, 0 skipped |
| `:app:testReleaseUnitTest` | Local ARM64 + CircleCI #31 | **PASS** | **525 / 525 passed**, 0 failed, 0 skipped |
| `:app:lintRelease` | CircleCI #31 | **PASS** | **0 errors** |
| `tools/check_release_security.py` | CircleCI #31 (`app-release-unsigned.apk`) | **PASS** | **0 forbidden debug/entitlement/bridge symbols** in Release DEX |
| `check_16kb.py` + `zipalign -c -P 16 4` | CircleCI #31 + Local re-sign | **PASS** | 16 KB page alignment & zipalign verified |
| `apksigner verify --print-certs` | Local final Preview APK | **PASS** | Valid v2+v3 signature, persistent preview cert `044a7cd3...f5690c2` |
| Robolectric multi-size/theme renders & `PremiumHostTest` | CircleCI #31 | **PASS** | All native PNGs & settings migration assertions passed |
| CircleCI Android 14 (API 34) KVM `emulator-qa` (`tools/emulator_qa_42.sh`) | CircleCI #32 | **PASS** | **225 / 225 PASS, 0 FAIL**, 0 FATAL/FGS/CacheException across `58,802` logcat lines |
| Android 11 Real-UI E2E (`tools/real_ui_e2e_42.sh`) | Local `localhost:5555` | **PASS** | **58 / 58 PASS, 0 FAIL** (all 3 styles, dialogs, customization, Volume Boost, 1.35× font, P1 timeline & PiP) |
| Live MediaStore `ContentObserver` add/delete test | Local `localhost:5555` | **PASS** | Automatic add (`8→9`) & delete (`9→8`) with zero manual refresh |
| Live PiP duplicate-session & 5-cycle timeline reveal test | Local `localhost:5555` | **PASS** | `Player4Activity=1`, `sessions=1`, 5/5 cycles `30–196 ms` |
| 10-cycle lifecycle/memory stability stress test | Local `localhost:5555` | **PASS** | 0 crashes, `sessions=1`, `clockLagMs=152 ms`, bounded PSS |
| Physical-device touchscreen, BT/wired acoustic, Play Billing sandbox, production-signed `3.5.2→4.2.0` migration | Physical Android phone + Play Console + Release keystore | **BLOCKED** | Requires owner's physical hardware, Play Console tester, and release signing key |

---

## 6. Verified Screenshots (All Three Player Styles, Portrait & Landscape, Dialogs)

- **Professional Power (Free / Default — Landscape, Android 11):** [`06-player-power-landscape.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/06-player-power-landscape.png)
- **Professional Power (Free / Default — Landscape with `TA · 1.0` & `HW · 720p`, Android 14 CI #32):** [`ci32-04n-controls-bottom-default.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-final/ci32-04n-controls-bottom-default.png)
- **Professional Power (Center Controls Position + Optional Rotate, Android 14 CI #32):** [`ci32-04o-controls-center-position.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-final/ci32-04o-controls-center-position.png)
- **Professional Power (Portrait, Android 11):** [`14-player-power-portrait.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/14-player-power-portrait.png)
- **Professional Power (1.35× Accessibility Font Scale Landscape, Android 11):** [`09-player-power-landscape-font135.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/09-player-power-landscape-font135.png)
- **Premium Modern (Landscape, Android 11):** [`12-player-modern-landscape-real-ui.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/12-player-modern-landscape-real-ui.png)
- **Cinematic Minimal (Borderless over bright neon test bars, Android 11):** [`13-player-minimal-landscape-real-ui.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/13-player-minimal-landscape-real-ui.png)
- **Appearance (Classic White Light Theme) & Focused Audio / Advanced Audio (200% Boost) Dialogs:** [`02-main-appearance.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/02-main-appearance.png), [`07-player-dialog-audio.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/07-player-dialog-audio.png), [`08-player-dialog-advanced-audio-on.png`](file:///home/ubuntu/SK-4.2/artifacts/4.2/overnight-e2e/08-player-dialog-advanced-audio-on.png)

---

## 7. Remaining Issues & Unverified Scenarios (Disclosed Honestly)

1. **`SK_PLAYER_REAL_DEVICE_QA_2026-12-31.zip` unavailable locally:** Could not inspect the 4 external real-device screenshots or markdown report because the archive was not uploaded to this host or git repository.
2. **Physical touchscreen feel & 60/120 Hz GPU frame pacing:** Software-rendered Android 11 container & KVM Android 14 emulator confirm logic, seek math, and reduced P95/P99 latency, but true 60/120 Hz capacitive touch smoothness must be felt on Hulk's physical device.
3. **Physical audio hardware & codecs:** AC3/EAC3/Dolby passthrough depends on OEM hardware decoders (Media3 exposes only platform-supported decoders with `EXTENSION_RENDERER_MODE_OFF`; no unverified software AC3/DTS claim is made). Physical Bluetooth A2DP/SCO, wired headset, USB-C DAC, and built-in speaker 200% acoustic clipping checks require real audio hardware.
4. **Google Play Billing sandbox & production-signed `3.5.2 → 4.2.0` upgrade:** Code & Keystore seal audited and unit-tested, but live Play Billing purchase/refund and production-keystore upgrade require Play Console + production signing key.

---

## 8. Dedicated Real-Device Regression Checklist for Hulk

1. **Install Side-by-Side Preview APK:** Install `SK-Player-4.2.0-preview.apk` (`com.skplayer.app.preview`); confirm existing production SK Player (`com.skplayer.app`) and all production data remain completely untouched.
2. **P1 — Timeline Sync (`<= 250 ms`):** Play a local video in landscape, let controls auto-hide for 10–15 s, tap to reveal controls. Confirm elapsed time & seek thumb match live playback immediately with ZERO jump. Repeat after pausing, seeking, rotating, and exiting PiP.
3. **P1 — PiP Single Active Session:** Tap PiP while playing Video A. While Video A plays in the floating PiP window, open Video B from the SK Player library. Confirm PiP expands/replaces cleanly with Video B (no second player, no overlapping audio). Also test closing PiP via `×` and confirming playback stops cleanly with no ghost audio.
4. **Gesture Ergonomics:**
   - Slow horizontal drag (fine 1 s precision) vs brisk horizontal sweep (smooth faster traversal) vs slide-up `3×` fine scrub.
   - Start a horizontal seek or SeekBar drag, then pull down notification shade or touch a second finger — confirm seek cancels cleanly without jumping.
   - Left-edge brightness swipe, right-edge volume swipe, 35° diagonal rejection, top/bottom system-bar edge protection, rapid double-tap ±10 s accumulation, pinch-to-zoom, and hold-to-2× speed.
5. **Landscape UI & Bright/Dark Readability:** Check default `Professional Power` layout: Bottom-Left `Lock · 1×`, Bottom-Center `Prev · -10s · Play/Pause · +10s · Next`, Bottom-Right `Fit · PiP` (no clutter Rotate button; confirm Rotate still toggles ON in Settings → Player Customization). Test over a bright daylight scene and a dark night scene.
6. **Tamil Audio & Decoder Reliability:** Open a dual-audio MKV/MP4 with Tamil (`ta`/`tam`) + English (`en`/`eng`). Select Tamil, rotate phone, enter/exit PiP, switch HW↔SW decoder, close and reopen the video — confirm Tamil stays selected throughout.
7. **200% Volume Boost & Safety:** Enable Volume Boost in Audio → Advanced audio settings. On phone speaker, swipe volume above 100% up to 200% (verify amber HUD + hardware Volume Down steps smoothly back to 100%). Plug in wired headphones or connect Bluetooth earbuds — confirm boost immediately disables back to `<= 100%`.
8. **MediaStore Auto-Refresh:** Keep SK Player Home open, record a short camera video or download a small MP4 via browser/WhatsApp, switch back or watch Home — confirm the new video/folder count updates automatically without tapping Refresh.
9. **Three Player Styles & Preview Tester:** Open Settings → SK Player Premium → toggle **Preview Build Premium Feature Tester** ON; test **Premium Modern** and **Cinematic Minimal**; toggle tester OFF during active playback and confirm seamless live fallback to **Professional Power** without pausing or losing position/Tamil track.

---

## 9. Verified Side-by-Side Preview APK & SHA-256

- **File Path:** [`SK-Player-4.2.0-preview.apk`](file:///home/ubuntu/SK-4.2/artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk)
- **Built From:** Verified CircleCI Job #31 (`1ba3367`) + re-signed with persistent preview keystore (`044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2`) for clean in-place upgrades over prior preview builds
- **Package ID:** `com.skplayer.app.preview` (`versionCode=29`, `versionName=4.2.0-preview`, side-by-side safe)
- **Size:** `27,484,264` bytes (`27 MB`)
- **APK Signatures:** `v2` + `v3` verified (`apksigner verify` PASS) · `zipalign -c -P 16 4` PASS
- **SHA-256:** `57ec4f47dfe50da0c11061194f952f091cd6e174b7d15c531146917321f5c4d3`

---

## 10. Secure Working Mobile Download Link (3-Day AES-256 Encrypted)

https://www.file.io/d/KTdjo?referrer=pq7i8xx7p2#zLcgv2hJOt

---

## 11. Final Release GO / NO-GO Decision

- **Preview Build for Hulk's Real-Device Testing:** **GO** — All confirmed P1/P2 defects (`P1-TIMELINE-01`, `P1-PIP-01`, `P1-AUDIO-01`, `P1-GESTURE-01`, `P1-LIBRARY-01`, `P2-UI-01`, `P2-PERF-01`, `P2-SEC-01`) are resolved, unit-tested (`525/525` Preview & Release), security-scanned (`0` debug symbols in Release DEX, `0` Release Lint errors), and live-verified across BOTH Android 11 (`58/58` Real-UI E2E + live MediaStore/PiP/timeline/stress) and Android 14 KVM (`225/225` CircleCI Pipeline #17).
- **Public Production Play Store Release / Merge of PR #12:** **CONDITIONAL NO-GO (Pending Physical-Device & Play Billing Sign-Off)** — Do NOT merge or release until Hulk completes Section 8's physical-device regression checklist, Play Billing sandbox purchase/refund test, and production-signed `3.5.2 → 4.2.0` upgrade verification.
