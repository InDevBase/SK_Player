# Real media integration — SK Player 4.2 (preview.5)

Baseline for this round: `f49d5ac` (preview.4). Every claim below was produced on the container
device (Android 11, 1080×1920, landscape via `wm size 1920x1080`) with real files pushed into
`/sdcard/Movies` and indexed by MediaStore. Where something is not verified, it says so.

## 1. What the player plays now

| source | how it reaches the player | status |
|---|---|---|
| the device library (MediaStore) | preview build starts on the real library; tapping a folder/video opens the 4.2 player with the whole folder as its queue | **working** — `clip=content://media/external/video/media/27`, `q=0/9` |
| external `ACTION_VIEW` / shared file | MainActivity hands the URI to `Player4Activity` (preview build only) | **working** — six real files opened this way |
| picked file (`ACTION_GET_CONTENT`) | not routed to the 4.2 player yet | **open** — 4.1 path still handles the picker |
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
