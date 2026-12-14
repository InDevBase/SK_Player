# GLM audit round 13
model: GLM
scope: app/src/main/java/com/skplayer/app/ui/player4/ — Player4State.kt, Player4Activity.kt, Player4NotificationService.kt (cross-checked against PlaybackQueueManager.kt, PlaybackEngineHolder.kt, MediaItems.kt, Media3Backend.kt, PlayerScreen.kt, Player4Prefs.kt, Metrics.kt and AndroidManifest.xml to verify or refute claims; those files were not audited in full)

## Findings

### G13-01 | high | Player4Activity.kt:198 (evidence also 201, 438-441, Player4State.kt:856-862)
- evidence: `refreshAutoEnterPip()` is called at line 198 inside the `remember { Player4State(...).also { ... } }` block, but the class field `state` is only assigned at line 201 (`state = playerState`). `refreshAutoEnterPip()` (line 438) starts with `val st = state ?: return`, so on every first composition — including after `recreate()` — the call at 198 is a guaranteed no-op. The other call sites are `onPlayStateChanged` (fires only on a play-state *change*) and `onNewIntent` (only on a singleTop relaunch). In the reopen path (background audio on, engine already playing), `openRequested()` takes the `adopt()` branch (Player4State.kt:856), which assigns `isPlaying = exo.isPlaying` directly (line 862) and produces no `onIsPlayingChanged`/`onPlaybackStateChanged` event because the engine was already playing and ready — so nothing ever calls `refreshAutoEnterPip()` with a live `state`.
- repro: enable background audio, start a clip, back out of the player (audio keeps playing), reopen the player from the library while the audio plays, then press Home on an Android 12+ device.
- expected: `setPictureInPictureParams` is applied with `autoEnterEnabled = true` (PipPolicy.shouldEnter is true for a playing, unlocked player), so leaving the app opens PiP — the behaviour the G12-01 comment claims is wired.
- actual: `setAutoEnterEnabled` is never called on this path (the flag stays at its default `false`), so no PiP window opens until the user manually pauses and plays once, which finally fires `onPlayStateChanged`.
- suggested fix: pass the state explicitly — `st.onPlayStateChanged = { refreshAutoEnterPip() }` stays, but replace the bare `refreshAutoEnterPip()` at line 198 with a variant that takes the instance (e.g. `refreshAutoEnterPip(playerState)` reading the parameter, not the field), or move the call after line 201 / into a `SideEffect { }`.
- verification requirement: instrumented test on API 31+: start background audio, destroy and recreate Player4Activity while `isPlaying == true`, assert `getLatestPictureInPictureParams()` (or a shadow equivalent) reports autoEnterEnabled=true without any play/pause toggle; plus a debug-bridge assertion that `pipParams(autoEnter)` was applied within one frame of composition.

### G13-02 | medium | Player4Activity.kt:146-201
- evidence: the entire engine bring-up — `Player4State` construction (which calls `exo.addListener`, starts the 200 ms ticker, and `exo.playWhenReady = true` for a screen-owned engine), `st.applyPreferences()` (SharedPreferences writes, `orientationWriter` → `requestedOrientation`), `st.onReady` (starts a foreground service via `Player4NotificationService.show`), `st.openRequested()` (→ `exo.prepare()`, seeks), and `refreshAutoEnterPip()` (→ `setPictureInPictureParams`) — runs inside a `remember { }` calculation during composition.
- repro: any time Compose runs a speculative/discarded composition for this content (e.g. a recomposer restart, or the content being composed and abandoned); the engine is prepared, a foreground service may be started, and the listener is attached to a process-owned engine whose `detach()` is only ever called from `onDestroy` for the state instance the activity kept.
- expected: composition must be side-effect free; engine start-up belongs in `LaunchedEffect`/`SideEffect` keyed on the state, so a discarded composition leaves no started service, no prepared engine and no leaked `Player.Listener` on the holder's long-lived engine.
- actual: a composition that Compose throws away still started playback, persisted preferences, rotated the window and attached a listener + ticker to the process engine that nothing will ever remove (the `rememberCoroutineScope` dies, cancelling the ticker, but the listener stays).
- suggested fix: keep `remember { Player4State(...) }` for the object only and move the `.also { ... }` body into `LaunchedEffect(Unit)`/`SideEffect` (with the ordering preserved: applyPreferences → onReady → openRequested → onPlayStateChanged), and route the `requestedOrientation` write through the same effect.
- verification requirement: a Compose test that forces a discarded composition (or two `setContent` rounds) and asserts `holder.backend.exoPlayer` has exactly one `Player4State` listener and no second `startForegroundService` call was made.

### G13-03 | medium | Player4State.kt:277 (with 1013-1025)
- evidence: `syncQueueState()` line 277 reads the engine speed back into the UI field: `runCatching { exo.playbackParameters.speed }.getOrNull()?.let { if (it != speed) speed = it }`. `syncQueueState()` is invoked from `onMediaItemTransition` (line ~316 area). During a hold-to-2x gesture, `startHold()` (line 1018) sets the engine speed to `Behaviour.SPEED_HOLD` (2.0f, Metrics.kt:83) while the user's chosen speed stays in `speed`; if a transition fires during the hold (clip end, REPEAT_ALL advance, next tap), line 277 copies 2.0f into `speed`. `endHold()` (line 1021) then calls `exo.setPlaybackSpeed(speed)` — pinning 2x permanently, and the speed dialog now shows 2.0x.
- repro: long-press the video for 2x hold while a clip is within ~200 ms of its end (or tap Next during the hold); release after the transition.
- expected: the temporary hold value is scoped to `holdSpeed`; `endHold()` restores the user's previously chosen speed (e.g. 1.0x).
- actual: playback continues at 2x after the gesture ends and the speed dialog shows 2.0x.
- suggested fix: guard the read-back, e.g. `if (!holdSpeed) runCatching { exo.playbackParameters.speed }...` in `syncQueueState()`, or read `playbackParameters.speed` only when `holdSpeed == false`.
- verification requirement: a unit/instrumented test that starts a hold, forces a media-item transition, calls `endHold()`, and asserts `exo.playbackParameters.speed` equals the pre-hold speed and the `speed` state field is unchanged.

### G13-04 | medium | Player4State.kt:1348 (with 1068-1081)
- evidence: `detach()` line 1348 cancels `sleepJob` (and `ticker`, which enforces the A-B loop at lines 809-810). In background-audio mode (`processOwned == true`) the engine keeps playing after the screen is destroyed (Player4Activity.onDestroy only detaches), so a sleep timer set via the Tools drawer ("Sleep Timer", DrawerSection.TOOLS at line 47) is silently disarmed while the audio it is supposed to stop keeps playing. Unlike A-B repeat, this limitation is nowhere stated or handled — the A-B case got an explicit comment (G7-04/G8-03), the sleep timer did not.
- repro: background audio on, set Sleep Timer to 5 min, back out of the player; audio continues past the deadline and forever.
- expected: the sleep timer pauses the engine at the deadline even when the screen is gone (it is a playback rule, like the engine-level repeat), or the row is disabled/greyed with an explanation in background-audio mode.
- actual: the timer never fires; `sleepJob` was cancelled with the composition scope.
- suggested fix: move the sleep countdown to a scope that outlives the screen — e.g. the holder exposes `setSleepTimer(minutes)` driven from its own scope (the holder outlives the screen), with the screen's field mirroring it; alternatively document and disable the row when `processOwned` and the screen is the only owner.
- verification requirement: instrumented test with background audio on: set a 1-minute timer, destroy the activity, fast-forward the clock, assert `exo.isPlaying == false` (or that the row is disabled in the drawer).

### G13-05 | medium | Player4NotificationService.kt:78-79 (with 34-68)
- evidence: `refresh()`'s doc says "(the next ticker update also does this)" — the service contains no ticker and registers no `Player.Listener`; the notification is only re-rendered inside `onStartCommand` for explicit Play/Pause/Next/Previous actions. Nothing updates it when the engine auto-advances to the next item (REPEAT_ALL / queue end), or when playback stops for an external reason (audio-focus loss, error, `STATE_ENDED` in OFF mode): the title and the "Playing in the background" text stay stale indefinitely.
- repro: background audio on, queue with REPEAT_ALL, let clip 1 finish in the background; the notification keeps showing clip 1's title while clip 2 plays.
- expected: the notification follows the engine's real state and current item title (the class is documented as "the media notification").
- actual: stale metadata until the user taps an action button.
- suggested fix: register a `Player.Listener` on `holder.backend.exoPlayer` in `onCreate` (removed in `onDestroy`) that calls `refresh()` on `onMediaItemTransition`, `onIsPlayingChanged` and `onPlaybackStateChanged`; delete the false "next ticker update" sentence.
- verification requirement: instrumented test: foreground the service, force a `seekToNextMediaItem()` from outside the service, assert `NotificationManager` posted id 4201 with the new title (e.g. via a shadow NotificationManager).

### G13-06 | medium | Player4NotificationService.kt:68 (with 34-38)
- evidence: `onStartCommand` unconditionally calls `startForeground(NOTIFICATION_ID, buildNotification(title(), playing))` at line 38 and the service returns `START_STICKY` at line 68. After the system kills and restarts the process, `onStartCommand` runs with a null intent against a freshly constructed holder whose engine plays nothing; `title()` falls back to "SK Player", `playing` is false, and a permanent foreground transport notification ("Previous / Play / Next / Stop") is posted with nothing behind it.
- repro: enable background audio, start playback, force-stop/kill the process from the system (or wait for a low-memory kill), let the system restart the sticky service.
- expected: a restarted service with no playback request does not claim an active media session — use `START_NOT_STICKY`, or `if (intent == null) { stopSelf(); return START_NOT_STICKY }` before promoting to foreground.
- actual: a zombie "SK Player · Paused" media notification for an idle engine survives until the user presses Stop.
- suggested fix: change line 68 to `START_NOT_STICKY`, or bail out on `intent == null` before line 38.
- verification requirement: test that kills the process while the service runs and asserts no notification is posted after restart (or that the service stops itself with a null intent).

### G13-07 | low | Player4State.kt:993 (with 1005, 755, 822)
- evidence: `seekTo` clamps with `ms.coerceIn(0L, durationMs.coerceAtLeast(0L))` (line 993; `seekBy` line 1005 does the same). `durationMs` is only set on `STATE_READY` (line 755) and from the ticker (line 822) via `exo.duration.coerceAtLeast(0L)` — for a live stream `exo.duration` is `C.TIME_UNSET` (very negative), so `durationMs` is pinned to 0 and every seek target, A-B clamp and gesture-mapped position collapses to 0 ms.
- repro: open a live/DASH source, drag the seek bar or double-tap seek after READY.
- expected: clamp only against a known positive duration; pass the target through when the duration is unknown.
- actual: the player seeks to 0 regardless of the requested position.
- suggested fix: `val target = if (durationMs > 0) ms.coerceIn(0L, durationMs) else ms.coerceAtLeast(0L)` in both `seekTo` and `seekBy`.
- verification requirement: test with `duration == C.TIME_UNSET`: `seekTo(30_000)` results in `exo.currentPosition` ≈ 30 s.

### G13-08 | low | Player4State.kt:465-471
- evidence: `afterDelete()` — when `remaining.isEmpty()` it sets `entries = emptyList()` and returns (lines 469-471) without stopping the engine; the engine timeline still contains the item whose backing file was just deleted by `deleteCurrent()`/`applyPendingDelete()`, `clip` still shows the deleted title, and decode of the deleted file fails into `onPlayerError` (reported as a failure toast) or plays a stale buffer.
- repro: a queue containing exactly one modifiable file; delete it via the player's Delete row and confirm the system dialog.
- expected: the screen exits to the library or stops the engine and shows an empty state, like the deleted-content path in the rest of the app.
- actual: the player keeps "playing" a deleted file (error toast or frozen last frame).
- suggested fix: in the `remaining.isEmpty()` branch call `exo.stop()` (or `pause()` + `clearMediaItems()`), clear `clip`, and invoke `onExit`/report an empty state.
- verification requirement: instrumented test deleting the only queue item and asserting `exo.playbackState == Player.STATE_IDLE` (or the screen exited) within one frame of the consent result.

### G13-09 | low | Player4Activity.kt:215-222 (with 129, 136, 140)
- evidence: decoder/source failures are delivered into an `AtomicReference` (line 129) and surfaced by an eternal polling loop — `LaunchedEffect(playerState) { while (true) { ...; delay(500) } }` (lines 215-222) — instead of the producers (`onFailure` at 136 and `externalFailure` at 140, both invoked on the app's main thread by Media3Backend) pushing directly to `playerState.reportFailure(msg)`.
- repro: any playback failure; the toast is delayed by up to 500 ms and the coroutine wakes every 500 ms for the whole session even when nothing fails.
- expected: an event-driven failure channel (direct call or a `mutableStateOf` written by the callback); no periodic polling.
- actual: constant polling, delayed user-visible failure, and an extra composition invalidation per failure.
- suggested fix: set `engine.externalFailure = { f -> playerState.reportFailure(f.message(isNetwork = false)) }` after the state exists (and pass a state-backed lambda into the fresh-engine constructor path), then delete the polling LaunchedEffect and the AtomicReference.
- verification requirement: test that a `PlaybackFailure` from the backend reaches `state.lastError` synchronously (same main-loop pass) with the polling loop removed.

### G13-10 | low | Player4NotificationService.kt:103
- evidence: `.setSmallIcon(android.R.drawable.ic_media_play)` — the platform media drawables are full-colour UI glyphs, not alpha-masked status-bar icons; in the status bar (pre-O) and on some OEM shade renderers they draw as a coloured/filled blob instead of the app's monochrome icon.
- repro: post the notification and look at the status bar icon.
- expected: a white-on-transparent vector from the app's own resources (as every other notification in the app should use).
- actual: a platform play-triangle glyph that does not follow the status-bar icon spec.
- suggested fix: add `res/drawable/ic_stat_playback.xml` (white vector) and use it for `setSmallIcon` (the `addAction` icons at lines 111-115 are fine as they are).
- verification requirement: screenshot of the status bar on API 26+ and pre-26 showing the monochrome icon.

### G13-11 | low | Player4State.kt:1299-1301 (and 1314-1316)
- evidence: `selectAudio` builds params then runs `exo.currentTracks.groups.forEach { params.clearOverridesOfType(C.TRACK_TYPE_AUDIO) }` — `clearOverridesOfType` is not per-group, so the loop calls it N times (once per track group) where once suffices; the identical pattern exists for text at line 1316. Pure redundancy, no behavioural difference, but it reads as if the call were group-scoped.
- repro: code inspection (called on every audio/subtitle pick).
- expected: a single `params.clearOverridesOfType(C.TRACK_TYPE_AUDIO)` call outside the loop.
- actual: one redundant call per track group.
- suggested fix: replace both `forEach` blocks with a single direct call.
- verification requirement: existing track-selection unit tests still pass after the change (behaviour-neutral refactor).

No critical findings: nothing in scope is a guaranteed crash, data loss, or a control that is entirely non-functional — the flagged items are a dead call path (G13-01), in-composition side effects (G13-02), state corruption under a gesture race (G13-03), and background-mode contract gaps (G13-04..06).

## Not audited / limits
- Runtime behaviour was not exercised — no emulator/device run, so all findings are from static reading; line numbers refer to the files as read in this session.
- PlayerScreen.kt, Dialogs.kt and Gestures handling were only spot-checked (brightness wiring at PlayerScreen.kt:130-148 and the ON_STOP pause at PlayerScreen.kt:157-167 were verified to refute/confirm claims in the audited files). Touch target sizes, gesture conflict resolution, TalkBack semantics and content descriptions live there and are out of this round's file scope.
- Media3Backend internals (decoder probe, retry path), AudioEnhance (equalizer/boost sessions), PlaybackEngineHolder owner registry and PlaybackService were read only as far as needed to verify cross-file claims; their full correctness was not audited.
- Media3 1.4.1 API behaviour (e.g. exact `startForeground` deadline semantics, NOT_EXPORTED broadcast delivery to PendingIntent senders) was taken from knowledge, not from a running 1.4.1 dependency tree; no dependency versions were checked.
- Unit/UI test suites were not run, so no pass/fail evidence exists for the current baseline.

## End
AUDIT-DONE
