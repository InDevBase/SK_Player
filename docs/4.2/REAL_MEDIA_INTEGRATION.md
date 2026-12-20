# Real media integration — SK Player 4.2 (preview.5)

Baseline for this round: `f49d5ac` (preview.4). Every claim below was produced on the container
device (Android 11, 1080×1920, landscape via `wm size 1920x1080`) with real files pushed into
`/sdcard/Movies` and indexed by MediaStore. Where something is not verified, it says so.

## 1. What the player plays now

| source | how it reaches the player | status |
|---|---|---|
| the device library (MediaStore) | preview build starts on the real library; tapping a folder/video opens the 4.2 player with the whole folder as its queue | **working** — `clip=content://media/external/video/media/27`, `q=0/9` |
| external `ACTION_VIEW` / shared file | MainActivity hands the URI to `Player4Activity` (preview build only) | **working** — six real files opened this way |
| picked file (`ACTION_OPEN_DOCUMENT`) | system picker result routed to `Player4Activity` in the preview build | **working** (preview.6) — real DocumentsUI pick: `picker-opens-player4` |
| bundled demo clips | `--ez demo true` (tests/harness) or a device with an empty library | **working** |

The queue is the shipped `PlaybackQueueManager`: the Media3 timeline *is* the queue, so
Next/Previous, shuffle and repeat are the engine's own behaviour, and the media notification and
any future session controller see the same order.

```
apps taps a folder  ->  Player4Activity.intentFor(entries, index, startMs)
                    ->  Player4State.setQueue()  ->  PlaybackQueueManager.setAll()
                    ->  ExoPlayer.setMediaItems(...)  (one engine, real queue)
```

Resume history, per-item subtitle/A/V offsets and the watched list are keyed by the item URI, so a
`content://` id never collides with an asset name (audit G11-12 moved the offsets onto the shipped
SHA-256 key helper).

## 2. Formats that were actually played

Files generated with ffmpeg, pushed to `/sdcard/Movies`, scanned into MediaStore, opened through
the library and through `ACTION_VIEW`:

| file | container / codecs | result |
|---|---|---|
| `real_h264_aac.mp4` | MP4, H.264 + AAC | plays, `OMX.google.h264.decoder` |
| `two_audio.mkv` | Matroska, H.264 + 2 AAC tracks | plays, both audio tracks listed, switch works |
| `real_vp9.webm` | WebM, VP9 + Opus | plays, `OMX.google.vp9.decoder` |
| `real_mpeg4.avi` | AVI, MPEG-4 Part 2 + MP3 | plays, `OMX.google.mpeg4.decoder` (needs ~8 s probe time) |
| `four_k.mp4` | MP4, 3840×2160 H.264 | plays |
| `long_60s.mp4` | MP4, 60 s | plays, seek/next/prev correct |
| `long_feature.mkv` | MKV, 20 min | plays; used for the long-duration run |
| a missing MediaStore id | — | **reported**: `err=This_file_could_not_be_opened.` |

A file the platform cannot decode is not silently ignored: the classified
`PlaybackFailure.message()` sentence is shown and stored in `SKSTATE err=` so a harness can assert
it (verified with a nonexistent id).

## 3. Background audio and the media notification

The preview.4 build kept playing in the background but never showed a notification: starting the
shipped `MediaSessionService` as a foreground service tripped Android's `startForeground` deadline
and killed the process.

preview.5 adds `Player4NotificationService`, which:

* takes the foreground immediately in `onStartCommand` (no deadline to miss),
* shows the item title, "Playing in the background" / "Paused", and four actions
  (previous, play/pause, next, stop),
* drives the *process* engine (`PlaybackEngineHolder`) directly, so the actions work with no
  activity attached,
* is hidden when the user turns background audio off, together with the process engine.

Verified on device:

| check | result |
|---|---|
| notification present | `id=4201`, `channel=sk_player_playback`, 4 actions |
| text while playing | "SK Player / now / Playing in the background" |
| PAUSE action (tapped in the shade) | player paused, notification text becomes "Paused", action becomes PLAY |
| playback continues in background | position 1 759 → 20 018 ms (clip end) with the screen on the launcher |
| turning background audio off | notification count 2 → 0, service count 2 → 0, `owner=process` → `owner=screen` |
| `startForeground` violations | **0** |

## 4. Rename, delete, share

* **Share** sends the real `content://` URI as `EXTRA_STREAM` with a read grant (assets fall back
  to a text share).
* **Rename** writes `DISPLAY_NAME` through MediaStore. Android 11 returns
  `RecoverableSecurityException` for files the app does not own, so the screen launches
  `MediaStore.createWriteRequest` consent and re-applies the rename on approval.
* **Delete** uses `MediaStore.createDeleteRequest` for the same reason and retries the delete after
  consent.

Verified end to end: the system dialog "Allow SK Player to modify this video?" appeared, ALLOW was
tapped, `/sdcard/Movies/real_h264_aac.mp4` became `real_renamed.mp4`, and `real_vp9.webm` was
removed from the device. Bundled assets refuse both operations and say why.

## 5. Test coverage added this round

| test | what it proves |
|---|---|
| `harness/p5_media_suite.sh` (15 checks) | formats, library tap, folder queue, rotation, home/return, per-item offsets, background audio + notification, 60 s stability |
| `RealMediaTest` (9 JVM tests) | queue clamping, rename/delete eligibility, real format summaries, notification titles, offset bounds |
| `IntegrationPolicyTest` (10 JVM tests) | PiP, resume rules, gesture zones, boost clamp |

`app` suite: **354 tests, 0 failures** (345 before this round).

## 6. Not done / blocked

* The system picker (`ACTION_GET_CONTENT`) still opens the 4.1 player; only the library, folder
  taps and external VIEW intents reach the 4.2 player.
* No physical device: sensor rotation, thermal behaviour, Doze, HDR, Bluetooth routing, TalkBack
  speech and 120 Hz touch latency are **blocked**, not passed.
* PiP is exercised on Android 11 only; the Android 12+ auto-enter path is implemented and its
  logic is unit-tested through `PipPolicy`, but no 12+/13/14 device was available.
* AVI probing takes ~8 s on this container; the suite waits for it instead of hiding it.


---

# Preview.6 completion (release-candidate round)

Added after the preview.5 real-media round. All claims below were produced on the same container
emulator (Android 11 / API 30, software codecs); no physical device was available.

## Closed preview.5 gaps

| gap | resolution | device evidence (`research/4.2-evidence/p6/suite.tsv`) |
|---|---|---|
| system picker opened the 4.1 player | preview build routes `ACTION_OPEN_DOCUMENT` results to `Player4Activity` | `picker-opens-player4`: DocumentsUI selection → `content://com.android.providers.media.documents/...`, `q=0/1` |
| sleep timer was screen-scoped | process-scoped `SleepTimer`, persisted deadline, pauses the process engine when no screen is attached | `sleep-timer-background`: paused on the launcher, notification text `Paused`, `livePos` stable |
| external `content://` share needed storage permission | `externalOpensImmediately` (content/asset immediate; file waits for grant/permission) | `external-grant-plays-without-permission`: plays with `READ_EXTERNAL_STORAGE` revoked |
| pending share lost on recreation | saved `STATE_PENDING_EXTERNAL`, restore only when present | `pending-external-survives-recreation`: density recreation while the permission dialog is open, then ALLOW opens the file |
| notification Stop unreachable on Android 11 | platform `Notification.MediaStyle` (compact Previous/Pause/Next + full expanded row) | `notification-actions`: real shade taps for Pause, Play, Next, Previous, Stop |
| preview restore used the 4.1 screen | preview cold start opens the 4.2 player with the restored queue/index/position | `stored-session-opens-player4`: `q=0/2`, `livePos=13699` from a 12 s stored position |
| library metadata missing in Properties | queue metadata encoded into `Player4Activity` intents | `library-metadata-properties`: `Details=480 x 270 · 12 s · Movies` |
| delete of a non-current item re-buffered playback | timeline shortened with `queue.removeAt` | `delete-non-current-keeps-playing`: `livePos 4624→7715→9965`, clip unchanged, `q 0/3→0/2` |
| settings sheet could show stale rows after a toggle | dialog revision is read inside the settings composable (Compose strong skipping) | `settings-refresh-stays-open`: dialog stays `Settings`, pref flips, row updates |
| "Play from beginning" resumed | explicit start policy (negative resume, 0 beginning, positive restore) | JVM test + p4 hit-test resume unchanged |

## Test coverage added this round

| layer | what | count/result |
|---|---|---|
| JVM unit tests | `Round22PolicyTest`: external-open gating, queue reconciliation, delete-in-place policy, share kind, honest properties, queue metadata round-trip, start policy, sleep-timer arithmetic | 12 new tests; suite **366 tests, 0 failures** |
| device suite | `harness/p6_suite.sh` (real picker, external grant, pending recreation, stored-session restore, settings refresh, library Properties, delete non-current, background sleep timer, notification actions, notification body) | **16 / 16 PASS** (including the background single-notification and sleep-timer-after-exit checks) |
| device suite | `harness/p6_perf.sh` (real-UI burst, paused UI burst, idle, background CPU, paused background CPU) | see `PERFORMANCE_REPORT.md` §preview.6 |
| regression suites | `p4_hit_test.sh`, `p4_land_toolbar.sh`, `p5_media_suite.sh` | 14/14, 7/8 (adb double-tap injection), 16/16 after harness determinism fixes |
| captures | screenshots of every screen/menu/setting/gesture/PiP/boost/background notification, walkthrough + picker recordings, crash scan | `research/4.2-evidence/p6/`, `artifacts/4.2/video/` |

## Still not verified (unchanged hardware limits)

* No physical Android phone was available, so sensor rotation, thermal behaviour, Doze, HDR,
  Bluetooth/headphone routing, TalkBack speech and real 60/90/120 Hz pacing remain **BLOCKED**.
* Android 12+ (API 31+) could not be tested: the only authorized virtual device runs Android 11.
  PiP auto-enter on 12+ and the Android 13+ `POST_NOTIFICATIONS` dialog remain code/unit-level
  checks; the emulator verified the Android 11 permission path.
* Two-finger pinch and real double-tap injection are still not possible through adb; pinch was
  exercised through the debug command and the double-tap rule through unit tests.
* A 60-minute continuous playback and a 300-file library stress run are recorded separately in
  `research/4.2-evidence/p6/` (see `LONGRUN_REPORT.md`).
