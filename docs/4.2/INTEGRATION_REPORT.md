# Integration report — the 4.2 player inside the real app

Branch `develop/4.2`, base `develop/4.1` @ `6b441ac`.
This is the first branch where `app/` is allowed to change: the mission authorises the
sanctioned integration of the approved 4.2 playback interface with an isolated application id.

## What was integrated

| piece | source | where it now lives |
|---|---|---|
| player chrome, gestures, drawer, dialogs | `playerdemo` (approved in preview.2 / preview.3) | `app/src/main/java/com/skplayer/app/ui/player4/` |
| engine | the shipped Media3 1.4.1 stack (`Media3Backend`, `SyncAwareRenderersFactory`) | reused, never duplicated |
| queue, resume history, sync offsets, decoder preference | new, on top of the shipped models | `Player4State`, `Player4Prefs`, `playback/SyncOffsets.kt` |
| media session / background engine | the shipped `PlaybackEngineHolder` + `PlaybackService` | used only when the user turns background audio on |

Application id of the integrated build: **`com.skplayer.app.preview`** (build type `preview`,
`initWith(debug)`, `applicationIdSuffix = ".preview"`, `versionNameSuffix = "-preview"`), so it
installs next to the shipped `com.skplayer.app` and the debug build without touching either.

The approved home/library, SK branding and the monetisation rules (one banner, no playback ads,
lifetime Ad-Free) are untouched: the preview makes the player activity the launcher only in the
`preview` manifest, and the production manifest changes by exactly one `<activity>` entry.

## Engine ownership — the rule the whole screen follows

```
background audio OFF  ->  screen-owned Media3Backend  ->  released in onDestroy
background audio ON   ->  PlaybackEngineHolder engine ->  the process owns it
```

* `Player4State.processOwned` records which mode a screen is in; the Compose lifecycle observer
  pauses on `ON_STOP` **only** when the screen owns the engine.
* `onDestroy` calls `state.detach()` (saves the position, releases this screen's audio effects)
  for a process-owned engine and `state.release()` for a screen-owned one, then
  `holder.detach(ownerKey)` and `holder.release()` only when no service is serving it.
* The media service is started from `onReady` with `startService`, not
  `startForegroundService`: the app is visible at that moment, and `MediaSessionService`
  promotes itself to the foreground when it posts its notification. Starting it as a foreground
  service before a notification exists made Android kill the process for missing the
  `startForeground` deadline (observed twice, `RemoteServiceException`), which is exactly the kind
  of "works in the demo, crashes in the app" defect this round was meant to find.

## Evidence that the integration is real, not a copy

| claim | how it was checked | result |
|---|---|---|
| the production engine is used | `SKSTATE owner=process` / `owner=screen`, one `ExoPlayer` per mode | `owner=process` with background audio, `owner=screen` without |
| the decoder read-back is the real component | `SKSTATE decoder=… kind=…` | `decoder=OMX.google.h264.decoder kind=software` |
| background audio survives the task | position before/after 6 s on the launcher | `17546 → 31657 ms`, `PlaybackService` present, 0 `startForeground` errors |
| audio effects are real | `SKSTATE boostDb=4.0 readBack=4.0 session=1329 eq=true` | applied and read back from the effect |
| resume works | leave at 12 s, reopen | resumed past 8 s, `IntegrationPolicyTest` covers the rule |
| sync offsets reach the renderer | `suboffset:500` / `avoffset:250` | `subOffset=500`, holder persists per clip |
| landscape controls are reachable | named-node taps in landscape | 7/8 (the only failure is the adb double-tap injection limit) |
| portrait chrome and transport | hit test | 14/14 |

## What this round deliberately does not claim

* **No hardware run.** Every measurement is the container device (1080×1920, 420 dpi,
  landscape forced with `wm size 1920x1080`). Sensor rotation, thermal behaviour, Doze, HDR,
  Bluetooth routing, touch latency at 120 Hz and TalkBack speech are **BLOCKED**, not PASS.
* **No double-tap injection.** adb cannot deliver two taps inside Compose's double-tap window;
  the rule is covered by `IntegrationPolicyTest` instead of being claimed as a device pass.
* **No media notification in this preview.** The process-owned engine keeps playing, but the
  full-screen activity no longer starts the foreground service (see above); the notification was
  not observed, so it is reported as not delivered rather than implied.
* **`app/` diff vs `develop/4.1` is non-zero by design** on this branch. The production suite is
  untouched and still passes 345/345.
