import io

# ---------- WORK_PROGRESS ----------
p = 'WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()
anchor = "## Session 11 — third audit: clock, subtitle path, threading, effect status"
block = """## Session 12 — P3 background playback + MediaSession (feature branch)

Branch `feat/p3-background-playback`, cut from `develop/4.0`. `main` (`2d60862`) and
the 3.5 baseline are untouched; PR #10 is not merged.

### Architecture: one engine owner

`playback/PlaybackEngineHolder.kt` is now the single owner of the playback engine:
one `Media3Backend` (one `ExoPlayer`), one `PlatformEqualizer`, and sync offsets read
from the persisted preferences on every cue/buffer. The activity and the service run
in the same process and therefore share the *same* player instance — there is no
handover step, no second engine and no state to reconcile.

`service/PlaybackService.kt` is a `MediaSessionService` that wraps that engine in a
`MediaSession` and keeps the process in the foreground, which is what makes playback
survive the screen turning off or the activity being destroyed.

### What is implemented

| Requirement | Implementation |
|---|---|
| MediaSessionService with a single engine owner | `PlaybackService` + `PlaybackEngineHolder` (shared engine) |
| MediaController integration | `playback/NowPlayingController.kt` binds to the session and drives `ui/NowPlayingBar.kt` in the library — real play/pause over the session, not a UI-only stub |
| Opt-in background audio | `playback/BackgroundPlayback.kt`, default **off**, switch in the player settings sheet; with it off, behaviour is exactly 3.5 (leaving the screen stops playback) |
| Screen-off playback | foreground service of type `mediaPlayback` + `setWakeMode(C.WAKE_MODE_LOCAL)` on the engine |
| Notification + lock-screen controls | Media3's `DefaultMediaNotificationProvider` through `MediaSessionService`, with a `PendingIntent` that reopens the player |
| Safe foreground-service lifecycle | started only when opted in and when a video opens; `onTaskRemoved` stops the service when nothing is playing so no stale notification remains; `onDestroy` releases the engine |
| Audio focus + headphone disconnect | `setAudioAttributes(..., handleAudioFocus = true)` (already present), `setHandleAudioBecomingNoisy(true)`, `setWakeMode` |
| Controller security | the service is exported because Media3 requires it for system controllers; `onConnect` **rejects** every controller that is neither trusted nor our own package |
| PiP / activity lifecycle | unchanged: the player screen keeps its own lifecycle, and with background audio on the engine simply outlives it; PiP behaviour is untouched |

### Not implemented (stated plainly)

- **Persistent playlist queue, shuffle and reorder.** The queue today lives in the
  library's next/previous callbacks, so a persisted queue needs a model shared by
  library, player and service. It is scoped as the next increment; no placeholder
  control was added.

### Verification

- `testDebugUnitTest`: **247 tests, 0 failures** — every pre-existing test preserved.
- `lintDebug`: **0 errors, 0 warnings**. Two findings were fixed properly rather
  than suppressed blindly: `UnsafeOptInUsageError` on the holder is now
  `@UnstableApi`, and `ExportedService` is documented plus backed by the
  `onConnect` allow-list (the export itself is a Media3 requirement).
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
  assembleRelease`: **BUILD SUCCESSFUL** (`verification/4.0-p3-build.log`).
- APKs: debug 20,551,899 B `bb347d88…` (+855 KB, the `media3-session` dependency),
  release unsigned 14,549,960 B `7a255d1a…`, androidTest unchanged.
- Security review: one new dependency (`androidx.media3:media3-session:1.4.1`,
  Apache-2.0, same licence family as the existing Media3 modules — recorded in
  `docs/LICENSE_COMPATIBILITY.md` and `THIRD_PARTY_NOTICES.md`); three new
  permissions, all required by the platform for media playback
  (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`);
  controller access restricted in code. Secret scan clean.

### Still BLOCKED (device-only)

Notification appearance, lock-screen controls, Bluetooth/system controller
interaction, screen-off behaviour, foreground-service timing under Doze, and PiP
interaction with background audio all need hardware.

"""
assert anchor in s
s = s.replace(anchor, block + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('WORK_PROGRESS updated')

# ---------- checklist ----------
p2 = 'docs/SK_PLAYER_4.0_CHECKLIST.md'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("| D-04 | MediaSession | notification/lockscreen controls work | device |",
 "| D-04 | MediaSession | notification/lockscreen controls work | device | PARTIAL — `PlaybackService` (MediaSessionService) wraps the single engine, notification via `DefaultMediaNotificationProvider`, controller access restricted; **device verification BLOCKED** |")
io.open(p2, 'w', encoding='utf-8').write(t)

# ---------- licence inventory ----------
p3 = 'docs/LICENSE_COMPATIBILITY.md'
u = io.open(p3, encoding='utf-8').read()
u = u.replace("| androidx.media3 (exoplayer, hls, dash, rtsp, ui, common) | 1.4.1 | Apache-2.0 | attribution |",
 "| androidx.media3 (exoplayer, hls, dash, rtsp, ui, common) | 1.4.1 | Apache-2.0 | attribution |\n| androidx.media3:media3-session (P3 background playback) | 1.4.1 | Apache-2.0 | attribution; no native code, no new obligation |")
io.open(p3, 'w', encoding='utf-8').write(u)

# ---------- third party notices ----------
p4 = 'THIRD_PARTY_NOTICES.md'
v = io.open(p4, encoding='utf-8').read()
v = v.replace("| androidx.media3 (exoplayer, exoplayer-hls, exoplayer-dash, exoplayer-rtsp, ui, common) | 1.4.1 | Apache-2.0 | include notice |",
 "| androidx.media3 (exoplayer, exoplayer-hls, exoplayer-dash, exoplayer-rtsp, ui, common) | 1.4.1 | Apache-2.0 | include notice |\n| androidx.media3:media3-session | 1.4.1 | Apache-2.0 | include notice |")
io.open(p4, 'w', encoding='utf-8').write(v)
print('checklist + licence inventory updated')

# ---------- architecture ----------
p5 = 'ARCHITECTURE.md'
a = io.open(p5, encoding='utf-8').read()
anchor5 = "### 3.3 Decoder reporting"
add5 = """### 3.4 Engine ownership (P3)

`playback/PlaybackEngineHolder` owns the single `Media3Backend` (one `ExoPlayer`), the
equalizer and the sync-offset providers for the whole process.
`service/PlaybackService` wraps that engine in a `MediaSession` and runs as a
`mediaPlayback` foreground service. Activity and service share the process, so they
share the player instance: there is no handover and no second engine.

Ownership is **opt-in** (`playback/BackgroundPlayback`, default off). With it off, the
player screen creates and releases its own engine exactly as in 3.5; with it on, the
holder owns it and the screen merely borrows it. The toggle deliberately applies when
the next video opens, because migrating a live engine between owners has no benefit and
would risk the accepted playback behaviour.

"""
if anchor5 in a:
    a = a.replace(anchor5, add5 + anchor5, 1)
io.open(p5, 'w', encoding='utf-8').write(a)
print('architecture updated')
