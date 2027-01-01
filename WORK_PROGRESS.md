# SK PLAYER — WORK PROGRESS

## Session 44 (`design/4.2-ux-sprint`) — Final Security Audit & Play Store 4.2.0 Release Candidate Preparation (CI Pipeline #19 100% PASS)

Declared feature freeze and completed the independent production security audit and Play Store `4.2.0` (`versionCode = 29`, `com.skplayer.app`) release candidate preparation on `design/4.2-ux-sprint` (verified code commit `5526fcbc9e3386c8dd42b4ca04d41e5b21f7812a`, CircleCI Pipeline **#19** 100% PASS; PR #12 not merged, `develop/4.2` and Play Console untouched; nothing published or released):
- **Confirmed Security Fixes (`SEC-01`..`SEC-05`, `5526fcb`):**
  - `SEC-01` (HIGH): Restored inline `http://` cleartext and `user:password@` credential warnings in 4.2 `B2NetworkScreen.kt` and `Player4State.openQueue()`, and hardened `UriSafety.hasCredentials()` regex-first evaluation.
  - `SEC-02` (HIGH): Added `sk_player_p4.xml`, `sk_player_background.xml`, and `sk_stream_boost.xml` to both `backup_rules.xml` and `data_extraction_rules.xml` (`cloud-backup` + `device-transfer`); updated `B2App.clearHistory()` to also clear `SessionStore` and `sk_player_queue` (`S-14`/`S-18` parity).
  - `SEC-03` (MEDIUM): Enforced defensive OOM caps (`MAX_BUFFERED_CUES=100_000`, `MAX_POSITIONS_PER_CUE=64`, `MAX_VIDEO_TRACKS=32`) in `VideoKeyframeAwareMatroskaExtractor`.
  - `SEC-04` (MEDIUM): Explicitly configured `DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(false)` in `Media3Backend` and `StreamBoostRuntime`; sanitized `Player4NotificationService.title()` via `UriSafety.safeLabel()` and removed `"SKDEBUG"` tag & raw exception message logging (`SKDEBUG` added to `check_release_security.py`).
  - `SEC-05` (MEDIUM): Bound `PENDING` cache retention in `EntitlementPolicy.evaluate()` strictly to matching `EntitlementCodec.tokenHash(pending.token) == cache.tokenHash`, preventing cross-account pending inheritance while preserving all `ACL-01..ACL-20` guarantees.
  - `SEC-06` (CRITICAL CONFIG — OPEN OWNER BLOCKER): `SK_PLAY_PUBLIC_KEY` is not provisioned in this build environment (`PLAY_PUBLIC_KEY=""`, fail-closed verified). Final Play Store upload AAB must be rebuilt with `-PSK_PLAY_PUBLIC_KEY=<Play Console RSA Base64 Public Key>`.
- **Verified Results (`5526fcb` — CircleCI Pipeline #19 + Local Release Certification):**
  - `541/541` Preview & `541/541` Release unit tests PASS (47 suites, incl. `FinalSecurityAuditTest.kt`); `:app:lintRelease` `0 errors`; Live OSV API scan (`15` direct Maven deps, HTTP 200, `0` advisories); `0` hardcoded secrets; `check_release_security.py`, `check_no_experimental_native.py`, `check_16kb.py` (APK & AAB, 4/4 ABIs), `check_42_manifest.py` ALL PASS.
  - CircleCI Pipeline **#19**: `#35 build-and-unit-test` `SUCCESS` + `#36 emulator-qa` (Android 14 KVM) `SUCCESS` (**226/226 PASS**, `0` FATAL across `59,901` logcat lines).
  - Signed with authorized production upload key (`/home/ubuntu/.sk-keys/sk-upload.jks`, alias `sk-upload`, cert SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30` — 100% identical to shipped `SK-Player-3.5.2-release.apk`):
    - Release AAB: `artifacts/4.2/release-rc2/SK-Player-4.2.0-release.aab` (`13 MB`, `sha256: b657202b07702216f0d9cc23e3ea869418e388446cca80b293fdbfaa7f7d553d`)
    - Verification Release APK: `artifacts/4.2/release-rc2/SK-Player-4.2.0-release.apk` (`8.1 MB`, `sha256: b9ea6fd6db6aeeb5d405527951ec153909bac1b2971307a0f0837b5c5f791809`, `zipalign -c -P 16 4` PASS, v2+v3 VERIFIED)
  - **Live Upload-Key Upgrade Migration (`3.5.2` v27 → `4.2.0` v29 on Android 11):** Installed real `SK-Player-3.5.2-release.apk` → seeded playback → `adb install -r SK-Player-4.2.0-release.apk` (`Success`, no uninstall) → `0 FATAL EXCEPTION`, Continue Watching & all 10 folders preserved, `run-as` rejected, `com.skplayer.app.DEBUG` ignored (`0 SKSTATE`), `Player4Activity`/`FileProvider`/`Player4NotificationService` confirmed `exported=false` in binary release manifest.
- **Play Store & Audit Deliverables:** `docs/4.2/FINAL_SECURITY_AUDIT_4.2.0.md`, `docs/store/RELEASE_NOTES_4.2.0.md`, `docs/store/PRIVACY_POLICY_4.2.0.md`, `docs/store/DATA_SAFETY_4.2.0.md`.
- **Release Verdict:** **HELD FOR OWNER APPROVAL & `SK_PLAY_PUBLIC_KEY` REBUILD** — do not upload to Play Console until rebuilt with `-PSK_PLAY_PUBLIC_KEY`, verified by Hulk's Round 3 physical-device + Play Internal Testing checks, and approved by owner.

---

## Session 43 (`design/4.2-ux-sprint`) — Round 2 Defect Remediation & Playback Engineering (CI Pipeline #18 100% PASS)

Resolved all 4 confirmed physical-device Round 2 QA defects (`R2-01..R2-04`) and Priority 3 gesture precision issues from the Kobiton 80-case Galaxy S22 + Pixel 6 QA report on `design/4.2-ux-sprint` (verified code commit `067d74a1805a9f40873bcb7e4e1febfa1577e9af`, CircleCI Pipeline **#18** 100% PASS; PR #12, `develop/4.2`, and production `com.skplayer.app` untouched; nothing merged or released):
- **`R2-01` (HIGH — Seek Frame Accuracy, `067d74a`):** Root-caused the S22 paused `0:18` UI vs `20.000 s` rendered-frame bug to Media3 1.4.1's `MatroskaExtractor` ignoring EBML `CueTrack (0xF7)` (inserting Track-4 subtitle `CuePoint` `18.1 s` into the container `SeekMap` with no video IDR) plus `CLOSEST_SYNC` SeekBar `ACTION_DOWN` live-preview flushing `SampleQueue`. Added zero-reflection `VideoKeyframeAwareMatroskaExtractor` + `SkExtractorsFactory` (filtering Matroska `Cues` to video-track keyframes while preserving audio-only `.mka`/WebM), `SeekAccuracyPolicy` + always-on `VideoFrameMetadataListener` (`renderedPtsMs`, `frameErrMs`), `PREVIOUS_SYNC` scrub start, and deferred SeekBar tap live preview. Live Android 11 BEFORE/AFTER reduced `21000 → 18500` paused seek error from **`1500 ms`** (`20.000 s` over `0:18`) to **`20 ms`** (`18.520 s` over `0:18` — single-frame accuracy at 25 fps; `0 ms` at `14200`/`23800`, `20 ms` at `7300`), and CircleCI #18 Android 14 KVM verified `PASS: R2-01 paused seek renderedPtsMs=28520 vs pos=28500 (diff=20ms <= 250ms)`.
- **`R2-02` (HIGH — AC-3/E-AC-3 Compatibility, `067d74a`):** Stopped `Player4State.refreshTracks()` from dropping unsupported container tracks (`!group.isTrackSupported(i)`). Exposed full detected container audio/subtitle tracks with `supported`/`unsupportedReason`, Dolby display names (`AC-3 (Dolby Digital)`, `E-AC-3 (Dolby Digital Plus)`), amber warning chips (`EN · AC3!`, `TA · EAC3!`), and amber compatibility notice card in `AudioTrackDialog` (never claiming `"No audio tracks in this clip"` or `"AUD · OFF"`). Verified live on BOTH supplied MKV fixtures (`R2QA-HEVC-AC3.mkv` & `R2QA-4K-HEVC-EAC3.mkv`). Documented full legal/LGPL/Dolby-patent/16-KB software-decoder evaluation in `docs/4.2/R2_02_CODEC_COMPATIBILITY_EVALUATION.md` (preserving Apache-2.0 zero-native posture unless owner approves LGPL AC-3 build).
- **`R2-03` (MEDIUM — Subtitle Safe Area & Zoom Isolation, `067d74a`):** Moved subtitles out of zoomed `PlayerView` into a dedicated un-zoomed sibling `PlayerSubtitleOverlay` physically bounded above actual measured fullscreen `rootHeightPx - chromeTopPx` + `12 dp` clearance (fixing `configuration.screenHeightDp` system-bar undercount, `mov_text`/Tx3g `Cue.line` collision, and `1.9×–4.0×` zoom scaling), with guarded `setCues`/`setFractionalTextSize` updates. Visually verified across 2-line Tamil `mov_text`, `2.0×` zoom, all 3 player styles, and `1.35×` font scale.
- **`R2-04` (MEDIUM — Orientation & State Persistence Across HW↔SW Switch, `067d74a`):** Extended `EngineRebuildSnapshot` and `Player4Activity` rebuild extras to preserve `manualOrientationLandscape`, `speed`, `zoomMode`, `zoomScale`, `panX`, `panY`, and `locked`, and guarded `setQueue()` / `onMediaItemTransition()` so manual orientation clears only on clip change. Live Android 11 verified `r2_portrait_360x640.mp4` retained `ROTATION_90` (`1920x1080`) and `1.5×` speed across `auto → software → hardware`.
- **Priority 3 (Gestures):** Raised hold-to-2× wobble tolerance to `18 dp` (live Android 11 verified real 1.6 s `input swipe` with 12 px drift logging `SKTAP: hold_start speed=2.0 → hold_end`), switched horizontal seek to strictly odd-symmetric `velocityFactor = 1f` (`0 ms` drift across 10 alternating pairs), and added debug `SKTAP` telemetry.
- **Verified Results (`067d74a` — CircleCI Pipeline #18):** `535/535` Preview & `535/535` Release unit tests PASS (incl. `Round2DefectRemediationTest.kt`); `lintRelease` `0 errors`; `check_release_security.py`, `check_no_experimental_native.py`, `check_16kb.py`, `zipalign -c -P 16 4` PASS; CircleCI #18 `job #34` Android 14 KVM `emulator-qa` **226/226 PASS, 0 FAIL, 0 FATAL across 62,719 logcat lines**; Android 11 Real-UI E2E **58/58 PASS**.
- **Deliverables:** `docs/4.2/ROUND2_REMEDIATION_REPORT_2027-01-01.md`, `docs/4.2/R2_02_CODEC_COMPATIBILITY_EVALUATION.md`, and `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`sha256: 32bbbe29153cead1ba9815f682d778bb6bfeb8c5d37e398ae2a66661151f5ec5`, persistent preview keystore `044a7cd3...f5690c2`, 3-day encrypted `file.io` link `https://www.file.io/d/qemtY?referrer=pq7i8xx7p2#XJgNoFnX7s`).
- **GO/NO-GO:** **GO** for Hulk's Round 3 physical-device QA (Galaxy S22 + Pixel 6); **NO-GO** for public production release until Round 3 physical QA, acoustic Volume Boost/BT tests, Play Billing sandbox, and production-signed 3.5.2→4.2.0 upgrade verification complete.

---

## Session 42 (`design/4.2-ux-sprint`) — Overnight Deep Engineering & Quality Mission (CI Pipeline #17 100% PASS)

Completed the full autonomous overnight engineering, reliability, performance, and QA mission on `design/4.2-ux-sprint` (verified code commits `b847a05` → `f5a3e0e` → `1ba3367`, CircleCI Pipeline **#17** 100% PASS; PR #12, `develop/4.2`, and production `com.skplayer.app` untouched; nothing merged or released; transparently disclosed that `SK_PLAYER_REAL_DEVICE_QA_2026-12-31.zip` is not present on this host or git remotes):
- **`P1-TIMELINE-01` (Real-Time Timeline Sync, `b847a05`):** Added `TimelineSyncPolicy` (`160 ms` visible / `1000 ms` hidden cadence), conflated `tickerWakeup` channel, synchronous `syncClockNow(force)` on `showChrome()`, `onResume()`, `onExitedPipToFullscreen()`, `onConfigurationChanged()`, `onPositionDiscontinuity()`, `onPlaybackStateChanged(READY/ENDED)`, and `onIsPlayingChanged()`. Live Android 11 BEFORE/AFTER reduced stale timeline reveal lag from **`5,061 ms`** down to **`30–196 ms`** across 5/5 cycles (`103 ms` E2E; `185 ms` on Android 14 CI #17 — well under the `250 ms` SLA).
- **`P1-PIP-01` (Single Active Playback Session & PiP Lifecycle, `b847a05`):** Switched `Player4Activity` to `android:launchMode="singleTask"` (`exported="false"`), added process-wide identity-safe `ActivePlaybackSession` coordinator + `PipLifecyclePolicy` distinguishing PiP expansion (restoring fullscreen + immediate clock sync) from user PiP dismissal (clean pause + `finish()`), and `REORDER_TO_FRONT | SINGLE_TOP` return to `MainActivity`. Live Android 11 BEFORE/AFTER reduced concurrent `Player4Activity` instances when opening a 2nd video from `MainActivity` while PiP is active from **`2`** down to strictly **`1`** (`sessions=1`).
- **`P1-GESTURE-01` & `P2-PERF-01` (Gesture Cancellation Rollback, Velocity-Aware Seek & Draw-Phase SeekBar, `f5a3e0e`):** Added `try/finally` coroutine-cancellation cleanup in `PlayerGestures.kt`, system pointer cancellation detection (`commit = !gestureCancelled`), live-preview playhead rollback on cancelled SeekBar drags, bounded EMA velocity-assist (`1.0×` at `<= 120 dp/s`, max `1.45×`, disabled during `3×` fine-scrub), and draw-phase lambda providers in `SeekBar.kt`. Live Android 11 BEFORE/AFTER improved cold startup (`3,977` → `3,456 ms`, -13.1%), gesture P95 (`450` → `300 ms`, -33.3%), P99 (`650` → `450 ms`, -30.8%), and PSS (`220.8` → `217.1 MB`).
- **`P1-AUDIO-01`, `P1-LIBRARY-01` & `P2-UI-01` (Tamil ISO-639-2 Persistence, MediaStore `ContentObserver` & Landscape Polish, `1ba3367`):** Canonicalized ISO-639-2/T & 2/B container codes (`tam`/`ta-IN`/`Tamil` → `ta`) and fixed premature track-restore latching & `STATE_IDLE` background `adopt()` restore; added debounced (`450 ms`/`1500 ms`) lifecycle-aware `MediaLibraryObserver` in `B2App.kt` (live Android 11 verified auto-add `8→9` and auto-delete `9→8` with zero manual refresh); defaulted optional `showRotate = false` for clean `Lock · Speed` | `Transport` | `Fit · PiP` landscape symmetry (still 1-tap toggleable in Player Customization) and strengthened neutral cinema edge scrims + subtle text shadows for bright/dark video legibility.
- **Verified Results (`1ba3367` — CircleCI Pipeline #17):** `525/525` Preview & `525/525` Release unit tests PASS (incl. `TimelineAndPipLifecycleTest.kt` & `OvernightAudioAndLibraryTest.kt`); `:app:lintRelease` `0 errors`; `check_release_security.py` PASS (`0` debug symbols in Release DEX); `16 KB` + `zipalign -c -P 16 4` PASS; CircleCI `job #32` Android 14 KVM `emulator-qa` **225/225 PASS, 0 FAIL, 0 FATAL across 58,802 logcat lines**; Android 11 Real-UI E2E **58/58 PASS**; 10-cycle stability stress PASS (`0` crashes, `sessions=1`, `clockLagMs=152 ms`).
- **Deliverables:** `docs/4.2/OVERNIGHT_ISSUE_LEDGER_2026-12-31.md`, `docs/4.2/OVERNIGHT_DEEP_ENGINEERING_REPORT_2026-12-31.md`, and `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`sha256: 57ec4f47dfe50da0c11061194f952f091cd6e174b7d15c531146917321f5c4d3`, persistent preview keystore `044a7cd3...f5690c2`, 3-day encrypted `file.io` link `https://www.file.io/d/KTdjo?referrer=pq7i8xx7p2#zLcgv2hJOt`).
- **GO/NO-GO:** **GO** for Hulk's physical-device preview QA; **CONDITIONAL NO-GO** for public production release until physical-device, BT/headphone acoustic, Play Billing sandbox, and production-signed `3.5.2 → 4.2.0` upgrade gates are completed.

---

## Session 41 (`design/4.2-ux-sprint`) — Complete Professional UX Redesign & Gesture Optimization (CI Pipeline #16 100% PASS)

Completed the full visual UX redesign (Classic White Light, Balanced Graphite Dark, retained pure-black AMOLED, simplified app screens, 3 cohesive Player Styles, and calm graphite playback dialogs) and ground-up gesture / Media3 playback-sync re-engineering on `design/4.2-ux-sprint` (verified code commit `f8e262b`, CircleCI Pipeline **#16** 100% PASS; PR #12 and `develop/4.2` untouched; nothing merged or released):
- **External Reference Research & Baseline:** Audited actual source code of VLC (`VideoTouchDelegate.kt`), mpv-android (`TouchGestures.kt`), Android Media3 (`DefaultTimeBar.java` & scrubbing docs), and MX Player documented specs; inspected YouTube mobile web via `playwright-cli` (honestly recorded datacenter anti-bot gate without bypass); measured live Android 11 BEFORE baseline (`82.61%` SeekBar jank / P95 `450 ms`, `+1.4 s` micro-drag jump, `40%→2%` top-edge brightness wipe, `+7.5 s` 35° diagonal misfire).
- **Gesture & Media3 Sync Re-Engineering (`Metrics.kt`, `PlayerGestures.kt`, `Player4State.kt`, `PlayerScreen.kt`):** Zero-jump deadzone-subtracted horizontal seek with duration-aware sensitivity & `3×` slide-up fine scrubbing (`FINE 3×` HUD); 0-slop `SeekBar` grab with hardware-only calm `CLOSEST_SYNC` preview (`220 ms`) & `EXACT` commit + `450 ms` post-seek ticker hold-off; pending-anchor cumulative multi-tap seeking with `300 ms` double-tap acceptance (`210 ms` crisp single-tap); `1.65×` directional axis lock & `40 dp` top/bottom edge exclusion; deferred vertical Binder IPCs (0 IPCs on tap); isolated `PlayerVideoStage` (GPU draw-phase lambda `.graphicsLayer`), `PlayerBrightnessEffect` (32 ms throttle), `PlayerChromeHost`, and `PlayerGestureHuds` scopes; `6%` pinch deadzone & haptic hold-to-2× (`350 ms`, Center-button guarded).
- **Complete Visual Redesign (`B2Theme.kt`, `B2Components.kt`, `B2HomeScreens.kt`, `B2NetworkScreen.kt`, `B2SettingsScreens.kt`, `B2App.kt`, `Theme.kt`, `PlayerStylePower.kt`, `PlayerStyleModern.kt`, `PlayerChromeShared.kt`, `Dialogs.kt`):** Classic `#FFFFFF` on `#F6F7F9` Light theme; balanced `#16181D` / `#20232A` Graphite Dark surfaces; pure `#000000` AMOLED retained; removed heavy card borders, boxed icon squares, bordered Network empty states, and 4-box Premium tiles; unified calm rounded graphite player docks and playback dialogs.
- **Verified Results (`f8e262b` — CircleCI Pipeline #16):** `515/515` Preview & `515/515` Release unit tests PASS (incl. `GestureAndUxRedesignTest.kt`); `:app:lintRelease` `0 errors`; Robolectric `22` renders + `PremiumHostTest` PASS; `check_release_security.py` PASS (`0` debug symbols in Release DEX); `16 KB` + `zipalign -P 16` + merged manifests PASS; CircleCI `job #30` Android 14 KVM `emulator-qa` **222/222 PASS, 0 FAIL, 32 PNGs, 0 FATAL across 63,632 logcat lines**; Android 11 Real-UI E2E **56/56 PASS**; live BEFORE/AFTER benchmark verified zero top-edge trigger (`85%→85%`), zero 35° diagonal misfire, 50% smoother micro-drag, and -44% SeekBar P95 frame latency.
- **Deliverables:** `docs/4.2/UX_REDESIGN_PROPOSAL.md`, `docs/4.2/UX_REDESIGN_AND_GESTURE_REPORT.md`, and `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`sha256: 7353ffe427d834eec730567351d60a1f6121261f8d4e1853d83bbb16ed2d823b`, persistent preview keystore `044a7cd3...f5690c2`).
- **Remaining External Blockers (BLOCKED):** Physical-device touchscreen/acoustic testing, Play Billing sandbox, production-signed `3.5.2 → 4.2.0` upgrade, and multi-OEM physical soak.

---

## Session 40 (`design/4.2-ux-sprint`) — Deep Audit Remediation (`P1-01..P2-06`) & Final Quality Gate (CI Pipeline #14 100% PASS)

Resolved all six independent audit findings on `design/4.2-ux-sprint` (code commit `a8565c3`, CI-verified commit `4cc5732`, CircleCI Pipeline **#14** 100% PASS; PR #12 and `develop/4.2` untouched; nothing merged or released):
- **`P1-01` (Responsive UI Alignment):** Added `PlayerChromeLayoutPolicy` (`PlayerCustomization.kt`) + `BoxWithConstraints` post-inset usable-width layout in `PlayerChromeShared.kt` + `screenWidthDp`/`fontScale` hit-registry invalidation in `PlayerScreen.kt`. Exhaustively verified across all `128` visibility masks × `2` positions × `12` widths × `4` font scales without shrinking touch targets below `48 dp`, and visually verified at `360 dp`, `640 dp`, `1280 dp`, and `1.35×` font scale.
- **`P1-02` (Truthful Volume Boost State):** Added `BoostEffectAdapter` / `PlatformBoostEffectAdapter` (`CONTROL_LOST` + confirmed read-back) in `AudioEnhance.kt` and single authoritative `recomputeAuthoritativeVolumePercent()` in `Player4State.kt`. Added deterministic failure-injection tests (`DeepAuditRemediationTest.kt`).
- **`P1-03` (Fail-Closed Audio Output Safety):** Added `AudioRouteSafety` + fail-closed `evaluateOutputRoute` (incl. API 33+ `getAudioDevicesForAttributes(USAGE_MEDIA)` and active-mode `communicationDevice` checks), `ACTION_AUDIO_BECOMING_NOISY` + PiP guards (`Player4Activity.kt` & `PlaybackEngineHolder.kt`), and truthful `+6 dB` bounded-cap copy (no false DSP clipping-protection claims).
- **`P2-04` (Single Background Audio-Effects Pipeline):** Added process-owned `AudioEnhance(attachEqualizer = false)` + process-scoped `AudioDeviceCallback` / `ACTION_AUDIO_BECOMING_NOISY` in `PlaybackEngineHolder.kt` alongside `PlatformEqualizer` (zero competing effects), verified live in `owner=process` background mode on Android 14 CI #14 (`boostAvail=true`, `volPct=175`, clean reset `0.0 dB`).
- **`P2-05` (Legacy Settings Migration):** Added dedicated non-destructive, idempotent `MIGRATED_CUSTOMIZATION_FLAG` + `LegacySettingsMigration.resolveInitialShowSeekButtons` in `Player4Prefs.kt`, preserving explicitly saved `landscape_seek_buttons` (`true` or `false`) while keeping fresh installs default `true` (verified via JVM unit tests + Robolectric real `SharedPreferences` in `PremiumHostTest.kt`).
- **`P2-06` (Genuine Real-UI Regression Coverage):** Added `tools/real_ui_e2e_42.sh` executing **56/56** genuine `uiautomator` + `input tap`/`swipe` checks on Android 11 across Main Settings (Appearance, Player customization + persistence + Reset, Playback, Premium Feature Tester) and Player4Activity (all dialogs, Volume Boost `170%` tap, in-player Customization, `1.35×` font scale, all 3 styles, and fallback).
- **Verified Results (`4cc5732` — CircleCI Pipeline #14):** `510/510` Preview & `510/510` Release unit tests PASS; `:app:lintRelease` `0 errors`; Robolectric `PremiumRenderTest` (`22` PNGs) + `PremiumHostTest` PASS; `check_release_security.py` PASS (`0` debug symbols in Release DEX); `16 KB` + `zipalign -P 16` + `check_42_manifest.py` PASS; CircleCI `job #26` Android 14 KVM `emulator-qa` **222/222 PASS, 0 FAIL, 32 PNGs, 0 FATAL across 61,730 logcat lines**; Android 11 Real-UI E2E **56/56 PASS**.
- **Deliverables:** `docs/4.2/DEEP_AUDIT_REMEDIATION_REPORT.md` and `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`sha256: 19113a5dbb8d3bc7fbb9d539948c3071ae367162d8d600c69fb9e4d7137cb7ae`, persistent preview keystore `044a7cd3...f5690c2`).
- **Remaining External Blockers (BLOCKED):** Physical headphone/BT/USB-C acoustic hardware tests, Play Billing live sandbox, production-signed `3.5.2 → 4.2.0` upgrade, and multi-OEM physical device soak.

---

## Session 39 (`design/4.2-ux-sprint`) — Final Quality Gate Audit, 2 Surgical Fixes & Android 11 Live UI Verification

Performed an independent 28-file review (`caf5493..593aa1c`), individual screenshot audit across Android 14 CI #12 (`32` emulator PNGs + `22` Robolectric renders) and live Android 11 (`1080×1920 @ 420 dpi`), real 12-button TalkBack-coordinate UI tap verification, and hardware volume-key + amber `BOOST 175% / 190%` HUD capture:
- **Defect 1 Fixed (`VideoThumbnail.kt`):** Fixed unreachable `TRIM_MEMORY_UI_HIDDEN (20)` 50% trim branch caused by Android's non-monotonic `ComponentCallbacks2` constants (`TRIM_MEMORY_RUNNING_LOW = 10 < 20`), with explicit `ThumbnailCache.trimActionForLevel` + unit test.
- **Defect 2 Fixed (`AudioEnhance.kt`):** Fixed `applyBoostDb` error recovery so a runtime `LoudnessEnhancer` exception never leaves stale `boostDb > 0` or `boostAvailable = true`.
- **Verified Locally (0 CI credits spent):** `:app:testPreviewUnitTest` (**500/500 PASS**), `:app:testReleaseUnitTest` (**500/500 PASS**), `check_release_security.py` (**PASS**), `check_16kb.py` (**PASS**), `check_no_experimental_native.py` (**PASS**), `check_42_manifest.py` (**PASS**), `zipalign -c -P 16 4` (**PASS**), Android 11 in-place upgrade (`com.skplayer.app.preview` updated cleanly; `com.skplayer.app` untouched) + live Volume Boost `175% / +4.5 dB` read-back smoke test (**PASS**).
- **Updated Preview APK:** `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`30,916,096 bytes`, `sha256: 71a2182a88d6a26e62dc82d472502052b1f952004feae3ec153ad1c3888c2f9e`, persistent preview keystore `044a7cd3...f5690c2`).

---

## Session 38 (`design/4.2-ux-sprint`) — Final Professional UI/UX & Playback Polish (Complete, Awaiting Owner Physical-Device Review)

Completed the final UI/UX & playback polish mission on `design/4.2-ux-sprint` (verified code commit `6d93304`, CircleCI Pipeline #12 100% PASS; PR #12 and `develop/4.2` untouched; nothing merged or released):

1. **Player Styles Free Default Swap & Safe Migration:** Swapped **Professional Power (`power_player`)** to **Free & Default** (`requiresPremium = false`), and made **Premium Modern** and **Cinematic Minimal** Premium (free-previewable via Appearance). Live mid-playback and cold-restart revocation now fall back safely to `Professional Power` without interrupting playback, preserving position, Tamil/multilingual audio, subtitles, speed, and queue.
2. **Approved Controls Arrangement Across All 3 Styles:** Implemented the exact approved landscape & responsive portrait controls layout (Top: Back, Title, compact Audio & Decoder indicators, Audio, Subtitles, Playlist, Settings; Bottom: aligned Seek Bar + Left Lock/Speed, centered prominent Play/Pause transport, Right Rotate/Fit/PiP) with zero duplicate controls, zero overlaps, and removed dynamic `PlayerView` padding so toggling chrome never resizes or crops the video frame.
3. **Customizable Player Controls (`Settings → Player Customization`):** Added synced Main Settings & in-player Player Customization supporting Bottom vs Center playback control position, individual toggles for Rotate, Fit, PiP, Speed, Previous/Next, Seek buttons, and Status indicators, plus Reset to default, persisting across restarts while guaranteeing Lock/Play/Pause/essential controls remain reachable.
4. **Simplified Focused Playback Dialogs:** Removed cluttered `TabbedInspectorSheet` and `TabbedPlaybackSheet`. Built independent, lightweight dialogs for Audio (+ separate Advanced Audio), Subtitles (+ separate Advanced Subtitles), Decoder (`Auto / Hardware / Software` + truthful active readout + Technical codec info), and 4-section Player Settings (`Playback`, `Gestures`, `Player customization`, `Advanced settings`).
5. **Volume Boost (0–200%) & Audio Safety:** Reused existing `AudioEnhance` (`LoudnessEnhancer` capped at `+6 dB` ≈ `2.0×`) with default OFF, vertical volume gesture integration, amber `BOOST` HUD readout, physical volume key sync (`Activity.onKeyDown`), and automatic wired headphone / Bluetooth exclusion (`VolumeBoostPolicy` + `AudioDeviceCallback`).
6. **PiP & Thumbnail Memory Tuning:** Upgraded PiP `RemoteAction`s to `[Rewind, Play/Pause (centered), Forward]` with live icon sync, `setSourceRectHint`, and `setSeamlessResizeEnabled(true)`. Replaced hardcoded `16 MiB` `ThumbnailCache` with heap-aware `8..24 MiB` budget + `PlayerApplication.onTrimMemory(level)`.

### Verified Results (`6d93304` — CircleCI Pipeline #12)
- `:app:testPreviewUnitTest` & `:app:testReleaseUnitTest`: **499 / 499 tests PASS, 0 failures, 0 skipped**.
- `:app:lintRelease`: **0 errors**; `tools/check_release_security.py`: **PASS** (zero debug hooks/overrides in Release DEX).
- Robolectric `PremiumRenderTest` + `PremiumHostTest`: **PASS** (22 native PNGs including `player-customization.png` and `appearance-style-power-default.png`).
- CircleCI Job #22 Android 14 (API 34) KVM `emulator-qa`: **215 / 215 PASS, 0 FAIL**, **32 real screenshots visually inspected**, **0 FATAL/FGS/CacheException** across `60,639` logcat lines.
- **Deliverables:** `docs/4.2/FINAL_POLISH_QA_REPORT.md` and `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk` (`24,836,135 bytes`, `sha256: 2cc91d18e213227448b74f079f76dbf5865150b3480ad59596764281df7efb62`, verified in-place side-by-side upgrade on `localhost:5555` alongside untouched `com.skplayer.app`).
- **Remaining Owner-Gated Blockers (BLOCKED):** Physical Bluetooth/headphone acoustic test, Play Billing sandbox purchase/refund, production-signed `3.5.2 → 4.2.0` upgrade, and multi-OEM thermal/battery soak.

---

## Session 37 (`design/4.2-ux-sprint`) — Independent Audit Remediation (Complete, Awaiting Owner Physical-Device & Release Sign-Off)

Completed full remediation of all independent audit findings on `design/4.2-ux-sprint` (commit `200a000`; PR #12 and `develop/4.2` untouched; nothing merged or released):

1. **Live Premium Entitlement:** Added reactive `PremiumEntitlement.revisionFlow` / `activeFlow` + `notifyChanged`, wired `Premium.updateOwned()` and `Player4Activity.onResume()` `Premium.refresh()`, and observed entitlement live during active playback (`Player4Activity` + `Player4State.onEntitlementChanged` + `B2App` + `MainActivity`). Revocation mid-playback now automatically falls back to `Cinematic Minimal` without restarting or interrupting video, preserving position, Tamil/multilingual audio, subtitles, playback speed, and queue.
2. **Premium Preview Isolation:** Added `PreviewSessionPolicy` requiring `EXTRA_PREVIEW_SESSION && EXTRA_DEMO && !restoredFromSavedState` (rejecting forged preview extras on real media and process-death resurrection), recreated cleanly across preview ↔ real playback in `onNewIntent`, disabled PiP and background persistence for previews, and isolated demo previews in `ephemeralSession=true` + `PlaybackQueueManager(persistQueue=false)` so zero writes touch real queues, `PlaybackHistory`, `Player4Prefs`, `BackgroundPlayback`, `SleepTimer`, or `PremiumTools`.
3. **Settings Synchronization:** Unified `Player4Prefs.snapshot()` + `observeSharedSettings()` across `B2App` and `Player4Activity`/`Player4State`, added reactive `Auto play next` / `Resume` / `Decoder` links in Player Settings, added `Subtitle defaults` card in Main Settings → Playback, and handled idle `PlaybackEngineHolder` release on decoder preference change.
4. **Security & 3.5.2 Migration Safety:** Sanitized `VideoInfoDialog` Source (`UriSafety.sanitizeUrl`) and `MediaEntry.ofUri` display name (`UriSafety.safeLabel`); added `BuildConfig.DEBUG` guards to all `debug*` methods; excluded `sk_test_entitlement.xml` and `sk_stream_boost_diag.xml` from backup/transfer rules; added automated Release APK DEX scan (`tools/check_release_security.py`); added non-destructive `LegacySettingsMigration` for 3.5.2/4.1 `sk_player_settings.xml` (`orientation_mode`) and `sk_player_subtitle_style.xml`.

### Verified Results (`200a000` — CircleCI Pipeline #9)
- `:app:testPreviewUnitTest` & `:app:testReleaseUnitTest`: **40 suites, 494 tests, 0 failures, 0 ignored**.
- Robolectric `PremiumRenderTest` + `PremiumHostTest`: **5 tests, 0 failures** (21 native renders + real `SharedPreferences` migration/sync/entitlement tests).
- `:app:lintRelease`: **0 errors** (32 warnings); `check_42_manifest.py`: **3/3 PASS**; `check_16kb.py` + `check_no_experimental_native.py` + `zipalign -P 16`: **PASS**.
- `tools/check_release_security.py`: **PASS (1 DEX scanned, 0 debug entitlement/bridge symbols in `app-release-unsigned.apk`)**.
- CircleCI Job #16 Android 14 KVM `emulator-qa`: **169/169 PASS, 0 FAIL**, **0 FATAL/FGS/CacheException** across 62,433 logcat lines — explicitly proving **LIVE same-PID (`7779`) mid-playback revocation**, isolated demo preview + `onNewIntent` cleanup + zero global prefs mutation, forged preview rejection on real media, rapid style switching, and cold-restart fallback.
- **Deliverables:** `docs/4.2/INDEPENDENT_AUDIT_REMEDIATION_REPORT.md` and `artifacts/4.2/preview-3styles/sk-player-4.2-3styles-preview.apk` (`sha256: c2b511adbefe5bf247fe6fd3167b55f3d67a1e1df03443ee7775bf0bac053d3f`).
- **Remaining Owner-Gated Blockers (BLOCKED):** Production-signed `3.5.2 → 4.2.0` in-place upgrade, Google Play Billing Sandbox live purchase/restore/refund, and physical-device hardware/accessibility QA.

---

## Session 36 (`design/4.2-ux-sprint`) — Multi-Style Player Implementation & Full Emulator QA (Complete, Awaiting Owner Approval)

Implemented all three owner-approved SK Player 4.2 design concepts on `design/4.2-ux-sprint` over one shared playback engine (`Media3Backend`), state owner (`Player4State`), gesture engine (`PlayerGestures`), hit registry (`ChromeHitRegistry`), and existing Premium entitlement (`monetization.Premium` / `skplayer_ad_free_lifetime`):

1. **Cinematic Minimal (`cinematic_minimal`)** — Free & default.
2. **Premium Modern (`premium_modern`)** — Premium exclusive (with free live preview).
3. **Professional Power Player (`power_player`)** — Premium exclusive (with free live preview & Split-Ergonomic Portrait Deck).

### Commits on `design/4.2-ux-sprint`
- `09484c2`: Shared multi-style architecture (`PlayerStyle.kt`, `PlayerChromeShared.kt`, `PlayerStyleMinimal.kt`, `PlayerStyleModern.kt`, `PlayerStylePower.kt`, unified `PlayerScreen.kt`), responsive translucent side/bottom sheets (`Dialogs.kt`, `PlayerDialogsExtra.kt`), palette-aware dark/light themes (`B2Theme.kt`, `Theme.kt`), safety/accessibility fixes (`UX-01..UX-28`), and `docs/4.2/PLAYER_STYLES_ARCHITECTURE_PLAN.md`.
- `fdf09a1`: Settings → Appearance Player Style selector & live previews, App Icon picker, Home Continue Watching strip, unified Playback settings, Network StreamBoost Pro disk cache meter (`16/32/64 MiB` + Clear Cache), upgraded Premium 2×2 benefit sheet, expanded Robolectric render suite & 3-style emulator QA.
- `d5d2237`: Fixed composition-time `ChromeHitRegistry` clear on style switch, applied visual QA polish (friendly codec/subtitle labels `AAC`/`Dolby`/`SRT`, capitalized `Hardware`, tighter 4-tab layout), and verified full 3-style entitlement & expiry fallback on CircleCI Android 14 KVM emulator.

### Verified Results (`d5d2237` — CircleCI Pipeline #8)
- `:app:testReleaseUnitTest`: **488 tests, 0 failures, 0 ignored** (PASS).
- `:app:testPreviewUnitTest`: **488 tests, 0 failures, 0 ignored** + 3 Robolectric render/host tests producing 21 PNGs (PASS).
- `:app:lintRelease`: **0 errors** (31 pre-existing warnings) (PASS).
- `tools/check_42_manifest.py` + 16 KB ELF + native allow-list + `zipalign -P 16`: **PASS**.
- **CircleCI Job #14 `emulator-qa` (Android 14 / API 34 KVM):** **135/135 PASS, 0 FAIL**, **0 FATAL/FGS/CacheException** across 55,157 logcat lines — covering all 3 styles independently (real touch Play/Pause, free preview vs. Premium active, live expiry fallback preserving Tamil audio/subtitles/resume), gestures, rotation, PiP, `bg:on/off`, `swdec:on/off`, and HTTP/HLS StreamBoost Pro >16 MiB cache eviction & `SimpleCache gen=2` replacement.
- **Deliverables:** `docs/4.2/MULTI_STYLE_FINAL_VERIFICATION_REPORT.md` and `artifacts/4.2/preview-3styles/sk-player-4.2-3styles-preview.apk` (`sha256: 545793c3ea3f53f2c357b389b24f011d70f71eabc35e061a647fc3f2ca0d7bb3`).

### Pending Physical-Device / Release Gates (Not Claimed Verified)
- Physical device hardware decode (4K/HEVC/HDR), Bluetooth/audio-focus interruptions, TalkBack/200% font/RTL/cutout inspection, and low-end ARM device thermal/frame profiling.
- Google Play Billing Sandbox live purchase/restore/refund of `skplayer_ad_free_lifetime`.
- Production-signed `3.5.2 → 4.2.0` in-place upgrade test.
- **Nothing merged or released**; PR #12 and `develop/4.2` remain untouched awaiting owner approval.

---

## Session 35 (develop/4.2) — independent audit round: evidence re-verified, prototype fixed

Audit of the 4.2 research at baseline `145297e`. Two independent review cycles
(evidence/claims, then interaction/product). **No production code changed**; 4.1 untouched.

### Cycled findings (19, all recorded in `docs/4.2/FINAL_RESEARCH_AUDIT.md`)

- **C-01** auto-hide was published as 1.9–2.15 s; a re-run on a restarted device shows
  **1.35–2.16 s over 5 runs** and that every touch restarts the timer. Corrected in six
  documents.
- **C-02/C-06** the seek mapping and gesture numbers had no stored artefact: a new
  `harness/verify_reference.sh` writes `notes/verify-{device,autohide,seek,vertical-gestures}.txt`
  and four fresh reference frames `R01…R04`.
- **C-03/C-04/C-05** nine evidence files removed: two were taken with the launcher in front
  (so their INDEX claims were false), four were byte-identical duplicates under other
  names, three were non-informative failed attempts. `INDEX.md` records each removal with
  a `git show` recovery command; duplicates now 0.
- **D-01…D-08** the prototype's emoji glyphs became 15 original SVG icons; dead-end drawer
  rows now open a labelled "specified content" sheet; the MX-familiar resume prompt and the
  second-pointer drag cancel were implemented; the landscape chips and the phone-viewport
  fit were fixed; JS/CSS were split because the hosting sandbox strips inline scripts.

### Verification

| gate | result |
|---|---|
| `harness/audit_evidence.py` | duplicates 0, tree mismatch 0, measurements reproducible |
| `harness/audit_claims.py` | CYCLE A PASS (46 references, 0 missing, 0 external URLs, 0 MX colours in code) |
| `node prototype/4.2/check.js` | **41/41**, stable over three runs incl. a 390×844 viewport |
| live phone link | HTTPS tunnel verified (`ssl_verify_result=0`), CDP-driven on a phone viewport |
| `./gradlew testDebugUnitTest` | 335 tests, 0 failures, 0 skipped |

### Repository findings

The tracked tree is 53 MB, of which **27 MB is two `.aab` release bundles in
`artifacts/4.1/`**. They are 4.1 release artefacts, so this round **flags** rather than
deletes them; the recommended owner action is `git rm --cached` + `artifacts/**/*.aab`
in `.gitignore`, keeping the bundles on the release page.

### Next step

Owner opens the prototype on a phone (link in `docs/4.2/FINAL_RESEARCH_AUDIT.md` §6),
decides D-01 (transport order) and D-09 (HUD side), then approves P-1. Nothing in
production starts before that.

## Session 34 (develop/4.2) — MX Player experience research and 4.2 design

Branched `develop/4.2` from `develop/4.1` @ `6b441ac` into an isolated worktree
(`/home/ubuntu/SK-4.2`). `main`, `release/3.5.1-playstore`, `develop/4.0`, `develop/4.1`
and `feat/4.1-monetization` were not touched; nothing was published. **No application
code changed**: `git diff develop/4.1 -- app/` is empty.

### What was actually observed (not read from an article)

MX Player 3.7.1 (`com.mxtech.videoplayer.ad`, versionCode 2001003591, owner-supplied
APKPure APK) was installed on an Android 11 **arm64 redroid** container (binderfs +
memfd), 1080x1920 @ 420 dpi, and driven with `adb`, `uiautomator` and
`dumpsys activity top -a`. Because MX's player chrome is hidden from accessibility, the
**`dumpsys` view hierarchy** (class, `app:id`, absolute frame, visibility flags) and
pixel probes were the primary instruments. 99 captures, 6 harnesses, all in
`research/4.2-evidence/` with an `INDEX.md` of hashes.

Measured facts that drive 4.2:

| fact | value |
|---|---|
| top band / progress row / transport row | 56.0 / 49.9 / 46.1 dp |
| transport slot | 56.8 x 46.1 dp, six of them, play centre at 205.5 dp |
| drawer | 196 dp wide, 48.0 dp rows, opaque #282828, starts at y=73 px (covers the toolbar) |
| auto-hide | 1.9-2.15 s while playing; **never** while paused |
| horizontal seek | **60 s per full screen width**, duration-independent (20:00 and 1:30 media) |
| scrim | 20 % top band, 14 % seek row, 38 % transport row |
| accent | #60b8f8; icons #f8f8f8 |

Vertical (brightness/volume) gestures and pinch could **not** be triggered in this
container; they are recorded as not verified with a 10-step device checklist, not
invented.

### Delivered (all under `docs/4.2/`)

`MASTER_PLAN.md` · `MX_PLAYER_OBSERVATION_REPORT.md` · `PLAYBACK_UI_SPEC.md` ·
`GESTURE_SPEC.md` · `MEDIA_LIBRARY_SPEC.md` · `FEATURE_PARITY_MATRIX.md` (61 rows) ·
`DESIGN_SYSTEM.md` · `IMPLEMENTATION_ROADMAP.md` · `TEST_MATRIX.md` ·
`DESIGN_AUDIT_REPORT.md`. Plus the interactive prototype
(`prototype/4.2/index.html` + `check.js`, **30/30 behavioural checks**) and the evidence
set with its measurement table.

### Verification performed

- `node prototype/4.2/check.js` — 30/30, and the "no page errors" check was proven
  able to fail with a deliberate throw.
- Two independent review passes (familiarity/UX and engineering/evidence): 16 findings,
  9 confirmed and fixed here, 2 rejected with reasons, 3 open (device/owner), plus the
  two disagreements resolved in the audit report.
- Baseline test count recounted and **run**: `testDebugUnitTest` on this worktree →
  **BUILD SUCCESSFUL, 335 tests, 0 failures, 0 skipped, 25 suites** (the "426" in
  earlier notes belongs to the monetization branch).

### Honest blockers

B1 no physical device (rotation, TalkBack, PiP, Doze, real decode) · B2 no Play
Services, so MX ads/account surfaces were never studied · B3 pinch zoom not injectable
by `adb` · B4 `look_at_image` returns HTTP 403 here, so no screenshot was judged by eye ·
B5 MX's vertical gestures produced no HUD and no brightness/volume change in the
container · B6 landscape was a 1920x1080 logical display, not a rotation · B7 owner
approval of the prototype is required before any production work.

### Next step

Owner reviews `docs/4.2/` and the prototype; on approval, phase P-1 of
`IMPLEMENTATION_ROADMAP.md` (behaviour-preserving extraction of the player chrome)
begins. Nothing else may start before that.

## Session 33 — release candidate: a11y state, a clean repo, signed Play-ready artifacts

Resumed at `74c4c39` on `develop/4.1` (tree clean) for the final release-readiness pass.

### Application changes (small, justified, none speculative)

| # | Change | Why |
|---|---|---|
| A11Y-1 | The time label now describes itself ("Elapsed 0:12 of 3:00. Activate to show remaining") via `timeLabelDescription()`, with two unit tests. | It is a control, but announced only a bare clock; a screen-reader user could not know it switches to remaining. |
| A11Y-2 | `ChoicePill` and `PlayerIconButton` set the standard `selected` semantics in addition to their state description. | Assistive technology could not report the chosen equalizer preset or an active toggle; colour alone is not state. |
| UI-1 | Now-playing bar play/pause: 48 dp touch target around the 40 dp glyph, one description ("Pause background audio") instead of a bare "Pause" override. | 40 dp is below the minimum interactive size, on the control used with the screen off. |
| UI-2 | Audio/subtitle track pickers now use the same 28 dp corner radius as every other sheet (they were 22 dp). | Visible inconsistency the moment two sheets are compared. |

### Repository and dependency cleanup (mission item 5)

- 95 applied one-shot patch scripts and a stale `WORK_PROGRESS.md.session30` removed from `tools/`.
  The maintained tooling stays: `audit_13_layers.py`, `emulator_qa.sh`, `make_track_fixture.py`,
  `check_16kb.py`, `check_no_experimental_native.py`, `pull_qa_evidence.py`,
  `fix41_lint_warnings.py`, plus a new `find_dead_code.py`.
- Two unused dependencies removed: `androidx.compose.ui:ui-tooling-preview` (the project has no
  `@Preview`) and `androidx.lifecycle:lifecycle-runtime-compose` (nothing imports
  `androidx.lifecycle.compose`). Both were verified by compiling debug and androidTest.
- `tools/find_dead_code.py` reports **0** declarations with no reference outside their own file.

### Verification

| Gate | Result |
|---|---|
| `testDebugUnitTest` | **335 / 335 PASS** (333 + 2 for the time-label description) |
| `lintDebug` | **0 errors / 0 warnings / 0 issues of any severity** |
| `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest` / `bundleRelease` | BUILD SUCCESSFUL |
| Emulator evidence | run **`47452923937`** on `72dd499`: **42 verified** screenshots, 0 missing, 0 unlisted, 10 unverified, 1 N/A |
| Run history (including five failed runs) | `verification/rc1-runs.md` |
| 13-layer audit | rounds **22** and **23** CLEAN on `72dd499` |
| 16 KB / native allow-list / OSV / secrets / licences | PASS (layers L4-L8) |

### Release candidate artifacts (`artifacts/4.1/`)

| File | SHA-256 |
|---|---|
| `SK-Player-4.1.0-rc1-debug.apk` | `99420aa76bafbc494f655746f934fadaf0e61818f5826553ce2d63db947162be` |
| `SK-Player-4.1.0-rc1-release.apk` (upload key) | `3b28540430f8cb40206c881821f3b69de76eb3df99c213f8cab821e6e9c3477b` |
| `SK-Player-4.1.0-rc1-release-unsigned.apk` | `0bbeecf6019d436f05fc5277271d99a10e56e5d1240db2ddfa3af4c7eea648fc` |
| `SK-Player-4.1.0-rc1-release.aab` (upload key) | `8795a053d7fe9959d3315113f73b2ac0a30d50c5929d2d2333c46c8f3ede3318` |
| `SK-Player-4.1.0-rc1-release-unsigned.aab` | `bf71892e3e12bafc3de133d9a5e8c44360db11b2aef1193f096813ae0357a3dc` |

`sha256sum -c SHA256SUMS.txt` verifies all five. The upload key was used read-only: its certificate
SHA-256 (`D1:87:24:…`) is the same one that signed 3.5.1, and no key was created, rotated or printed.

### Documentation produced

`docs/RELEASE_NOTES_4.1.md`, `docs/RC1_VERIFICATION.md`, `docs/store/INSTALL_AND_UPGRADE_4.1.md`,
`docs/store/DEPLOYMENT_AND_ROLLBACK_4.1.md`, `docs/store/PERMISSIONS_DECLARATION_4.1.md`, a rewritten
`DEVICE_ACCEPTANCE_CHECKLIST.md`, and `verification/rc1-runs.md`.

### Honest gaps

- The five failed instrumented runs of this session are recorded with their causes; the green run is
  the sixth and the delivered evidence comes only from it.
- `player-aspect`, `player-orientation`, `player-equalizer-preset`, `player-more-menu` and
  `player-subtitles-on` were not reachable in the green run and are in `unverified.txt` with reasons.
  Three were captured in earlier green runs of the same code path.
- Everything in `DEVICE_ACCEPTANCE_CHECKLIST.md` stays BLOCKED: no hardware, and the vision tool
  still answers HTTP 403, so no screenshot is claimed as visually reviewed.

## Session 32 - four defects found by reading the engine, 43 verified screenshots, audit 2/2 clean

Resumed at `e81f3a5` on `develop/4.1` (tree clean). This session was an independent audit of the
production sources rather than a continuation of the screenshot work: read the playback package,
the player screen, the library, the service and the data layer, and fixed what was actually wrong.

### Defects found and fixed (each with regression tests)

| # | Defect | Severity | Fix |
|---|---|---|---|
| Q1 | `PlaybackQueueManager.next()`/`previous()` advanced the durable queue index **twice** per skip: Media3 dispatches `onMediaItemTransition` inside `seekToNextMediaItem()` and the listener had already copied the new index, then `PlaylistQueuePolicy.next()` advanced it again. One Next tap left the queue one item past what was playing, so a restart or a service reopen resumed the wrong track. | high | `QueueIndexPolicy.afterMove()` reads the index back from the engine (idempotent whether the transition is dispatched synchronously or a frame later); the second increment is gone. |
| Q2 | `removeAt()` removed the engine item and moved the model but never started the replacement, so deleting the playing item left a valid "current" track with a stopped player. | medium | Playback is handed to the replacement when it was running, with the new index from `QueueIndexPolicy`. |
| P1 | The lifecycle observer paused the engine on `ON_STOP` unless PiP was active, **regardless of the Background audio opt-in** - the one feature whose purpose is to keep playing with the screen gone. Enabling it and leaving the app stopped playback. | high | The pause is conditional on that opt-in; the position is still checkpointed on `ON_STOP`/`ON_PAUSE`. |
| L1 | The library asked `PlaybackHistory.resumePoint()` once per video inside `remember{}` on the composition thread: ~2 SHA-256 digests and ~3 preference reads per video (~10,000 digests for 5,000 videos), and the legacy fallback could *write* preferences from there. Four separate `groupBy` passes over the same list. | performance | One `ResumeLookup` snapshot built off the UI thread, `LibraryDerived` computes both derived lists in one pass, and the four groupings collapse into one. |

Measured on the JVM (`LibraryDerivedTest`, 2,000 videos): the old per-video hashing alone is
**90.7 ms** of digests on the calling thread; the snapshot path is **17.1 ms** to build and
**42.0 ms** for all 2,000 lookups, both off the main thread, with no preference reads. Device
timing is BLOCKED (no hardware).

### Performance, second pass

Lint's 28 `AutoboxingStateCreation` infos were all on the player's hot paths - position, duration
and buffered are written every 500 ms, the seek preview and the pinch/pan floats on every pointer
move. They now use `mutableLongStateOf` / `mutableIntStateOf` / `mutableFloatStateOf`, so a write
no longer allocates a box. `lintDebug` is now **0 errors, 0 warnings, 0 issues of any severity**.

### Phase 4 fixtures: the track pickers are verifiable now

`tools/make_track_fixture.py` generates `fixture-tracks.mkv` from ffmpeg's synthetic sources only
(one H.264 video, **two** AAC audio tracks, an embedded SubRip subtitle) and `tools/emulator_qa.sh`
pushes and indexes it. The deck's audio-track and subtitle controls can therefore be driven instead
of recorded N/A, and `player-audio-tracks` is now a verified capture - the first run to exceed the
40-image target.

### Verification actually executed

| Check | Result |
|---|---|
| `testDebugUnitTest` | **333 / 333 PASS** (319 before; +6 `QueueIndexPolicyTest`, +8 `LibraryDerivedTest`) |
| `lintDebug` | **0 errors / 0 warnings / 0 infos** |
| `assembleDebug` + `assembleRelease` + `assembleDebugAndroidTest` | BUILD SUCCESSFUL |
| CI `android-verify` | run **`47403807284`** on `026af90` -> **success**; run **`47415591496`** on `612e387` -> **success** |
| L12 runtime evidence | **46 verified** manifest-backed screenshots, 48 manifest rows, 0 missing, 0 unlisted, 8 unverified, 1 N/A |
| 13-layer audit | rounds **14**, **15**, **16 CLEAN** on `026af90`; **17**, **18 CLEAN** on `612e387` -> two consecutive clean rounds, twice |

### Deliverables

| Artifact | SHA-256 |
|---|---|
| `artifacts/4.1/SK-Player-4.1.0-dev-r7-debug.apk` | `b440a76cfbf4e5845154343d16e33bf6252467c241f5c802520bc8ec4c13f507` |
| `artifacts/4.1/SK-Player-4.1.0-dev-r7-release-unsigned.apk` | `17c388589adf121f1244c6b27b7beac22555303267c32fc1005755bd37f6f23c` |

SHA-256 of both verified with `sha256sum -c`. APK identity `com.skplayer.app.debug` 4.1.0-dev
versionCode 28, 16 KB aligned, 4 native libraries, all on the allow-list, libass not packaged.

### Still blocked (unchanged, and honest)

- **Visual inspection**: `look_at_image` answers 403 in this environment; every screenshot is
  published for the owner and none is claimed as visually reviewed.
- **Physical device**: notification controls, lock screen, Bluetooth, screen-off/Doze, PiP,
  lip-sync, equalizer audibility, FGS timing, install-over-3.5.1.
- **`player-subtitles-on`** only: the subtitle *sheet* is verified now (the control was simply off screen at 320 dp - `tapVisibleDesc` scrolls the rail to it) and it lists the fixture's embedded
  SubRip track, so embedded subtitle detection works. The caption pixels themselves cannot be
  proven here because the cue text never appears in the accessibility tree.
- **libass** stays experimental and unpackaged; **4.x upload keystore** (BUG18) is still the
  owner's action.

## Session 31 — the manifest was published three times, and rows below the fold were tapped blind

Resumed at `7bd4769` on `develop/4.1` (tree clean, HEAD == `origin/develop/4.1`), read
`WORK_PROGRESS.md`, and continued from the pending list rather than restarting anything.

### Pending work completed

1. **The sheet-open race (the H8 family, in text).** Subtitle timing, Equalizer and A-B repeat are
   in the settings sheet's tree *below the fold* at 320×640, so `scrollUntil()` found them, `tap()`
   clicked a centre outside the display, and the step honestly reported "row present but no sheet".
   `tapVisibleText()` / `tapExactVisibleText()` scroll until `visibleBounds` are inside the window
   and only then tap. `"1:1"` is a prefix of the seek bar clock (`1:15`), so short labels match
   exactly.
2. **The manifest was inserted, not updated.** `publishText()` called `resolver.insert()` on every
   write, so three chapters left `manifest.txt`, `manifest (1).txt`, `manifest (2).txt`; the audit
   read the stale first file and reported 33 verified images as "17 rows, 29 unlisted". It now
   queries by `DISPLAY_NAME` + `RELATIVE_PATH` and writes through the existing row; images do the
   same. L12 was right both times — it failed on what it could see.
3. **Three-way evidence vocabulary.** `missing.txt` (a real failure, fails the gate),
   `unverified.txt` (the state exists, this run could not reach it, with the reason and a tree
   dump), `not-applicable.txt` (the state cannot exist on this device/fixture set). L12 prints all
   three counts and never lets an unverified line stand as evidence.
4. **V09 corrected before it shipped.** I recorded "Original Size and Fit Screen share
   `RESIZE_MODE_FIT`, so 1:1 draws the same frame". Wrong: for ORIGINAL the player sizes the view to
   the video's intrinsic dp (`requiredSize(videoWidth / density, …)`), so the frame really changes.
   The note is replaced; no product change was made on a false reading.
5. Deterministic chapter ends: the player chapter closes its own scenario instead of racing the
   library transition, the folder capture guards on the clip's own row (`fixture-long`) rather than
   the root's `fixture-` prefix, and the aspect chip is polled up to 6 s instead of read once.

### Verification actually executed

| Check | Result |
|---|---|
| `testDebugUnitTest` | **319 / 319 PASS** |
| `lintDebug` | **0 errors / 0 warnings** |
| `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest` | BUILD SUCCESSFUL (26m 09s) |
| CI `android-verify` | run **`47339374350`** on `b0d3f56` → **success** |
| Runtime evidence (L12) | **46 verified** manifest-backed images, 0 missing, 0 unlisted, 8 unverified, 1 N/A |
| 16 KB ELF / native allow-list / secrets / licences / doc-version / version codes | PASS |
| APK identity | `com.skplayer.app.debug` 4.1.0-dev versionCode 28 |

### 13-layer audits — **2/2 clean**

Round 9 → `verification/audit-round-9.md` **CLEAN** (12 PASS + L13 PASS on `47339374350`, commit `b0d3f56`).
Round 10 → `verification/audit-round-10.md` **CLEAN**.
Round 11 → `verification/audit-round-11.md` **CLEAN** (12 PASS + L13 PASS on `47351269069`, commit `bbcc24e`).
Round 12 → `verification/audit-round-12.md` **CLEAN**.
Round 13 → `verification/audit-round-13.md` **CLEAN** (12 PASS + L13 PASS on `47366579401`, the
delivered tree `1d13742`).

Consecutive clean rounds: **2 of 2**, reached twice — on `b0d3f56` (rounds 9–10) and again on
`bbcc24e` (rounds 11–12), so the clean pair holds on the delivered commit and not only on a
pre-docs one.

### Deliverables

- `artifacts/4.1/SK-Player-4.1.0-dev-r6-debug.apk` — `3d988a2c2680288c5ff5c1dc012f5600ee67b956bac074c4d313628430866028`
- `artifacts/4.1/SK-Player-4.1.0-dev-r6-release-unsigned.apk` — `24acaf223e6630d420a61182941ef5906ea2ae0cad42b0520765c0ebee136961`
- `artifacts/4.1/SHA256SUMS.txt`, `qa/screenshots-4.1/` (38 PNGs + manifest + unverified + N/A)

### Remaining, stated plainly

- **40+ screenshots: reached in session 32** — 46 verified with a green build (`47415591496`); earlier rounds reached 38.
  The gap is named in `unverified.txt`; no duplicate was counted as a new state.
- Device rows stay **BLOCKED** (no physical device): notification, lock screen, Bluetooth,
  screen-off/Doze, lip-sync, EQ audibility, thumbnail latency/memory, PiP, FGS timing, install over
  3.5.1.
- Visual inspection stays **BLOCKED** (`look_at_image` → HTTP 403); images are published for the
  owner, never marked visually PASS.
- libass **experimental**, not packaged. BUG18: no 4.x upload keystore; release APK intentionally
  unsigned. Store graphics, hosted privacy URL, Data Safety and content rating are owner actions.
  Nothing published to Play. No NAS/SMB/FTP/SFTP/DLNA, no ads, billing or analytics.

## Session 30 — V08: six features had no entry point at any width; 28 verified images; audit 0/2

Started from `develop/4.1` at `86e320a` (tree clean, HEAD == `origin/develop/4.1`), read run
`47088278432`'s artefacts instead of re-running blindly, and then fixed what the evidence named —
one cause per run, no assertion weakened, no image faked.

## Product work landed this session

| # | Kind | Root cause | Fix | Evidence |
|---|---|---|---|---|
| V07 | **Product, critical** | `DelayAudioProcessor.queueInput` ended both branches with `out.put(inputBuffer)`. The sink may hand a processor a buffer that *is* its own output buffer, and `ByteBuffer.put` on itself throws `IllegalArgumentException: The source buffer is this buffer` → `ExoPlaybackException` → "Cannot play this video" | `AudioBufferCopy` never writes a buffer onto itself; the prefix path stages samples first and counts them explicitly | logcat stack at `AudioSync.kt:102`; 4 JVM regression tests fail on the old code, pass now |
| V06 | **Product** | `requestedOrientation` had two writers; the `DisposableEffect(Unit)` forced `SENSOR_LANDSCAPE` unconditionally | orientation has exactly one owner; library portrait lock restored on exit | emulator run returns 320×640 |
| **V08** | **Product (new)** | Queue · N items, Subtitle style, Audio timing, Subtitle timing, Equalizer and A-B repeat lived **only** in the transport's MORE slot, and the deck creates that slot only when it cannot fit all five controls. The published deck trees show PREV/REWIND/PLAY/FORWARD/NEXT at 320×640 **and** 640×320 — so on this device those six features had **no entry point at any width** | a **Playback** section in the Settings sheet carries the same rows, wired to the same listeners. The overflow menu still works on cramped decks; nothing is duplicated on the deck | `tree-player-deck.xml` (both orientations) before; the sheet captures after |
| V03 | Product | resume rail used a fixed 164 dp card | width derives from the window (96–148 dp, ≥ 2.2 cards) | `RailCardWidthTest`, 6 cases |
| V01/V02/V05 | Product | squeezed toolbar title; duplicated "Library" block; sort order repeated as a card | fixed; sorting has one home | earlier sessions, unit + lint |
| Lint | Build | 35 `UseKtx` / `ImplicitSamInstance` warnings | 34 prefs `edit { }` + `toUri()`, one named Intent | **0 errors / 0 warnings** |
| CI | Build | Maven Central HTTP 429 killed runs before compilation | Google's Maven Central mirror first, `mavenCentral()` fallback; 4 attempts with 60/120/180 s backoff | runs compile again |

## Harness defects — and the honest end state

The emulator QA is the only thing that never went green, and the reason is now written down rather
than retried. Six harness defects were found **by reading published trees**, each fixed at the cause:

| # | Harness defect | Fix |
|---|---|---|
| H0 | `emulator_qa.sh` counted committed screenshots as fresh; a failed pull logged `png-count: 7` | evidence dir emptied first, `NOTHING PULLED` printed, manifest pulled too |
| H1 | `atLibraryRoot()` matched "SK Player", which the licences dialog also prints | root proven by **two** controls: `Settings` + `Sort videos` |
| H2 | auto-hiding chrome meant a menu tap could merely re-show the chrome | `showChrome()` verifies the deck and retries |
| H3 | silent returns hid precondition failures | every precondition records the step |
| H4 | a failed capture left no trace of the screen | `recordFailure()` dumps and publishes `missing-<step>.xml` |
| H5 | 300 s timeout inherited from a 20-capture plan | per-chapter budgets (420 / 600 / 240 s) |
| H6 | `dismissPopup()` pressed back at the library root and finished the activity | never back at the root; close drop-downs by tapping empty space |
| H7 | six planned captures were byte-identical | `capture()` hashes every PNG and **refuses** duplicates |
| H8 | `UiObject2.contentDescription` read across a recomposition → `StaleObjectException` | `descOf()` reads as a value, never holds a node |
| H9 | "Subtitles" on a track-less fixture launches the system picker, which took the screen | recorded as N/A; the picker is no longer opened |
| H10 | `enterPlayer()` reopened the fixture *from the library* even when already in the player, so the chapter walked out of itself | three cases: deck up → pause; chrome hidden → tap video; player gone → reopen |

### Why it still fails, stated plainly

After this session's last two fixes the run `47307809789` (HEAD `7e2dda1`) reached **33 images**, up
from 28, and the lock chapter passed — "player-locked (no unlock affordance after locking)" is gone
from `missing.txt`, which confirms the diagnosis: the pill lives in the chrome the lock had just
hidden, and tapping the video is what brings it back.

What is left is narrower and still a harness race, not a product failure:

```
player-aspect-alt            (Crop not applied)
player-subtitle-timing       (row present but no 'Subtitle timing' sheet)
player-equalizer             (row present but no 'Equalizer' sheet)
player-more-menu             (more menu did not open; not in the tree)
player-orientation           (more menu did not open)
```

The "row present but no sheet" lines are sheets that open but not inside the 5 s the guard waits;
the more-menu lines are the drop-down still animating. Both are the H8 family — reading across a
recomposition — and both are recorded rather than papered over. `qa/screenshots-4.1/` keeps the
verified set: **28 images**, every one in `manifest.txt`, no unlisted file, which is what L12 checks.

Recorded N/A (states this device/fixture set genuinely cannot show, each with its reason):

```
player-subtitle-tracks (fixture has no embedded text track; the picker does not offer the sidecar .srt)
player-audio-tracks    (fixture has a single audio track, so the deck's Audio track control is disabled)
player-video-clean     (deck stayed up during playback; this build keeps controls visible while playing)
```

## Verified evidence

**28 distinct, manifest-backed, pixel-distinct emulator screenshots** (run `47292414534`, artefact
`qa/screenshots-4.1/` + `manifest.txt`, duplicates refused by SHA-256):

```
01-library-home   02-folder-Download  03-sort-selector   04-search-empty
05-search-results 06-search-no-matches 07-search-cleared  08-settings-sheet
09-settings-about 10-legal-dialog     11-network-stream  12-network-paste
13-network-stream-invalid 14-folder-Camera 15-folder-Movies 16-player-controls
17-player-seek    18-player-muted     19-player-more-menu 20-player-settings
21-player-speed-15x 22-player-speed-05x 23-player-speed-075x 24-player-speed-125x
25-player-speed-2x 26-player-queue    27-player-landscape 28-library-restored
```

## Test matrix (local, executed)

| Check | Result |
|---|---|
| `testDebugUnitTest` | **319 / 319 PASS** |
| `lintDebug` | **0 errors / 0 warnings** |
| `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest` | exit 0 |
| 16 KB ELF segments | all `PT_LOAD` aligned ≥ 0x4000 |
| Native allow-list | 4 `.so`, all allow-listed, libass **not** packaged |
| APK identity | `com.skplayer.app.debug` 4.1.0-dev versionCode 28 |
| Secret sweep / licences / docs / version codes | PASS |

## 13-layer audits

`python3 tools/audit_13_layers.py --round 3` → **12 PASS, L13 FAIL** (run `47302447041` failed at the
instrumentation stage) → **NOT CLEAN**. Two consecutive clean rounds: **0/2**. L13 cannot pass while
the harness race above exists, and it must not be marked PASS without a green run.

## Deliverables

- `artifacts/4.1/SK-Player-4.1.0-dev-r4-debug.apk` — `3d988a2c2680288c5ff5c1dc012f5600ee67b956bac074c4d313628430866028`
- `artifacts/4.1/SK-Player-4.1.0-dev-r4-release-unsigned.apk` — `e48d0d24122d262bcbfab06e4f259c1b2f0777aa8129d79b423f0b550a4cf83c`
- `artifacts/4.1/SHA256SUMS.txt`
- `verification/audit-round-3.md`, `qa/screenshots-4.1/` (28 images + manifest + N/A)

`main` (`2d60862`) and `release/3.5.1-playstore` untouched. Nothing published to Play. libass still
**experimental** and not packaged. No NAS/SMB/FTP/SFTP/DLNA, no ads, billing or analytics.

## Exact next step

Fix the lock chapter's exit: `driveLockedState()` must prove the player is still foreground before
`resetToPlayerDeck()`, and when it is not, reopen from the library row instead of searching for root
controls. That is one focused change, and it is what unlocks L13 and the second clean round.


## Session 29 — the playback crash the screenshots were hiding; lint 35 → 0

Recovered from `86e320a` (working tree clean, HEAD == `origin/develop/4.1`), then read run
`47154814313`'s artefacts instead of re-running blindly. The diagnostic view-hierarchy dumps added
in the previous session immediately named the failure: every capture after the player was missing
because the app was sitting on **"Cannot play this video / This video cannot be played"**.

### Root causes and fixes

| # | Kind | Root cause | Fix | Verification |
|---|---|---|---|---|
| V07 | **Product defect (critical)** | `DelayAudioProcessor.queueInput` finished both branches with `out.put(inputBuffer)`. The sink may hand the processor a buffer that *is* its own output buffer (pass-through with nothing pending), and `ByteBuffer.put` on itself throws `IllegalArgumentException: The source buffer is this buffer` — ExoPlayer surfaced it as `ExoPlaybackException: Unexpected runtime error` → "Cannot play this video". Playback therefore failed outright whenever the delay processor was in the sink chain, even at offset 0. | `AudioBufferCopy` encapsulates both copy rules and never writes a buffer onto itself; the silence-prefix path stages its samples before writing the prefix, and the sample count is explicit because a grown aliased buffer's `remaining()` also covers the new prefix | logcat stack at `AudioSync.kt:102`; 4 new JVM regression tests (aliased/distinct × pass-through/prefix) fail on the old code with the production exception, pass now. Tests **319/319** |
| V06 | **Product defect** | `requestedOrientation` had two writers with different values: the mode-driven `LaunchedEffect(orientationMode, w, h)` and a `DisposableEffect(Unit)` that unconditionally forced `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`. The forced write could win, so Portrait was silently overridden and the window stayed landscape after leaving the player | the `DisposableEffect` now only keeps the screen awake and the bars hidden; orientation has exactly one owner, and the library's portrait lock is restored on exit | measured in the emulator run: the player rotates and returns to 320×640 |
| H1 | Harness | `atLibraryRoot()` matched the text `SK Player`, which the About/legal dialog also prints, so it reported "at the root" while the licences dialog covered the screen. Every later tap failed and 9 captures were reported missing — which read like 9 product defects | the root is now proven by **two** controls that only exist when no folder/sheet/dialog is open: `Settings` + `Sort videos` | run `47154814313` no longer reports `library-after-Download` / settings cascade |
| H2 | Harness | the player chrome auto-hides, so a tap meant to open a menu could merely re-show the chrome; the deep-menu trigger then vanished | `showChrome()` verifies the deck and retries; every menu opener verifies a real row before returning | guarded captures stop failing for a state the test did not verify |
| H3 | Harness | `driveNetworkStream` / `driveSorting` / `driveSearch` returned silently when a precondition tap failed, so a failure vanished instead of being attributed | every precondition records the step in `missing.txt` | no step can disappear again |
| H4 | Harness | a failed capture left no trace of what was on screen | `recordFailure()` dumps the hierarchy and publishes `missing-<step>.xml` next to the manifest | this is exactly what exposed V07 |

### Lint: 35 warnings → **0 errors / 0 warnings**

- 34 × `UseKtx`: `prefs.edit().putX(...).apply()` → `prefs.edit { putX(...) }` (KTX commits with
  `apply()` by default, behaviour identical) and `Uri.parse(x)` → `x.toUri()`.
- 1 × `ImplicitSamInstance`: the inline `Intent` in `stopService(Intent(...))` read as an implicit
  SAM conversion; naming the Intent removes the ambiguity.
- `tools/fix41_lint_warnings.py` applies these with exact anchors. Its unused-import heuristic did
  not see type positions, so `android.net.Uri` had to be restored in `PlaybackHistory.kt` and
  `PlayerScreen.kt` — the build caught it, not a guess.

### Evidence integrity (carried from session 28, now enforced)

- `tools/emulator_qa.sh` empties the evidence directory before pulling and prints
  `NOTHING PULLED` when the device has none, so committed images can never be counted as fresh.
- `manifest.txt` / `missing.txt` are published through MediaStore into `Download/SKPlayerQA` so they
  survive the uninstall Gradle performs after the test.
- `tools/audit_13_layers.py` L12 fails the tree when an image exists without a manifest line.

### Test matrix (local, verified)

- `testDebugUnitTest`: **319 / 319 PASS** (315 + 4 audio-buffer regression tests).
- `lintDebug`: **0 errors / 0 warnings**.
- `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest`: exit 0.
- Audit round 2 (local, `--skip-build`): **12 PASS**, L12 FAIL (no fresh manifest-backed images yet),
  L13 BLOCKED (run `47159610600` in flight). Round 2 is **not** a clean round.

### Commits

- `f888ffd` — V07 audio-buffer crash + regression tests, V06 orientation owner, lint 35 → 0.
- `1311090` — playback errors are captured as evidence instead of swallowed.

### Pending

- Emulator run `47159610600` on `1311090`: 40 targeted guarded captures (library, Download, Movies,
  player, transport, quick menu, playback settings, 1.5× speed, screenshot result, fullscreen, deep
  menu, next-video, A-B repeat, equalizer, subtitle style, audio timing, subtitle timing, queue,
  locked, landscape, restored, settings, hidden folders, legal, network stream, paste, sort, search
  empty/results/no-matches, restored) — result not yet in at the time of writing.
- 13-layer audit: two consecutive clean rounds still **0/2**.
- Visual inspection remains **BLOCKED** (`look_at_image` → HTTP 403).

## Session 28 — V01/V02/V05 fixed, evidence integrity repaired, the 13 layers defined

Session 28 recovered the interrupted build, corrected the owner-reported UI defects, and then
found two defects **in the QA harness itself** that would have made every later screenshot claim
meaningless.

### Product fixes

| ID | Defect | Fix | Verification |
|---|---|---|---|
| V01 | The library toolbar title was squeezed to "SK Pl..." on narrow screens because the text column used `weight(1f, fill = false)` beside the logo and three action icons | column owns the remaining width, `titleMedium` | visual row BLOCKED (no image inspection); layout reasoned from the modifier chain, source in `ui/LibraryScreen.kt` |
| V02 | The Settings sheet opened with a second "Library" heading directly above the real one | duplicate block removed | unit + lint clean, sheet content asserted by the capture guard `Refresh library` |
| V05 | The Settings sheet repeated the sort order as a full card although the toolbar already owns it | card removed; one home for sorting | `LibrarySort` still reachable from the toolbar (`By.desc("Sort videos")`), persists `sortMode` |

### Harness defects found and fixed

1. **Stale screenshots counted as fresh captures.** `tools/emulator_qa.sh` pulled
   `/sdcard/Pictures/SKPlayerQA` into `qa/screenshots-4.1` (which already held the seven
   committed PNGs), the pull failed with `No such file or directory`, and the script then logged
   `png-count: 7` and uploaded the committed files. Run `47030833548` therefore produced an
   artefact that *looked* like seven fresh captures while the emulator had captured nothing.
   The script now empties the directory first, prints `NOTHING PULLED` when the device has no
   screenshots, and pulls the manifest too.
2. **The foreground guard never passed.** It piped `dumpsys window | grep ...` through
   `UiAutomation.executeShellCommand`, which does not run a shell: the pipe became literal
   `dumpsys` arguments. Every capture failed its guard, which is why run `47030833548` reported
   all 24 steps missing. Replaced with `UiDevice.currentPackageName`.
3. **The manifest did not survive the run.** Gradle uninstalls the app after
   `connectedDebugAndroidTest`, taking the app-private `manifest.txt` with it. The test now
   publishes `manifest.txt` and `missing.txt` through MediaStore into `Download/SKPlayerQA`.

The seven unverifiable images were deleted rather than kept; `qa/screenshots-4.1/README.md`
records the provenance rule that now governs the directory.

### The 13 audit layers, finally written down

The missions required "two consecutive clean 13-layer audits" but the thirteen layers were never
specified, so each round re-decided what to check and the counter could not be reproduced.

- `docs/AUDIT_13_LAYERS.md` — every layer with its command, its machine-readable pass rule and
  the rule that a device-dependent row is never upgraded by a static check.
- `tools/audit_13_layers.py` — runs L1–L13 and writes `verification/audit-round-N.md`.
  New automated checks: secret sweep (L6), licence (L8), doc/version agreement (L10),
  version-code monotonicity (L11), runtime-evidence integrity (L12).
- L12 immediately earned its place: it failed the tree for holding 7 screenshots with no manifest.

### P3 started with a measured gate, not an opinion

`ui/theme/Contrast.kt` + `ContrastTest` make the palette checkable: primary, secondary
(composited from its `0xB3` alpha) and accent text must reach WCAG AA 4.5:1 on `background`,
`panel` and `panelSoft`, with anchors on black/white (21:1), identical colours (1:1) and the
`#767676` AA boundary so a broken formula cannot pass silently.

Measured: **primary 15.8–18.7:1, secondary 6.3–6.9:1, accent 7.3–8.6:1** on all three surfaces.

### Verification actually executed

- `testDebugUnitTest`: **309 / 309 PASS** (304 + 5 contrast).
- `lintDebug`: **0 errors / 35 warnings**.
- `assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`: exit 0
  (`verification/4.1-r4-build.log`).
- Audit round 1: 11 PASS, L12 FAIL (the stale screenshots, now fixed), L13 BLOCKED (run in flight).
- CI: run `47029982096` failed on **Maven Central HTTP 429** before compiling anything — an
  upstream outage, recorded as infrastructure, fixed with a Gradle dependency cache and a
  three-attempt retry; `develop/4.1` now triggers the workflow.

### Commits

`14fb193` V01/V02/V05 + harness v2 · `c07cb53` contrast gate · `2f483e0` CI cache/retry ·
`e291b88` 13 layers · `5400ab7` evidence integrity + foreground guard.

### Still open

- 40+ verified screenshots: **0 verified now** by choice (the seven lost their provenance).
  Run `47033623472` is the first run that can produce manifest-backed evidence.
- Visual inspection: **BLOCKED** — `look_at_image` returns HTTP 403 in this session.
- P3 beyond the contrast gate: density/tokens review pending.
- Two consecutive clean audits: **0/2** (round 1 was legitimately not clean).

## Session 27 — verified captures only; folder navigation proven on the emulator

Independent audit of session 26 was correct: those eight images were permission dialogs, the
launcher and a search screen, because the app never left the permission prompt and the test
captured unconditionally. That harness is gone.

### What changed
- `pm grant READ_MEDIA_VIDEO / READ_MEDIA_VISUAL_USER_SELECTED / POST_NOTIFICATIONS` before and
  inside the run, so the app cannot sit on a permission screen.
- **Every capture is guarded**: the expected element (settings control, `fixture-` video row,
  player transport) must be found first; a missing element is written to `missing.txt` and
  **fails the test** instead of producing a misleading image.
- The flow walks library -> folder -> video -> player -> controls -> settings -> sort -> legal ->
  search -> landscape.

### Real result of run 46941066430
Seven guarded screenshots, each with the view hierarchy that proved the state:

`01-library-home`, **`02-folder-Movies`**, `03-library-after-folder`, `04-settings-sheet`,
`05-sort-selector`, `06-library-landscape`, `07-library-restored`.

**Folder navigation works on the emulator with the seeded fixtures** - the owner-reported
Download-folder path (open folder, see the fixture row) is now exercised and captured, which is
the first runtime evidence for the P1 fix. The old unverified set was deleted from the repo.

The run **failed by design**: the player, legal and search captures did not satisfy their guards,
so the test refused to emit them and reported the missing steps. Player-screen selectors and the
legal dialog still need to be matched to the real content descriptions - that is the next fix,
not a claimed pass.

### Still not done
- 40+ screenshots: **7 verified** now.
- Visual inspection: **BLOCKED** (`look_at_image` returns HTTP 403 in this session).
- P3 premium UI work: **not started**.
- Two consecutive clean audits: **0/2**.

## Session 26 — first real emulator screenshots captured

Commit chain: `68a9a8f` → last run [46935509236](https://github.com/officialfoneerp-tech/SK_Player/actions/runs/46935509236).

### The CI bug that blocked all evidence (fixed)
The emulator action executes every line of an inline `script:` block in a **separate** `/bin/sh -c`,
so variables, loops and `|| true` guards never survived between lines (`: Permission denied`, exit
127). The whole QA job now lives in `tools/emulator_qa.sh`. Two further defects were found while
fixing it: the screenshot pull ran in a step that executed **after** the emulator was gone, and
`adb pull` from the app-private directory yielded nothing because Gradle uninstalls the app after
`connectedDebugAndroidTest` (`run-as: unknown package`). The test now publishes each PNG through
MediaStore into `Pictures/SKPlayerQA`, which survives uninstall.

### What the emulator actually produced
- Instrumentation suite: **PASS** (run 46935509236), including the new screenshot test.
- **8 real screenshots** (not 40 — stated honestly), pulled from the device:
  `01-library-home`, `02-settings-sheet`, `03-sort-selector`, `04-legal-dialog`,
  `05-library-after-settings`, `06-search-mode`, `07-library-landscape`, `08-library-restored`.
- View hierarchies (`.xml`) and `logcat-4.1.txt` from the same run.
- Fixtures: 4 self-generated MP4s pushed to Movies, Download and DCIM/Camera plus one deliberately
  broken file in Download.

### Visual audit: BLOCKED
`look_at_image` returned HTTP 403 for every request in this session, so **no image was actually
inspected**. Per the mission rules the visual audit is recorded as BLOCKED, not PASS. The PNGs are
committed under `qa/screenshots-4.1/` so the next session (or the owner) can inspect them
immediately without re-running CI.

### Still outstanding
- 40+ screenshots (8 captured), screenshots of playback, gestures, subtitles, PiP, notification.
- **P3 premium UI work: not started.**
- Two consecutive clean audits: **0/2**.
- Download-folder defect: fixed in source and covered by tests, but **not yet confirmed on a
  device with real fixtures** — the fixtures are in place now, so the next emulator run can verify
  it by opening the folder.

## Session 25 — 4.1 P2/P4: compact sorting, version migration, CI screenshot QA

Branch `develop/4.1`. Commits `151c58b` (P1 source fix), `1acc313` (P2 + version + QA harness),
`d09929d` (CI hardening).

### Delivered and verified

| Item | State | Evidence |
|---|---|---|
| Version migration | **DONE** — `versionName 4.1.0`, `versionCode 28` | `aapt2 dump badging`: `com.skplayer.app.debug versionCode='28' versionName='4.1.0-dev'` |
| **P2 sorting redesign** | **DONE** — the five permanent rows are replaced by one row (`Sort videos … <current order> ›`) that opens a bottom sheet only on request; all five orders and the persisted preference are unchanged | `ui/LibraryScreen.kt` settings sheet; compiles, unit tests pass |
| In-app legal version | updated to 4.1.0 so the About screen cannot lie | `ui/AboutLegal.kt` |
| **P4 emulator QA harness** | **PARTIAL** — `ScreenshotCaptureTest` drives the real app with UiAutomator and writes UiAutomation screenshots plus view hierarchies; `android-verify` seeds self-generated MP4 fixtures, grants media permission, pulls screenshots + logcat and uploads `screenshots-4.1` | workflow YAML valid; androidTest APK builds |
| Unit tests | **304 / 304 PASS** | `testDebugUnitTest` |
| Lint | **0 errors / 35 warnings** | `lintDebug` |
| CI `unit-and-lint` | **PASS** on `d09929d` (incl. 16 KB ELF + packaging alignment) | run `46929683048` |

### Not verified (and why)

- **Instrumentation run `46929683048` was still executing when this session ended.** The
  screenshot evidence and the emulator test results are therefore **not** claimed; they must be
  read from that run's artifacts before any PASS is recorded.
- **P3 premium UI/UX and performance work: NOT STARTED.** No visual changes were made beyond
  the settings-density fix, and no performance numbers are claimed.
- **Visual screenshot audit: BLOCKED** (no images captured yet in this session).
- **Two consecutive clean 4.1 audits: NOT REACHED** — the counter is 0/2; this session's round
  produced P1 (D-01…D-05), P2 and CI findings.
- 35 lint warnings remain uninspected.

### Honest summary
The mission asked for P2, P3, P4 and two clean audits. P2 and the version migration are done
and verified; the P4 harness exists and is wired, but its first full run had not finished, so
there is **no screenshot evidence yet**; P3 has not been started. The next session must begin by
reading run `46929683048`'s `screenshots-4.1` artifact — that is the first real runtime evidence
for 4.1 — and then do P3.
## Session 24 — rounds 10-13: exact service claim, instance-keyed service state

Resumed from `6547055`. Four further audit rounds; each produced at least one real defect, so
the clean-audit counter never reached 1 until round 14 (see below).

### Findings and fixes

| ID | Round | Severity | Root cause | Fix |
|---|---|---|---|---|
| **R10-01** | 10 | Critical | `onDestroy` still had a `peek()` fallback, so a service that never claimed an engine - or whose session build failed - could act on "whatever engine exists now" and destroy the activity's player | the service claims the exact instance inside `buildSession()`; destruction has **no** fallback and only touches `ownedHolder` |
| **R10-02** | 10 | High | nothing enforced "libass stays experimental" | `tools/check_no_experimental_native.py` fails any artifact that packages a native library outside the allow-list; wired into `android-verify` |
| **R11-01** | 11 | High | service destruction duplicated the detach-and-decide sequence that `dropOwnership()` implements, so two copies could drift | `onDestroy` delegates to the single helper |
| **R12-01** | 12 | High | `POST_NOTIFICATIONS` was declared in the manifest but never requested, so on Android 13+ the media notification could be withheld while the service ran | requested only when the user opts in to background audio, never at launch |
| **R13-01** | 13 | Critical | service ownership was one boolean: a **delayed** destroy of an old service instance cleared the flag of the instance that had already replaced it, and the policy then treated a live service as gone | service ownership is a second `OwnerRegistry` keyed by service instance; `serviceActive` is derived, and an old instance can only remove its own key |

### Ownership transitions verified by tests
`OwnershipRoundTenTest` (6 cases) walks the real order: activity claims at `onStart` → player
screen claims when it creates the engine → service claims at session construction; then screen
leaves, activity leaves, service dies late, and failed construction. `OwnershipRoundThirteenTest`
(4 cases) proves an old service instance cannot silence a replacement and that activity/screen
claims survive every service transition.

### Verification (round 14 evidence)
- `testDebugUnitTest` **298 / 298 PASS**.
- `lintDebug` **0 errors**, 35 deprecation warnings.
- `assembleDebug` clean (`verification/4.0-r13-build.log`).
- `tools/check_16kb.py` PASS on all four ABIs; `zipalign -c -P 16` → *Verification successful*.
- `tools/check_no_experimental_native.py` → only `libandroidx.graphics.path.so` packaged; libass
  **not** in the APK.
- Merged debug manifest re-read from the built APK: 9 permissions, `READ_EXTERNAL_STORAGE`
  capped at API 32, no `MANAGE_EXTERNAL_STORAGE`.
- Secret-pattern sweep over `app/`, `tools/`, `native/`, `website/`, `.github/`: clean.

### Audit counter
Rounds 10, 11, 12 and 13 each found an actionable defect, so each **reset** the counter.
Round 14 was the first pass with no new finding in the verifiable scope (**1 of 2**).

### Round 15 — CI verdict
The first `android-verify` run for `af07ae4` failed in the **instrumentation** job with
`Could not find com.google.errorprone:error_prone_annotations:2.3.1` while resolving the
androidTest classpath (both `google()` and `mavenCentral()` were searched). Nothing in the
diff touches dependencies, so this was investigated as infrastructure rather than patched
blindly: the job was re-run (`gh run rerun --failed`) and then **passed**, including the
emulator instrumentation tests. Recorded as a **transient registry/resolution failure**, not
a code defect — a change to `settings.gradle.kts` would have been an unverified guess.

Final state for `af07ae4`: `native-libass` PASS (`46883613626`), `android-verify` PASS
(`46883587869`, both jobs after rerun), `dependency-and-secret-scan` PASS.

**Two consecutive clean audits: reached (rounds 14 and 15), with the caveat that both are
static/build/CI audits with no physical device.**

**libass stays experimental**: built and ELF-verified in CI, deliberately not packaged.

## Session 23 — round 9: service ownership, libass artifacts verified

Resumed from `f391ba5`. Round 9 audited the service path and the native pipeline.

### Round 9 findings (fixed)

| ID | Severity | Where | Root cause | Fix |
|---|---|---|---|---|
| **R9-01** | Critical | `PlaybackService.onCreate` | The service called `setServiceActive(true)` on whatever `peek()` returned **before** `buildSession()` created the engine. In the normal start order the engine did not exist yet, so the flag was set on nothing; afterwards the policy saw an unowned engine while the service was actively serving it and could pause or release it. | The service records the exact instance it claims (`ownedHolder`) and attaches it in the `OwnerRegistry` with its own key, exactly like the activity. |
| **R9-02** | High | `PlaybackService.onDestroy` | The `PAUSE` branch paused audio and stopped there, leaving the engine, its equalizer and its audio session alive with **no owner** — a leak, not a safe state. | `PAUSE` now means "silence it, then destroy it": pause followed by `release()`. Documented on `Release.PAUSE`. |
| **R9-03** | High | `PlaybackService` | The service was invisible to the owner registry, so `ownerCount()` described activities only and the "service is active" bit was a second, staleable channel. | The service is a first-class owner key; the destroy path detaches that key **first** and then decides from the remaining owners. |
| **R9-04** | Medium | `PlaybackService.onCreate` failure path | A failed session build called `stopSelf()` but left the holder flagged as service-owned. | `dropOwnership()` clears the flag and the registry claim before stopping. |

### Native libass: CI complete, artifacts verified independently

`native-libass` is **green on all three ABIs**. The workflow also runs the real ELF verifier
as a job step, and the downloaded artifacts were re-verified here against their own recorded
checksums:

| ABI | SHA-256 of the built `libass.so` | 16 KB ELF check |
|---|---|---|
| arm64-v8a | `5bb374b0fcd10a0c9edc4f6b03f9f60a05c311d7fdc6ebfcdcaa904936d0ac96` | PASS (all PT_LOAD `p_align >= 0x4000`) |
| armeabi-v7a | `10a8c55f17fc0a0fba4387b8cedbf7004a7f3cc5671819ed3c68ee0ce43ac7e2` | PASS |
| x86_64 | `2c57e8517e13111c11ba3d7d90547b1eba5b087414231384320cdf3acf1c9d88` | PASS |

The four fixes that got it there: `autogen.sh` fallback to `autoreconf`, Android-specific
`--disable-fontconfig --disable-require-system-font-provider`, `configure`/`make` run inside
the source tree, and `bash -x` plus bounded `JOBS` so the next failure names itself.
**The library is still not packaged into the APK**: it needs a device test of ASS/SSA
rendering and a licence review of what gets bundled, so ASS support remains PARTIAL.

### Verified
- `testDebugUnitTest` **288 / 288 PASS** (`OwnershipRoundNineTest`, 4 cases, added).
- `lintDebug` **0 errors**, 35 warnings.
- `assembleDebug` clean (`verification/4.0-r9-build.log`).
- Development APK `SK-Player-4.0.0-dev-r9-debug.apk` — SHA-256
  `949ab3a6454899876372cd4a749f3bbff841c58711f9fd4b156d461b3983dbb4`,
  package `com.skplayer.app.debug`, versionCode 27, versionName `4.0.0-dev`.
- `artifacts/4.0/SHA256SUMS.txt` lists the APKs and the three verified `libass.so` files.

### Audit counter
**0/2.** Rounds 7, 8 and 9 each produced actionable defects, so the counter resets every
time. Round 10 is the next attempt at a clean pass; it has not been run.

## Session 22 — round 8: exact-instance engine ownership, 16 KB verifier in CI

Resumed from commit `476ea74`. An independent audit of that commit found the ownership defect
fixed here; the audit also showed that the Session 18-21 documentation scripts had silently
no-op'd (their anchors never matched, so `WORK_PROGRESS.md` was never written). Those sessions
are reconstructed below and the doc script now asserts before it writes.

### Round 8 findings (fixed)

| ID | Severity | File | Root cause | Fix |
|---|---|---|---|---|
| **R8-01** | Critical | `MainActivity`, `PlaybackEngineHolder`, `PlayerScreen` | Ownership was a counter attached only in `Activity.onStart`. That runs **before** the player screen creates the engine, so a holder created later was never attached; the service then saw `activitiesAttached == 0` and could pause or release a player the activity was still showing. A second attach for the same activity also inflated the count, so last-owner cleanup never fired. | Identity-keyed `OwnerRegistry` (pure Kotlin, JVM-tested): `attach(key)`/`detach(key)` are idempotent. The activity stores the **exact holder instance** it attached (`attachedHolder`) and detaches that instance; the player screen claims its own key in a `DisposableEffect`, so an engine created after `onStart` is always owned. |
| **R8-02** | High | `tools/check_16kb.py` | The verifier was never wired into native CI, and a bare `.so` path could not be checked at all. | `read_library()` accepts an APK, AAB or a raw `.so`; the native job now runs the real ELF verification on the library it just built, and `android-verify` runs it on the APK plus `zipalign -c -P 16` for packaging alignment. |
| **R8-03** | High | `native-libass.yml` | The build died with exit `127` and the log named no command. | The native job runs the build under `bash -x`, so the next failure names the exact missing binary instead of a bare status code. |
| **R8-04** | Medium | `WORK_PROGRESS.md` | Four sessions of documentation were never written because the update scripts replaced non-matching anchors without asserting. | Sessions 18-22 written directly; the update helper now asserts the anchor exists. |

### Verified in this session
- `testDebugUnitTest` **284 / 284 PASS** — `OwnershipRoundSevenTest` (5) and the new
  `OwnershipRoundEightTest` (6) cover the release decision matrix, idempotent attach, detach of
  the exact instance, the engine-created-after-onStart case and the last-owner rule.
- `lintDebug` **0 errors**, 35 deprecation warnings.
- `assembleDebug` clean (`verification/4.0-r8-build.log`).
- **16 KB**: real ELF verifier passes on all four ABIs of the packaged APK
  (`libandroidx.graphics.path.so`, PT_LOAD `p_align >= 0x4000` and offset/vaddr congruence);
  `zipalign -c -P 16 -v 4` on the debug APK reports **Verification successful**.

### Still open
- **libass**: CI now prints the failing command; the build has not yet produced an artifact, so
  ASS/SSA stays PARTIAL/BLOCKED.
- **Audit gate 0/2**: rounds 7 and 8 each produced actionable defects.
- Instrumentation jobs: executed in CI, results must be read from the run, never assumed.

## Session 21 — 4.0 resumed: SDK 36 migration, round-7 ownership, legal screen

- Integrated the verified 3.5.1 toolchain (AGP 8.9.2, Gradle 8.11.1, compileSdk/targetSdk 36)
  and the offline `AboutLegal.kt` screen; development version set to **4.0.0 / 27** (3.5.1 = 26
  is live on Play and was not touched).
- R7-01: `PlaybackOwnershipPolicy.decide(serviceActive, activitiesAttached, isPlaying)` so a
  paused or buffering player is never released while an activity owns it.
- R7-02: `check_16kb.py` read Elf64 `p_flags` as `p_offset`; fixed to parse the real Phdr layout.
- R7-03: Media3 `UnstableApi` opt-in on `MainActivity`; lint 10 errors → 0.
- R7-04: libass CI given a 100-minute budget, `max-parallel: 2`, cached sources/NDK, `JOBS=4`.

## Session 20 — signing, in-app legal, official website

- Upload key created on the owner's instruction (4096-bit RSA, PKCS12), stored outside the
  repository with a 0600 password file; signing enabled only through `SK_UPLOAD_*` env vars.
- First signed AAB verified (`jarsigner -verify`, base module, `BundleConfig.pb`,
  `META-INF/SK-UPLOA.RSA`); certificate SHA-256 recorded.
- Offline in-app About & Legal; `website/` (home, privacy, terms, support, 404, robots, sitemap,
  comment-only `app-ads.txt`, security headers) prepared for Cloudflare Pages.

## Session 19 — monetization-aware listing and honest claims

- Removed A-B repeat and subtitle styling from the 3.5.1 listing: both are 4.0-only features.
- No permanent "ad-free" promise anywhere: listing, privacy policy, Data Safety worksheet and
  in-app text describe the planned AdMob + one-time Remove Ads update.
- Upload-key plumbing, key-creation helper and release verification script added.
- OSV scan: 14 direct coordinates, HTTP 200, 0 advisories.

## Session 18 — Play Store production preparation (3.5.1)

- Toolchain migration AGP 8.9.2 / Gradle 8.11.1 / API 36, versionName 3.5.1, versionCode 26.
- 170 unit tests, lint 0 errors, debug APK + release APK + release AAB.
- Permission declaration from the merged manifest, Data Safety worksheet, privacy policy,
  listing package, signing/rollback plan, Android 15/16 compatibility report.
- Store graphics and device acceptance left open: nothing was fabricated.

## Session 6 — SK Player 4.0, milestone P1e: playback engine layer

Branch `develop/4.0`, created from `main` @ `2d60862`; the accepted 3.5 build is
frozen and tagged `3.5-rc3-baseline`. Nothing here touches `main` and nothing is
released as production.

### Recorded decisions and authorisation

- **The user accepted the 3.5 UI** (`v3.5-mx-polish-rc3`) and **postponed further
  UI/UX polish**. The player layout, library, branding and the brightness/volume
  gestures are frozen for this cycle.
- The user authorised **isolated next-generation development** on `develop/4.0`.
  This does **not** satisfy the production release gate
  (`SK_PLAYER_4.0_MASTER_PLAN.md` §4): the 73 BLOCKED verification items, BUG18
  signing and the missing dependency CVE scan stay open and are not claimed closed.
- MX Player 2025 remains the only UI reference for any future visual work.

### What was added (P1e)

| File | Role | Verified by |
|---|---|---|
| `playback/PlaybackBackend.kt` | engine contract + `MediaRequest` + `PlaybackRetry` + `PlaybackSnapshot`/`PlaybackTransition` | JVM tests |
| `playback/PlaybackFailure.kt` | 9 failure kinds + `PlaybackFailureClassifier` mapped from Media3 error codes, sanitised messages | JVM tests |
| `playback/DecoderPolicy.kt` | hardware → software → blocked decision, 10-bit and resolution fitting, `softwareFallback`, `describe()` | JVM tests (8 cases) |
| `playback/CodecProbe.kt` | `MediaCodecList` → `CodecCapability`, cached, API-29 flags with pre-29 naming fallback | compilation |
| `playback/Media3Backend.kt` | Media3 1.4.1 implementation; decoder fallback **on**, extension renderer mode **off** | compilation + review |

UI wiring kept deliberately small (UI is frozen): the engine is created and
released through `Media3Backend`; the error path now classifies the failure and
performs **at most one** automatic, position-preserving re-prepare; the existing
details sheet gains one informational `Decoder` line from real capability
detection. No new control, no mode switch, no redesign.

### Why no second engine was added

`docs/CODEC_COMPATIBILITY_MATRIX.md` §7 records the evaluation: Media3 FFmpeg
extension, libmpv and libVLC all cost 15–40 MB per ABI plus an NDK/ARM64 build and
a licence boundary change, and the codec gap that would justify them is **not
measured** (P0 is BLOCKED for lack of a device). `setEnableDecoderFallback(true)`
plus the platform software decoder is the honest capability available today.
No software **audio** decoder is packaged either, so AC-3/DTS remains a documented
gap rather than a false claim.

### Verified in this session (real output)

- `testDebugUnitTest`: **189 tests, 0 failures** (170 preserved + 19 new
  `PlaybackEngineTest`).
- `lintDebug`: **0 errors, 0 warnings** (25 informational).
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
  assembleRelease`: **BUILD SUCCESSFUL** (`verification/4.0-engine-build.log`).
- APKs: debug 19,614,913 B (`a9012a4f…`) — +32,826 B (+0.17 %) over the frozen 3.5
  build, which is the engine layer itself; androidTest 1,061,289 B (`2c5c127b…`,
  unchanged); release unsigned 13,775,526 B (`9aea234d…`). Checksums in
  `artifacts/4.0/SHA256SUMS.txt`.

### Explicitly NOT claimed

- No device or emulator exists here, so decoder fallback, hardware selection,
  HDR/10-bit playback and gesture feel remain **BLOCKED**.
- `Media3Backend` and `CodecProbe` are framework adapters: compiled and reviewed,
  not JVM-tested, and they are listed as such.
- Production readiness is unchanged: NOT ready.

## Session 17 — round 6, CI green (incl. emulator), final packaging

### Round 6 finding (fixed)

| ID | Severity | File / function | Root cause | Fix |
|---|---|---|---|---|
| R6-01 | High | `service/PlaybackService.kt` `onDestroy` | destroying the service while audio was running left the engine decoding with no notification — background audio without any control surface; releasing instead would have left the activity on a released player | pause the engine and keep it (the activity may still show it); release only when idle |

**Clean-audit counter: 0/2** — round 6 still found a defect; rounds 7+ pending.

### CI: executed and green

| Workflow | Result |
|---|---|
| `dependency-and-secret-scan` | **PASS** (OSV + gitleaks) |
| `android-verify` / `unit-and-lint` | **PASS** — unit tests, lint and the debug APK on a clean GitHub runner (no local aapt2 override) |
| `android-verify` / `instrumentation` | **PASS** — API 34 x86_64 emulator, 4 instrumented tests: real `SharedPreferences` queue round-trip, corrupt-queue handling, sanitised notification `MediaItem`, explicit title |
| `native-libass` | **FAIL** — builds fribidi + freetype, reaches the harfbuzz compile, then the matrix job is terminated by the job time budget |

Runtime rows that are now **PASS (emulator scope only)**: queue persistence across a real
process-level store, corrupt persisted queue handling, notification metadata sanitisation.
Everything requiring real playback, a real notification or real audio stays BLOCKED.

### Final local verification

- **273 unit tests, 0 failures**; **4 instrumented tests PASS on the emulator (CI)**.
- lint **0 errors, 0 warnings**.
- build: `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` → **BUILD SUCCESSFUL** (`verification/4.0-final-build.log`).
- Debug APK 20,584,835 B `347a0ff3…`; release unsigned 14,566,512 B `b7a68307…`; androidTest 1,064,255 B `b73466bd…`.

## Session 16 — audit rounds 4-5, CI executed for real, instrumentation added

Branch `feat/p3-background-playback`. `main` (`2d60862`) and the 3.5 baseline untouched.

### Round 4 findings (fixed)

| ID | Severity | File / function | Root cause | Fix |
|---|---|---|---|---|
| R4-01 | Critical | `service/PlaybackService.kt` `onDestroy` | the service released the process engine even while it was **still playing** and the activity was still bound to it, leaving the player screen on a released player | release only when the engine is idle (`PlaybackEngineHolder.isPlaying()`), otherwise the engine stays with the activity |
| R4-02 | High | `ui/NowPlayingBar.kt`, `ui/LibraryScreen.kt`, `MainActivity` | the now-playing bar had **no tap action** (`onOpenPlayer = null`), so "reopen the mini-player" did nothing | `PlaylistQueues.current()` + `onResumePlayback`; tapping opens the item already loaded and `PlayerScreen` attaches instead of re-preparing, so playback is not restarted |
| R4-03 | Medium | `ui/PlayerScreen.kt` `replaceMedia` | the engine never received the library title, so the notification fell back to a URI-derived label | the display name is passed through `MediaRequest.title` |

### Round 5 findings (fixed) — CI defects found by actually running the workflows

| ID | Severity | Where | Root cause | Fix |
|---|---|---|---|---|
| R5-01 | High | `.github/workflows/native-libass.yml` | `meson`/`ninja` were never installed → `exit 127` | install them before configuring |
| R5-02 | High | `native/libass/build.sh` `fetch()` | `sha256sum -c` wrote "OK" to stdout and the helper returns its path by command substitution, so the extracted directory path was polluted | `sha256sum -c - >&2` |
| R5-03 | High | `native/libass/build.sh` | the meson cross file named compilers without a PATH | the script generates a per-ABI cross file with absolute NDK paths |
| R5-04 | Medium | `.github/workflows/dependency-scan.yml` | referenced a `gradle.lockfile` the project does not generate | the authoritative OSV API query set is used directly |
| R5-05 | Medium | `androidTest/` | the instrumentation job had **no tests to run** | `QueuePersistenceInstrumentedTest` (4 tests) exercises real `SharedPreferences`, the queue store and the notification `MediaItem` on device |

### CI executed for real (not just written)

| Workflow | Result | Evidence |
|---|---|---|
| `dependency-and-secret-scan` | **PASS** — osv + gitleaks | run `46830643706`, jobs `osv: success`, `secrets: success` |
| `android-verify` / `unit-and-lint` | **PASS on a clean GitHub runner** (unit tests, lint, debug APK — without the local aapt2 override) | run `46832208298` |
| `android-verify` / `instrumentation` | **FAIL** — `Could not find org.jetbrains.kotlin:kotlin-reflect:1.9.22` while resolving the plugin classpath on the cold emulator runner | run `46832208298`; the job now has a Gradle cache and SDK setup, re-run pending |
| `native-libass` | **FAIL** — now builds fribidi and freetype and reaches the harfbuzz compile, then the job is terminated (matrix job time budget) | runs `46831092907`, `46831703444`, `46832208298` |

**Clean-audit counter: 0/2.** Rounds 4 and 5 both produced actionable defects, so the
counter resets again. The gate in §15 of the mission is genuinely not met.

### Verification (local, full)

- **273 unit tests, 0 failures**; 4 instrumented tests added (not yet executed here).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-final-build.log`).
- Debug APK 20,584,835 B `347a0ff3…`; release unsigned 14,566,512 B `b7a68307…`;
  androidTest 1,064,255 B `b73466bd…` (now contains the instrumentation tests).

### Blockers with evidence

- **ASS/SSA native rendering** — CI reaches the harfbuzz compile then the matrix job is
  terminated; needs a longer `timeout-minutes` and a cached dependency layer. No artifact
  has been produced, so ASS rendering stays **PARTIAL/BLOCKED**.
- **Instrumentation execution** — needs the classpath fix above to be re-run; until then
  no runtime row is PASS.
- **Signing (BUG18)**, **measured performance**, **all device acceptance** — unchanged.

## Session 15 — audit rounds 2 and 3: lifecycle/concurrency, decoder selection, CI, CVE scan

Branch `feat/p3-background-playback`. `main` (`2d60862`) and the 3.5 baseline untouched.

### Round 2 findings (fixed)

| ID | Severity | File / function | Root cause | Fix | Test |
|---|---|---|---|---|---|
| R2-08 | Critical | `playback/MediaItems.kt` `PlaybackOwnership` | the engine was released **before** the service stopped, leaving the `MediaSession` bound to a released player | ordering encoded as data (`PlaybackOwnershipPolicy.steps`) and executed in that order: stop → release → start | 3 tests |
| R2-09 | High | `ui/PlayerScreen.kt` ownership block | ownership side effects (service stop, engine release) ran inside `remember {}`, i.e. during composition | moved to `LaunchedEffect`; `remember` only decides the owner and looks up the holder | build + review |

### Round 3 finding (fixed)

| ID | Severity | File / function | Root cause | Fix |
|---|---|---|---|---|
| R3-01 | High | `ui/PlayerScreen.kt` sync sheets | with the process-owned engine the subtitle/audio offsets are volatile caches refreshed only on media transition, so a timing change **did not apply until the next video** | both commit paths call `engineHolder?.refreshOffsets()` after persisting |

**Clean-pass counter:** round 1 found 7 defects, round 2 found 2, round 3 found 1 — the
counter therefore resets to 0. Two consecutive clean passes have **not** been reached.

### Delivered in this session

| Item | State |
|---|---|
| Genuine decoder selection (B-12) | `playback/DecoderSelectorFactory` — a real `MediaCodecSelector` that orders Media3's own candidate list by the tested `DecoderPolicy.selectionOrder` (hardware-first, or software-first), installed at player construction through `SkRenderersFactory.setMediaCodecSelector`. Every candidate is kept so Media3's fallback still has somewhere to go. Deliberately not exposed as a UI switch: applying it to a live engine would need a player rebuild, and a control that only took effect on the next launch would be fake. |
| libass CI build | `.github/workflows/native-libass.yml` + `native/libass/build.sh` + pinned `versions.env` + meson cross file: builds fribidi/freetype/harfbuzz/libass per ABI with 16 KB page alignment and fails closed on checksum mismatch. Nothing is packaged into the APK until a device test passes. |
| Emulator/instrumentation CI | `.github/workflows/android-verify.yml`: unit tests + lint + debug APK, then `connectedDebugAndroidTest` on an API 34 x86_64 emulator with KVM. |
| Dependency + secret scanning in CI | `.github/workflows/dependency-scan.yml`: `osv-scanner` on the Gradle lockfile, a fallback OSV API query that fails the build on any advisory, and gitleaks. |
| **Real vulnerability scan** | OSV API queried for all 13 direct dependencies: HTTP 200, **0 advisories**. Evidence and limits in `docs/DEPENDENCY_SCAN.md`, raw response in `verification/osv-scan-raw.json`. |

### Verification

- **273 tests, 0 failures** (270 preserved + 3 ordering tests).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-audit-round2b.log`).
- Debug APK 20,584,835 B `1454b3c3…`; release unsigned 14,566,512 B `2a377c16…`;
  androidTest unchanged.

### Still blocked (evidence recorded, not hidden)

- **libass runtime** — the build is CI-only; no artifact has been produced in this
  container (no NDK), and no device test has run. ASS/SSA stays "basic text until the
  native renderer is verified".
- **Instrumentation/emulator** — the workflow exists but has never run in this
  environment (no `/dev/kvm`, no emulator image). Every runtime row stays BLOCKED.
- **Signing (BUG18)** — the 3.4 private key is unavailable; the release APK remains
  unsigned on purpose. Nothing was replaced or invented.
- **Performance measurements** — no execution device, so no numbers are claimed.

## Session 14 — full-program audit round 1 (integration remediation)

Branch `feat/p3-background-playback`. `main` (`2d60862`) and the 3.5 baseline are
untouched; PR #10 and PR #11 remain open and unmerged.

### Remaining-task inventory used for this round

Ordered by risk, from a code read (not from previous reports):
1. service destruction creating a player, 2. private preferences in cloud backup,
3. competing next/previous, 4. queue vs engine timeline divergence, 5. repeat-mode
numbering, 6. stale-event handling, 7. sanitised notification metadata, 8. decoder
selection evidence, 9. ASS/SSA rendering, 10. audio delay clock, 11. thumbnails,
12. performance measurement, 13. dependency CVE scan, 14. signing identity.

Items 1–5 and 7 were actionable **now** and are fixed in this round; 6 was already
covered by the generation/media-id checks from session 13. Items 8–14 stay listed
below with their blockers.

### Defects found and fixed (audit round 1)

| ID | Severity | File / function | Root cause | Fix | Verification |
|---|---|---|---|---|---|
| R2-01 | Critical | `service/PlaybackService.kt` `onDestroy` | called `PlaybackEngineHolder.get(this)`, which **creates a new player while the service is being destroyed** | use `peek()?.release()`; a missing engine is a no-op | build + review |
| R2-02 | High (privacy) | `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | `sk_player_queue` (raw media URIs), `sk_player_sync` and `sk_player_ab_repeat` (per-media keys) were **not excluded from cloud backup / device transfer** | all three excluded in both rule sets | review + manifest check |
| R2-03 | High | `ui/PlayerScreen.kt` More menu | two independent next/previous paths (library callback and queue manager) could both act | single rule `PlaybackNavigation.decide(queueSize, engineSize, hasCallback)`; queue wins whenever the engine timeline holds the queue | 2 tests |
| R2-04 | High | `playback/PlaybackQueueManager.kt` + `replaceMedia` | loading one item directly left a **one-item engine timeline behind a multi-item queue**, so next/previous acted on the wrong list | new `playAt(index)`; every load of a queued video goes through the queue, keeping timeline and queue identical | review + tests |
| R2-05 | High | `playback/PlaylistQueue.kt` | the queue used `1 = repeat all, 2 = repeat one` while Media3 uses `1 = ONE, 2 = ALL`, so **"repeat all" behaved as "repeat one"** | policy now uses Media3's numbering (`REPEAT_OFF/ONE/ALL`), removing the translation layer entirely | 3 tests (one of which failed first, exposing the bug) |
| R2-06 | Medium | `ui/PlayerScreen.kt` settings sheet | repeat labels/order were a third hard-coded copy | labels and order come from `PlaybackNavigation.repeatModes`/`repeatLabel` | tests |
| R2-07 | Medium | `playback/MediaItems.kt` | display titles are the notification metadata; the earlier fallback could surface a content id | pure string derivation (query/fragment/user-info stripped, never the media id) | 1 test |

Two tests had to be corrected because they encoded the wrong repeat numbering
(R2-05). Both were demonstrably incorrect against `Player.REPEAT_MODE_*`, and the
correction is recorded here as required.

### Verification (real output)

- **270 tests, 0 failures** (262 preserved + 8 new `P3AuditRoundTwoTest`).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-audit-round2.log`).
- Debug APK 20,568,451 B `5d31b8e5…`; release unsigned 14,566,512 B `44248481…`;
  androidTest unchanged 1,061,289 B.
- Secret scan clean; no new dependency, no new permission in this round.

### Still open (with the reason, not hidden)

- **ASS/SSA full rendering** — needs libass (native, NDK/ARM64). Not buildable in this
  container; a GitHub Actions NDK job is the documented path, and the licence (ISC) is
  approved in `docs/LICENSE_COMPATIBILITY.md`.
- **Genuine software decoder selection** — `DecoderPolicy.selectionOrder` exists and is
  tested; wiring it into `MediaCodecSelector.PREFER_SOFTWARE` needs a device to prove the
  two-decoder path (checklist B-12).
- **Dependency CVE scan** — no offline advisory database and no scanner in the image; CI
  workflow is the path (`docs/SECURITY_AUDIT.md` §dependencies).
- **Signing identity (BUG18)** — the 3.4 key does not exist; unchanged.
- **Measured performance** — no device/emulator, so no numbers are claimed.
- **All runtime acceptance** — notification, lock screen, screen-off, lip-sync, EQ,
  thumbnails, queue behaviour on device: BLOCKED.

## Session 13 — P3 lifecycle hardening + persistent queue

Branch `feat/p3-background-playback`. `main` (`2d60862`) untouched, PR #10 not merged,
PR #11 open.

### Audit findings P3-01…P3-05

| ID | Finding | Fix | Evidence |
|---|---|---|---|
| P3-01 | `release()` did not clear the singleton | Idempotent `release()` under one lock: marks the holder closed, releases queue/equalizer/backend, clears the static instance. `get()` never returns a closed holder (`peek()`/`isClosed()`), and creation is lock-guarded so two threads cannot build two engines. A later `get()` builds a fresh engine. | review + build |
| P3-02 | Local and background players could coexist | `PlaybackOwnership` + `EngineOwner` state machine: entering a screen performs an explicit transition (release previous engine **first**, start/stop the service), leaving ends a local owner and keeps a background one. `PlaybackOwnershipPolicy` is pure and tested (4 tests). | `P3LifecycleTest` |
| P3-03 | Foreground-service startup, delayed preparation, failed playback, permissions, task removal, destruction | The service is started only from `STATE_READY`/first playing, never on a bare screen open, so the platform start deadline cannot be missed with nothing to play. `startForegroundService` failures are **surfaced** to the player (`Background audio could not start`) instead of swallowed. Without the notification permission (Android 13+) background audio is not started and the user is told. `PlaybackService.onCreate` builds the session in `runCatching`, logs and `stopSelf()`s on failure; `onTaskRemoved` stops when nothing plays; `onDestroy` releases the engine. | review + build |
| P3-04 | Engine getters touched from renderer threads | The media id and both sync offsets are now **volatile caches** updated on the app thread (`onMediaItemTransition`, `refreshOffsets`). The subtitle decoder and audio processor read only those primitives — no ExoPlayer call happens on a renderer thread. | review |
| P3-05 | NowPlayingBar restarting playback, leaking URIs, unsafe connection | A safe **display title** is stored in `MediaMetadata` (`MediaItems.displayTitle`: query/fragment and user-info stripped, never the media id); the bar falls back to nothing rather than to a URI. Re-entering the player for the media already loaded now **attaches** instead of re-preparing, so the video resumes where it was. The controller connection guards a late completion (`released` flag) and releases the controller instead of leaking it. | `P3LifecycleTest` (title) |

### Persistent playlist queue

`playback/PlaylistQueue.kt` (pure, 10 tests) + `PlaybackQueueManager` (applies the queue
to the single engine) + `QueueStore` (persistence) + `PlaylistQueues` (library-side
writes). The library replaces the queue when a folder is opened, the manager mirrors the
engine's own `shuffleModeEnabled`/`repeatMode`/`currentMediaItemIndex`, and the player's
More menu gained a **Queue** sheet with per-item move up/down/remove plus shuffle and
repeat controls. Media3's own queue is the authority (`setMediaItems`, `moveMediaItem`),
so there is no parallel item list.

Correctness rules covered by tests: index shifting on remove, removing the current item,
reorder that keeps the same track current, repeat off/all/one for next and previous,
duplicate rejection, `playNext` insertion, Unicode/`|`/US-separator round-trip, and
malformed stored data decoding to an empty queue.

### Verification

- **262 tests, 0 failures** (247 preserved + 15 new `P3LifecycleTest`).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-p3b-build.log`).
- Debug APK 20,568,283 B `42a71099…`; release unsigned 14,566,344 B `c780a8b8…`;
  androidTest unchanged.
- Security review: no new dependency (the `media3-session` addition was recorded in
  session 12), no new permission, display titles sanitised so notifications cannot leak
  a path, query string or credentials; secret scan clean.

### Device acceptance (BLOCKED until run)

The consolidated debug APK is `artifacts/4.0/SK-Player-3.5-4.0engine-debug.apk`
(verified against `artifacts/4.0/SHA256SUMS.txt`). Checklist for a device run:
background audio on/off transitions, notification and lock-screen controls, screen-off
playback, notification permission denial, unplugging headphones, task removal, reopen
from the notification (must not restart), queue reorder/shuffle/repeat, and a process
death followed by reopening with the queue intact.

## Session 12 — P3 background playback + MediaSession (feature branch)

Branch `feat/p3-background-playback`, cut from `develop/4.0`. `main` (`2d60862`) and
the 3.5 baseline are untouched; PR #10 is not merged.

### Architecture: one engine owner

`playback/PlaybackEngineHolder.kt` is now the single owner of the playback engine:
one `Media3Backend` (one `ExoPlayer`), one `PlatformEqualizer`, and sync offsets read
from the persisted preferences on every cue/buffer. The activity and the service run
in the same process and therefore share the *same* player instance — there is no
handover step, no second engine and no state to reconcile.

`service/PlaybackService.kt` is a `MediaSessionService` that wraps that engine in a
`MediaSession` and keeps the process in the foreground, which is what makes playback
survive the screen turning off or the activity being destroyed.

### What is implemented

| Requirement | Implementation |
|---|---|
| MediaSessionService with a single engine owner | `PlaybackService` + `PlaybackEngineHolder` (shared engine) |
| MediaController integration | `playback/NowPlayingController.kt` binds to the session and drives `ui/NowPlayingBar.kt` in the library — real play/pause over the session, not a UI-only stub |
| Opt-in background audio | `playback/BackgroundPlayback.kt`, default **off**, switch in the player settings sheet; with it off, behaviour is exactly 3.5 (leaving the screen stops playback) |
| Screen-off playback | foreground service of type `mediaPlayback` + `setWakeMode(C.WAKE_MODE_LOCAL)` on the engine |
| Notification + lock-screen controls | Media3's `DefaultMediaNotificationProvider` through `MediaSessionService`, with a `PendingIntent` that reopens the player |
| Safe foreground-service lifecycle | started only when opted in and when a video opens; `onTaskRemoved` stops the service when nothing is playing so no stale notification remains; `onDestroy` releases the engine |
| Audio focus + headphone disconnect | `setAudioAttributes(..., handleAudioFocus = true)` (already present), `setHandleAudioBecomingNoisy(true)`, `setWakeMode` |
| Controller security | the service is exported because Media3 requires it for system controllers; `onConnect` **rejects** every controller that is neither trusted nor our own package |
| PiP / activity lifecycle | unchanged: the player screen keeps its own lifecycle, and with background audio on the engine simply outlives it; PiP behaviour is untouched |

### Not implemented (stated plainly)

- **Persistent playlist queue, shuffle and reorder.** The queue today lives in the
  library's next/previous callbacks, so a persisted queue needs a model shared by
  library, player and service. It is scoped as the next increment; no placeholder
  control was added.

### Verification

- `testDebugUnitTest`: **247 tests, 0 failures** — every pre-existing test preserved.
- `lintDebug`: **0 errors, 0 warnings**. Two findings were fixed properly rather
  than suppressed blindly: `UnsafeOptInUsageError` on the holder is now
  `@UnstableApi`, and `ExportedService` is documented plus backed by the
  `onConnect` allow-list (the export itself is a Media3 requirement).
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
  assembleRelease`: **BUILD SUCCESSFUL** (`verification/4.0-p3-build.log`).
- APKs: debug 20,551,899 B `bb347d88…` (+855 KB, the `media3-session` dependency),
  release unsigned 14,549,960 B `7a255d1a…`, androidTest unchanged.
- Security review: one new dependency (`androidx.media3:media3-session:1.4.1`,
  Apache-2.0, same licence family as the existing Media3 modules — recorded in
  `docs/LICENSE_COMPATIBILITY.md` and `THIRD_PARTY_NOTICES.md`); three new
  permissions, all required by the platform for media playback
  (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`);
  controller access restricted in code. Secret scan clean.

### Still BLOCKED (device-only)

Notification appearance, lock-screen controls, Bluetooth/system controller
interaction, screen-off behaviour, foreground-service timing under Doze, and PiP
interaction with background audio all need hardware.

## Session 11 — third audit: clock, subtitle path, threading, effect status

### The four audit findings

| # | Finding | Fix | Evidence |
|---|---|---|---|
| 1 | PCM silence insertion does not prove A/V sync | `DelayAudioProcessor` now declares its longer output duration (`getDurationAfterProcessorApplied`) and `DelayAudioProcessorChain.getMediaDuration` subtracts the inserted amount, so the sink's playback-head position maps back to the correct media time. Without this the reported position ran ahead by exactly the offset. Arithmetic in `AudioDelayClock`, tested for inverse-consistency | 5 new tests |
| 2 | Subtitle sync output-buffer flags/EOS/timestamps/seek/flush | The output-buffer wrapper is **gone**. The shift is applied to the **input** buffer time stamp and to `setPositionUs` (both through tested `SyncOffsetPolicy` helpers), so flags, end-of-stream, buffer recycling and seeking stay Media3's own. Also verified in the 1.4.1 jars that `DefaultMediaSourceFactory.setSubtitleParserFactory(SubtitleParser.Factory)` exists — recorded as the alternative path and deliberately not used, to avoid double-shifting | 2 new tests + review |
| 3 | Thumbnail cancellation/release could block the main thread; full-res allocation | `release()` detaches immediately, evicts the cache and closes the retriever on `Dispatchers.IO`; `getScaledFrameAtTime` (API 27+) decodes straight to preview size so a 4K frame is never allocated, with the old path kept for API 26 and the bitmap recycled | review + policy tests |
| 4 | Equalizer lifecycle / inaccurate failure reporting | Explicit `EqualizerStatus` (NOT_STARTED / ATTACHED / UNSUPPORTED / CONTROL_LOST / FAILED), `setControlStatusListener` for control loss, and messages derived from the real `AudioEffect` error codes (`EqualizerFailure`) | 1 test (distinct messages) |

### Added this session

- **Advanced subtitle styling** — real Media3 `SubtitleView` control:
  `setStyle(CaptionStyleCompat)`, `setFixedTextSize`, `setBottomPaddingFraction`,
  `setApplyEmbeddedStyles`, `setApplyEmbeddedFontSizes`, persisted, reachable from
  the More menu ("Subtitle style"). Embedded ASS/SSA styling keeps working when the
  file-style toggle is on.
- **Audio focus and headphone disconnection** — `setHandleAudioBecomingNoisy(true)`
  and `setWakeMode(C.WAKE_MODE_LOCAL)` on the engine; focus handling was already
  enabled through the audio attributes. These are Media3's own behaviours, not a
  custom implementation.

### Not implemented (stated plainly)

- **Background audio + MediaSessionService, notification and lock-screen controls.**
  This needs the service to own the player and the UI to talk to it through a
  `MediaController`; anything less creates two players. That is a rewrite of the
  player screen's lifecycle and every acceptance criterion is device-only. It is the
  next architectural milestone, not something to ship half-wired.
- **Playlist management improvements.** The queue currently lives in the library's
  next/previous callbacks; a real queue (reorder, shuffle, persisted order) needs a
  queue model owned across the library and the player, which is a separate
  milestone. No placeholder was added.

### Verified

- `testDebugUnitTest`: **247 tests, 0 failures** (244 → 247).
- `lintDebug`: **0 errors, 0 warnings** — 8 `UnsafeOptInUsageError` findings from the
  new `SubtitleView` calls were fixed by marking the styling object
  `@UnstableApi`, not by suppressing lint.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
  assembleRelease`: **BUILD SUCCESSFUL** (`verification/4.0-audit11-build.log`).
- APKs: debug 19,696,833 B `9026170c…`, release unsigned 13,841,062 B `5ecded9e…`,
  androidTest unchanged.
- Security review: no new dependency, no new permission, no new network or file
  access; the new code touches only the audio session, already-granted media URIs
  and SharedPreferences with fixed keys. Secret scan clean.

### Still BLOCKED

Lip-sync, thumbnail latency/memory, audible equalizer result and the visual result of
the subtitle styling need hardware. Decoder fallback and HDR remain device-only.

## Session 10 — second integration review + working features

### Integration defects fixed

| Finding | Fix | Evidence |
|---|---|---|
| Media replacement paths diverged | One `replaceMedia()` in `PlayerScreen` calls `backend.setMedia(...)` for the first load, the state-preserving retry and the manual Retry button, so the decoder reset, analytics generation and pending restore are reset by exactly one code path | `SubtitleMime` shared by all paths; compile + review |
| Analytics used `currentMediaItem`, not the event | The decoder callbacks now resolve the media id from the event's **own** timeline window (`eventTime.timeline.getWindow(eventTime.windowIndex, …).mediaItem.mediaId`) and drop the event when it is absent or does not match the generation | review + policy tests |
| A-B bounds for short/live/non-seekable media | `AbRepeatPolicy.canLoop(duration, isLive, isSeekable)`; `AbRepeatController.onMediaReady` disarms and clears on live/non-seekable/short media; marks clamp to a *known* duration; the menu item shows "not available" and is disabled | 4 new tests |
| Pending restore could be consumed by a stale timeline | `pendingRestoreMediaId` binds the parked snapshot to its media; a mismatch drops it | review + coordinator tests |

### Working features (not policy-only)

| Feature | Implementation | Verified by |
|---|---|---|
| **Platform equalizer** | `playback/PlatformEqualizer.kt` — real `android.media.audiofx.Equalizer` on the Media3 audio session (`onAudioSessionIdChanged`), effect re-created per session and released on detach/player dispose, every `AudioEffect` call guarded (it throws in normal use), curve persisted; sheet with 6 presets + 5 band sliders reachable from the More menu | compile + preset/band/mapping tests |
| **Seek-bar thumbnails** | `playback/ThumbnailExtractor.kt` — `MediaMetadataRetriever` on `Dispatchers.IO`, `ensureActive()` cancellation, byte-bounded `LruCache` (16 MB), retriever reuse/release; the scrub preview shows the frame and the `LaunchedEffect` key cancels stale extractions | policy tests + compile |
| **Subtitle sync** | `playback/SubtitleSync.kt` — Media3-compatible offset through `TextRenderer`'s `SubtitleDecoderFactory`: `ShiftingSubtitleDecoder` + `ShiftedSubtitleOutputBuffer`, installed by `SkRenderersFactory.buildTextRenderers` (both members verified against the 1.4.1 jars). Offset read live per cue; sheet from the More menu; persisted per media | compile + offset/arithmetic tests |
| **Audio sync** | `playback/AudioSync.kt` — real `DelayAudioProcessor` (`BaseAudioProcessor`) inserting a sample-exact silence prefix, installed via `DefaultAudioSink` with a custom `AudioProcessorChain`. Negative offsets are reported as unsupported, never faked | **5 JVM tests driving the production PCM path** (`AudioSyncTest`) |
| **Background audio / MediaSession** | **Not implemented** — see below | — |

### Why background playback is still the one open feature

`MediaSessionService` requires the **service to own the player** and the UI to talk
to it through a `MediaController`; otherwise two players exist. That is a rewrite of
the player screen's lifecycle — the largest structural change in 4.0 — and every
acceptance criterion (notification, audio focus, lock-screen, PiP interaction) is
device-only. Shipping it half-wired, or shipping it and calling it verified, would
break the project's own rule. It needs its own milestone with device access.
`docs/4.0_FEATURE_RESEARCH.md` §4 records the exact design and the dependency
(`androidx.media3:media3-session:1.4.1`, Apache-2.0).

### Verified

- `testDebugUnitTest`: **237 tests, 0 failures** (232 → 237).
- `lintDebug`: **0 errors, 0 warnings** (27 informational).
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-features-build.log`).
- Debug APK 19,680,449 B `fd8bb3e3…`; release unsigned 13,824,678 B `a990c77e…`;
  androidTest unchanged.

### Self-audit of this session

- The first `markA` change broke marking without a known duration; caught by the
  suite (7 failures) and fixed with "refuse only when the duration is *known* and
  too short".
- `DelayAudioProcessor.queueInput` was rewritten to emit one contiguous buffer
  (silence + samples) instead of two `replaceOutputBuffer` calls.
- `SkRenderersFactory` had a placeholder constructor from scaffolding; removed.

### Still BLOCKED

Audible equalizer result, thumbnail latency/memory, lip-sync, decoder fallback and
HDR remain device-only. Background playback: not started (structural + device).

## Session 9 — integration review fixes (1–5) + feature foundations

Branch `develop/4.0`; `main` (`2d60862`) and the 3.5 baseline remain untouched.

### The five integration findings, fixed

| # | Finding | Fix | Test |
|---|---|---|---|
| 1 | `DisposableEffect(player)` captured the original uri/media id | The listener reads `uriNow`/`mediaIdNow` (`rememberUpdatedState`), and the failure path resolves identity from `player.currentMediaItem?.mediaId`, i.e. the actual media event, so a stale failure can neither re-prepare nor relabel the next video | `theRetryBudgetIsPerVideo…` |
| 2 | Track restore ran right after the asynchronous `prepare()` | The snapshot is parked in `pendingRestore` and applied in `onTracksChanged`, when the new timeline's tracks exist. Subtitles **OFF** is a separate field (`subtitlesDisabled`), so an intentional OFF cannot become auto-selection — and a real track id always wins over the flag | `aSnapshotKeepsSubtitlesOffSeparate…` |
| 3 | Decoder status never reset; label read once | Reset on every `setMedia` and on `release`; events are dropped when `player.currentMediaItem.mediaId` is not the current generation; the UI now collects `backend.decoderStatus` (`StateFlow`) so the label reacts to real changes | policy-level (ACTIVE/AVAILABLE/UNKNOWN) |
| 4 | Retry near end / live / flapping | `startPosition(…, isLive)` never resets a live or unknown-duration stream; `RetryCoordinator` refunds the budget only after **real progress** past the failure point (3 s) and enforces a **hard ceiling of 3** automatic retries per media | `aRetryNearTheEnd…`, `reachingReadyRefunds…OnlyAfterRealProgress`, `theRetryStormCeilingHolds…` |
| 5 | A-B repeat only existed as a policy | `AbRepeatController` drives the loop from the existing position updates (same 500 ms loop), latches the seek so one loop boundary issues **exactly one** seek, clamps marks to the media duration, persists per media under a **SHA-256** key, and is reachable from the existing More menu ("A-B repeat · Set A / Set B / A-B looping"). No new control on the deck, no redesign | `AbRepeatTest` (16 cases incl. latch, bounds, duration clamp, hashed key) |

Two defects were found by self-review of this work and fixed before commit: a parked
restore could leak onto the *next* media (now cleared on media start), and an
explicit track id could be overridden by the OFF flag (now the id wins).

### Feature foundations (verified, device-free)

`docs/4.0_FEATURE_RESEARCH.md` records the practical research for subtitle sync,
audio sync, equalizer, background playback and seek thumbnails, with the concrete
Media3 findings (no subtitle/audio delay API in 1.4.1; `Equalizer` needs a live audio
session; `MediaSessionService` is the documented background pattern and needs
`media3-session` + foreground-service permissions; `MediaMetadataRetriever` is the
dependency-free thumbnail route).

Implemented and unit-tested here:

| Module | What it fixes in place | Tests |
|---|---|---|
| `playback/SyncOffset.kt` | offset clamped to ±5 s, quantised to 50 ms, `0` = off; `shiftCue`/`isCueVisible` are exactly what a subtitle-decoder wrapper needs; hashed per-media keys | 5 |
| `playback/EqualizerModel.kt` | five bands, six presets, ±12 dB clamp, "Custom" state, nearest-band mapping to real device bands, `isFlat` so a no-op effect is skipped | 4 |
| `playback/ThumbnailPolicy.kt` | stable frame grid, ≤120 frames and 16 MB, interval coarsening for long films, refusal on live timelines, hashed keys | 5 |

### Verified

- `testDebugUnitTest`: **227 tests, 0 failures** (204 → 227).
- `lintDebug`: **0 errors, 0 warnings** (24 informational).
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
  assembleRelease`: **BUILD SUCCESSFUL** (`verification/4.0-integration-build.log`).
- Debug APK 19,631,297 B `0f55e6e9…`; release unsigned 13,791,910 B `3f3c921b…`;
  androidTest unchanged 1,061,289 B. `artifacts/4.0/SHA256SUMS.txt`.

### Still BLOCKED / not started

Device-only: subtitle/audio offset application, equalizer effect on a real session,
thumbnail extraction latency and memory, A-B loop feel, decoder fallback and HDR.
Background playback + MediaSession is **not started** on purpose: it moves the player
into a service (largest lifecycle change in 4.0) and its acceptance is device-only.

## Session 8 — next safe milestone: A-B repeat policy (P4 slice)

Chosen over P2 (subtitles) and P3 (audio) **for a reason, not for convenience**:

- **P2 subtitle sync** has no supported Media3 mechanism. Media3 1.4.1 exposes no
  subtitle-timing offset, so a sync feature needs a custom `SubtitleDecoder`/
  renderer wrapper — unverifiable here and a real regression risk with no device.
  ASS/SSA rendering needs libass, i.e. an NDK/ARM64 build this container cannot
  produce or test. Both stay BLOCKED/PENDING rather than half-wired.
- **P3** needs MediaSession/audio focus work that only a device can judge.
- **P4 A-B repeat** is pure, self-contained and device-independent, so it is the
  next milestone that can be *verified* here.

### What was added

`playback/AbRepeat.kt` (production) + `AbRepeatTest` (11 cases):

- `AbRepeatState.markA/markB/clear`, `loopTarget(positionMs)`, `label()`.
- Segments shorter than 1 s are refused (a two-frame loop strobes).
- 120 ms overshoot tolerance so a seek landing a frame past B still loops.
- A new A mark clears B; backwards B is refused; negative positions clamp.
- `AbRepeatKeys` stores a segment per media id (`ab:<mediaId>`) and decodes
  malformed values to "no segment" instead of throwing.

**Not done, deliberately:** the A/B buttons and the loop seek wiring. The UI is
frozen until device verification is possible, and shipping a control that seeks on
a device nobody can test would be exactly the unverified claim this project avoids.

### Verified

- `testDebugUnitTest`: **204 tests, 0 failures** (193 → 204).
- `lintDebug`: **0 errors, 0 warnings** (24 informational).
- `BUILD SUCCESSFUL` — `verification/4.0-ab-repeat-build.log`.
- Debug APK 19,645,696 B `b2d2d13d…`; release unsigned 13,791,910 B `c55986b8…`;
  androidTest unchanged.

## Session 7 — P1e independent audit: E01–E06 fixed

Independent source review of the P1e engine layer found six defects. All six are
fixed on `develop/4.0`; the 3.5 UI stays frozen and `main` is untouched.

| ID | Finding | Fix | Regression test |
|---|---|---|---|
| E01 | `RetryWithSoftware` implied a codec choice that never happened | The action set is now `Retry`/`GiveUp` only. A retry re-prepares the same item and lets Media3 re-run decoder selection (with its own fallback enabled). `DecoderPolicy.selectionOrder()` exists as the **mechanism** for a real `MediaCodecSelector` override, and is documented as not yet wired (B-12). Nothing calls it a software fallback. | `aRetryIsAnOrdinaryMedia3Reprepare…`, `theSoftwareFallbackIsOnlyADescription…` |
| E02 | Retry captured `playing = true, speed = 1f` | Captures the real `playWhenReady`, `speed`, position, audio track id, subtitle track id and the external subtitle file, then re-applies them after the re-prepare. `RetryCoordinator` binds the budget to the media id, so a stale failure cannot hijack the next queue item. | `aRetryRestoresTheRealPlaybackState…`, `theRetryBudgetIsPerVideo…`, `reachingReadyRefunds…` |
| E03 | `selectTrack` built an unused override and hardcoded index 0 | Resolves the actual `Tracks.Group` + track index, applies `setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))`; `null` means "default audio" for audio and `setTrackTypeDisabled(TEXT, true)` for subtitles. Verified against the Media3 track-selection docs. | compile + review (framework adapter) |
| E04 | `CodecProbe` included encoders and applied one MIME's caps to all | Encoders excluded (`info.isEncoder`), one `CodecCapability` **per MIME** with that MIME's own limits and 10-bit profiles, hardware/software flags reconciled so both can never be true. Enumeration now runs off the main thread (`prefetch` on IO, `cachedOrNull()` on the UI). | `perMimeCapabilitiesAreNotConfused` |
| E05 | The label described a prediction as the active decoder | `DecoderStatus`/`DecoderStatusClassifier`: **ACTIVE** only from `AnalyticsListener.onVideoDecoderInitialized`, **AVAILABLE** for a capability prediction, **UNKNOWN** otherwise. An unknown vendor codec is not called "Hardware" on a hunch. | `theActiveDecoderIsReportedOnlyWhenTheEngineSaysSo`, `aPredictionIsNeverLabelledAsTheActiveDecoder` |
| E06 | Several failures were misclassified and some were retried pointlessly | `IO_NO_PERMISSION` → PERMISSION (not SERVER); container-unsupported → its own kind (not MALFORMED); malformed, missing file, HTTP status, read-out-of-range → **not retryable**; audio errors → AUDIO_OUTPUT (no video-decoder blame); `TIMEOUT` → retryable OTHER. The UI now shows only the predefined sentence and never raw exception text. | `permanentFailuresAreNeverRetried`, `permissionIsNotClassifiedAsAServerProblem`, `anUnsupportedContainerIsNotReportedAsADamagedFile`, `audioOutputFailuresAreTheirOwnClass…`, `everyKindHasAPredefinedSentence…` |

### Scope honesty (unchanged by these fixes)

`ui/PlayerScreen.kt` still calls the `ExoPlayer` handle directly for PlayerView
binding, track selection and position/duration reads. The engine-independent
architecture is therefore **not complete**; `Media3Backend` is used for
construction, release, failure classification and decoder reporting. Tracked as
B-11 and stated in `ARCHITECTURE.md` §3.1 — no claim of full independence.

### Verified in this session (real output)

- `testDebugUnitTest`: **193 tests, 0 failures** (P1e 189 → 193).
- `lintDebug`: **0 errors, 0 warnings** (24 informational). Four `InlinedApi`
  warnings introduced by the 10-bit profile constants were fixed with an
  `SDK >= Q` guard rather than suppressed.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
  assembleRelease`: **BUILD SUCCESSFUL** (`verification/4.0-engine-audit-build.log`).
- APKs: debug 19,614,913 B `ea08dc8c…`; release unsigned 13,791,910 B `46bf268f…`;
  androidTest 1,061,289 B (unchanged). `artifacts/4.0/SHA256SUMS.txt`.

## Session 5 — MX Player 2025 polish (this run)

Reference: the published MX Player 1.99.1 feature list and support docs
(`mx.j2inter.com/features` → decoder button on screen, "touch elapsed time text to
toggle elapsed/remaining", aspect selection, screen lock; `support.mxplayer.in`
UI folder). **No 2025 screenshot could be read in this environment and there is no
device**, so this round implements documented behaviour and the requested
structure, and claims no visual equivalence.

### What changed

| Item | Change | Test |
|---|---|---|
| M-01 elapsed/remaining toggle | `TimeLabelMode` + `formatTimeLabel()`; the time label is a 48dp-tall button | `PlaybackPolicyTest` ×2 |
| M-02 prominent play | 64dp phone / 72dp wide; medium tier threshold 264→272dp | `TransportPlanTest` (exact-fit at 272, larger tier) |
| M-03 modern track menus | `TrackPickerSheet`: bottom sheet, 48dp rows, leading icon, accent + check, footer action | inspection |
| M-04 flat controls | per-button gradients → flat translucent fills; flat accent play | inspection |
| M-05 lighter scrims | middle stops 0x99→0x66 (top) and 0xB3→0x99 (bottom); darkest stop kept | inspection |

### Preserved (approved on the user's phone last round)

- Brightness/volume gesture coalescing (`LevelGate`) — untouched.
- HUD isolation from full-player recomposition — untouched.
- Settings safe-area inset — untouched.
- Playback engine, decoder behaviour, package identity — untouched.

### Verified in this session (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (2m 51s) |
| Unit tests | **170 / 170**, 0 failures |
| Lint | 0 errors, 0 warnings (24 informational) |
| Debug APK | 19,582,087 B — `4edaf69a…` |
| Release APK (unsigned) | 13,759,142 B — `b4c1dbbd…` |

**Not claimed:** visual or runtime equivalence with MX Player. Device steps
D-53…D-56 are the acceptance checks for this round.

### Delivery

| Item | Value |
|---|---|
| Branch | `feat/mx-2025-polish` |
| Pull request | #9 → merged into `main` as `0e171e5` |
| Pre-release | `v3.5-mx-polish-rc3` — debug APK + `SHA256SUMS.txt` attached |
| Reviewer feedback | none posted before merge (polled 2×; 0 reviews, 0 comments) |

## Session 4 — real-device UI/UX remediation

Basis: the user installed the previous build on a physical phone and reported
gesture lag plus an unfamiliar control layout. Nothing in this round is a
device-measured claim; every fix below removes a cause that is visible in the
code.

### Priority 1 — gesture performance

| Finding | Cause in the code | Fix |
|---|---|---|
| G-01 brightness lag | `setBrightness` assigned `window.attributes` on **every** pointer move (a WindowManager transaction per event) | `LevelGate.shouldApplyBrightness` — apply only when the value moved by ≥ 1/255, never for non-finite input |
| G-02 volume lag | `setStreamVolume` (a Binder call into the audio service) on every move | `LevelGate.volumeIndex` quantises to the stream step; the call is issued only when the index changed |
| G-03 whole-player recomposition | `brightnessLevel`/`volumeLevel` were read in the player body, so every HUD change recomposed the entire screen | HUD state moved into `LevelHudState` read only by `LevelHudLayer`; the applied values live in plain arrays |
| G-04 HUD repaint per event | the overlay repainted for invisible sub-1 % changes | `LevelGate.shouldUpdateHud` |
| G-05 gradient in the HUD | `Brush.verticalGradient` inside the level bar repainted during gestures | solid accent fill |
| G-06 rails overlapping the HUD | rails and the brightness HUD share the screen edges | rails step aside while a gesture is active |

### Priority 2 — MX-inspired layout

Top: back · filename · decoder chip · audio tracks · subtitles · more.
Left rail: lock. Right rail: aspect · orientation · fullscreen.
Bottom: timeline, current/duration, previous · rewind · play/pause · forward · next.

`TransportLayout.plan()` now produces the five-control row (48/56dp on phones,
52/64dp from 456dp), and `planChrome()` decides whether the rails fit
(height ≥ 220dp). Every rail action stays reachable from the More menu when the
rails are hidden, so no capability is lost. Still exactly one Play/Pause.

### Priority 3 — library visual defects

- Settings sheet keeps its title below the status bar (`statusBars` inset).
- Settings cards tightened (radius 16→14, padding 14/12→12/10, section gaps smaller).
- Library header title/subtitle can no longer push the actions: they take the
  remaining width and ellipsise with `softWrap = false`.
- Video titles 14→15sp with a 20sp line height; metadata may wrap to two lines.

### Verified in this session (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (4m 07s) |
| Unit tests | **170 / 170**, 0 failures (was 157) |
| Lint | 0 errors, 0 warnings (24 informational) |
| Debug APK | 19,582,087 B — `ad3ad074…` |
| Release APK (unsigned) | 13,759,142 B — `267f8762…` |

**Not claimed:** that the lag is fixed. Only the user's phone can confirm the
feel; the reasoning is in the commit message and the manifest.

### Delivery

| Item | Value |
|---|---|
| Branch | `feat/device-feedback` |
| Pull request | #8 → merged into `main` as `ff55d19` |
| Pre-release | `v3.5-device-feedback-rc2` — debug APK + `SHA256SUMS.txt` attached for phone testing |
| Reviewer feedback | none posted before merge (polled 3× over 45 s; 0 reviews, 0 comments) |
| Device steps for this round | `DEVICE_ACCEPTANCE_CHECKLIST.md` D-48…D-53 |

## Session 3 — GitHub-issue driven round 6

Autonomous continuation. Engineering channel: GitHub issues on
`officialfoneerp-tech/SK_Player`, one branch (`fix/audit-round-6`), one pull
request.

| Issue | Fix | Status |
|---|---|---|
| #1 | Queue window on encode + tolerant decode (501+ items no longer lose the session) | fixed, 5 tests |
| #2 | `startPositionFor` / `playWhenReadyFor`: a restored 0 and a restored paused state are authoritative | fixed, 6 tests |
| #3 | `SessionRestore.mayClearStored`: only the exact probed payload may be deleted | fixed, 1 test |
| #5 | `UriSafety.safeLabel` for `DISPLAY_NAME` and `Format.label` | fixed, 3 tests |
| #6 | `SessionWriter`: off-thread, latest-write-wins, synchronous flush on stop/save | fixed, 6 tests |
| #4 | `verification/VERIFICATION_MANIFEST.md` + totals reconciled to 197 / 73 / 1 | fixed |

### Outcome

| Item | Value |
|---|---|
| Issues | #1–#6 opened, all closed with evidence |
| Pull request | #7 (`fix/audit-round-6`) → merged into `main` as `e8c7476` |
| Round-7 self-review | 3 further defects found and fixed before merge (empty-session encode, window-only equality in the clear rule, check-and-store race in the writer) |
| Reviewer feedback | none posted before merge (polled 3× over 60 s; 0 reviews, 0 comments) |

### Verified in this session (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (2m 9s) |
| Unit tests | **170 / 170**, 0 failures, 0 errors, 0 skipped (9 classes) |
| Lint | **0 errors, 0 warnings** (24 informational) |
| Debug APK | 19,582,087 B — `9c1f0496…2d020` |
| Release APK (unsigned) | 13,759,142 B — `0fe1154e…79e8a` |
| androidTest APK | 1,061,289 B — `2c5c127b…8cdc1` |
| Manifest | `verification/VERIFICATION_MANIFEST.md` (commit, build, tests, lint, hashes) |

### Files changed in this session

| File | Change |
|---|---|
| `data/PlaybackSession.kt` | windowed `encode()`, tolerant `decode()`, `SessionRestore.mayClearStored` |
| `data/SessionWriter.kt` | **new** — off-thread writer with generation guard |
| `data/SessionStore.kt` | implements `SessionSink` |
| `data/UriSafety.kt` | `safeLabel()` |
| `ui/PlaybackPolicy.kt` | `startPositionFor()`, `playWhenReadyFor()` |
| `ui/PlayerScreen.kt` | uses both, `safeLabel` for title and track labels |
| `MainActivity.kt` | `SessionWriter` wiring, compare-and-clear restore path |
| tests | `SessionWriterTest` (new, 6), `PlaybackSessionTest` (+6), `PlaybackPolicyTest` (+6), `DataPolicyTest` (+3) |
| docs | audit round 6, security S-20, test matrix, checklist totals, final report, release notes, new verification manifest |

### Blockers (unchanged)

1. No device/emulator → **73** device-only checklist items BLOCKED.
2. BUG18: no 3.4 key; debug keys are per machine → no in-place upgrade.
3. No release keystore → release APK unsigned.
4. No CVE scanner / offline advisory DB (P4-087).

### Exact next action

```bash
adb install -r artifacts/SK-Player-3.5-debug.apk   # uninstall any earlier build first
# then DEVICE_ACCEPTANCE_CHECKLIST.md D-01 … D-55
```

## Session 2 — release candidate

- Authorisation: unattended continuation after a session reset (up to 8 h).
- Baseline: the stability snapshot (`SK_PLAYER_3.5_STABILITY.zip`, 94 tests).
- Current stage: **release candidate delivered**; production gate still BLOCKED
  on device verification, a release keystore and a dependency scan.

### What this run did

| Step | Result |
|---|---|
| Context recovery | All markdown, `verification/`, sources, tests, artefacts inspected; prior PASS claims re-checked against code |
| Task A — credential protection (R10) | `UriSafety` rewritten; 12 new adversarial tests |
| Task B — session restoration (R11) | `SessionSummary` + merge + subtitle restore; 9 new tests |
| Adversarial audit round 5 | 9 further defects found and fixed (S-14…S-18, U-01, U-02, L-01, L-02) |
| Second review pass | No new actionable defect in the verifiable code paths |
| Full verification | Clean build, 134/134 tests, lint 0/0, debug + androidTest + unsigned release APKs, integrity, checksums |
| Deliverables | `SK_PLAYER_3.5_RELEASE_CANDIDATE.zip` (120 files), `artifacts/*` + `SHA256SUMS.txt`, `DELIVERY_SHA256.txt`, `DEVICE_ACCEPTANCE_CHECKLIST.md`, updated audit docs |

The archive's own SHA-256 is published beside it as
`SK_PLAYER_3.5_RELEASE_CANDIDATE.zip.sha256` (a file cannot contain its own hash).
Inside the archive the APKs verify with `sha256sum -c artifacts/SHA256SUMS.txt`.

### Verified in this run (real output)

| Check | Result |
|---|---|
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (7m 17s, 123 tasks) |
| Unit tests | **134 / 134 passed**, 0 failures, 0 errors, 0 skipped |
| Lint | **0 errors, 0 warnings** (24 informational) |
| Debug APK | 19,582,087 B — `d2645f96…48f1` |
| Release APK (unsigned) | 13,759,142 B — `482f7888…e563` |
| androidTest APK | 1,061,289 B — `2c5c127b…cdc1` |
| APK metadata | `com.skplayer.app` 3.5 (25), minSdk 26, target 34 |
| Signing | debug cert `044a7cd3…90c2`, v2 scheme (per-machine debug key) |
| Integrity | `unzip -t` clean for all three APKs |

### Files changed in this run

| File | Change |
|---|---|
| `data/UriSafety.kt` | **new file**; scheme/host/port/path-only diagnostics, shape-based redaction |
| `data/HistoryKeys.kt` | `UriSafety` moved out; hashing unchanged |
| `data/PlaybackSession.kt` | `SessionSummary` (compact Bundle payload) + `merge` |
| `MainActivity.kt` | summary in the instance state, durable merge, subtitle restore, late-restore guard, English permission copy |
| `ui/PlayerScreen.kt` | `restoreSubtitleUri`, `rememberUpdatedState(inPip)`, gesture maths through `PlayerMath`, per-video banner/tap reset |
| `ui/PlayerMath.kt` | non-finite guards on brightness/volume/zoom/pan/seek |
| `ui/LibraryScreen.kt` | clearing history clears the durable session |
| `data/VideoRepository.kt` | a failed provider query raises instead of reporting an empty library |
| `ScreenshotStore.kt` | millisecond names, no orphan `IS_PENDING` row |
| `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` | `sk_session` excluded |
| tests | `DataPolicyTest` (+14), `PlaybackSessionTest` (+9), `PlayerMathTest` (+2) |
| docs | audit, security, test matrix, checklist, performance, release notes, final report, new device checklist |

### Blockers (unchanged)

1. No device/emulator → 73 device-only checklist items BLOCKED.
2. BUG18: no 3.4 key; debug keys are per machine, so no in-place upgrade.
3. No release keystore → release APK unsigned.
4. No CVE scanner / offline advisory DB (P4-087).
5. ~~Not a Git repository~~ — **resolved**: `main` @ `4c6b43d`, public remote `github.com/officialfoneerp-tech/sk-player`.

### Exact next action

```bash
adb install -r artifacts/SK-Player-3.5-debug.apk   # uninstall any earlier build first
# then work through DEVICE_ACCEPTANCE_CHECKLIST.md D-01 … D-53
```


## Session

- Authorisation: unattended overnight engineering run (up to 8h)
- Start: 2026-12-01 (UTC)
- Current stage: **ALL STAGES CLOSED** (1–6 done, 7 gated by design)
- Baseline: SK Player 3.5, 80 tests, lint 0/0, 196 PASS / 74 BLOCKED / 1 N/A

## Stage status

| Stage | Scope | Status |
|---|---|---|
| 1 | R01–R09 remediation + regression tests | **DONE** |
| 2 | Fresh 13-layer/271-item audit rounds | **DONE** — 4 rounds, 16 new findings, 2 clean passes |
| 3 | Full verification + SK_PLAYER_3.5_STABILITY.zip | **DONE** |
| 4 | Professional 4.0 research + master plan | **DONE** (docs) |
| 5 | Open-source reuse audit | **DONE** (live repo data) |
| 6 | 4.0 architecture, ADR, UI/UX spec | **DONE** (docs) |
| 7 | Professional implementation gate | **BLOCKED by design** — stability gate not satisfied (no device, no signing key) |
| 8 | Continuous QA | **DONE** — see audit rounds |

## Stage 1 — R01–R09 (all DONE)

| ID | Fix | Test |
|---|---|---|
| R01 | migration merges stored keys, keeps unresolved names, clears only when resolved | `DataPolicyTest` ×3 |
| R02 | header/cookie/bearer/assignment/fragment/scheme-less redaction + credential warning | `DataPolicyTest` ×4 (8 total sanitising cases) |
| R03 | durable completed marker, no resume into credits | resume policy tests |
| R04 | listener reads current media id (`rememberUpdatedState`) | code evidence |
| R05 | transport menu state hoisted into the auto-hide policy | `shouldAutoHide` tests |
| R06 | 2D double-tap distance validation | `doubleTapRejectsAVerticalJumpInsideTheSameZone` |
| R07 | `PlaybackSession` + activity-level selection saved/restored | `PlaybackSessionTest` ×4 |
| R08 | refresh failure snackbar with working Retry | code evidence |
| R09 | deck sized from actual available width (`BoxWithConstraints`) | `TransportPlanTest` ×8 |

## Stage 2 — audit rounds

| Round | Perspective | Findings | Fixed |
|---|---|---|---|
| 1 | independent reviewer (R-series) | 9 | 9 |
| 2 | QA automation / edge cases | 4 (menu auto-hide, banner state, external Back, O(n²) folder names) | 4 |
| 3 | data/privacy engineer | 3 (unbounded history, pending MediaStore rows, hash formatting) | 3 |
| 4 | UX/accessibility | 1 (content-URI numeric title) | 1 |
| Final pass A | release engineer | 0 new actionable | — |
| Final pass B | independent reviewer | 0 new actionable | — |

Total findings across the whole 3.5 program: **56** (22 + 18 + 9 + 7 + 0 + 0).
55 fixed, 1 documented/blocked (BUG18).

## Stage 3 — verification (final)

| Check | Command | Result |
|---|---|---|
| Clean build + all tasks | `./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease` | BUILD SUCCESSFUL (1m 28s) |
| Unit tests | `testDebugUnitTest` | **94 tests, 0 failures, 0 skipped** (8 classes) |
| Lint | `lintDebug` | **0 errors, 0 warnings** |
| Debug APK | `assembleDebug` | 19,532,883 B |
| Release APK | `assembleRelease` | 13,726,322 B, unsigned |
| Instrumentation APK | `assembleDebugAndroidTest` | 1,061,289 B, 2 Compose tests compiled |
| APK metadata | `aapt2 dump badging` | com.skplayer.app 3.5 (25), minSdk 26, target 34 |
| Archive integrity | `unzip -t` | no errors |
| Signing | `apksigner verify` | debug cert `536bd0ae…9e71` (BUG18 mismatch documented) |
| Checksums | `sha256sum` | `artifacts/SHA256SUMS.txt` |

Checklist: **196 PASS / 74 BLOCKED / 1 N/A** (271 items) — statuses unchanged;
12 evidence entries corrected, R-findings folded into their items.

## Files changed in this run

| File | Change |
|---|---|
| `ui/TransportPlan.kt` | available-width tiers, 48dp targets |
| `ui/PlayerMath.kt` | 2D `doubleTapZone`, `isTapCandidate` (kept) |
| `ui/PlaybackPolicy.kt` | `shouldAutoHide`, `showsCentrePlay` (kept) |
| `ui/PlayerScreen.kt` | transport menu state, per-URI banner, completion marker, current-media identity, available-width deck, session title, checkpoint, 48dp controls |
| `ui/LibraryScreen.kt` | O(n) folder naming, refresh Retry snackbar (from previous round, retained) |
| `data/HistoryKeys.kt` | header/assignment/fragment redaction, fast hex |
| `data/PlaybackHistory.kt` | completed markers, retention, prune |
| `data/PlaybackSession.kt` | **new** session serialisation |
| `data/FolderIdentity.kt` | migration plan with unresolved tracking |
| `data/VideoRepository.kt` | IS_PENDING filter, history pruning |
| `MainActivity.kt` | session save/restore, external Back behaviour, sanitised stream title |
| `ui/NetworkStreamScreen.kt` | credential warning card |
| tests | `TransportPlanTest` (8), `PlaybackSessionTest` (4), +11 cases in existing suites |
| docs | audit/checklist/test matrix/perf/security/final/notes + 4.0 set |

## Blockers (unchanged, honestly preserved)

1. No emulator or physical device → all 74 BLOCKED items (gesture feel, PiP,
   TalkBack, media formats, performance, install/upgrade) stay BLOCKED.
2. BUG18 signing mismatch (3.4 key unavailable) → no in-place upgrade; no key
   created or replaced.
3. No release keystore → release APK unsigned (not installable).
4. No dependency CVE scanner / advisory DB offline.
5. Not a Git repository → no diff/commit reference.
6. compileSdk 34 only → targetSdk 34.

## Exact next command (after hardware is available)

```bash
adb install -r artifacts/SK-Player-3.5-debug.apk   # clean install until BUG18 is resolved
# then run docs/TEST_MATRIX.md §5–§6 and record docs/DEVICE_CODEC_RESULTS.md
```

## Stage 4–6 deliverables

`docs/OPEN_SOURCE_REUSE_AUDIT.md`, `docs/LICENSE_COMPATIBILITY.md`,
`docs/PLAYBACK_ENGINE_COMPARISON.md`, `docs/CODEC_COMPATIBILITY_MATRIX.md`,
`docs/SK_PLAYER_4.0_MASTER_PLAN.md`, `docs/SK_PLAYER_4.0_ARCHITECTURE.md`,
`docs/SK_PLAYER_4.0_CHECKLIST.md`, `docs/ADR_PLAYBACK_ENGINE.md`,
`docs/PROFESSIONAL_UI_UX_SPEC.md`, root `SK_PLAYER_4.0_MASTER_PLAN.md`.

## Stage 8 — final packaging

| Artefact | Size | SHA-256 |
|---|---|---|
| `SK_PLAYER_3.5_STABILITY.zip` | 170 entries | recorded in `DELIVERY_SHA256.txt` (the archive contains this file's siblings, so its own hash cannot live inside it) |
| `SK-Player-3.5-debug.apk` | 19,532,883 B | `11d2a7818bfef5e204a0020da2966f3b9bd01e3344a2d0c6e43cc027b66ee04d` |
| `SK-Player-3.5-release-unsigned.apk` | 13,726,322 B | `96b1ccf314a0a90161d5f5954144a97fa518419e41a9bd4ed4e9a1329e11858b` |

Archive checks: `unzip -t` clean, internal `sha256sum -c` OK, no build outputs,
no keystores, no `local.properties`; only the documented `password=` regex/test
fixture matches the secret scan.

Final report: `OVERNIGHT_FINAL_REPORT.md`.

## Stage 7 decision

The stability gate is **not** satisfied (device verification and signing are
blocked). Per the authorisation rules: no experimental code is added to 3.5 and
the professional implementation does not start. The 3.5 stability snapshot is
kept isolated in `SK_PLAYER_3.5_STABILITY.zip`.

## 4.2 overnight · playback
Resumed 8c967fa on develop/4.2. Replaced stereo placeholder with PCM16 stereo mixing in the existing delay processor. Default original. Regression pending.

### Playback audit
Fixed Audio → Synchronization routing to subtitle timing. Scoped stereo selection to the engine. Both isolated JUnit mixer tests passed, including direct native buffers and an incomplete trailing frame. Qwen2.5-Coder 0.5B Instruct reviewed the mixer locally. Its byte order and start-offset concerns were checked against the Media3 native output and the zero or exact silence-prefix offset. Swap intentionally exchanges the channels. No additional defect confirmed. Device listening remains BLOCKED.

### Phase 1 regression
Release and preview each passed 406 tests with zero skips after restoring the delay processor trailing-lambda API. Includes live mode change after silence insertion.

### Unified Premium
Reused 4.1 SKU skplayer_ad_free_lifetime, policy and Keystore cache from 65ad6aa. Added Play Billing inventory, price, restore and acknowledgement, settings and four themes. No ad SDK added. BLOCKED on Play public key, catalog price and account tests.

Phase 2 release regression passed 451 tests, zero skips. Local Qwen review returned commentary without a verified security finding. Live Play tests remain BLOCKED.

### Advanced tools
Added swipe and hold controls, three user EQ slots, per-video speed/aspect/stereo profiles keyed by URI hash, player diagnostics, bounded cache size and clearing, and an emerald launcher alias. Added signature tamper tests and opt-in host renders. Free playback review used Qwen locally. Release, preview and render validation pending.

### Integrated regression
Release and preview each passed 456 JVM tests, no skips, including signature, profile, EQ, mixer, cache, restoration policy and theme fallback checks. R8, lint and renders pending.

### First release lint pass
481 errors (475 Media3 opt-in usages and six API guards), 33 warnings. Replaced the superseded build after JVM tests passed. Added explicit Media3 opt-ins, Android 10 and 11 file-consent checks and Android 13 permission checks. Revalidation pending.

### UI review
18 Android 14 Robolectric native screenshots produced. Aligned theme cards and separated Premium/Appearance icons. Updated outdated purchase and privacy copy after review. Hosted policy and Play disclosures remain owner-controlled.

### Release lint and full regression
Lint passed with 0 errors and 31 warnings. Debug, preview and release each passed 456 tests with zero skips. Started optimized release packaging without signing.

### Manifest audit
Found a misplaced MediaSessionService filter in the first launcher alias edit. Superseded packaging canceled. Restored service discovery, moved MAIN/LAUNCHER to both aliases and added a check that rejects the prior merged output. Rebuild required.

Corrected source and all three generated manifests pass the launcher and Media3 service regression check. Release also passes billing permission, no advertising ID permission, and non-debuggable checks. JVM task inputs are unchanged.

### Optimized release and screenshots
APK and AAB built unsigned. Bundletool validation, packaged AAB manifest, APK zip alignment, native allowlist and 16 KiB checks passed. Refreshed 18 native host screenshots after disclosure edits.

### Morning handover
Two native rendering tests and one additional offline application startup/restore test passed. See docs/4.2/MORNING_HANDOVER.md for artifact hashes, independent review limits, billing setup and remaining device checks. All deliverables saved in /workspace/overnight. No signing or publication.

### Complete engineering audit & fix campaign (`reconcile/4.2-ta-fixes`, PR #12)
Reconciled `01dbab4` with `5822e2d` (TA-01/04/05/06/12/13/14/15) and resolved all confirmed audit findings: Android 8+ `Player4NotificationService` foreground-service race & `peek()`-only `onCreate()`, serialized `applyStreamCacheLimit()` + `StreamBoostCache` generation invalidation, `Player4Activity.onNewIntent()`/`recreateForPrefs` adopt-only intent-loss bug (caught live by `emulator-qa` on `bg:on`), `Player4Activity.onStart()` palette refresh, PiP overlay hiding, unified `TransportLayout` (`>= 48 dp` controls down to `320 dp`), buffering spinner + `adopt()` sync, HUD/toast insets, live scrub clock/thumb, `SeekBarAccessibility`, AMOLED preview Light-tap fix, and CI/emulator QA hardening. Verified: Preview & Release unit tests **466/466 PASS** each, `lintRelease` **0 errors / 28 warnings**, Preview/Release APK & AAB PASS, `check_42_manifest.py` 3/3 PASS, GitHub Actions CI run `52272592122` (x86_64 `-PrenderQa` 18 renders + 16 KB alignment + KVM Android 14 `emulator-qa` incl. sidecar `.srt` and `bg:on`/`bg:off`) **100% PASS**. Physical-device, Play Billing sandbox (`SK_PLAY_PUBLIC_KEY`), and production-signed `3.5.2 → 4.2` upgrade remain owner-BLOCKED. See `docs/4.2/TRACEABILITY_AUDIT.md`.
