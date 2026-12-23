# GLM audit round 25
model: GLM-4.6
scope: StreamBoost/Rescue (StreamBoostPolicy, StreamBoostRuntime, Media3Backend rescue path), AudioSync delay processor + clock, DecoderSelectorFactory, B2 shell/components/network screen, Player4 activity/state/dialogs/debug bridge; static audit of the real sources plus a JVM run of the two in-scope unit test classes.

## Findings

### G25-01 | medium | app/src/main/java/com/skplayer/app/playback/Media3Backend.kt:543-547
- evidence: `executeRescue` for `RETRY_MUTED_AUDIO` sets `setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)` on `player.trackSelectionParameters` (lines 543-547, applied at 551). Track-selection parameters are player-level state that survives media-item transitions, but `onMediaItemTransition` (169-176) only resets `rescueMediaKey`/budget/`forceSoftwarePreferred`/`hasPlaybackStarted` — it never restores the audio track type, and `resetRescueBudget()` (428-434) does not either. The only code in the repo that re-enables audio is the manual UI pick `Player4State.selectAudio` (Player4State.kt:1641, `setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)`); the backend's own `selectAudio` (318-330) clears overrides but never clears the disabled flag, so it could not undo the mute either.
- repro: Play a network stream whose audio output fails once (rescue → `RETRY_MUTED_AUDIO` after the first `RETRY_AUDIO` also fails). Let the queue advance to the next item (auto-advance or Next).
- expected: The mute is scoped to the item it rescued; the next clip plays with audio (or the UI states audio is still off).
- actual: The next (and every following) item in the same player plays with the audio track type disabled — silent playback with no notice; the one-shot toast "Audio offline — continuing muted" referred to the failed item only.
- suggested fix: In `onMediaItemTransition`, restore the pre-rescue `trackSelectionParameters` (snapshot them in `handlePlaybackError` before mutating, restore on transition), or at minimum call `setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)` in `resetRescueBudget()`/on transition; also make `selectAudio` clear the disabled flag (`setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)`) whenever it sets an override.
- verification requirement: Device/JVM-freeze test: force an audio-output failure, let the muted rescue run, advance to the next item and assert `player.trackSelectionParameters.trackTypeDisabled(C.TRACK_TYPE_AUDIO) == false` on the new item; plus a unit test on a policy-level snapshot/restore helper.

### G25-02 | high | app/src/main/java/com/skplayer/app/playback/Media3Backend.kt:529-549
- evidence: A rescue is queued with up to `decision.delayMs + jitter` delay (516-517; reconnect delay up to 6000 + 250 ms jitter). `onMediaItemTransition` (169-175) deliberately skips the reset while `pendingRescue != null`, so when the queued `Runnable` runs, `executeRescue` operates on whatever the player is playing *now*: `val position = lastFailurePositionMs.coerceAtLeast(...)` (529) is the failed item's position, `item = player.currentMediaItem` (532) is the new item, and the runnable seeks there (`player.seekTo(position)`, 553-555), forces `playWhenReady = true`/`play()` (555-557), and applies the rescue's track tweaks (mute / subtitle strip / software-forced) to the new item.
- repro: On a flaky network stream, trigger a network error (rescue scheduled, e.g. 3.5 s delay on attempt 2). Within that window tap Next (or let REPEAT_ALL advance) to another clip.
- expected: A rescue belongs to the item that failed; either it is cancelled when the user moves to a different item, or it is scoped to that item's media id.
- actual: The newly chosen clip jumps to the previous clip's failure position (or past its end if shorter, ending it immediately), starts playing against the user's intent, and inherits the failed item's rescue adjustments (e.g. muted audio).
- suggested fix: Capture `rescueMediaKey`/generation when the rescue is scheduled and have the runnable bail out (and clear `pendingRescue`) if `player.currentMediaItem?.mediaId != rescueMediaKey`; reset the budget on transition regardless of `pendingRescue` once the runnable is cancelled.
- verification requirement: Unit test on the extracted decision/ownership logic plus a device check: schedule a rescue, call `noteMediaId` for a different item (or transition), and assert the runnable no-ops (no seek, no `prepare()` on the new item).

### G25-03 | medium | app/src/main/java/com/skplayer/app/playback/Media3Backend.kt:402-419
- evidence: The recovery branch in `sampleStreamState` fires on position progress alone: `lastFailurePositionMs >= 0 && pendingRescue == null && !buffering` and `pos > lastFailurePositionMs + PROGRESS_RESET_MS` (402-405) — it never checks that the current media is the one that failed. `onMediaItemTransition` (169-176) resets the attempt budget but leaves `lastFailurePositionMs`, `lastOutcome` and `noticeOnRecovery` (set at 506 for every rescue attempt) untouched. After a give-up on item A with prior reconnect attempts (`rescueTotalAttempts > 0`), playing a different item B past `P_A + 3 s` counts `recoveriesTotal += 1`, sets `lastOutcome = "recovered"` and, because `noticeOnRecovery` is still true, toasts "Playback recovered" (406-414).
- repro: Network stream fails, reconnect attempts 1-4 fail and give up ("Couldn't reconnect after 4 attempts"). Open a different (working) stream from the Network page and let it play past the failed item's failure position + 3 s.
- expected: A recovery is only recorded when the *failed stream* plays again; item B's clean playback must not be booked as item A's recovery.
- actual: Diagnostics show `recoveries +1` / outcome "recovered" for a session that never needed recovery, and a "Playback recovered" toast is shown while item B simply plays.
- suggested fix: Key the recovery check on the failed item's media id (store `rescueMediaKey` with `lastFailurePositionMs` and require `player.currentMediaItem?.mediaId == thatKey`), or clear `lastFailurePositionMs`/`noticeOnRecovery` in `onMediaItemTransition` when the key changes.
- verification requirement: Unit test over a small state-machine extraction (fail → give up → transition → sample) asserting no recovery is counted and no notice fires for a different media id; verify diagnostics snapshot on device.

### G25-04 | low | app/src/main/java/com/skplayer/app/playback/Media3Backend.kt:276-281
- evidence: The KDoc block "Tells the backend which media id the player is about to receive … (G5-01) … the app could never report the component it really used." sits directly above `var externalFailure` (281), not above `fun noteMediaId` (283) which it describes; `externalFailure`'s own one-line doc is sandwiched at 280. The same pattern exists in Player4State.kt:1673-1682, where the "Stops this screen's work without releasing the engine …" KDoc is attached to `livePosition()` (1679) while it describes `detach()` (1682).
- repro: Read the symbols at those lines (or generate dokka/docs).
- expected: Documentation is attached to the symbol it describes.
- actual: `externalFailure` and `livePosition()` carry contracts that belong to `noteMediaId` and `detach()`, so future edits can "fix" the wrong thing.
- suggested fix: Move each orphaned KDoc block directly above `fun noteMediaId` / `fun detach()`.
- verification requirement: Recompile (dokka/kdoc warning-free is enough) and eyeball the two files.

### G25-05 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:592
- evidence: `OptionRow` (268-279) always applies `.clickable(onClick)`; several rows are information-only and pass an empty lambda `{}`: "Auto-hide controls" (592), "Audio output" (629), "Prototype build" (665), "Geometry source" (666) in `SettingsScreen`, and "Active decoder" (225) in `DecoderDialog`. They render the standard ripple/focus/press feedback but do nothing.
- repro: Open Settings → tap "Audio output" or "Prototype build"; tap "Active decoder" in the Decoder dialog.
- expected: Static information rows are not interactive (no clickable, no ripple), or tapping gives feedback/opens the relevant control.
- actual: Rows highlight and ripple like the working rows around them but perform no action — read as broken controls.
- suggested fix: Add a `clickable: Boolean = onClick != {}`-style flag (or an `info: Boolean`) to `OptionRow` and skip `.clickable` for info rows; for "Auto-hide controls" and "Active decoder" either make the row open the relevant editor or drop the click affordance.
- verification requirement: UI check that info rows no longer show ripple/pressed state and accessibility scanners no longer report them as clickable buttons.

### G25-06 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:382-394
- evidence: The audio-track dialog footer renders `"$footer - not wired in this preview"` with `footer = "Use SW audio decoder"` (184). The claim is stale: a real software-decoder preference exists and is wired — `SettingsScreen` "Prefer software decoder" (636-644) calls `state.setPreferSoftwareDecoder` (Player4State.kt:1175), the engine rebuilds with `DecoderSelectorFactory.createDynamic`/`softwareFirstProvider` (AudioSync.kt:157-165, Media3Backend.kt:65/542), and Rescue's `RETRY_SOFTWARE` flips it at runtime (Media3Backend.kt:542).
- repro: Open Audio Track; the footer says the SW decoder is not wired while Settings offers a working software-decoder switch for the same engine.
- expected: UI claims match the implementation.
- actual: The footer contradicts a shipped control on the same build, underselling a real feature and confusing the reader.
- suggested fix: Reword the footer to point at the real control, e.g. "Software decoding: Settings → Decoder → Prefer software decoder (rebuilds the engine)". Keep the row non-interactive.
- verification requirement: Text review + device check that the Settings switch really rebuilds and resumes (already the documented path).

### G25-07 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:294-296
- evidence: The speed presets are plain `Text` with `clickable` and `padding(6.dp)` (294-296) — a 13 sp label plus 12 dp total padding gives a touch target of roughly 24-25 dp high; the sync-offset chips (726-736, `padding(horizontal = 12.dp, vertical = 8.dp)`) reach only about 33-34 dp. Both are well under the 48 dp minimum interactive size these custom controls bypass (they are not Material buttons, so `minimumInteractiveComponentSize` does not apply).
- repro: Open Playback Speed or A/V offset; inspect the chip bounds (or use an accessibility touch-target audit).
- expected: Every tappable control offers ≥ 48x48 dp (or an equivalent outer hit area).
- actual: Preset/offset chips are hard to hit reliably, especially with the dialog open one-handed.
- suggested fix: Wrap each chip in a fixed `Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)` hit box (content centred) or use `minimumInteractiveComponentSize()`.
- verification requirement: DOM-style bounds dump or screenshot measurement showing each chip ≥ 48 dp in both axes.

### G25-08 | low | app/src/main/java/com/skplayer/app/ui/b2/B2NetworkScreen.kt:456
- evidence: The favourite and remove icon buttons in `StreamRow` use `size = 44` (456, 464) — a 44 dp tap target inside `B2IconButton`'s `size(size.dp)` box, below the 48 dp guideline the same file uses elsewhere (e.g. the URL-clear button at `size = 48`).
- repro: Measure the favourite/remove buttons on the Network page.
- expected: 48 dp minimum touch target, consistent with the rest of B2.
- actual: 44 dp targets, adjacent to each other (star and close are side by side), which raises mis-tap risk between "remove from recents" and "toggle favourite".
- suggested fix: Use `size = 48` for both buttons (the icon inside stays 21-23 dp).
- verification requirement: Layout bounds check showing ≥ 48 dp hit areas; re-screenshot the Network page.

### G25-09 | low | app/src/main/java/com/skplayer/app/ui/b2/B2App.kt:245-258
- evidence: The Network-tab live card is driven by `LaunchedEffect(tab, refreshTick) { while(true) { …; delay(2_000L) } }` with no lifecycle gate. When the app is backgrounded with the Network tab open, the composition is not disposed, so the loop keeps waking every 2 s and does `Dispatchers.IO` work (`PlaybackEngineHolder.peek()` + `StreamBoostDiagnosticsStore(context).load()` SharedPreferences read) while nothing is visible. The file already has a lifecycle observer (ON_PAUSE/ON_RESUME, ~200-215) that could gate this.
- repro: Open the Network tab, press Home, watch logcat/proc stats: the polling continues.
- expected: Polling stops (or pauses) when the host is not resumed, like the rest of the screen's refresh logic.
- actual: A 0.5 Hz background IO/recomposition loop runs for as long as the process lives on that tab.
- suggested fix: Observe `Lifecycle` in the effect (e.g. `repeatOnLifecycle(STARTED)`-style flag) and suspend the loop while below STARTED.
- verification requirement: Background the app on the Network tab and assert via logging that the 2 s tick stops; resume and assert it restarts.

### G25-10 | low | app/src/main/java/com/skplayer/app/playback/StreamBoostRuntime.kt:421-429
- evidence: `cacheBytes()` does `File(...).walkTopDown()` over the whole cache directory (277-281) and is called from `snapshotDiagnostics()` inside `sampleStreamState()`, which runs on the main thread from the 1 Hz `streamSampler` (and from player-state callbacks). It is throttled to one walk per 5 s, but that walk — plus `StreamBoostEnvironmentReader.read` (StatFs/ConnectivityManager/PowerManager, 155-176, also on the main thread every 5 s) — happens on the same looper that renders frames during playback.
- repro: Enable StreamBoost + Pro disk cache, play a long VOD stream with a populated cache; observe frame timing/main-thread blocks at the 5 s sampling boundaries.
- expected: Directory walks and environment probes run off the main thread (or are event-driven).
- actual: Recurring main-thread IO (directory recursion, StatFs) during playback; worst case visible jank on slow storage with many cache entries.
- suggested fix: Move `cacheBytes()` and `StreamBoostEnvironmentReader.read` into a single-thread dispatcher (or compute them in the background and publish via a volatile snapshot), keeping the 5 s throttle.
- verification requirement: StrictMode ThreadPolicy violation no longer fires for those calls; measure main-thread frame time before/after (or at least confirm the walk runs on a worker dispatcher in a unit/instrumented check).

### G25-11 | low | app/src/main/java/com/skplayer/app/playback/Media3Backend.kt:92
- evidence: Dead state and unused wiring that read as functionality: `recoveryInFlight` is written at 92/434/504/525/536/565 and never read; `StreamBoostPlan.reconnect` and `maxReconnectAttempts` (StreamBoostPolicy.kt:88-90, 119-125) have no runtime consumer — the rescue budget reads `StreamBoostPolicy.STANDARD/BOOST/PRO_MAX_RECONNECT` directly (StreamBoostPolicy.kt:231-235), so the plan's reconnect fields are test-only; `AdaptiveLoadControl.update`'s `playing` parameter (StreamBoostRuntime.kt:176-181) is stored and never used; `DecoderSelectorFactory.create` (DecoderSelectorFactory.kt:28) has no callers (only `createDynamic` is used).
- repro: Grep each symbol; the only references are writes or tests.
- expected: State/fields that suggest behaviour ("recovery in flight", "plan reconnect") are either consumed or removed.
- actual: Dead code inflates the apparent control surface and can mislead the next audit/reader into assuming wiring that does not exist.
- suggested fix: Delete `recoveryInFlight` (or use it to gate the recovery check), either consume the plan's reconnect fields in the rescue decision or mark them `@VisibleForTesting`, drop the unused `playing` parameter, and remove `create` or give it a caller.
- verification requirement: Build with the removals plus the existing unit tests green (`testDebugUnitTest`).

### G25-12 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:966-968
- evidence: The ticker runs at 200 ms only while `chromeVisible || seekPreviewMs >= 0 || holdSpeed || doubleTapFlash != null` (966-968); with the chrome hidden it polls at 1000 ms, and the A-B check (969-975 area: `if (abStartMs >= 0 && abEndMs > abStartMs && p >= abEndMs) seekTo(abStartMs)`) runs in the same loop. The AbRepeat dialog promises "Playback loops between the two marks" (Dialogs.kt) — with the chrome hidden the loop overshoots B by up to ~1 s before seeking back.
- repro: Set A/B marks, hide the chrome (tap video), observe the position passing B by close to a second before the jump.
- expected: A-B looping precision does not depend on whether the controls are visible.
- actual: Up to ~1 s overshoot past B when the chrome is hidden (200 ms when visible).
- suggested fix: Keep the fast 200 ms cadence whenever an A-B loop is armed (add `(abStartMs >= 0 && abEndMs > abStartMs)` to `fast` — it is currently only in the comment's list for the A-B rule but not in `fast`), or compute the next wake from the remaining time to B.
- verification requirement: Device/harness check: hidden chrome, A-B armed, measure max overshoot ≤ ~200 ms.

### G25-13 | low | app/src/main/java/com/skplayer/app/ui/b2/B2NetworkScreen.kt:166
- evidence: The Network page states "Changes apply to the next playback." That holds for the screen-owned engine (a new `Media3Backend` is built per `Player4Activity` onCreate and snapshots prefs at construction, StreamBoostRuntime.kt:87-91), but not with background audio on: the process-owned `PlaybackEngineHolder` engine persists across playbacks (`enabledAtStart`/`proExtendedForEngine`/`proDiskForEngine` are construction snapshots), so toggling StreamBoost/Pro switches applies to no playback until the engine is released (background audio off/on or decoder rebuild).
- repro: Enable background audio, play a stream, go to Network, toggle StreamBoost off/on, play another stream from the queue/notification path.
- expected: The stated semantics hold, or the UI says otherwise when a live engine is pinned.
- actual: With background audio the toggles silently keep the old engine behaviour while the text promises the new one.
- suggested fix: When `PlaybackEngineHolder.isCreated()`, show "Applies after the background engine restarts (turn background audio off/on)" instead of the unconditional sentence.
- verification requirement: Device check reproducing both paths and the corrected copy shown in the background-audio case.

### G25-14 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:155
- evidence: Compiler-verified dead branch: `w: Dialogs.kt:155:9 Duplicate branch condition in 'when'` — `onDrawerRow`'s `when (row)` contains `"Speed" -> state.showDialog(PlayerDialog.Speed)` twice (the first near the top of the `when`, the second at 155 after "Synchronization"); the second is unreachable.
- repro: `./gradlew :app:compileDebugUnitTestKotlin` (already emits the warning on the current tree).
- expected: One branch per label.
- actual: Duplicate branch; harmless today but masks future edits to the Speed row.
- suggested fix: Delete the duplicate `"Speed"` branch at line 155.
- verification requirement: Warning disappears from the compile output; drawer Speed row still opens the speed dialog.

## Not audited / limits
- Static audit only: no emulator/device run in this round, so device-only behaviours listed as BLOCKED in the code (rendered A/V sync of the delay processor, lip-sync, audio-track latency) were not re-verified; the code-level clock invariants were checked against the unit tests instead.
- I did run the two in-scope JVM test classes: `AudioSyncTest` 14/14 passed, `StreamBoostRescuePolicyTest` 11/11 passed (`./gradlew :app:testDebugUnitTest --tests …`, BUILD SUCCESSFUL in 2m 9s). I did not run the full app test suite, lint, or an APK build.
- Gestures were audited only where they live in the in-scope files (touch-target sizes in dialogs and the Network rows). `PlayerGestures.kt`, `PlayerScreen.kt`, `SeekBar.kt`, `ChromeTap.kt`, `PlayerDialogsExtra.kt`, the notification service, `PlaybackService`, `Player4Prefs`, and the persisted-queue policy internals were read only where the in-scope code calls into them (PlaybackQueueManager, PlaybackEngineHolder, SubtitleSync/SkRenderersFactory, MediaItems, SyncOffsets, AudioEnhance, Player4MediaPolicy, SleepTimer); their internals were not fully re-audited this round.
- PiP, background audio and process-death paths were checked for wiring consistency from the source (manifest `configChanges`/`supportsPictureInPicture` confirmed), not executed.
- Line numbers refer to the working tree as of this audit; the `1ec2d2e` commit's benchmark JSON was not re-validated against a device.

## End
AUDIT-DONE
