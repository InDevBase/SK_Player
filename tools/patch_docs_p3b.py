import io

p = 'WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()
anchor = "## Session 12 — P3 background playback + MediaSession (feature branch)"
block = """## Session 13 — P3 lifecycle hardening + persistent queue

Branch `feat/p3-background-playback`. `main` (`2d60862`) untouched, PR #10 not merged,
PR #11 open.

### Audit findings P3-01…P3-05

| ID | Finding | Fix | Evidence |
|---|---|---|---|
| P3-01 | `release()` did not clear the singleton | Idempotent `release()` under one lock: marks the holder closed, releases queue/equalizer/backend, clears the static instance. `get()` never returns a closed holder (`peek()`/`isClosed()`), and creation is lock-guarded so two threads cannot build two engines. A later `get()` builds a fresh engine. | review + build |
| P3-02 | Local and background players could coexist | `PlaybackOwnership` + `EngineOwner` state machine: entering a screen performs an explicit transition (release previous engine **first**, start/stop the service), leaving ends a local owner and keeps a background one. `PlaybackOwnershipPolicy` is pure and tested (4 tests). | `P3LifecycleTest` |
| P3-03 | Foreground-service startup, delayed preparation, failed playback, permissions, task removal, destruction | The service is started only from `STATE_READY`/first playing, never on a bare screen open, so the platform start deadline cannot be missed with nothing to play. `startForegroundService` failures are **surfaced** to the player (`Background audio could not start`) instead of swallowed. Without the notification permission (Android 13+) background audio is not started and the user is told. `PlaybackService.onCreate` builds the session in `runCatching`, logs and `stopSelf()`s on failure; `onTaskRemoved` stops when nothing plays; `onDestroy` releases the engine. | review + build |
| P3-04 | Engine getters touched from renderer threads | The media id and both sync offsets are now **volatile caches** updated on the app thread (`onMediaItemTransition`, `refreshOffsets`). The subtitle decoder and audio processor read only those primitives — no ExoPlayer call happens on a renderer thread. | review |
| P3-05 | NowPlayingBar restarting playback, leaking URIs, unsafe connection | A safe **display title** is stored in `MediaMetadata` (`MediaItems.displayTitle`: query/fragment and user-info stripped, never the media id); the bar falls back to nothing rather than to a URI. Re-entering the player for the media already loaded now **attaches** instead of re-preparing, so the video resumes where it was. The controller connection guards a late completion (`released` flag) and releases the controller instead of leaking it. | `P3LifecycleTest` (title) |

### Persistent playlist queue

`playback/PlaylistQueue.kt` (pure, 10 tests) + `PlaybackQueueManager` (applies the queue
to the single engine) + `QueueStore` (persistence) + `PlaylistQueues` (library-side
writes). The library replaces the queue when a folder is opened, the manager mirrors the
engine's own `shuffleModeEnabled`/`repeatMode`/`currentMediaItemIndex`, and the player's
More menu gained a **Queue** sheet with per-item move up/down/remove plus shuffle and
repeat controls. Media3's own queue is the authority (`setMediaItems`, `moveMediaItem`),
so there is no parallel item list.

Correctness rules covered by tests: index shifting on remove, removing the current item,
reorder that keeps the same track current, repeat off/all/one for next and previous,
duplicate rejection, `playNext` insertion, Unicode/`|`/US-separator round-trip, and
malformed stored data decoding to an empty queue.

### Verification

- **262 tests, 0 failures** (247 preserved + 15 new `P3LifecycleTest`).
- lint **0 errors, 0 warnings**.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-p3b-build.log`).
- Debug APK 20,568,283 B `42a71099…`; release unsigned 14,566,344 B `c780a8b8…`;
  androidTest unchanged.
- Security review: no new dependency (the `media3-session` addition was recorded in
  session 12), no new permission, display titles sanitised so notifications cannot leak
  a path, query string or credentials; secret scan clean.

### Device acceptance (BLOCKED until run)

The consolidated debug APK is `artifacts/4.0/SK-Player-3.5-4.0engine-debug.apk`
(verified against `artifacts/4.0/SHA256SUMS.txt`). Checklist for a device run:
background audio on/off transitions, notification and lock-screen controls, screen-off
playback, notification permission denial, unplugging headphones, task removal, reopen
from the notification (must not restart), queue reorder/shuffle/repeat, and a process
death followed by reopening with the queue intact.

"""
assert anchor in s
s = s.replace(anchor, block + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('WORK_PROGRESS updated')

p2 = 'docs/SK_PLAYER_4.0_CHECKLIST.md'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("| E-02 | Playlist queue | order, next/prev, repeat, survives rotation | JVM + device |",
 "| E-02 | Playlist queue | order, next/prev, repeat, survives rotation | JVM + device | PARTIAL — `PlaylistQueue` policy (10 tests) + `PlaybackQueueManager` on the single engine + persistence + library population + Queue sheet (reorder/shuffle/repeat/remove); device run BLOCKED |")
io.open(p2, 'w', encoding='utf-8').write(t)
print('checklist updated')
