# GLM audit round 15
model: Particle-1 (free-pi model id: `particle`)
scope: `app/src/main/java/com/skplayer/app/ui/player4/{Player4State,Player4Activity}.kt` at HEAD 0525833 — read in full, cross-checked read-only against `PlaybackQueueManager.kt`, `MediaItems.kt`, `PlaybackEngineHolder.kt`, `Media3Backend.kt`, `PlaylistQueue.kt`, `Player4Prefs.kt`, `AudioEnhance.kt`, `DebugBridge.kt`, `PipPolicy.kt`, `PlayerScreen.kt`, `Dialogs.kt`, `PlayerGestures.kt`, `ChromeTap.kt` and `AndroidManifest.xml`
## Findings
No **critical** findings were found in the two in-scope files this round.

### G15-01 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:470-480
- evidence: `afterDelete()` drops the deleted item from `entries` but returns before touching the engine when the queue becomes empty: `if (remaining.isEmpty()) { entries = emptyList(); return }` (475-476). There is no `exo.clearMediaItems()`, `exo.stop()` or `queue.setAll(emptyList(), …)` anywhere in the class (verified by grep: no `clearMediaItems` in Player4State.kt), so the engine keeps the timeline of the file that was just deleted from MediaStore. The empty-queue guards elsewhere test the engine, not `entries` (`nextClip()`/`previousClip()`: `if (exo.mediaItemCount == 0) return`, lines 238, 244), so they still pass, and `syncQueueState()` cannot re-resolve `clip` because `entries.getOrNull(index)` is now null — the toolbar keeps showing the deleted clip's title.
- repro: Open a single-item queue (an external `ACTION_VIEW` open, or a library holding one file — `requestedEntries()` builds a one-element list for both, Player4Activity.kt:319-327), let it play, then Tools → Delete → confirm the system dialog.
- expected: The file is deleted, playback stops, the timeline is empty, and next/previous/queue are inert.
- actual: `entries` is empty while ExoPlayer continues playing the deleted file from its own buffer, `logo`/title still name the deleted item, and `nextClip()`/`previousClip()` keep calling `queue.next()/previous()` over a stale timeline.
- suggested fix: Clear the engine on the empty branch: `queue.setAll(emptyList(), 0); exo.clearMediaItems(); exo.stop()` before `return` (and optionally `showChrome()`), so `mediaItemCount == 0` and the existing guards start working.
- verification requirement: Instrumented test: delete the only queued item, then assert `exo.mediaItemCount == 0`, `exo.isPlaying == false`, `entries.isEmpty()`, and that a subsequent `nextClip()`/`previousClip()` does not resume or throw; plus a device run showing the transport row inert after the delete.

### G15-02 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1343 (and 1358)
- evidence: `selectAudio`/`selectSubtitle` build a `TrackChoice` index against one snapshot of the tracks (`refreshTracks()`, 1305-1334, stores `groupIndex` from `tracks.groups.forEachIndexed`) and then index the *live* list with no bounds check or identity check: `val group = exo.currentTracks.groups[choice.groupIndex]`. `exo.currentTracks` is re-read at click time and can be shorter (or empty) than the snapshot the dialog was composed from — `setQueue()` calls `exo.prepare()` (line 553 in `setQueue`), `onNewIntent` calls `setQueue`, and a queue transition clears and rebuilds the groups.
- repro: In a debug build open Tools → Audio Track (or Subtitle Track) so the dialog is up, then push a new queue into the already-running activity (`adb shell am start … --es … uris` / `cmd:next` via the debug bridge) and tap a track row from the dialog that is still on screen.
- expected: A stale track choice is ignored (or the selection is re-resolved by track id/format), never a crash.
- actual: `IndexOutOfBoundsException` on `groups[choice.groupIndex]` inside a click handler — an uncaught exception in the player activity, at the moment the user taps a list item.
- suggested fix: Resolve the group defensively at click time, e.g. `val group = exo.currentTracks.groups.getOrNull(choice.groupIndex) ?: run { showToast("Track list changed"); dismissDialog(); return }`, and check `choice.trackIndex in 0 until group.length` before building the `TrackSelectionOverride`.
- verification requirement: Instrumented/unit test that mutates the track list under the dialog (or a fakes track supplier) and asserts no exception and a user-visible "track list changed" toast; plus a device run following the repro above.

### G15-03 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1029-1031 (and 1038-1043)
- evidence: `seekTo` clamps with `ms.coerceIn(0L, durationMs.coerceAtLeast(0L))` and `seekBy` with `(live + seconds * 1000L).coerceIn(0L, durationMs.coerceAtLeast(0L))`. `durationMs` is 0 until `STATE_READY` (lines 767, 274) and stays 0 for any item whose `exo.duration` is `C.TIME_UNSET`, because every assignment coerces it to `0L` (`coerceAtLeast(0L)` at 274, 767, 834, 897). While `durationMs == 0` the upper clamp is 0, so every seek target collapses to the start. This is the same defect reported as **G9-05** and is still present.
- repro: Tap a library item and double-tap the right third (or press the landscape `+10 s` button, or call `state.seekTo`) before the engine reports READY; alternatively seek in an item whose duration is `TIME_UNSET`.
- expected: The requested delta is applied; clamping to a known duration only when one is known.
- actual: The player jumps to 0:00 and the "… +10 s" flash confirms a backwards seek.
- suggested fix: Clamp the upper bound only when known: `val max = durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE; val target = ms.coerceIn(0L, max)` in both functions, and stop writing 0 into `durationMs` for `C.TIME_UNSET` (keep `C.TIME_UNSET` or a `hasKnownDuration` flag so the seek bar can disable itself instead).
- verification requirement: JVM test over a pure clamp helper covering `durationMs = 0`, `C.TIME_UNSET` and a real duration; plus a device/`adb` run that double-taps during preparation and asserts `positionMs` increased by the step.

### G15-04 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:504-511
- evidence: `playQueueItem(index)` sets `queueIndex`, calls `queue.playAt(index)` (507), updates `clip`, marks history and loads offsets — it never starts playback. `open()` does exactly that one line more: `exo.playWhenReady = true` (923). `PlaybackQueueManager.playAt` only `seekTo(index, …)`s when the timeline already has the right size (PlaybackQueueManager.kt:79-95), which does not change `playWhenReady`.
- repro: Pause playback, open the overflow → Tools/Queue dialog (`QueueDialog`, Dialogs.kt:471-481, rows call `state.playQueueItem(index)`), and tap another item.
- expected: The chosen item plays (the same gesture works in the drawer's clip list and in `open()`).
- actual: The item is loaded and left paused — the row looks like it did nothing, and the only feedback is that the seek bar/labels changed.
- suggested fix: Add `exo.playWhenReady = true` (or `exo.play()`) after `queue.playAt(index)` in `playQueueItem`, matching `open()`.
- verification requirement: Device/`adb` test: pause, open the queue dialog, tap item 3, assert `exo.currentMediaItemIndex == 3` **and** `isPlaying == true`; repeat for the same tap while already playing to prove no double-start.

### G15-05 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:140 (with :359 and :170-192)
- evidence: The activity installs the only failure sink on the shared engine — `engine.externalFailure = { f -> failures.set(f.message(isNetwork = false)) }` (140) — and removes it in `onDestroy` (`backend?.externalFailure = null`, 359). The process-owned engine exists before and after this screen: `PlaybackEngineHolder` constructs its `Media3Backend` without an `onFailure` argument (PlaybackEngineHolder.kt:89-96), and `Media3Backend`'s default is `= {}` (Media3Backend.kt:39). So while the screen is gone, a `PlaybackException` on the background engine reaches `onFailure(failure)` and `externalFailure?.invoke(failure)` (Media3Backend.kt:72-78) with both channels empty.
- repro: Enable background audio, start a clip, leave the player (engine and notification stay alive), then trigger a decode/network failure — revoke the media permission, delete/truncate the file, or open an unsupported variant from the notification.
- expected: The failure is reported to the user (notification state, `lastError`, a "playback failed" message) exactly as it is while the screen is open.
- actual: The error is dropped silently: playback stops with no explanation, the notification keeps its last snapshot (see G14-05), and `lastError` never sees it.
- suggested fix: Give the holder its own sink (pass `onFailure` when it builds `Media3Backend`, or keep a small failure record on `PlaybackEngineHolder`) and let the notification/service and any future screen read it, instead of making the activity the sole owner of error reporting.
- verification requirement: Instrumented test with background audio on and the activity destroyed: inject a `PlayerError`, then assert the failure is observable (holder record / notification text / re-attached screen shows `lastError`), with a negative control while the screen is attached.

### G15-06 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:65 (with :74)
- evidence: `PlayerDialog.SpecOnly(title, detail)` exists precisely to disclose unwired rows, and `AspectOption.CUSTOM("Custom")` is the one aspect entry that is not wired yet is *not* given a `SpecOnly` treatment: `AspectOption`'s `ratio` returns `null` for `DEFAULT, CUSTOM` (line 76-77), and `AspectDialog` renders every `AspectOption.entries` value as a selectable row (Dialogs.kt:323-329). Selecting "Custom" therefore sets `aspect = CUSTOM`, whose render path is `if (ratio != null) Modifier.aspectRatio(ratio) else Modifier.fillMaxSize()` (PlayerScreen.kt:169-172) — byte-for-byte the "Default" behaviour — and there is no custom-ratio field or input anywhere in the class.
- repro: Video → Aspect Ratio → tap "Custom", then compare with "Default"; also grep the class for any custom-ratio state (none exists).
- expected: Either a working custom ratio, or the same "not wired in this preview" disclosure the other unimplemented rows carry.
- actual: A ratio that visibly does nothing, presented as a working choice — the only unlabelled dead row in that dialog.
- suggested fix: Remove `CUSTOM` from the enumerable list the dialog renders (keep it for a future input) or add `customRatio: Float?` state plus a numeric entry in `AspectDialog`, and show the disclosure text until then.
- verification requirement: Screenshot pair proving "Default" and "Custom" are identical today; after the fix, a screenshot/test where a user-entered ratio produces the expected letterboxing (or the row is gone).

### G15-07 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:85-86 (with :725-728)
- evidence: `ZoomMode.CUSTOM("Custom")` renders as `AspectRatioFrameLayout.RESIZE_MODE_FIT` (PlayerScreen.kt:224-231) — the same mode as `ZoomMode.FIT`. The only difference in the state is that `chooseZoomMode` resets `zoomScale`/pan for `FIT` and for `CUSTOM` leaves whatever pinch zoom was last applied.
- repro: Pinch to 1.6x, choose "Custom", then choose "Fit to screen": the visible geometry is identical except for the retained zoom; no custom crop/scale is offered.
- expected: A row labelled "Custom" either exposes a custom value or is not offered.
- actual: A fifth row that is a synonym for "Fit" that happens to preserve a stale pinch.
- suggested fix: Drop `CUSTOM` from `ZoomMode` (the pinch gesture already provides custom zoom), or wire it to an explicit scale/offset control.
- verification requirement: Screenshots of FIT/CUSTOM/FULL on the same clip showing the documented difference, or the row removed and the zoom dialog down to four real modes.

### G15-08 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:729-730 (with :1128)
- evidence: `var resumePrompt by mutableStateOf<Long?>(null); private set` is never written and never read anywhere in the module (grep over `ui/player4` returns only the declaration). `var hasChromeHint by mutableStateOf(true); private set` is only ever assigned `false` in `showChrome()` (1128) and has no reader, so the "first visit chrome hint" and the "resume from here?" prompt exist as API surface only.
- repro: grep `resumePrompt` / `hasChromeHint` in `app/src/main/java` — no consumer; open the player on a partially watched clip: no resume prompt ever appears.
- expected: Either the hint/prompt UI exists or the state does not advertise it.
- actual: Dead snapshot state in a class whose doc claims it holds "every piece of playback state the UI shows".
- suggested fix: Delete both properties, or implement the readers (e.g. a resume banner driven by `resumePrompt` set in `openRequested()` when `prefs.resumeAt(...)` was non-zero).
- verification requirement: Grep-level check that each property has a writer and a reader, or a screenshot of the implemented hint/prompt.

### G15-09 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1258-1262
- evidence: `onZoom(scale)` multiplies `zoomScale` and has no caller: the pinch path uses `setZoom(next)` (PlayerGestures.kt:95), and grep over the module finds `onZoom` only at its declaration. It is also semantically wrong for the calling convention it mimics (a pinch step passes a ratio, but `onZoom` clamps the *product* to `ZOOM_MIN..ZOOM_MAX` while `setZoom` takes an absolute value).
- repro: grep; then pinch — the working path is `setZoom`, so `onZoom` can never be exercised.
- expected: One zoom entry point.
- actual: Two, one of them dead and subtly different (relative vs absolute), which invites a future patch to wire the wrong one.
- suggested fix: Delete `onZoom`.
- verification requirement: Build + a device pinch still zooming (screenshot/`state.zoomScale` from the debug report), and a grep showing a single zoom mutator.

### G15-10 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:162 (with :145-148, :303)
- evidence: The block is commented "G13-02: composition stays side-effect free … a discarded composition cannot start playback or attach a listener nothing will remove" (145-148), yet the very next statement writes an activity field from inside composition: `state = playerState` (162). That field is the only entry point used by `onNewIntent` (`val st = state ?: return`, 303), by the debug bridge (`state?.handleDebug(cmd)`, 288-294) and by `onDestroy` (358). Relatedly, `Player4State.init` already mutates the engine from the constructor (`if (!processOwned) exo.playWhenReady = true`, Player4State.kt:193), which is also a composition-time effect if the constructor is invoked from `remember` (it is, 150-161).
- repro: Send two library taps back to back while the player is cold-starting (`adb shell am start` with `uris/index` twice, ~50 ms apart, `singleTop`): the second `onNewIntent` can run before the first composition commits and is dropped silently, leaving the first video playing.
- expected: No composition side effects, or the field set from a `SideEffect`/`DisposableEffect`, and intents that arrive before the state exists are queued and applied afterwards.
- actual: Side-effect-style field assignment in composition plus a silent drop of an intent; the surrounding comment claims neither happens.
- suggested fix: Store the pending intent, and set/clear `state` in `SideEffect { state = playerState }` / `DisposableEffect(playerState) { onDispose { state = null } }`; in `onNewIntent`, if `state == null`, keep the intent and apply it once the state exists.
- verification requirement: Instrumented test posting two intents during first composition and asserting the final queue index matches the second intent; plus a grep/lint check that `state` is not assigned directly in the composable body.

### G15-11 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:175
- evidence: `playerState.externalAudioFx = true` is set inside `LaunchedEffect(playerState)` (175), i.e. after the state object — and its `Player.Listener`, added in `Player4State.init` at 811 — already exist. Both session callbacks decide on that flag: `if (externalAudioFx) audioFx.markExternal() else audioFx.attach(sid)` (778) and the same at 808. A session event delivered in the window between construction and the first effect run therefore attaches a second `Equalizer(0, session)`/`LoudnessEnhancer` (AudioEnhance.kt:44-91) to the process-owned session that `PlaybackEngineHolder.equalizer` (PlaybackEngineHolder.kt:87, 103-105) is already controlling — the exact condition the G4-10 comments say must not happen.
- repro: Open the player with background audio on while the process engine is live (screen re-opened from the library after background playback, or a decoder rebuild): the engine can be preparing during that window, so `onAudioSessionIdChanged`/`STATE_READY` may fire before the effect body runs.
- expected: The flag is known before any listener can act on it (constructor parameter), so a background-owned session is never touched.
- actual: A race that silently takes over the engine's audio effects; `audioFx.release()` then also disables the holder's effects while the shared session keeps playing.
- suggested fix: Pass it as a constructor argument of `Player4State` (it is already derivable at construction: `holder != null`) instead of a mutable `var` set from an effect.
- verification requirement: Instrumented test that opens the re-attached screen and asserts `audioFx.boostAvailable == false`/`markExternal` was used and that exactly one `Equalizer` is enabled on the session (via `AudioEffect.queryEffects()` or a holder-level probe).

### G15-12 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:211-218
- evidence: The failure channel is drained by a permanent 500 ms poller: `LaunchedEffect(playerState) { while (true) { failures.get()?.let { … reportFailure(it) }; delay(500) } }` — even though the producer side is already a callback written three lines into `onCreate` (`externalFailure`, 140). This is **G14-11** re-confirmed at the same lines and still unfixed.
- repro: Open the player and idle; the coroutine wakes every 500 ms for the whole session and adds up to 500 ms of latency to any error message that does arrive.
- expected: Event-driven delivery into the existing state, no timer.
- actual: Permanent polling on the main thread plus up to 500 ms delay before a decode failure is shown.
- suggested fix: Write to a `mutableStateOf<String?>`/`Channel` from the existing `externalFailure` and `Media3Backend(onFailure=)` lambdas and collect it once; drop the loop.
- verification requirement: A test that a synthetic failure surfaces in the next frame (no `delay`), plus a trace showing no periodic wakeups while idle.

## Not audited / limits
- Gestures and accessibility cannot be judged from these two files: touch-target sizes, content descriptions and semantics live in `PlayerScreen.kt`, `ChromeTap.kt`, `SeekBar.kt` and `Dialogs.kt` (out of scope this round; the modifier-ordering defect in `LabeledIcon`/`UnlockChip` is already on record as G9-02). Within the in-scope files the only gesture-adjacent surface is the y-based geometry (`isOnChrome`/`isOnSeekRow`, Player4State.kt:653-663), which no code in scope contradicts.
- No build, test run or on-device execution was performed in this round; every finding is static analysis of the cited lines. Where runtime behaviour matters (Media3 throwing on an out-of-range track group, Android disabling earlier `AudioEffect` instances, PiP auto-enter) the claim rests on documented platform/Media3 behaviour, not on a captured stack trace or logcat.
- Recurrences I re-confirmed but did not re-open with new evidence: G14-03 (`pipParams()` without `autoEnter` clobbers auto-enter, Player4Activity.kt:389-411/462), G14-04 (`getInsetsIgnoringVisibility` while bars are hidden, 261-269), G14-07 (debug receiver registered on the application context and unregistered on the activity, 282/352-353), G14-08 (engine released under a still-composed state, Player4State.kt:955-985), G14-10 (comment claims speed persistence that does not exist, 275-277), G14-12 (`onReady` restarts the foreground service on every READY, 189-191 + Player4State.kt:753-755).
- `PlaybackQueueManager`, `PlaylistQueuePolicy`, `PlaybackEngineHolder` and `Player4NotificationService` internals were read only far enough to confirm or refute the in-scope files' claims; their own correctness was not audited here.
- `Player4State.chromeTopPx`/`videoBottomPx`/`subtitlePadFraction` are written by `PlayerScreen.kt` layout callbacks; whether those measurements are correct was not verified (no UI run), only that the state exposes them consistently.
## End
AUDIT-DONE
