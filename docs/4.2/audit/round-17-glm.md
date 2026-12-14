# GLM audit round 17
model: GLM (coding assistant in free-pi)
scope: app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt, Player4Activity.kt, Player4NotificationService.kt (read in full), cross-checked against Media3Backend.kt, PlaybackEngineHolder.kt, PlaybackQueueManager.kt, AudioEnhance.kt, Player4Prefs.kt, Player4MediaPolicy.kt, PlayerScreen.kt, PlayerGestures.kt, SeekBar.kt, Dialogs.kt, ChromeTap.kt, Metrics.kt, PipPolicy.kt, AndroidManifest.xml.
## Findings

### G17-01 | high | Player4State.kt:991 and Player4State.kt:1042 (crash via ticker at Player4State.kt:821)
- evidence: Both `setPreferSoftwareDecoder` (processOwned branch, line 991) and `setBackgroundAudio(false)` (line 1042) call `PlaybackEngineHolder.get(context).release()` while this screen's state still holds the released player as `exo` and its ticker is still running. The ticker body calls `val p = exo.currentPosition` (line 821) and `exo.bufferedPosition` (line 833) with no `runCatching` and no detach first. ExoPlayer throws `IllegalStateException` on use after release; the exception is uncaught in the `scope.launch` coroutine and crashes the process.
- repro: Enable background audio, play a clip, open Settings → "Prefer software decoder" (or toggle "Background audio" off). The ticker's next 200 ms tick reads the released player before `recreate()` (async) can rebuild the screen.
- expected: The screen must stop using the engine before it is released: cancel the ticker/jobs and remove the listener (i.e. run this screen's `detach()` path) before `holder.release()`, or the ticker must tolerate a released player.
- actual: Uncaught `IllegalStateException` from `ExoPlayer.currentPosition` → unhandled coroutine exception → process crash, so the intended "reopening" never happens.
- suggested fix: In both paths, call the equivalent of `detach()` (cancel `ticker`/`hideJob` etc. and remove `playerListener`) before `holder.release()`, or wrap the ticker's direct engine reads (lines 821, 822, 833) in `runCatching` and bail out of the loop when the player is gone.
- verification requirement: On-device test: background audio on → toggle the decoder preference and toggle background audio off while playing; assert no crash (logcat free of `IllegalStateException`), and that the recreated screen resumes at the saved position.

### G17-02 | high | Player4NotificationService.kt:119-137 with Player4Activity.kt:309-318
- evidence: The notification's content intent is `Intent(this, Player4Activity::class.java)` with no extras (line 121) — no queue, index or title. The activity is `singleTop` and handles config changes itself, so after Home it is alive but stopped. Tapping the notification reaches `onNewIntent` (Player4Activity.kt:309), where `requestedEntries()` falls through to the library scan (line 355-358) with `EXTRA_CLIP` defaulting to 0, and line 317 unconditionally calls `st.setQueue(newEntries, newIndex /* 0 */, ...)`.
- repro: Background audio on, play any item that is not the first in the library, press Home, tap the notification body (not the Play/Pause button).
- expected: Reopening the player should re-attach to the item that is playing (the same rule `openRequested()` applies via `adopt`, Player4State.kt:848-856).
- actual: `setQueue` replaces the engine timeline at index 0 and calls `exo.prepare()` — playback jumps to the first library video and the user's position/item is lost.
- suggested fix: Have the service put the current item's uri/index into the content intent, or make `onNewIntent` delegate to the state's re-attach path when the intent carries no explicit selection and the current media id is present in the resolved queue.
- verification requirement: Device test: play item N (N>0), Home, tap notification body; assert the same item and position continue and no `setMediaItems` reset occurs (verify via debug report or logcat).

### G17-03 | high | Player4State.kt:848-856
- evidence: `openRequested()` in process-owned mode matches the engine's current media id against `entries` and calls `adopt(playing); return` before ever consulting the intent's `startIndex`/`queueIndex`. Because the library launcher passes the whole queue (`Player4Activity.intentFor`, MainActivity.kt:672), the currently playing item is always present in `entries`, so the adopt branch wins for every fresh launch.
- repro: Background audio on with item X playing in the background; from the library tap a different video Y. A fresh `Player4Activity` is created; the intent requests index of Y.
- expected: A launch with an explicit queue/index must play the requested item — the rule `onNewIntent` itself states ("Re-resolve the queue from the new intent and start it rather than silently continuing to play the previous video", Player4Activity.kt:305-307).
- actual: The screen adopts X; the user's tap on Y is silently dropped.
- suggested fix: Only adopt when the incoming launch carries no explicit selection (e.g. notification re-open with no index extra); otherwise fall through to `setQueue(entries, startIndex, startMs)`.
- verification requirement: Device test in background-audio mode: start X, background it, tap Y in the library; assert Y starts (and X's queue entry is preserved for next/previous).

### G17-04 | medium | Player4State.kt:1134-1146 and Player4State.kt:1413-1414
- evidence: The sleep timer coroutine (`sleepJob = scope.launch { delay(minutes * 60_000L); exo.pause() ... }`) runs in the screen's composition scope, and `detach()` cancels it unconditionally (line 1414). With background audio the engine keeps playing after the screen is gone, but the timer is gone with it, while the user was told "Sleep in N min".
- repro: Background audio on → Drawer → Tools → Sleep Timer → 30 min → leave the player (Back). Audio continues indefinitely.
- expected: The timer must live as long as the engine it is meant to pause (process scope/holder-owned job), or background mode must refuse the sleep timer with an honest message.
- actual: The timer is silently cancelled; audio plays past the promised deadline.
- suggested fix: Arm the sleep job on a process-lifetime scope (e.g. owned by `PlaybackEngineHolder` or the service) when `processOwned`, keeping the screen-scoped job only for the screen-owned engine.
- verification requirement: Device test: arm a 1-minute timer in background-audio mode, leave the player, assert playback pauses at ~60 s.

### G17-05 | medium | Player4State.kt:1058-1061 (and duration read-back at 274, 834)
- evidence: `seekTo` clamps `ms.coerceIn(0L, durationMs.coerceAtLeast(0L))`. `durationMs` is 0 until `STATE_READY`, and for media with unknown duration `exo.duration` is `C.TIME_UNSET`, which `coerceAtLeast(0L)` turns into a permanent 0 (lines 274, 767, 834), so every seek — TalkBack `setProgress` on the SeekBar (SeekBar.kt:66-71), `seekBy` (line 1069-1075) — collapses to 0 ms.
- repro: For unknown-duration content (or any seek before READY): trigger seek via TalkBack setProgress or a debug `seek:<ms>` command; position jumps to 0:00 instead of the requested time.
- expected: Clamp only against a known duration; pass the target through when duration is unknown (`C.TIME_UNSET`).
- actual: Any seek is coerced into `[0, 0]`, i.e. restart from the beginning.
- suggested fix: Clamp with `if (durationMs > 0) ms.coerceIn(0L, durationMs) else ms.coerceAtLeast(0L)`, and keep `durationMs` at `C.TIME_UNSET` semantics instead of forcing 0.
- verification requirement: Unit test on the clamp rule plus a device seek on a stream with unknown duration.

### G17-06 | low | Player4State.kt:1407-1413 (comment contradicts code)
- evidence: The `detach()` comment claims "the ticker stays when a loop is armed" (G7-04, lines 1408-1409), but line 1413 cancels the ticker unconditionally, so an armed A-B loop is silently dropped when the screen closes while background audio keeps playing. The drawer presents A-B Repeat as a playback control (Dialogs.kt AbRepeatDialog), and nothing tells the user the loop ended.
- repro: Background audio on → set A and B → leave the player; audio continues without looping.
- expected: Either the loop survives with the engine, or the UI/comment must say the loop is screen-scoped (the comment says the ticker stays; the code says it does not).
- actual: Loop disarmed silently; comment is stale.
- suggested fix: Align code and comment: either keep a process-scoped A-B enforcer for `processOwned`, or correct the comment and show a toast when the loop is dropped on detach.
- verification requirement: Device test asserting the chosen behaviour; comment and code must agree after the fix.

### G17-07 | low | PlayerScreen.kt:606-607 (with Player4State.kt seekStepS)
- evidence: The transport buttons are labelled "Rewind 10 seconds" / "Forward 10 seconds" with hardcoded `Replay10`/`Forward10` icons, but they invoke `state.seekBy(±state.seekStepS)`, and the Settings sheet offers 5/10/15/30 s steps (Dialogs.kt Settings "Seek step" chips).
- repro: Set seek step to 30 s; the control whose content description says "10 seconds" jumps 30 s.
- expected: The accessible label (and ideally the glyph) must reflect the real step.
- actual: The content description lies whenever the step is not 10 s.
- suggested fix: Build the label as "Rewind $seekStepS seconds" / "Forward $seekStepS seconds" from `state.seekStepS`.
- verification requirement: Robolectric/Compose semantics test asserting the content description equals the configured step.

### G17-08 | low | Dialogs.kt:153-154 (row declared in Player4State.kt:42)
- evidence: The Audio drawer section lists "AV sync" and "Synchronization"; `onDrawerRow` maps "AV sync" to the A/V offset dialog (line 153) but "Synchronization" to `PlayerDialog.SubtitleSync` (line 154) — the subtitle-timing dialog — duplicating the Subtitle section's own "Synchronization" row and opening a subtitle control from the Audio section.
- repro: Drawer → Audio → "Synchronization" → the dialog shown is titled "Subtitle timing".
- expected: The Audio section's synchronization row should be the A/V offset (or be removed); each row's dialog must match its section.
- actual: Subtitle timing opens under the Audio section.
- suggested fix: Map the Audio section's "Synchronization" to `PlayerDialog.AvSync` (or drop the duplicate row from the AUDIO list in Player4State.kt:42).
- verification requirement: UI test opening the row and asserting the dialog title.

### G17-09 | low | Dialogs.kt:664-673 (Chip) and Dialogs.kt:291-299 (speed presets)
- evidence: `Chip` sizes itself from 12 sp text with `padding(horizontal = 12.dp, vertical = 7.dp)` — roughly 26-31 dp tall — and the Speed dialog presets are text with `padding(6.dp)` (~25 dp). Both are below the 48 dp minimum touch target the rest of the chrome enforces (LabeledIcon uses `height.coerceAtLeast(48.dp)`, PlayerScreen.kt; UnlockChip uses `heightIn(min = 48.dp)`).
- repro: Open Settings in the player and measure the orientation/seek-step/auto-hide chips; open Speed and measure the 0.5×/1×/1.5×/2× rows.
- expected: ≥48 dp touch targets (Material accessibility guidance, and the project's own G9-02/G6-10 rule).
- actual: Sub-48 dp targets for exactly the controls used to change settings.
- suggested fix: Add `.heightIn(min = 48.dp)` (and a min-width floor) to `Chip`, and give the speed presets a 48 dp box.
- verification requirement: Compose geometry audit measuring the touch bounds of every chip ≥ 48 dp.

### G17-10 | low | PlayerScreen.kt:222-276 (update lambda) and Player4Activity.kt:224-231 (failure poll)
- evidence: Two perf items. (a) The `PlayerView` `update` lambda re-runs `setFractionalTextSize`, `setBottomPaddingFraction` and `setPadding` unguarded on every recomposition of its scope (only the caption style is guarded by `appliedSubStyle`), and each run also writes `state.subtitlePadFraction = fraction` (line 275) — a snapshot write from a layout callback that can schedule further invalidation whenever the value moves. (b) The decoder-failure channel is a `while (true) { delay(500) }` poll loop (Player4Activity.kt:224-231) running for the whole screen lifetime even though `Media3Backend` already exposes a push callback (`externalFailure`, and the constructor `onFailure`), so failures are delivered late (up to 500 ms) and polled forever.
- repro: Toggle chrome/subtitle state changes and count AndroidView update invocations; observe failure toasts arriving up to 500 ms after `onPlayerError`.
- expected: View writes only when the driving values change; failure surfaced by callback, not polling.
- actual: Redundant per-recomposition view writes; a permanent 2 Hz poll.
- suggested fix: Guard the subtitle sizing/padding with a remembered key (like `appliedSubStyle`), and replace the polling loop with a direct `playerState.reportFailure(...)` call from the backend's failure callback (dispatched on the main thread).
- verification requirement: Recomposition count/benchmark before and after; failure toast latency asserted ≤ one frame after `onPlayerError`.

No critical findings: nothing was found that fails at first launch on the happy path, and the Media3 API use in the three in-scope files (listener lifecycle, `Tracks`/`TrackSelectionOverride`, `PlayerView` wiring, foreground-service ordering with `startForeground` before any early return) is otherwise used correctly.
## Not audited / limits
- No build, unit-test run or on-device run was performed in this round (audit-only scope; no files may be modified except the report), so all findings are static-analysis findings; none carries runtime evidence. The crash in G17-01 in particular is reasoned from documented Media3 use-after-release behaviour, not from a captured stack trace.
- Supporting classes were read only as far as needed to verify the in-scope files' claims (`PlaylistQueue.kt` policy functions, `SyncAwareRenderersFactory`, `Player4Prefs` persistence, `DebugBridge` command handling beyond `handleDebug`'s dispatch, `service/PlaybackService.kt`) were not audited.
- Runtime-only aspects could not be checked: actual decoder fallback behaviour on devices, MediaStore `createWriteRequest`/`RecoverableSecurityException` flows on real providers, Android 12+ PiP auto-enter timing, audio-focus interactions, and intent-transaction size for very large libraries passed through `EXTRA_URIS`.
- Compose version-specific behaviours the code comments rely on (zero-sized semantics nodes, native-view touch ordering) were taken from the code's own recorded measurements, not re-measured.
## End
AUDIT-DONE
