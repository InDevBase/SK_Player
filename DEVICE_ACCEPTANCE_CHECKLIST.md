# SK PLAYER 3.5 — DEVICE ACCEPTANCE CHECKLIST

Purpose: the exact, executable hardware verification that this build environment
cannot perform. Nothing in this file is a PASS claim. Every row starts BLOCKED
and becomes PASS only with the evidence column filled in from a real device.

Build under test (release candidate):

| Artefact | Size | SHA-256 |
|---|---:|---|
| `artifacts/SK-Player-3.5-debug.apk` | 19,582,087 B | `4edaf69a8f137faf04efc4fddf9b5fc36a17b4c3d76205a0a4c5b6b859732fd0` |
| `artifacts/SK-Player-3.5-release-unsigned.apk` | 13,759,142 B | `b4c1dbbd0e860dbcc767bdbca442f1d1ccf244a177438d08c142cbab54f6a319` |
| `artifacts/SK-Player-3.5-androidTest.apk` | 1,061,289 B | `2c5c127b3ff114b227683c4650f954264071d02ccd866158635f4b628a98cdc1` |

The debug APK is signed with this machine's debug key
(`044a7cd3…90c2`). It installs cleanly on an empty device; it does **not** upgrade
an installed 3.4 or an earlier 3.5 debug build (BUG18). The release APK is
unsigned and cannot be installed at all.

## 1. Preparation

```bash
sha256sum -c artifacts/SHA256SUMS.txt
adb devices                     # target must be listed
adb install -r artifacts/SK-Player-3.5-debug.apk      # clean install
adb install -r artifacts/SK-Player-3.5-androidTest.apk
adb shell am instrument -w com.skplayer.app.test/androidx.test.runner.AndroidJUnitRunner
```

Record for every device: model, SoC, Android version, API level, RAM, display
size/density, navigation mode (gesture / three-button), font scale.

## 2. Install and first run

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| D-01 | Fresh install, launch | Permission screen, no crash, SK branding | | BLOCKED |
| D-02 | Deny storage permission | Guidance text, "Choose video" and "Open app settings" still work | | BLOCKED |
| D-03 | Grant permission | Library lists folders; no blank screen | | BLOCKED |
| D-04 | Choose a single video with the file picker | Plays without storage permission | | BLOCKED |
| D-05 | Relaunch after force stop | Last video resumes at its saved position (cold-start restore) | | BLOCKED |
| D-06 | Relaunch after deleting the last video file | Message "no longer available", library opens, no crash | | BLOCKED |

## 3. Playback basics

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| D-07 | MP4 / H.264 720p and 1080p | Plays, correct aspect, no audio drift | | BLOCKED |
| D-08 | MKV / H.265 8-bit, 10-bit | Plays where hardware supports it; clear error otherwise | | BLOCKED |
| D-09 | WebM / VP9, AV1 (if supported) | Plays or a specific error, never a black screen | | BLOCKED |
| D-10 | Portrait source video | Not stretched; orientation control works | | BLOCKED |
| D-11 | Multi-audio file | Audio dialog lists tracks with language/codec, switching works | | BLOCKED |
| D-12 | Embedded + external subtitles | Both render; external file loads and survives a video switch away and back | | BLOCKED |
| D-13 | Corrupt file | Error overlay with sanitised message, Retry and Close work | | BLOCKED |

## 4. Interaction and gestures

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| D-14 | Tap video | Controls toggle, one Play/Pause only | | BLOCKED |
| D-15 | Horizontal swipe | Seek stays inside a ±90 s window, preview + delta shown | | BLOCKED |
| D-16 | Vertical swipe left / right third | Brightness / volume HUD, values clamped | | BLOCKED |
| D-17 | Vertical swipe in the centre | Nothing happens (no speed change) | | BLOCKED |
| D-18 | Double tap left / right / centre | −10 s / +10 s / play-pause; two taps far apart do not seek | | BLOCKED |
| D-19 | Long press 2 s, release | 2× badge, speed restored, controls not toggled | | BLOCKED |
| D-20 | Pinch zoom then pan | Zoom 1–4×, pan clamped, no NaN/blank frame after a zero-size pinch | | BLOCKED |
| D-21 | Lock, tap, press Back | Unlock overlay only; Back never exits playback | | BLOCKED |
| D-22 | Auto-hide | Hides after ~2.8 s only while playing; never during a gesture, panel or menu | | BLOCKED |
| D-23 | 320 dp window (split screen) | Deck fits, every button ≥ 48 dp, no clipping | | BLOCKED |

## 5. Lifecycle, PiP and audio interruption

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| D-24 | Play, press Home | Auto-PiP (Android 8–11 via `onUserLeaveHint`, 12+ via auto-enter) | | BLOCKED |
| D-25 | In PiP, press Back to dismiss | Player releases, library returns | | BLOCKED |
| D-26 | **Enter PiP, then background PiP** | Playback keeps running (L-01 regression) | | BLOCKED |
| D-27 | Pause, press Home | No PiP, app backgrounds paused | | BLOCKED |
| D-28 | Unplug headphones | Playback pauses immediately | | BLOCKED |
| D-29 | Incoming call / audio focus loss | Pauses, resumes correctly afterwards | | BLOCKED |
| D-30 | Rotate with the settings sheet open | Sheet stays open, playback continues | | BLOCKED |
| D-31 | Developer option "Don't keep activities", then return | Video, queue, position, speed and subtitle restored (R11) | | BLOCKED |
| D-32 | Kill the process from the app switcher, relaunch | Same restore as D-31 | | BLOCKED |

## 6. Library, privacy UI and network

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| D-33 | Two folders with the same name; hide one | The other stays visible | | BLOCKED |
| D-34 | Search while a folder is hidden | No results from the hidden folder | | BLOCKED |
| D-35 | Continue watching row | Shows unfinished videos, excludes hidden folders and finished videos | | BLOCKED |
| D-36 | Settings → Clear playback history | Resume marks gone **and** the last session no longer restores (S-18) | | BLOCKED |
| D-37 | Screenshot from the overflow menu | Clean frame, saved to `Pictures/SK Player Captures`, share sheet works | | BLOCKED |
| D-38 | Two screenshots within one second | Both files exist (S-15) | | BLOCKED |
| D-39 | Paste `http://…` link | Cleartext warning card; Cancel works while connecting | | BLOCKED |
| D-40 | Paste `https://…/a.m3u8` (HLS), a DASH URL and an RTSP camera URL | Each plays; live streams show `LIVE` and disable seeking | | BLOCKED |
| D-41 | Open a video from a file manager while SK Player is in the foreground | The new video opens (singleTop `onNewIntent`) | | BLOCKED |
| D-42 | Revoke storage permission while the app is in the background, return | Library asks for access instead of showing an empty list (U-02) | | BLOCKED |
| D-43 | Reboot the device with a `content://` video in history | Resume still works (persisted URI grant) | | BLOCKED |
| D-44 | Open a folder with **more than 500** videos, play #900, force stop, relaunch | The same video resumes at its position with its queue (**#1**) | | BLOCKED |
| D-45 | Play a video, drag to the very start, pause, force stop, relaunch | Resumes at 0 and stays paused (**#2**) | | BLOCKED |
| D-46 | Open a video immediately after launch (before the last-session probe finishes) | The opened video stays; the last session is neither restored nor deleted (**#3**) | | BLOCKED |
| D-47 | Open a video from an app that stores a URL with a token in the file name | The header shows the cleaned name (**#5**) | | BLOCKED |
| D-48 | Drag brightness up and down for ~5 s | Overlay tracks the finger with no visible lag, no stutter in the video, no audio drop-outs (G-01/G-03) | | BLOCKED |
| D-49 | Drag volume up and down for ~5 s | Same as D-48; the system volume panel does not flicker (G-02) | | BLOCKED |
| D-50 | Check the new chrome | Top row (back, filename, codec chip, audio, subtitles, more), lock on the left edge, aspect/orientation/fullscreen on the right edge, five-control row at the bottom (P2-01) | | BLOCKED |
| D-51 | Rotate to portrait, then to split screen | Bottom row stays centred and complete; rails stay reachable or every rail action is in the More menu (P2-01) | | BLOCKED |
| D-52 | Open library → Settings on a phone with a notch/status bar | Title fully visible below the status bar (P3-01) | | BLOCKED |
| D-53 | Tap the left time label twice | It switches between elapsed and remaining, and stays on the last choice (M-01) | | BLOCKED |
| D-54 | Open the audio and subtitle pickers | Bottom sheet, 48dp rows, the active track marked with accent + check, "Load subtitle file…" present (M-03) | | BLOCKED |
| D-55 | Compare Play/Pause against the neighbouring buttons | Clearly the largest control; exactly one play control on screen (M-02) | | BLOCKED |
| D-56 | Watch over a bright scene with controls visible | Overlay scrims are light enough not to swallow the picture, labels still readable (M-04/M-05) | | BLOCKED |
| D-57 | Open a long folder name; check a long filename in the list | Header ellipsises without moving the toolbar actions; filenames are readable over two lines (P3-03/P3-04) | | BLOCKED |

## 7. Accessibility

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| D-58 | TalkBack: play, pause, seek, unlock | Every action reachable and announced | | BLOCKED |
| D-59 | Font scale 200 % | No clipped labels, panels scroll | | BLOCKED |
| D-60 | Gesture and three-button navigation | Controls clear of the insets in both modes | | BLOCKED |

## 8. Performance (methods in `docs/PERFORMANCE_REPORT.md` §3)

| # | Metric | Target | Evidence | Status |
|---|---|---|---|---|
| D-61 | Cold start to first frame | ≤ 1.2 s | `am start -W`, 5 runs, median | BLOCKED |
| D-62 | Seek latency p95 | ≤ 250 ms | frame capture + position delta | BLOCKED |
| D-63 | Janky frames during control animation | < 1 % | `dumpsys gfxinfo` framestats | BLOCKED |
| D-64 | Memory, 30 min playback | no monotonic growth | `dumpsys meminfo` every 5 min | BLOCKED |
| D-65 | Leaks after 10 open/close cycles | no retained Activity/Player | heap dump | BLOCKED |

## 9. Upgrade path (BUG18)

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| D-66 | Install over an installed 3.4 debug build | Fails today with `INSTALL_FAILED_UPDATE_INCOMPATIBLE` — expected until the original key is supplied | | BLOCKED |
| D-67 | Signed release over 3.4 with the original key | Version 3.5, resume positions and hidden folders preserved | | BLOCKED |

## 10. Recording the result

Only fill a row's Status with PASS when its Evidence cell contains the observed
result (device, step, actual outcome). Leave every unexecuted row BLOCKED.

When the run is complete, write the outcome into:

- `docs/DEVICE_CODEC_RESULTS.md` (codec matrix)
- `docs/UI_UX_CHECKLIST.md` (move BLOCKED → PASS only with evidence)
- `docs/FINAL_AUDIT_REPORT.md` (replace the CONDITIONAL verdict only if all
  mandatory rows above are PASS)
