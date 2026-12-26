# GLM audit round 28
model: deepseek-v4.1-flash
scope: AudioSync/Media3Backend/StreamBoostRuntime (playback), MainActivity, NowPlayingBar, Player4Activity, Player4NotificationService (SK Player 4.2, Media3 1.4.1) — correctness, feature honesty, lifecycle, gestures/accessibility, performance

## Findings

### G28-01 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:181
- evidence: `engine.externalRecoveryNotice = { notice -> Toast.makeText(applicationContext, ...).show() }` captures `this@Player4Activity` (via the `applicationContext` getter). In `onDestroy` the screen clears only `backend?.externalFailure = null` (line 449); `externalRecoveryNotice` is never cleared. With background audio enabled the engine is process-owned and outlives the activity.
- repro: enable background audio, open the 4.2 player so `PlaybackEngineHolder` owns the engine, then close the player activity; afterwards trigger any playback failure that enters rescue (e.g. drop network mid-stream). `Media3Backend.handlePlaybackError`/`sampleStreamState` (lines 618/522) invokes the still-registered lambda.
- expected: the destroyed screen's callbacks are detached from the process-owned engine, as `externalFailure` is.
- actual: the destroyed Player4Activity instance is retained by the engine lambda (activity leak), and a toast is posted from a dead activity on the next rescue/recovery event.
- suggested fix: in `onDestroy`, clear both channels for a process-owned engine (`engine.externalRecoveryNotice = null` next to `externalFailure = null`), ideally only when the engine is not owned by this screen.
- verification requirement: a unit/instrumentation check (or leakcanary/debug assertion) that after `Player4Activity.onDestroy` with a process-owned engine, `backend.externalRecoveryNotice == null` and `externalFailure == null`, and no toast is posted when a simulated error runs afterwards.

### G28-02 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4NotificationService.kt:85 (with Player4Activity.kt:448-456)
- evidence: `ACTION_STOP` releases the engine only when `holder.ownerCount() == 0` (line 92). Player4Activity attaches its `ownerKey` in `onCreate` (line 187) and detaches only in `onDestroy` (line 451); `onStop` does not detach. `Player4Activity.onDestroy` then releases the engine only when `!BackgroundPlayback.isEnabled(applicationContext)` (line 455). `Player4NotificationService.show()` returns silently without starting the service when `!canPost(context)` (line 203), so on Android 13+ with notifications denied no service ever exists.
- repro A: background audio on, open player, press Home, press Stop in the notification (service stops, ownerCount==1 so the engine is not released), then leave the player activity (onDestroy sees background audio enabled and skips `holder.release()`). The process engine and its ExoPlayer are never released until process death.
- repro B: background audio on, POST_NOTIFICATIONS denied; open and close the player. `show()` is a no-op, the screen only detaches, and the holder is never released.
- expected: stopping background audio (or the absence of any running service) returns ownership to the screen and ends with the engine released, so a later session starts clean.
- actual: the Holder singleton keeps a live ExoPlayer, its media item and its handlers alive indefinitely with no notification and no owner able to stop it.
- suggested fix: have ACTION_STOP mark the session stopped (e.g. store a "background active" flag the activity also checks in onDestroy, or detach the owner before stopping), and release the holder in `Player4Activity.onDestroy` when `Player4NotificationService` is not running (not merely when the preference is enabled). In `show()`, let the caller know the service did not start so it does not treat the engine as background-owned.
- verification requirement: on a device/emulator, run repro A and B and prove (via `holder.isClosed()`/`Media3Backend` release log or a leak probe) that the engine is released; verify a subsequent launch does not resume stale state.

### G28-03 | medium | app/src/main/java/com/skplayer/app/playback/Media3Backend.kt:597 (restore only at 238-241, mute applied at 662-664)
- evidence: `RETRY_MUTED_AUDIO` disables the audio track type in `executeRescue` (lines 662-664). The saved `preRescueTrackParams` is restored only in `onMediaItemTransition` and only when `key != rescueMediaKey` (lines 222, 238-241). The GIVE_UP branch (597-604) returns without restoring, and `noteMediaId` (line 343) returns early when the id is unchanged, and `onMediaItemTransition` skips the same media id (`key != rescueMediaKey`).
- repro: play a network clip, force an audio-output failure (`debugInjectFailure("audio")` in debug, or a device with no audio route) so the rescue mutes audio, then let the rescue give up or replay the same media item. Audio stays disabled.
- expected: the mute is a per-attempt last resort; on give-up (or when the item is reloaded) the original track selection is restored so the next play attempt is not silently muted.
- actual: the item plays with audio disabled with no UI indication, and replaying the same media id never restores it.
- suggested fix: restore `preRescueTrackParams` when the rescue gives up, and when `setMedia` is called for the same id as `rescueMediaKey` (or reset the bookkeeping in `setMedia`). Also clear `preRescueTrackParams` after restoring it on a real transition.
- verification requirement: an instrumented check that after a mute rescue and GIVE_UP (or `setMedia` with the same uri), `player.trackSelectionParameters` has `C.TRACK_TYPE_AUDIO` enabled again.

### G28-04 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:470-472
- evidence: `pipParams()` hardcodes `.setAspectRatio(Rational(16, 9))` for every media, while the legacy player computes the ratio from the real video dimensions (`MainActivity.enterPipFromActivity` uses `pipRatio(pipVideoWidth, pipVideoHeight)`).
- repro: play a portrait or 4:3 video in the 4.2 player and enter PiP (Home / PiP button).
- expected: the PiP window uses the media's aspect ratio (clamped to the platform's allowed range), as the 4.1 player does.
- actual: the PiP window is always requested at 16:9 and the video is letterboxed or cropped inside it.
- suggested fix: pass the loaded video's width/height from the state into `pipParams()` and use the existing `pipRatio`/clamp logic, with 16:9 as the fallback when dimensions are unknown.
- verification requirement: enter PiP with a portrait clip and confirm the PiP window bounds match the media ratio on a device (screenshot + reported bounds).

### G28-05 | low | app/src/main/java/com/skplayer/app/playback/StreamBoostRuntime.kt:194 (with 202-237)
- evidence: `AdaptiveLoadControl` returns the stock allocator (`getAllocator() = stock.allocator`, line 194) and delegates every `onTracksSelected` overload to stock (lines 202-223), so the allocator's target buffer size is computed from stock `DefaultLoadControl` defaults (50 s). `shouldContinueLoading` (231-237) and `shouldStartPlayback` (239-246) instead use the StreamBoost window, which for Pro VOD reaches 180 s max / 60 s min (`StreamBoostPolicy.kt:100-110`).
- repro: enable StreamBoost Pro on a VOD stream and watch the allocator: the diagnostics report `sbBufTarget=180000`, but `DefaultAllocator.setTargetBufferSize` is set from stock's 50 s figure and `minBufferMs` is never consulted at all.
- expected: the buffer policy reported to diagnostics and the one governing allocation/trimming come from the same window.
- actual: the extended window only affects the boolean continue/start decisions; allocation trimming is governed by stock's 50 s target, and `minBufferMs` is dead in this load control.
- suggested fix: own the allocator (create a `DefaultAllocator` in `AdaptiveLoadControl` and pass the window's max bytes to `setTargetBufferSize` in `onTracksSelected`) or call `stock.allocator.setTargetBufferSize(...)` with the current window, and use `minBufferMs` as the lower bound in `shouldContinueLoading`.
- verification requirement: unit test on `AdaptiveLoadControl` proving the allocator target reflects the active window, plus an on-device check that diagnostics `bufferTargetMs` matches the allocator's target.

### G28-06 | low | app/src/main/java/com/skplayer/app/playback/StreamBoostRuntime.kt:445 (plan consumed), StreamBoostPolicy.kt:35,69,91
- evidence: `StreamBoostPlan.maxReconnectAttempts` and `StreamBoostPlan.reconnect` are computed per mode (BOOST 4, PRO 6, STANDARD 1) in `StreamBoostPolicy.decide`, but no code reads them; `PlaybackRescuePolicy.decide` re-derives the limits from the constants (`StreamBoostPolicy.PRO_MAX_RECONNECT` etc.), and `reconnect` is never read anywhere in `app/src/main/java`.
- repro: read `StreamBoostRuntime.currentPlan.reconnect` / `maxReconnectAttempts` in the app; nothing consumes them, so changing those plan fields has no effect on the rescue behaviour.
- expected: a plan field either drives behaviour or is not advertised as the strategy.
- actual: dead policy fields that look like they control reconnect but do not.
- suggested fix: pass the plan's limits into `RescueInputs`/`PlaybackRescuePolicy.decide`, or remove the unused plan fields.
- verification requirement: a unit test that a BOOST vs PRO plan yields the documented reconnect counts through the actual rescue path, or removal of the fields.

### G28-07 | low | app/src/main/java/com/skplayer/app/ui/NowPlayingBar.kt:42-44 (against 55-56)
- evidence: the KDoc states "This is the real `MediaController` consumer … When background audio is off, or the session is not running, nothing is shown and no connection is attempted." Lines 55-56 return unconditionally for `BUILD_TYPE == "preview"` and `"release"` — the two 4.2 shipping build types — so the bar never exists there; it only exists in debug (4.1) builds.
- repro: build release/preview and enable background audio; the library never shows the now-playing strip described in the KDoc.
- expected: documentation matches the shipped behaviour (the inline comment explains the reason, the public KDoc does not).
- actual: the composable's documented contract is false for the shipping builds and is only reachable in debug.
- suggested fix: move the build-type exclusion statement into the KDoc, or restrict the composable to the 4.1 path explicitly.
- verification requirement: doc-only unless the intent is to re-enable the bar; if so, verify the bar appears in the release build with a running session.

### G28-08 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4NotificationService.kt:27 (used at 55-65)
- evidence: `private val holder by lazy { PlaybackEngineHolder.get(this) }` creates the process engine on first access. `onStartCommand` touches `holder.isPlaying()` at line 55 before the `intent == null` / empty-media check at lines 61-66; on that path it stops the service without releasing the engine it just created (the release call only exists inside `ACTION_STOP`).
- repro: any start of the service with a null intent when no holder exists (sticky restart / an Intent with no action after the process recreated the holder) creates a live ExoPlayer that the service then abandons.
- expected: the null-intent/empty-media path does not create an engine, and if one was created it is released before stopping.
- actual: a live, ownerless engine is left behind by a path that never releases it.
- suggested fix: use `PlaybackEngineHolder.peek()` for the title/playing checks on the stop path, and release the holder before `stopSelf()` when this service created it and the owner count is 0.
- verification requirement: a test/instrumentation that `onStartCommand(null, ...)` with no pre-existing holder leaves `PlaybackEngineHolder.peek() == null` afterwards.

### G28-09 | low | app/src/main/java/com/skplayer/app/playback/Media3Backend.kt:530-541 (sampleStreamState every 1 s)
- evidence: the 1 Hz `streamSampler` calls `sampleStreamState()` unconditionally (line 183 `mainHandler.postDelayed(streamSampler, 1_000L)`); it allocates a new `StreamBoostDiagnostics` with `timestampMs = System.currentTimeMillis()` (line 570) and assigns it to `diagnosticsState` (a `MutableStateFlow`). Because `timestampMs` changes every tick, the flow emits every second even when the player is idle and nothing else changed.
- repro: leave the engine alive but paused and observe `diagnosticsState` emissions: one per second.
- expected: diagnostics updates only when something changed, or at least without a guaranteed value change each tick.
- actual: a periodic allocation + StateFlow emission every second for the lifetime of the engine (1 Hz wakeup), which would recompose any collector of that flow.
- suggested fix: compare the snapshot without the timestamp before emitting, or keep the timestamp out of the equality-relevant value and emit only on real state transitions.
- verification requirement: a unit test on the snapshot/emission logic showing no emission for an unchanged state across ticks.

## Not audited / limits
- Gestures and a11y: no defect found in the seven in-scope files beyond the items above. `NowPlayingBar`'s `minimumInteractiveComponentSize().size(40.dp)` ordering does produce a >=48 dp clickable target (Compose coerces `size(40.dp)` to the 48 dp minimum constraint), and its content descriptions are present; Player4 chrome/gestures live in PlayerScreen/Player4State, outside this scope. Notification action labels/icons were reviewed statically only.
- The delay-processor's rendered A/V sync is device-only; I verified the Media3 1.4.1 API contract against the cached jars (`AudioProcessor.getDurationAfterProcessorApplied` exists as a default method, while `DefaultAudioSink.applyMediaPositionParameters` calls `AudioProcessorChain.getMediaDuration`, so the chain subtraction is the live path, as the code comment claims). I did not run any device/emulator playback.
- No build, unit test or instrumentation run was performed in this audit; all findings are static-code findings with the cited line numbers.
- Media3-specific runtime states (audio focus, passthrough switches, decoder fallback ordering) were checked only against the source and 1.4.1 bytecode, not on hardware.

## End
AUDIT-DONE
