# SK Player 4.2 — Preview 5

The real-media round. The 4.2 player no longer plays three bundled clips: it plays the library on
the device, external files, whole folders, and it keeps playing in the background with a working
media notification. Everything below was checked on the emulator; anything that needs hardware is
listed as not verified.

- APK: `sk-player-4.2-preview.5.apk` (package `com.skplayer.app.preview`, coexists with 4.1)
- Branch: `develop/4.2` at `248ae2f`, baseline `develop/4.1` = `6b441ac`

## What is new since preview.4

**Real media**
- The library, a folder, a shared file or an `ACTION_VIEW` link opens the 4.2 player (preview
  build). A folder becomes the queue, so next/previous move through real files.
- Verified formats on this device: MP4/H.264+AAC, MKV/H.264+2×AAC, WebM/VP9+Opus,
  AVI/MPEG-4+MP3, 4K H.264, and a 60 s and a 20 min file.
- Resume position, subtitle and A/V offsets, and A-B marks all follow the item, including across a
  process switch into background-audio mode.

**Background audio and notification**
- Process-owned engine plus a foreground service: the notification shows the real file name
  ("long_60s.mp4 — Playing in the background"), has previous / play-pause / next / stop, and follows
  the engine when it changes item by itself.
- Turning background audio off releases the notification and the engine; a 20 s playback check on
  the launcher continued to advance.
- Android 13+ now asks for `POST_NOTIFICATIONS` before enabling it and refuses honestly if denied.

**Files**
- Rename and delete go through the Android 11 consent dialog and change the real file
  (`real_h264_aac.mp4` → `real_renamed.mp4`, `real_vp9.webm` deleted). Share sends the real
  `content://` URI with a read grant.
- Properties reads the real container, codecs, resolution and audio channels.

**Decoder / sync / boost**
- Software-decoder preference rebuilds the engine and resumes; the active decoder is read back
  (`OMX.google.h264.decoder kind=software`).
- Sound Boost and the equalizer are verified in the audio mixer (`audio_flinger`: Loudness Enhancer
  and Equalizer attached to the session, boost 6.0 dB enabled).

**PiP**
- Android 11 path verified (`mode=pinned`). The Android 12+ auto-enter flag now follows the real
  play state (pausing stops it), but there is no Android 12+ device here to watch it happen.

## Bugs fixed from the audit rounds

Rounds 11–18 of the GLM audit loop produced 2 critical and 9 high findings; every confirmed one was
fixed and re-checked. Highlights:

- **Critical**: tapping the 10th library video played the first one, with the 10th item's resume
  position applied to it.
- **Critical**: background audio never actually worked in an early build (service started, engine
  released, screen paused on stop).
- **High**: opening a screen onto the process engine showed a 0:00, paused player.
- **High**: releasing the engine while the screen's ticker was reading it crashed the process.
- **High**: tapping the notification body reloaded the library from item 0 instead of showing what
  was playing; a library tap while something played in the background was silently ignored.
- **High**: shuffle and Loop All were cosmetic; shuffle now drives the queue and Loop All uses the
  engine's repeat mode.
- Plus the notification's title, the offset store used in background mode, per-item sync offsets
  (SHA-256 keys, so no collisions), zoom restart, dead controls, and 48 dp touch targets.

Full tables: `docs/4.2/AUDIT_FIX_HISTORY.md`, `docs/4.2/GLM_AUDIT_FINDINGS.md`.

## Verification

| gate | result |
|---|---|
| `:app:testDebugUnitTest --rerun-tasks` | 354 tests, 0 failures |
| `harness/p4_hit_test.sh` | 14 / 14 |
| `harness/p5_media_suite.sh` | 15 / 15 (formats, library, queue, rotation, home/return, offsets, background audio, 60 s stability) |
| `harness/p4_land_toolbar.sh` | 7 / 8 — only `land-double-tap-forward`, which adb cannot inject |
| 5-minute long run | 0 crashes, 0 ANRs, PSS ~230 MB flat, position 60 s → 350 s |
| GLM audit round 18 | 0 critical, 0 high |

## Not verified here (stated, not hidden)

1. No physical device: sensor rotation, TalkBack speech, Doze, HDR, Bluetooth routing, thermal and
   decode pacing are **not** tested.
2. The system file picker (`ACTION_GET_CONTENT`) still opens the 4.1 player.
3. PiP auto-enter on Android 12+ has code and a unit-level check only.
4. The sleep timer is screen-scoped, so it stops when the screen is gone.
5. Rotation was exercised with a logical size change, not a sensor rotation.

## Install

```
adb install -r sk-player-4.2-preview.5.apk
```

`com.skplayer.app.preview` installs next to your 4.1 install; the production package is untouched.
Not published to Google Play.
