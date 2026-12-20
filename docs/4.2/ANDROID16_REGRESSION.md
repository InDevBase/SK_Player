# Android 16 regression testing on Emuly — SK Player 4.2 RC1

Date: 2026-12-20. Device: Emuly cloud phone `phone-vivid-whale` (generic preset, **Android 16 /
API 36**, 720×1440 @ 320 dpi), hardware-accelerated codec (`c2.goldfish.h264.decoder`).
Build under test: RC1 APK `sk-player-4.2-rc.1.apk`
(sha256 `00b9bcbf14425829ca95ed0cbdcff341b8ac8c65cc6abbecf867650abc1e3103`), package
`com.skplayer.app.preview`, versionCode 28.
Phone was stopped immediately after testing; final allowance usage: **25.80 / 120 core-hours**
(~94.2 core-hours remaining; no purchase).

Evidence: `research/4.2-evidence/phase2/emuly/android16/` (34 screenshots + UI JSON/trees + logs),
`research/4.2-evidence/phase2/emuly/connectivity.txt`, `install-rc1.txt`.

## Setup performed on the Emuly phone (official API/CLI)

- Official key stored at `~/.config/emuly/key` (mode 600, never displayed).
- Existing stopped phone started; Android ready; `emuly.mjs` downloaded from the documented `/v1/cli`.
- RC1 APK installed via `emuly.mjs install phone-vivid-whale sk-player-4.2-rc.1.apk -r` →
  `stage=succeeded`; package installed (versionName 4.1.0-preview, versionCode 28).
- Test media generated with ffmpeg and pushed over the official `/adb/upload` ticket route:
  `p2_h264.mp4` (10 s H.264/AAC), `p2_multitrack.mkv` (8 s H.264 + 2 AAC),
  `p2_vp9.webm` (8 s VP9/Opus), `p2_long.mp4` (40 s H.264/AAC), `p2_ops.mp4`
  (for rename/delete), all scanned into MediaStore (`_id 18..22`).
  Extra files were cleaned; phone was stopped with the test media in place (Emuly keeps state).

## Results

| area | test | result | evidence |
|---|---|---|---|
| Permissions | Fresh install → Storage access screen, no crash | **PASS** | `01-player-or-library.png`, `01-ui.json` (from Phase 2 initial verify) |
| Permissions | Android 16 photo/video dialog: `Allow limited access` / `Allow all` / `Don’t allow` shown | **PASS** | `02-permission-dialog.png`, `02-permission-dialog-ui.json` |
| Permissions | Deny → PermissionScreen shows denial guidance; Grant → prompt again | **PASS** | `03-permission-denied.png`, `03-permission-denied-ui.json` |
| Permissions | Allow all → `READ_MEDIA_VIDEO` granted, library loads (`Movies · 3 videos`; later 4/5) | **PASS** | `04-library-after-grant.png`, `04-library-after-grant-ui.json`; permission dump |
| Media library | MediaStore videos listed with metadata (`p2_vp9`, `p2_multitrack`, `p2_h264`, `p2_long`); folder 4–5 videos | **PASS** | `06-folder-4-videos.png`, UI trees |
| Playback | Real video opens in 4.2 player; `playing=true dur=40000`; hardware decoder `c2.goldfish.h264.decoder kind=hardware` | **PASS** | `07-player-portrait-long.png`, SKSTATE at 13:02:19 |
| Playback | Queue auto-advance across all 4 files (H.264 MP4, VP9 WebM, H.264+2AAC MKV, 40 s MP4) | **PASS** | SKSTATE at 13:04:00 reached `clip=media/18 q=3/4` after sequential playback |
| Playback | Real-UI Next / Previous taps | **PASS** | `tap-next q=1/4`, `tap-previous q=0/4` (`gesture-results` observations) |
| Playback | Real-UI Pause / Play taps | **PASS** | `tap-play-pause false -> true` |
| Gestures | Center tap toggles chrome | **PASS** | `center-tap-chrome-toggle true->false` |
| Gestures | Seek-bar tap at 50 % | **PASS** | `pos=21101` (of 40 s) |
| Gestures | Seek-bar drag to right | **PASS** | `pos=38766` |
| Gestures | Surface horizontal drag seek | **PASS** | `pos=33022` from 5 s |
| Gestures | Volume drag (right third, up) | **PASS** | streamVolume 5 → 9 (`dumpsys audio`) |
| Gestures | Brightness drag (left third) no crash; HUD captured via debug | **PASS** | `19-hud-brightness.png`, state healthy |
| Gestures | Lock / Unlock real taps | **PASS** | `locked=true -> false` |
| Gestures | Long-press 2× (900 ms) no crash | **PASS** | state healthy, `playing=true` |
| Gestures | Double-tap seek | **NOT VERIFIED (injection timing)** | two sequential Emuly input commands did not land inside the double-tap window (`pos=8088`, no +10 s); same adb limitation as local emulator; policy unit-tested |
| Dialogs | All 19 dialogs opened via the app's debug bridge, correct dialog state, process PID unchanged | **PASS 19/19** | `dialog-results.tsv` (all PASS; PID 4097→4097) |
| Dialogs | Key screenshots captured (Sound Boost, Equalizer, VideoInfo, SubtitleStyle, Settings, Properties, Sleep Timer, Queue, HUDs, drawer) | **PASS** | `10-…21-*.png` |
| PiP | Home while playing → Android 12+ auto-enter PiP: `mode=pinned`, `mLastReportedPictureInPictureMode=true`, bounds `Rect(294,836-688,1058)`; playback continued (`playing=true`, pos advanced) | **PASS** | `22-pip-android16.png`, `22-pip-android16-ui.json`, dumpsys excerpt |
| PiP | PiP action button tap / exit by PiP control | **PARTIAL** — auto-enter/continuity verified; the Emuly `/ui` tree exposes the launcher (PiP overlay not in tree) and tapping PiP coordinates was not conclusive; Android 11 PiP action toggle covered by `p4_hit_test` | `22b-pip-controls.png` |
| Background | Turning background audio on without `POST_NOTIFICATIONS` → Android 16 notification permission dialog shown | **PASS** | `24-notification-permission.png`, `-ui.json` |
| Background | Allow → `POST_NOTIFICATIONS granted=true`, owner=process, playing=true, notification id 4201 ("p2_long.mp4" / "Playing in the background") | **PASS** | SKSTATE 13:17:36; `dumpsys notification` |
| Background | On launcher playback advances while activity is background (`pos 9297 → 14010`) | **PASS** | SKSTATE samples |
| Background | Notification compact 3 actions + Expand; expanded shows Previous/Pause/Next/Stop | **PASS** | `25-notification-shade.png`, `25b-notification-expanded.png`, `-ui.json` |
| Background | Real shade Pause → `playing=false`, notification flips to "Paused" + Play action; Play resumes | **PASS** | `25d-notification-paused-refresh.png`; SKSTATE |
| Background | Notification Next / Previous on a 4-item queue | **PASS** | `q 0/4 → 1/4 (clip 20)`; Previous → `q 0/4 (clip 21)` |
| Background | Notification Stop → `playing=false`, notification id 4201 count 0, Player4NotificationService active count 0 | **PASS** | stop sequence output |
| Background | Background audio off → owner=screen (service released) | **PASS** | SKSTATE 13:50:32 `owner=screen playing=true chrome=false` |
| File ops | Share → Android 16 resolver chooser ("Sharing 1 file", Quick Share/Drive/Messages/Photos…) | **PASS** | `26-share-chooser.png`, `-ui.json` |
| File ops | Rename → Android 16 MediaProvider consent ("Allow SK Player to modify this video?", Deny/Allow); Allow → file `p2_ops.mp4` → `p2_ops_renamed.mp4` on disk and in MediaStore | **PASS** | `27-rename-consent.png`, `-ui.json`, `28-after-rename.png`; `ls /sdcard/Movies`; MediaStore query |
| File ops | Delete current file → removed from disk and MediaStore; queue dropped 5→4 items and advanced to `media/21` playing | **PASS** | `29-delete-consent.png` / `30-after-delete.png` (no second dialog: the write grant from the rename consent applied; deletion succeeded) |
| Stability | Crash buffer `logcat -b crash -d` empty; no `FATAL EXCEPTION` in app errors log across the whole run | **PASS 0 crashes / 0 ANRs** | `crash-logcat.txt` (0 bytes), `errors-logcat.txt` (none) |

## Android 16-only observations and limitations

1. **Immersive-mode first-run education** ("Viewing full screen / Got it") appears once on first
   fullscreen entry; expected Android 16 platform behaviour, dismissed with Got it.
2. **Rotation via Emuly**: `wm user-rotation lock 1` briefly enters `ROTATION_90` (confirmed in
   `dumpsys window displays`), then Emuly's `UiAutomationConnection#restoreRotationStateLocked`
   resets it to `ROTATION_0` immediately after a UI-tree fetch, so a stable landscape capture could
   not be held on Emuly. Portrait playback/UI was tested on Android 16; landscape is covered by the
   Android 11 local emulator.
3. **Double-tap injection** could not reliably land two taps inside the gesture double-tap window
   through sequential API calls; recorded as NOT VERIFIED on Android 16 (rule unit-tested; local
   adb double-tap also not injectable).
4. **PiP action tap** was not isolated on Android 16 because the Emuly `/ui` tree exposes only the
   foreground launcher while PiP is pinned; PiP auto-enter, bounds, playback continuity and visual
   frame were verified.
5. The **decoder read-back shows `decoder=none` after a REPEAT_MODE_ONE loop / after some system
   dialogs** on Android 16 (it showed `c2.goldfish.h264.decoder kind=hardware` on open). This is
   investigated in `PHASE2_JANK_RESUME_INVESTIGATION.md` §3 as a separate honesty finding.
