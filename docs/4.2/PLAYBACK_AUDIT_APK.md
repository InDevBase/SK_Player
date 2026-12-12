# SK Player 4.2 — playback audit (APK prototype)

Deliverable: `playerdemo/` → `artifacts/4.2/sk-player-4.2-playback-demo-debug.apk`
(installable debug APK, 24 MB, SHA-256 in `screenshots/apk/SHA256.txt`), served at
`…/download.html` while the tunnel is up.

This document reports what was **measured**, what was **verified**, and what is still
**broken or unverified**. It is not a success narrative: one defect ships and is called
out in §6.

---

## 1. Evidence base

| what | where | count |
|---|---|---|
| MX Player 3.7.1 runtime captures (portrait, landscape, dialogs) | `research/4.2-evidence/arch/` | 32 states, each with screenshot + full view dump + a11y dump |
| SK prototype captures (portrait, landscape, dialogs, HUDs) | `research/4.2-evidence/apk/` | 30 states, same three artefacts |
| Machine audit of those captures | `research/4.2-evidence/apk/audit.json` | 38 geometry checks |
| Comparison images | `docs/4.2/screenshots/apk/` | 46 PNGs (prototype states + 2 MX references) |
| Architecture + spec | `docs/4.2/MX_PLAYBACK_ARCHITECTURE.md`, `PLAYBACK_ARCHITECTURE_SPEC.md` | — |

## 2. Geometry audit — 38 / 38 pass

`harness/apk_audit.py` reads the prototype's own uiautomator dumps and compares every
control with the MX dump (1 dp = 2.625 px, device 1080 × 1920).

| control | MX (px) | prototype (px) | result |
|---|---|---|---|
| toolbar band | 63–210 (56 dp) | 63–210 | pass |
| toolbar back target | 0–147 wide | 0–147 | pass |
| seek row | 1542–1673 (50 dp) | 1542–1673 | pass |
| transport row | 1673–1794 (46 dp) | 1673–1794 | pass |
| lock centre | 98.5 | 98.5 | pass |
| play centre | 539.5 | 540.5 | pass |
| prev / next pitch | 149 | 149 | pass |
| seek− / seek+ centre | 832.5 / 981.5 | 837.5 / 986.5 (5 px right, within 6 px tolerance) | pass |
| drawer width · rows | 196 dp · 48 dp | 196 dp · 48 dp | pass |
| landscape toolbar | 48 dp, 5 actions | 48 dp, 5 actions | pass |
| landscape play centre | 959.5 | 960 | pass |
| landscape transport pitch | 269 | 269 | pass |
| drawer rows (order) | Select subtitle · Play · Display · Audio · Subtitle · Tools · Help | identical | pass |
| aspect dialog rows | 12 ratios + footer | identical | pass |
| audio track list | 2 tracks + Disable | identical | pass |
| locked screen | only the unlock chip | only the unlock chip | pass |

## 3. Behaviour verified on the device

Verified through the debug bridge (`DebugBridge.kt` broadcasts) and read back from the
app's own state report (`SKSTATE` in logcat):

* real 45 s H.264 clip plays (`MediaCodec OMX.google.h264.decoder`, surface attached);
* play/pause toggles (`playing=false` after a tap on the centre slot);
* lock hides the chrome and swallows taps (`locked=true`, chrome `false`);
* unlock restores the chrome; seek ±10 s changes the position; drawer opens and closes;
* aspect ratio changes the surface box; audio track override switches the MKV clip's two
  tracks; subtitle track on/off; speed, loop, shuffle, A-B, sleep timer, properties,
  settings all change state;
* rotation: `wm size 1920x1080` re-lays out the player without losing position — toolbar
  48 dp with subtitle + audio actions, transport pitch 102.5 dp, play still centred.

## 4. Two audit rounds and what they caught

| round | lens | found | fixed |
|---|---|---|---|
| 1 (geometry) | positions vs the MX dump | 5 | transport row measured at zero height (AnimatedVisibility), zero-bounds a11y nodes, chrome under the navigation bar, landscape tolerance, docked drawer pitch |
| 2 (interaction) | does a finger actually reach the control | 4 | native gesture view over the Compose canvas swallowing every tap; double delivery between resolver and button; toast overlay covering the transport; UI laid out to 1920 while the window was 1794 |

The decisive finding of round 2: a **native child view always draws above the Compose
canvas**, so the first gesture `AndroidView` made the whole chrome untouchable while still
looking correct. Gestures are now Compose-only (`PlayerGestures.kt`) and taps inside the
chrome are resolved by one hit-test (`ChromeTap.kt`) instead of by the buttons themselves.

## 5. What is implemented vs specified

**Implemented and real:** Media3 playback, portrait/landscape layouts, chrome auto-hide
(2 s, never while paused), seek bar with live scrub, transport row, lock/unlock, drawer
with the measured sections, aspect ratio (12), video zoom modes, audio track switch,
subtitle track switch and size, speed, loop one/all, shuffle, A-B repeat, sleep timer,
properties, settings (auto-hide delay, seek step, keep screen on, orientation lock,
subtitle size), queue, double-tap ±10 s, horizontal seek, brightness and volume HUDs,
2× hold, pinch zoom with pan, resume prompt, immersive fullscreen.

**Specified only** (a sheet states this in the app): equalizer, stereo mode, AV sync,
audio/video synchronization, subtitle open/file picker, online subtitles, delete, rename,
share sheet.

## 6. Known defect and unverified areas (honest list)

1. **Re-entering the player from the in-app library loses touch input** until the app is
   relaunched. The launch path (icon → player) is the verified one and is what the APK
   opens into; the library is reachable with Back.
2. **No physical device**: sensor rotation, TalkBack speech, PiP, HDR and decode pacing
   were not observed. Landscape is a logical display (`wm size`), not sensor rotation.
3. **Pinch zoom** is implemented but only exercised through the debug command
   (`scale`), because `adb` cannot inject two-finger sequences reliably here.
4. **The automated hit-test harness is unreliable in this container**: `input tap` is
   occasionally dropped after a `uiautomator dump`, and a locked player swallows taps by
   design. The pass/fail table in `apk/hit-tests.tsv` must be read together with this
   note; the interactions were confirmed by hand with the state report as evidence.
5. No emulator/device screenshots were judged by eye (the vision tool returns HTTP 403
   in this environment); visual claims are structural and numeric.

## 7. Reproduction

```bash
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 :playerdemo:assembleDebug
adb install -r playerdemo/build/outputs/apk/debug/playerdemo-debug.apk
cd research/4.2-evidence
./harness/apk_capture.sh          # 30 states -> apk/screens, apk/trees
python3 harness/apk_audit.py      # 38 geometry checks
./harness/apk_hit_test.sh         # touch/behaviour tests (see §6.4)
```
