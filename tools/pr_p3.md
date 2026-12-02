## P3 — Background playback and MediaSession (experimental, not merged)

Branch `feat/p3-background-playback` off `develop/4.0`. Opt-in and off by default, so the accepted 3.5 behaviour stays reachable and the experimental feature can be disabled without a reinstall.

### Architecture: one engine owner

`playback/PlaybackEngineHolder` owns the single engine (`Media3Backend` → one `ExoPlayer`), the equalizer and the sync-offset readers for the whole process. `service/PlaybackService` (a `MediaSessionService`) wraps that engine in a `MediaSession` and runs as a `mediaPlayback` foreground service. Activity and service share one process, so they share one player: **no handover, no second engine, no state to reconcile**.

### Implemented

| Requirement | Implementation |
|---|---|
| MediaSessionService, single engine owner | `PlaybackService` + `PlaybackEngineHolder` |
| MediaController integration | `playback/NowPlayingController` + `ui/NowPlayingBar` — the library shows the current title and pauses/resumes over the session |
| Opt-in background audio | `playback/BackgroundPlayback`, default **off**, switch in the player settings sheet |
| Screen-off playback | `mediaPlayback` foreground service + `setWakeMode(C.WAKE_MODE_LOCAL)` |
| Notification + lock-screen controls | Media3 `DefaultMediaNotificationProvider`; session activity re-opens the player |
| Safe foreground-service lifecycle | started only when opted in and a video opens; `onTaskRemoved` stops it when nothing plays; `onDestroy` releases the engine |
| Audio focus / headphone disconnect | `handleAudioFocus = true` (existing), `setHandleAudioBecomingNoisy(true)`, wake mode |
| Controller security | service exported (Media3 requirement for system controllers) but `onConnect` **rejects** any controller that is neither trusted nor our own package |
| PiP / activity lifecycle | untouched; with background audio on the engine simply outlives the screen |

### Not implemented

**Persistent playlist queue, shuffle and reorder.** The queue lives in the library's next/previous callbacks today; a persisted queue needs a model shared by library, player and service. Scoped as the next increment — no placeholder control was added.

### Verification

- **247 / 247 tests**, 0 failures — every existing test preserved.
- lint **0 errors, 0 warnings** — `UnsafeOptInUsageError` fixed with `@UnstableApi`; `ExportedService` documented and backed by the `onConnect` allow-list.
- clean `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest` successful.
- debug APK 20,551,899 B (＋855 KB, the `media3-session` dependency); release unsigned 14,549,960 B.

### Security review

One new dependency (`media3-session:1.4.1`, Apache-2.0 — licence inventory and notices updated), three platform-required permissions (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`), controller access restricted in code, no new network or storage surface, secret scan clean.

### BLOCKED (device-only)

Notification appearance and actions, lock-screen/Bluetooth control, screen-off behaviour, foreground-service timing under Doze, PiP interaction with background audio.

`main` untouched, PR #10 not merged, this branch not merged until device verification.
