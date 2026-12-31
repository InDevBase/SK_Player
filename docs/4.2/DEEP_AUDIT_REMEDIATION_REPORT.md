# SK Player 4.2 — Deep Audit Remediation & Final Engineering Quality Gate Report

**Branch:** `design/4.2-ux-sprint`  
**Baseline Commit:** `ea18606159ead6c922e32428d216d182377f546c`  
**Verified Code Commit:** `4cc5732783624fd3d7bb890bdde2918e192baf14` (code changes in `a8565c3973d7503c7b8fb25c14138004532a10b7`, QA harness hardening in `4cc5732783624fd3d7bb890bdde2918e192baf14`)  
**CircleCI Verification:** Pipeline **#14** — `job #25 (build-and-unit-test)`: **PASS**, `job #26 (emulator-qa)`: **PASS (222/222 PASS, 0 FAIL, 32 screenshots, 0 FATAL/FGS/CacheException across 61,730 logcat lines)**  
**Android 11 Real-UI E2E:** `tools/real_ui_e2e_42.sh` on `localhost:5555` (`1080×1920 @ 420 dpi` + compact `360 dp`/`640 dp` + tablet `1280 dp`): **56/56 PASS, 0 FAIL**

---

## 1. Finding-by-Finding Root-Cause Analysis & Exact Changes

### `P1-01` — Responsive UI Alignment (Eliminating Overlap & Preserving Dead-Center Play/Pause)
- **Root Cause:** `ApprovedBottomControlsRow` previously gated single-row vs two-row layout on a coarse heuristic (`landscape && screenWidthDp >= 560`) using raw `screenWidthDp` instead of actual usable inner width after deck padding, display cutouts, and system insets. Inside a `Box` with `Alignment.Center` transport (`252 dp`) and `Alignment.CenterEnd` right utility cluster (`144 dp`), any usable width below `252 + 2×144 + 2×12 = 564 dp` (such as a `640 dp` landscape phone with a `44 dp` display cutout and `52 dp` dock/edge padding) caused `Next` to collide with `Rotate`.
- **Architectural Fix:**
  - Added pure, JVM-verified `PlayerChromeLayoutPolicy` & `BottomControlsLayoutPlan` in `app/src/main/java/com/skplayer/app/ui/player4/PlayerCustomization.kt` (L121–248) computing exact non-overlapping width from actual usable width (`usableW >= transportW + 2 * max(leftW, rightW) + 2 * 12 dp`) and `fontScale` **without** shrinking icons or touch targets below `48 dp`.
  - Wrapped `ApprovedTopBarContent` and `ApprovedBottomControlsRow` in `BoxWithConstraints` in `app/src/main/java/com/skplayer/app/ui/player4/PlayerChromeShared.kt` (L232–785) so all three Player Styles (`Power`, `Modern`, `Minimal`) adapt smoothly between single-row and two-row layouts using actual post-inset usable width and `LocalDensity.current.fontScale`.
  - Added `configuration.screenWidthDp` and `density.fontScale` to `hitRegistry.clear()` invalidation keys in `app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt` (L247–259).
- **Verification:** Exhaustive JVM proof across all `128` visibility combinations × `2` positions × `12` widths (`300..1280 dp`) × `4` font scales (`1.0×..1.5×`) in `DeepAuditRemediationTest.kt` + live visual inspection of `360 dp` compact portrait, `640 dp` compact landscape, `1280 dp` tablet, `1.35×` font scale landscape/portrait, and Android 14 CI #14 screenshots across all 3 styles.

### `P1-02` — Truthful Volume Boost State (Single Authoritative Read-Back)
- **Root Cause:** `Player4State.setVolumePercent()` previously assigned `volumePercent = clamped` blindly without verifying that `LoudnessEnhancer` actually applied the requested gain, and `onVolume()` wrote `hudVolumePercent = targetPercent` before confirming platform effect read-back. If `LoudnessEnhancer` failed, clamped partially, rejected gain silently, or lost audio-effect control, the HUD could falsely display `200%`.
- **Architectural Fix:**
  - Introduced `BoostEffectAdapter` & `PlatformBoostEffectAdapter` (with `setControlStatusListener` for `CONTROL_LOST` and confirmed platform read-back) in `app/src/main/java/com/skplayer/app/ui/player4/AudioEnhance.kt` (L19–285).
  - Updated `AudioEnhance.applyBoostDb(db): Float` to return strictly confirmed read-back dB, reset cleanly to `0f` / `boostAvailable = false` on runtime exceptions or control loss, and attach cleanly at `0 dB` on every audio session change.
  - Refactored `Player4State.kt` (L680–845) around one authoritative `recomputeAuthoritativeVolumePercent()` derived strictly from live `STREAM_MUSIC` + confirmed `audioFx.boostDb`, subscribed via `audioFx.onStateChanged`, keeping gestures and hardware volume keys synchronized.
  - Exposed `boostAvail=` and `route=` telemetry in `DebugBridge.kt` (L190).
- **Verification:** Deterministic failure-injection tests in `DeepAuditRemediationTest.kt` (`FakeBoostAdapter`: attach failure, runtime throw, partial platform clamping `+3.0 dB` -> `150%`, silent `0 mB` rejection -> `100%`, session switch reset, control loss) + Android 14 CI #14 + Android 11 real-UI `170%` chip tap (`volPct=170, boostDb=4.2`).

### `P1-03` — Fail-Closed Audio Output Safety & Honest Gain-Cap Copy
- **Root Cause:** `VolumeBoostPolicy.hasExternalHearingDevice()` previously defaulted to `false` on exceptions or unknown/empty output queries (failing open), did not query API 33+ active routed media devices (`getAudioDevicesForAttributes(USAGE_MEDIA)`), and UI copy risked implying DSP clipping protection rather than a bounded `+6 dB` gain cap.
- **Architectural Fix:**
  - Added fail-closed `AudioRouteSafety` (`SAFE_BUILTIN_SPEAKER`, `UNSAFE_EXTERNAL_DEVICE`, `UNSAFE_UNKNOWN_ROUTE`) and `VolumeBoostPolicy.evaluateDeviceTypes()` / `evaluateOutputRoute()` in `AudioEnhance.kt` (L290–465). Null, empty, exception, or unknown routes strictly fail closed; wired, USB, Bluetooth (A2DP/SCO/BLE/Broadcast), hearing-aid, HDMI/eARC, line-out, dock, and active non-speaker communication routes block software amplification immediately.
  - Added `ACTION_AUDIO_BECOMING_NOISY` receiver and PiP transition safety refresh in `Player4Activity.kt` (L568–610) and process-lifetime guards in `PlaybackEngineHolder.kt` (L133–175).
  - Updated `Dialogs.kt` (`AdvancedAudioDialog` & `SoundBoostDialog`) and `AudioEnhance.kt` comments to state honestly that Volume Boost uses a bounded `+6 dB` gain cap without a DSP dynamic-range limiter.
- **Verification:** Unit tests across null/empty/unknown/external/API 33+ routed media/communication-mode cases in `DeepAuditRemediationTest.kt` + live `route=SAFE_BUILTIN_SPEAKER` assertions on Android 14 CI #14 and Android 11. Physical headphone/Bluetooth acoustic verification remains honestly marked **BLOCKED** pending physical device hardware.

### `P2-04` — Background Playback & Volume Boost Single Pipeline
- **Root Cause:** `PlaybackEngineHolder` owned `PlatformEqualizer` but no `LoudnessEnhancer`, causing `Player4Activity` to call `audioFx.markExternal()` and disable Volume Boost whenever Background Audio (`owner=process`) was active, while unregistering `AudioDeviceCallback` in `Player4Activity.onStop()`.
- **Architectural Fix:**
  - Added ONE process-owned `val audioEnhance = AudioEnhance(attachEqualizer = false)` alongside `PlatformEqualizer` in `app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt` (L88–180, released in `release()`), guaranteeing zero competing `Equalizer` or `LoudnessEnhancer` instances on the same audio session, plus process-scoped `AudioDeviceCallback` and `ACTION_AUDIO_BECOMING_NOISY` safety guards active throughout background audio and PiP.
  - Wired `sharedAudioFx = holder?.audioEnhance` into `Player4State` from `Player4Activity.kt` (L345–365), removing `externalAudioFx` / `markExternal()`, and updated `Dialogs.kt` to clearly report background-managed Equalizer state.
- **Verification:** `DeepAuditRemediationTest.backgroundAudioEnhanceNeverCreatesCompetingEqualizer` + CircleCI Pipeline #14 Android 14 `emulator-qa` Section 7 (`bg:on` -> `owner=process`, `boostAvail=true`, `route=SAFE_BUILTIN_SPEAKER`, `vboost:175` -> `volPct=175`, `vboost:reset` -> `boostDb=0.0`, `bg:off` -> seamless return to `owner=screen`).

### `P2-05` — Non-Destructive, Idempotent Legacy Settings Migration
- **Root Cause:** `Player4Prefs` defaulted `custom_show_seek_buttons` to `true` without migrating explicitly saved legacy `landscape_seek_buttons` values (and existing users already had `legacy_settings_migrated_v1 = true`, skipping the older migration block).
- **Architectural Fix:**
  - Added dedicated `MIGRATED_CUSTOMIZATION_FLAG = "legacy_customization_migrated_v1"`, pure `LegacySettingsMigration.resolveInitialShowSeekButtons()`, and non-destructive, idempotent `migrateLegacyCustomizationOnce()` in `app/src/main/java/com/skplayer/app/ui/player4/Player4Prefs.kt` (L46–170).
  - Explicitly saved `landscape_seek_buttons` (`false` or `true`) is preserved into `custom_show_seek_buttons`; fresh installs without the legacy key still default to `true`; legacy keys and unrelated settings, history, audio selections, and Premium ownership are never modified or deleted.
- **Verification:** Pure matrix unit tests in `DeepAuditRemediationTest.kt` + real Robolectric `SharedPreferences` end-to-end migration test in `tools/render/PremiumHostTest.kt` (run inside CircleCI `job #25`).

### `P2-06` — Genuine Real-UI Regression Coverage
- **Root Cause:** Prior emulator automation relied heavily on debug broadcast commands for dialog navigation and customization switches.
- **Architectural Fix:**
  - Built `tools/real_ui_e2e_42.sh` driving the live Preview APK exclusively through `uiautomator dump` + `adb shell input tap` / `swipe` across Main Settings (`Appearance`, `Player customization` switches + cold-restart persistence + `Reset to default`, `Playback`, `SK Player Premium`, `Preview Build Premium Feature Tester`) and `Player4Activity` (Audio, Advanced Audio + live `170%` Volume Boost toggle, Subtitles, Advanced Subtitles, Decoder, Playlist, Player Settings, Advanced Settings, in-player Customization Center/Bottom, `1.35×` font scale landscape & portrait, Premium Modern Pause/Play, Cinematic Minimal Pause/Play, and safe fallback to Professional Power). Debug commands are restricted to read-only `report` / `hold` / `loop:ONE` diagnostics.
- **Verification:** **56/56 PASS** on Android 11 (`localhost:5555`) with `13` rendered UI screenshots individually inspected, plus **222/222 PASS** on CircleCI Android 14 KVM `emulator-qa`.

---

## 2. Issues Encountered & Resolved During Fix–Test–Repeat

1. **JVM Unit Test Failure (`DeepAuditRemediationTest.kt:168`):** First local unit test run hit `509/510` due to unguarded `android.util.Log.i(...)` inside `AudioEnhance.attach` failure branch under Preview (`BuildConfig.DEBUG == true`). Fixed with `runCatching { Log.i(...) }` in `AudioEnhance.kt` (also guarding `SKEQ` log behind `BuildConfig.DEBUG`); rerun passed **510/510 Preview** and **510/510 Release**.
2. **Android 12–14 Audio Route Refinement:** Caught pre-CI that Android 12–14 `getCommunicationDevice()` can return idle `TYPE_BUILTIN_EARPIECE` in `MODE_NORMAL`, and virtual audio HALs expose dormant `AUDIO_DEVICE_OUT_REMOTE_SUBMIX`. Added API 33+ `AudioManager.getAudioDevicesForAttributes(USAGE_MEDIA)` check + `AudioManager.mode != MODE_NORMAL` guard so built-in speaker works accurately on API 26–36 while failing closed on active non-speaker routes and all external outputs.
3. **CircleCI Pipeline #13 `job #24` Failure (`emulator_qa_42.sh` Section 4):** `SK42_Clip1` (`120s`) reached `119.3s` EOF mid-swipe and auto-advanced to landscape `Clip2`, causing portrait volume-UP swipe coordinates to fire off-screen. Fixed by rewinding `Clip1` to `10s` before Section 4 surface swipes (`4cc5732`); CircleCI Pipeline #14 passed **222/222**.
4. **Android 11 Real-UI Harness Refinements (`real_ui_e2e_42.sh`):** Fixed heredoc stdin collision, dynamic screen scroll, portrait reset between runs, `loop:ONE` to prevent short demo clip transitions mid-dump, and `tap_expect` post-`uiautomator` settle handling; full suite passed **56/56**.

---

## 3. Verification Matrix (PASS / FAIL / PARTIAL / BLOCKED)

| Area | Evidence | Status |
|---|---|---|
| Preview & Release JVM unit tests | `510/510` Preview, `510/510` Release (local + CircleCI #14 `job #25`) | **PASS** |
| Release Lint | `:app:lintRelease` — `0 errors, 38 warnings` (CircleCI #14 `job #25`) | **PASS** |
| Robolectric renders & host tests | `PremiumRenderTest` (`22` PNGs) + `PremiumHostTest` (incl. `P2-05` migration) | **PASS** |
| Release security & DEX hygiene | `tools/check_release_security.py`: `0` debug/entitlement symbols in Release DEX | **PASS** |
| 16 KB ELF, native allow-list, zipalign, manifests | `check_16kb.py`, `check_no_experimental_native.py`, `zipalign -c -P 16 4`, `check_42_manifest.py` | **PASS** |
| Android 14 (API 34) KVM Emulator QA | CircleCI #14 `job #26`: `222/222 PASS`, `0 FAIL`, `32` PNGs, `0` FATAL across `61,730` lines | **PASS** |
| Android 11 Real-UI E2E (`P2-06`) | `tools/real_ui_e2e_42.sh`: `56/56 PASS`, `13` UI PNGs + `3` compact/tablet PNGs | **PASS** |
| Responsive layout (`360 dp`, `640 dp`, `1280 dp`, `1.35×` font) | Exhaustive JVM + Android 14 & Android 11 individually inspected screenshots | **PASS** |
| Volume Boost (`0–200%`), failure injection, background `owner=process` | `DeepAuditRemediationTest` + CI #14 Section 4.55 & 7 + Android 11 real UI `170%` tap | **PASS** |
| Live same-PID entitlement revocation & preview isolation | CI #14 `job #26` (`PID 8025` same-process fallback to Power, Tamil/1.5×/pos/queue preserved) | **PASS** |
| Physical headphone / Bluetooth / USB-C / BLE acoustic & route hardware | Requires physical Android phone + real audio peripherals | **BLOCKED** |
| Google Play Billing live sandbox purchase / restore / refund | Requires Play Console license tester account & Play Services sandbox | **BLOCKED** |
| Production-signed `3.5.2 → 4.2.0` in-place upgrade | Requires owner production signing keystore (never claimed via preview/debug installs) | **BLOCKED** |
| Multi-OEM physical display cutout & long-duration thermal/battery soak | Requires physical OEM devices | **BLOCKED** |

---

## 4. Verified Preview APK Artifact

- **File:** `artifacts/4.2/preview-3styles/SK-Player-4.2.0-preview.apk`
- **Commit SHA:** `4cc5732783624fd3d7bb890bdde2918e192baf14` (CI Pipeline #14 `job #25` & `job #26`)
- **Package ID:** `com.skplayer.app.preview` (`versionCode=29`, `versionName=4.2.0-preview`, `targetSdk=36`)
- **Persistent Preview Signer SHA-256:** `044a7cd3432c093c4fe3a953519e12cbf46397bd3cd000c2a38cce6d3f5690c2` (v2+v3 verified; in-place update over previous preview without touching `com.skplayer.app`)
- **Preview APK SHA-256:** `19113a5dbb8d3bc7fbb9d539948c3071ae367162d8d600c69fb9e4d7137cb7ae`
- **Release Unsigned APK SHA-256 (`job #25`):** `b8b8ef2c6b3f0eefc0a1666d6e7b5386549c0c750c34b0c7ad22519c7f1bf400`
