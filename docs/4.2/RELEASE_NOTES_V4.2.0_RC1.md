# SK Player 4.2 — release candidate 1 (preview channel)

The completion of the 4.2 preview line. It keeps every capability of 4.1 (the release/debug
builds are untouched) and closes the gaps that preview.5 listed as open: the system file picker,
a process-scoped sleep timer, Android 11 notification controls including Stop, honest external
URI handling, and the round-19/20 audit findings. It also fixes the performance issues found in
this round and the integration defects found with independent emulator testing.

- APK: `sk-player-4.2-rc.1.apk` (package `com.skplayer.app.preview`, coexists with your 4.1
  install; versionName `4.1.0-preview`, versionCode 28 — same isolated preview id as preview.5)
- Branch: `develop/4.2` at the commit/tag `v4.2.0-rc1`; baseline `develop/4.1` = `6b441ac`
- NOT published to Google Play; NOT a modification of 3.5.1 or `develop/4.1`

## What is new since preview.5

### Features completed

- **System file picker → 4.2 player.** "Choose video" (permission screen, empty library, library
  menu) now opens the system document picker and hands the picked `content://` document to the
  4.2 player. Verified with real DocumentsUI navigation (`picker-opens-player4`; recording
  `sk-4.2-rc1-picker-demo.mp4`).
- **Process-scoped sleep timer.** The timer no longer dies with the player screen: the deadline
  is persisted, works with background audio, and still fires after leaving the player to the
  library (the process engine pauses and the notification flips to "Paused").
  Verified by `sleep-timer-background` and `sleep-timer-after-screen-exit`.
- **Notification controls.** The notification is now a platform `MediaStyle` notification with
  Previous / Play-Pause / Next / **Stop** reachable in the Android 11 shade (the plain 4-action
  notification hid Stop behind Android's 3-action limit — found by real shade testing). Swiping
  the paused notification away also stops the session. Verified by real shade taps for every
  action (`notification-actions`).
- **Network links** in the preview build open in the 4.2 player (shared `MediaEntry` path).
- **Honest Properties** for library files: dimensions/duration/bucket travel with the queue into
  the player intent; externally opened files say "not provided by the source" and "unknown"
  instead of a fake 0:00 (`library-metadata-properties`).
- **"Play from beginning"/replay** really starts at 0 (previously it resumed because 0 and -1
  both hit the resume branch). Start policy is unit-tested; normal resume still works.

### Audit findings fixed (rounds 19 and 20)

All confirmed findings from `docs/4.2/audit/round-19-glm.md` and `round-20-glm.md` were fixed:
preview stored-session restore opens the 4.2 player (G19-01); a granted `content://` share plays
without the storage permission (G19-02); a pending share survives recreation — plus a null-assign
bug that wiped it (G19-03); one provider query (G19-04); honest non-persistable picker grant
warning (G19-05); PermissionScreen semantics (G19-06); `adopt` adds the item (G20-01); decoder is
no longer polled (G20-02); `onPause` respects process ownership (G20-03); dialog refresh no longer
clears the sheet (G20-04) and the row actually updates (Compose strong skipping, found on device);
deleting a non-current item keeps playback running (G20-05); network URLs share as text (G20-06);
duration on tracks-changed (G20-07); queue reconciliation only uses the index when the timeline
matches (G20-08); Properties honesty (G20-09); guarded seek start (G20-10); clip fallback no
longer shows a demo title for a real file (G20-11).

Round 21 of the automated GLM runner could not start: the free capacity was exhausted mid-session
and no report was invented (`docs/4.2/audit/round-21-pty.log`). The audit loop state and this
limitation are recorded in `GLM_AUDIT_FINDINGS.md`.

### Independent emulator findings fixed

- **Critical: four feature dialogs crashed the app.** Video information, Sound Boost, Equalizer
  and Subtitle style threw `IllegalStateException: Vertically scrollable component was measured
  with an infinity maximum height constraints` because they nested a second `verticalScroll`
  inside the dialog shell's scrolling column. Found while verifying the crash scan and the
  screenshot evidence (13 byte-identical captures exposed it); the inner scroll wrappers were
  removed and a 19-dialog sweep now verifies every dialog opens without changing the process.
  The previously captured p4/p6 screenshots and both recordings were recaptured.
- **Repeated external opens stacked activities and engines.** Each VIEW while the player was open pushed a new MainActivity + Player4Activity pair (5 activities after three opens) and kept the old screen-owned ExoPlayer alive. `launchPlayer4` now uses CLEAR_TOP + SINGLE_TOP so the existing player adopts the new queue through `onNewIntent`; the task stays `[Main, Player4]` and the new file plays.
- **Duplicate notification + paused external open in background-audio mode.** With background
  audio enabled, the 4.1 library's NowPlayingBar bound the legacy `PlaybackService`, which posted
  its own Media3 notification (id 1001) next to the 4.2 one (4201) and restored a paused queue
  into the shared engine before the 4.2 player loaded — an external share opened paused. Fixed:
  the preview build does not bind the 4.1 session in the library bar (debug/release 4.1 keeps
  it), and explicit opens always start playback (`openQueue(..., startPlaying = true)`). Verified
  by three device checks, including Back-to-library while playing.
- **Settings sheet stale row** after toggling "Resume where I stopped" (same strong-skipping
  cause as above) — fixed and verified by real taps.
- **Notification Stop unreachable** (see above).

## Verification gates

| gate | result |
|---|---|
| `:app:testDebugUnitTest --rerun-tasks` | **366 tests, 0 failures** (354 existing preserved + 12 new in `Round22PolicyTest`) |
| `harness/p4_hit_test.sh` | **14 / 14** |
| `harness/p4_land_toolbar.sh` | **7 / 8** — only `land-double-tap-forward`, which adb cannot inject (unit-tested policy) |
| `harness/p5_media_suite.sh` | **16 / 16** (formats, library tap, queue, rotation, home/return, offsets, background audio + notification, 60 s stability) |
| `harness/p6_suite.sh` | **16 / 16** on the final RC build (picker, external grant, pending recreation, stored-session restore, settings refresh, **sweep of all 19 dialogs without a crash**, library metadata, delete non-current, background sleep timer, notification actions, notification body, background single-notification checks, sleep timer after screen exit) |
| `harness/p6_perf.sh` paired A/B | interaction-burst janky frames 5.71 % → 2.30 % and 9.13 % → 3.29 %; idle frames unchanged; background CPU dominated by software decode (no measurable change) — full table and honest caveats in `PERFORMANCE_REPORT.md` |
| long playback | 65-minute continuous run with 30/60-minute checkpoints + a final-build 30-minute run — `LONGRUN_REPORT.md` |
| large library | 300-file folder scan/load/scroll/queue — `research/4.2-evidence/p6/library-stress.tsv` |
| lifecycle stress | 10 cycles of launch/home/return/rotation/dialog/lock + background on/off — `lifecycle-stress.tsv` |
| crash scan | 0 new `FATAL EXCEPTION` / ANR after the dialog-scroll fix: dropbox `data_app_crash` count unchanged (3 old entries from the pre-fix capture, 0 new) across the final suites; `crash-scan.txt` is empty |
| evidence | 34 fresh screenshots (`research/4.2-evidence/p6/screens/`), two recordings (`sk-4.2-rc1-walkthrough.mp4`, `sk-4.2-rc1-picker-demo.mp4`), comparison PDF, all audit reports |

The test matrix is in `docs/4.2/FEATURE_MATRIX_RC1.md`; the complete feature list in
`COMPLETE_FEATURE_INVENTORY.md`; the fix-by-fix history in `AUDIT_FIX_HISTORY.md`.

## Not verified here (stated, not hidden)

1. **No physical Android phone.** Sensor rotation, thermal behaviour, Doze, HDR, Bluetooth /
   headphone routing, TalkBack speech and true 60/90/120 Hz pacing are NOT VERIFIED. Everything
   above ran on the Android 11 container emulator with software codecs.
2. **No Android 12+ device.** PiP auto-enter (`setAutoEnterEnabled`) and the Android 13+
   `POST_NOTIFICATIONS` flow are implemented and unit/code-checked; the Android 11 PiP and
   permission paths were verified on the emulator.
3. Two-finger pinch and real double-tap cannot be injected by adb on this container; they are
   covered by debug commands and unit tests.
4. Residual interaction jank on the emulator is dominated by `OMX.google.h264.decoder`
   (software). A hardware-device measurement is required before any further optimisation.
5. Remote casting / Chromecast is not part of 4.2.

## Install

```
adb install -r sk-player-4.2-rc.1.apk
```

`com.skplayer.app.preview` installs next to your 4.1 install; the production package and the
separate monetization branch are untouched. No playback advertisements. Not on Google Play.
