# SK Player 4.1 — physical device acceptance checklist

Everything in this file is **BLOCKED** until it is executed on real hardware. No row is a PASS
claim, and no row may be marked PASS from an emulator run: the emulator cannot reproduce notification
shading, Bluetooth routing, Doze, real decoders, real audio output or a real GPU.

Record for every device: model, SoC, Android version, API level, RAM, display size and density,
navigation mode (gesture / three-button), font scale, and whether Google Play services are present.

## Builds under test (release candidate 1)

| Artefact | Size (bytes) | SHA-256 |
|---|---:|---|
| `artifacts/4.1/SK-Player-4.1.0-rc1-debug.apk` | 25398812 | `dbdfdb3219610247f414bd7c39bbc4eda42693206a4f93a06358b8e8e08dd7c3` |
| `artifacts/4.1/SK-Player-4.1.0-rc1-release.apk` (signed, upload key) | 14604882 | `464c8afab1da2572acd7ba5f54bb022bf7fdc97c56d3aee1233105a8b6992f5f` |
| `artifacts/4.1/SK-Player-4.1.0-rc1-release-unsigned.aab` | 13993920 | `a0037acb9b5f7c4d7f26135b3125a7d4e102fb7e68ed4cefb4b1679dbc09607e` |

The debug build uses application id `com.skplayer.app.debug` and installs **beside** the published
app. The signed release build uses `com.skplayer.app` with the **upload** key: it does not install
over a Play-installed copy (Play re-signs with the app signing key). For an in-place upgrade test,
install the published 3.5.1 first, then update through Play with a 4.1 build uploaded to a testing
track - never by sideloading the upload-key build.

## 0. Preparation

```bash
cd artifacts/4.1 && sha256sum -c SHA256SUMS.txt
adb devices
adb install -r SK-Player-4.1.0-rc1-debug.apk
adb shell am start -n com.skplayer.app.debug/com.skplayer.app.MainActivity
```

## 1. Install, upgrade, identity

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| I-01 | Fresh install of the debug build | Launches, SK branding, no crash | | BLOCKED |
| I-02 | Install beside the published 3.5.1 | Both apps present, published app untouched | | BLOCKED |
| I-03 | Play in-place upgrade 3.5.1 → 4.1 (testing track) | Updates without data loss; settings, hidden folders, queue and resume positions survive | | BLOCKED |
| I-04 | Deny the media permission | Guidance shown, "Open app settings" works, no blank screen | | BLOCKED |
| I-05 | Grant full and partial (Android 14+) access | Library lists what was granted; no crash on the other tabs | | BLOCKED |

## 2. The Download folder (the owner-reported blocker)

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| F-01 | Choose `Download` with the system folder picker | Folder opens with its videos listed | | BLOCKED |
| F-02 | Kill the app, reopen | The folder is still granted; videos listed | | BLOCKED |
| F-03 | Revoke the folder grant in system settings, reopen the app | Clear message, the rest of the library still works, re-grant is offered | | BLOCKED |
| F-04 | Add a new video to `Download` while the app is open, refresh | The new video appears | | BLOCKED |

## 3. Playback

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| P-01 | Play H.264/AAC MP4 | Starts within a second, audio in sync, no dropped frames | | BLOCKED |
| P-02 | Play HEVC 10-bit and VP9 where the SoC supports them | Hardware decode, no green frames | | BLOCKED |
| P-03 | Play a file with 2 audio tracks and embedded subtitles (MKV) | Audio track picker lists both; subtitles render and switch | | BLOCKED |
| P-04 | Play a broken file | Structured error with a retry, never a silent stop | | BLOCKED |
| P-05 | Seek, double-tap to seek ±10 s, long-press for 2× speed | Responsive, correct positions, audio stays in sync | | BLOCKED |
| P-06 | Pinch zoom, pan, brightness and volume swipes | Gestures follow the finger; HUD appears; values apply | | BLOCKED |
| P-07 | Rotate mid-playback, lock controls, unlock | Position and tracks preserved; no restart | | BLOCKED |
| P-08 | A-B repeat across a loop point | Loops cleanly, no audio drift over 20 loops | | BLOCKED |
| P-09 | Subtitle timing −0.5 s / +0.5 s, subtitle style changes | Cues move and restyle immediately | | BLOCKED |
| P-10 | Equalizer presets and bands with wired headphones | Audible change per preset, no clipping or distortion | | BLOCKED |
| P-11 | 4K HDR file on a capable device | Plays or fails with a clear reason; no OOM | | BLOCKED |

## 4. Background playback, notifications, PiP

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| B-01 | Enable background audio, press Home | Audio keeps playing; notification shows title and controls | | BLOCKED |
| B-02 | Pause/play from the notification and from a Bluetooth headset | State stays in sync with the app | | BLOCKED |
| B-03 | Screen off for 30+ minutes | Playback continues; the service is not killed by Doze | | BLOCKED |
| B-04 | Incoming call, alarm and another media app | Playback pauses, resumes after; audio focus never fights | | BLOCKED |
| B-05 | Disable background audio, press Home | Playback pauses and the position is saved | | BLOCKED |
| B-06 | Enter and leave PiP, resize, close | Video keeps playing, controls work, position preserved | | BLOCKED |
| B-07 | Force-stop from the notification, reopen | No phantom session; the library loads normally | | BLOCKED |

## 5. Library, queue and settings

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| L-01 | Library with 5,000+ videos | Scrolls smoothly, no stutter while "Continue watching" fills in | | BLOCKED |
| L-02 | Sort by each column, ascending and descending | Order changes immediately and persists after a restart | | BLOCKED |
| L-03 | Hide a folder, then show it again | Hidden everywhere (including Continue watching); restores | | BLOCKED |
| L-04 | Queue 5 videos, skip, remove the playing item | The replacement plays; the persisted index matches what is playing after a restart | | BLOCKED |
| L-05 | Search across the library | Finds by name, never leaks hidden folders | | BLOCKED |
| L-06 | Open every Playback settings row | Each opens its own sheet; nothing is unreachable at any width | | BLOCKED |

## 6. Accessibility and visual quality

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| A-01 | TalkBack on the library and the player | Every control is announced; the time label says "Elapsed … Activate to show remaining" | | BLOCKED |
| A-02 | Font scale 200 % | No clipped labels, no overlapping controls | | BLOCKED |
| A-03 | Display size "largest" | Sheets still scroll to every row | | BLOCKED |
| A-04 | Contrast in bright sunlight | Text remains readable on the gradients | | BLOCKED |
| A-05 | 120 Hz display | Gestures and scrolling are smooth (no dropped frames in a `dumpsys gfxinfo` capture) | | BLOCKED |

## 7. Memory, battery, thermals

| # | Step | Expected | Evidence | Status |
|---|---|---|---|---|
| M-01 | Open and close 30 videos in a row | Memory returns to a stable baseline; thumbnails do not leak | | BLOCKED |
| M-02 | 2 hours of playback | No thermal throttling artefacts; battery drain consistent with screen-on video | | BLOCKED |
| M-03 | `adb shell dumpsys meminfo` before and after 30 minutes | No unbounded growth | | BLOCKED |

## Sign-off

A release is accepted only when every row above carries a device name, a date and an evidence
reference (screenshot, logcat extract or measurement). Rows that were not run stay **BLOCKED**, and
the acceptance record must say so.
