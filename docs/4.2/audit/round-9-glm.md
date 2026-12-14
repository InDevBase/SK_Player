# GLM audit round 9
model: GLM-4.6
scope: SK Player 4.2 integrated player — ui/player4 (Player4State, Player4Activity, PlayerScreen, Dialogs) and playback/Media3Backend, cross-checked against the helpers they call (PlayerGestures, ChromeTap, SeekBar, AudioEnhance, Player4Prefs, Metrics/MX, PipPolicy, PlaybackEngineHolder, AudioSync, DebugBridge, AndroidManifest).

## Findings

### G9-01 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:514 (with 1006, 1011)
- evidence: The 200 ms ticker only publishes the engine position when the chrome is on screen: `val visible = chromeVisible || seekPreviewMs >= 0 || holdSpeed || doubleTapFlash != null; if (!visible) continue` (line 514). Both teardown paths persist the *snapshot* value, not the engine's: `detach()` line 1006 and `release()` line 1011 call `prefs.savePosition(clip.asset, positionMs, durationMs)` without first reading `exo.currentPosition`.
- repro: Auto-hide is 1.5–3 s (MX.AUTO_HIDE_MS / Settings chips), so during normal viewing `positionMs` freezes within seconds of pressing play. Hide the chrome, watch several minutes, press Home (PlayerScreen's lifecycle observer calls `state.onPause()` on ON_STOP), then back out / swipe the task away → `onDestroy` → `release()`/`detach()` writes the minutes-old `positionMs` as the resume point. Reopening the player restarts minutes behind.
- expected: The persisted resume position must reflect where playback actually stopped; teardown should save `exo.currentPosition` (or the ticker should keep `positionMs` in sync regardless of chrome visibility — when the chrome is hidden nothing that reads `positionMs` is composed, so publishing it is cheap).
- actual: Resume position regresses to the moment the chrome was last visible (last gesture, last play/pause toggle, or clip start).
- suggested fix: In `onPause()`/`detach()`/`release()`, refresh `positionMs = exo.currentPosition` (guarded with runCatching for a released player) before `prefs.savePosition`, or drop the `if (!visible) continue` guard for the `positionMs`/save block now that the chrome is alpha-gated out of composition.
- verification requirement: Instrumented test: start a clip, hide the chrome, advance ≥ 60 s, stop the activity, assert `Player4Prefs.positionMs(asset)` is within ~3 s of the stopped position; plus a debug-bridge run showing the resumed start position matches.

### G9-02 | medium | app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt:433-436 and 754
- evidence: `LabeledIcon` chains `.size(width, height)` (line 433, height = MX.Transport = 46 dp) *then* `.heightIn(min = 48.dp)` (line 436). The size modifier fixes the incoming height constraints to [46,46]; the following `heightIn(min=48)` can only coerce its minimum into the incoming max, so it resolves back to 46 — the modifier is a no-op. The same pattern is in `UnlockChip` (line 754: `.size(MX.LockWidth, MX.Transport).heightIn(min = 48.dp)`).
- repro: Measure the transport boxes with a geometry audit (or Layout Inspector) with G5-10 applied: every transport touch box is 46 dp tall, not the 48 dp floor the comment at 433-435 claims; same for the unlock chip.
- expected: Per the in-code claim ("the touch box grows to the floor", G5-10), the touch/semantic bounds are at least 48 dp.
- actual: The floor is never applied; targets stay 46 dp and the audit trail claims a fix that is not in the code.
- suggested fix: Replace `.size(width, height).heightIn(min = 48.dp)` with `.requiredSize(width, 48.dp)` or `.heightIn(min = 48.dp).size(width, height)` ordering plus `requiredHeightIn`, or wrap: `Modifier.height(IntrinsicSize...)` — concretely `Modifier.requiredSize(width, maxOf(height, 48.dp))` so the box really exceeds the parent band's 46 dp.
- verification requirement: A DOM/geometry audit dump of the transport row and unlock chip showing node heights ≥ 48 dp, plus a screenshot proving the visual band did not shift.

### G9-03 | medium | app/src/main/java/com/skplayer/app/ui/player4/SeekBar.kt:66-86
- evidence: `SeekBar` installs its own `detectTapGestures` (line 66) and `detectHorizontalDragGestures` (line 75) with a `dragging` thumb state (77, 81). But in PlayerScreen.kt:366-370 a full-screen `Box(...).playerGestures(...)` is composed as a *later sibling* of the chrome, so it is hit-tested first in the Main pass; `PlayerGestures.kt:81` even uses `awaitFirstDown(requireUnconsumed = false)`. With the chrome visible, a horizontal drag on the bar is classified `Mode.SEEK_ABS` (PlayerGestures.kt, `state.isOnSeekRow(startY)`) and every move is consumed, so the SeekBar's drag detector never sees an unconsumed change; taps on the bar are resolved by `chromeTap` (ChromeTap.kt:63-67) instead. The SeekBar's own touch code is unreachable and `dragging` can never become true.
- repro: Drag the seek bar while the chrome is up: the position scrubs (via the gesture layer) but the thumb never turns white / shows the inner disc (`if (dragging) drawCircle(...)` at SeekBar.kt:114-116 never fires).
- expected: Either the bar handles its own drags (and the gesture layer stays off the seek row), or the bar is a pure drawing+semantics composable and the dead pointer handlers are removed; the dragging visual must track the real gesture.
- actual: Two parallel seek-input paths exist, one of them dead; the documented "scrubs live" drag feedback (thumb highlight) is missing, and `onScrubStart` from the bar (which also cancels the auto-hide job) never runs on bar drags.
- suggested fix: Delete the two `pointerInput(total)` blocks from SeekBar and drive a `dragging` parameter from the gesture layer (`state.seekPreviewMs >= 0` while `isOnSeekRow`), or exclude the seek-row band from the gesture layer and let SeekBar own the drags.
- verification requirement: Instrumented drag on the bar showing (a) the thumb highlight during the drag and (b) exactly one `seekTo` commit per gesture (no double handling); plus a grep-level check that no second tap handler remains on the bar.

### G9-04 | medium | app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt:364-370 + PlayerGestures.kt:74-149
- evidence: The comment at PlayerScreen.kt:364-365 says "The gesture surface covers the video only. The bands own their own taps", but the gesture Box is `Modifier.fillMaxSize().playerGestures(...)` composed above the chrome and the drawer. A drag that starts on the bottom transport row, the top toolbar, or the open drawer's scrim (DrawerOverlay's scrim is only `.clickable { state.closeDrawer() }`, which consumes taps but not position changes; the gesture layer's `awaitFirstDown(requireUnconsumed = false)` accepts it) is axis-classified by x-thirds in PlayerGestures and drives BRIGHTNESS / VOLUME / SEEK (60 s window) underneath those surfaces.
- repro: Open the overflow drawer, drag vertically on an empty part of the scrim → the volume HUD appears and the stream volume changes although the user is interacting with the drawer. Same for a vertical drag starting on the toolbar band.
- expected: Gestures constrained to the video area (as the comment and the MX reference state); drags on chrome bands and over the open drawer must not change volume/brightness/seek.
- actual: Full-surface gesture handling; the in-code comment describes behaviour the code does not have.
- suggested fix: In the drag classifier, ignore gestures whose `startY` falls inside the chrome bands (use the already-published `chromeTopPx` / `isOnSeekRow` geometry) and cancel the awaitEachGesture when `state.drawerOpen || state.dialog != null` becomes true mid-gesture; or scope the gesture Box to the video rect.
- verification requirement: Instrumented drags on the toolbar, transport row and open drawer scrim asserting no volume/brightness/seek change; re-run the existing chrome hit-test harness to confirm taps still work.

### G9-05 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:657 and 669
- evidence: `seekTo`: `val target = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))`; `seekBy`: `val target = (live + seconds * 1000L).coerceIn(0L, durationMs.coerceAtLeast(0L))`. When `durationMs` is 0 (duration not yet known, or an unbounded/live stream where `exo.duration` is `C.TIME_UNSET` and the ticker fallback at line 518 keeps it 0), both coerce every target to 0. The seek bar's TalkBack path has the same class of bug: `val total = durationMs.coerceAtLeast(1L)` (SeekBar.kt:60) makes `setProgress` seek to ≤ 1 ms.
- repro: With an unbounded stream (or any seek before `STATE_READY` fired), double-tap the right zone or press the seek+ transport button → position jumps to 0 instead of +10 s.
- expected: When the duration is unknown, seeks must be computed from the live position without an upper clamp (`exo.seekTo(live + delta)`, letting Media3 clamp), and the accessibility range should be withheld until the duration is known.
- actual: All relative seeks collapse onto 0.
- suggested fix: Only clamp to `durationMs` when `durationMs > 0`; otherwise clamp with `exo.duration` if it is set, else apply the unclamped target. Gate the SeekBar `progressBarRangeInfo`/`setProgress` on `durationMs > 0`.
- verification requirement: A test with `exo.duration == TIME_UNSET` stub asserting `seekBy(10)` produces `currentPosition ≈ start + 10 s`, and a TalkBack setProgress action asserting no 1 ms seek before READY.

### G9-06 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:338-339
- evidence: The `onStop` comment claims "Playback keeps running while the process lives, which is what the user sees when a clip finishes in the background (verified: position advanced 17546 -> 31647 ms over ~6 s on the launcher)". But for a screen-owned engine (background audio off) PlayerScreen.kt:159 (`if (!state.processOwned) state.onPause()`) pauses the engine on ON_STOP, so position does *not* advance. The comment presents as verified a behaviour that only holds in the process-owned mode.
- repro: Background audio off → play → Home → wait 6 s → return: playback is paused and the position has not advanced, contradicting the comment.
- expected: Comments describing verified runtime behaviour must state the mode they apply to.
- actual: The stale "verified" note conflates the two engine-ownership modes and would mislead the next maintainer into "fixing" the pause-on-stop path.
- suggested fix: Rewrite the comment to: screen-owned engines are paused by the Compose ON_STOP observer; only process-owned engines (background audio on) keep decoding behind the launcher.
- verification requirement: Reviewer sign-off that the comment now matches both code paths; no code change required.

### G9-07 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:284, 438, 749 + PlayerScreen.kt:229
- evidence: Three honesty/dead-state items. (a) `var inPlayer by mutableStateOf(false)` (284) is never written anywhere in the module; the PiP decision hardcodes the flag instead (`PipPolicy.shouldEnter(inPlayer = true, ...)` at Player4Activity.kt:303), so the state exists but carries nothing. (b) `hasChromeHint` (438) is written in `showChrome()` (749) and never read by any file in the module. (c) `ZoomMode.CUSTOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT` (PlayerScreen.kt:229) — the Video zoom dialog offers "Custom" (Dialogs.kt `ZoomMode.entries.forEach`) but it behaves identically to "Fit to screen"; nothing in the UI says so, unlike the SpecOnly rows that do declare their limits.
- repro: (a/b) grep the module. (c) Open Video zoom → pick "Custom" → the video sizing is pixel-identical to Fit.
- expected: Dead state removed; a mode that is offered must either do something distinct or be labelled like the other not-wired controls ("specified, not wired").
- actual: Dead snapshot state and a silently no-op zoom choice.
- suggested fix: Delete `inPlayer`/`hasChromeHint` (and pass the real value at Player4Activity.kt:303 if PiP policy wants it), and either implement CUSTOM (user scale/pan persisted) or mark the row "Custom - same as Fit in this preview".
- verification requirement: Grep shows no remaining references; a debug-bridge run switching Fit→Custom shows the intended distinction or the label is present.

### G9-08 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:221 (and SettingsScreen info rows)
- evidence: `OptionRow("Active decoder", true, trailing = kind.label) {}` renders a row with the selected check icon and a clickable modifier whose onClick is empty. The Settings sheet repeats the pattern for purely informational rows ("Audio output" → `{}`, "Prototype build", "Geometry source"), all tappable but inert.
- repro: Tap the "Active decoder" row in the Decoder dialog or "Audio output" in Settings: nothing happens, but the check mark and ripple suggest a selection/activation.
- expected: Informational rows should not be clickable and should not render a selection check; only rows that act should look interactive.
- actual: Decorative selection state on rows that cannot act.
- suggested fix: Give `OptionRow` a `selected`-only-when-interactive contract: render the check and `.clickable` only when `onClick != null` (default null), and pass `selected = false` for info rows.
- verification requirement: UI audit showing no focusable/ripple rows without actions in the Decoder and Settings sheets.

### G9-09 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:959, 974
- evidence: `exo.currentTracks.groups.forEach { params.clearOverridesOfType(C.TRACK_TYPE_AUDIO) }` — `clearOverridesOfType` is idempotent on the builder, so calling it once per group (once per loop iteration, result discarded) is redundant work; it should be a single call outside the loop. Additionally, `TrackChoice.groupIndex` (captured by `refreshTracks` against the tracks snapshot at that time) is re-resolved against the *live* `exo.currentTracks.groups[choice.groupIndex]` at click time; if tracks change while the dialog is open (e.g. `onTracksChanged` from a late item transition), the index resolves to the wrong group or throws IndexOutOfBoundsException.
- repro: With the audio-track dialog open, force a track change (debug `next` then reopen quickly) and tap a stale row: override applied to the wrong group, or crash.
- expected: One clearOverridesOfType call, and track selection resolved by identity (mediaTrackGroup reference stored in TrackChoice) rather than a positional index into a later snapshot.
- actual: Redundant loop; positional re-resolution against a possibly-changed snapshot.
- suggested fix: Hoist the clear call out of the loop and store `Tracks.Group.mediaTrackGroup` (or the group's `getTrackFormat` identity) inside `TrackChoice` so selection does not depend on `currentTracks` ordering at click time.
- verification requirement: Unit/instrumented test that mutates tracks between `refreshTracks` and `selectAudio` and asserts the intended group is overridden (or the row is invalidated), with no index crash.

### G9-10 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:182-190
- evidence: Failure surfacing is a polling loop: `LaunchedEffect(playerState) { while (true) { failures.get()?.let { ... }; kotlinx.coroutines.delay(500) } }`. `Media3Backend.onPlayerError` already runs on the app thread and writes the AtomicReference; a 500 ms poll adds up to half a second of latency to every error toast and wakes the composition twice a second for an event that is rare.
- repro: Code inspection; trigger a decode failure with background audio off and observe the toast appears up to 500 ms after `onPlayerError`.
- expected: Event-driven hand-off (a `MutableStateFlow<String?>` or a callback into `Player4State.showToast`) so the error is shown on the next frame.
- actual: 500 ms worst-case latency and a permanent polling coroutine per screen instance.
- suggested fix: Replace the AtomicReference+poll with `MutableStateFlow<String?>` collected in a `LaunchedEffect`, or have `onFailure` call `playerState.showToast` directly via a setter installed before `openRequested`.
- verification requirement: A failure-injection test asserting the toast is posted in the same frame batch as `onPlayerError`, and that no polling coroutine remains.

### Severity summary
- critical: none found.
- high: G9-01.
- medium: G9-02, G9-03, G9-04.
- low: G9-05, G9-06, G9-07, G9-08, G9-09, G9-10.

## Not audited / limits
- No device or emulator run was performed in this audit: every finding above is from source reading plus the supporting files (PlayerGestures, ChromeTap, SeekBar, AudioEnhance, Player4Prefs, Metrics, PipPolicy, PlaybackEngineHolder, AudioSync, DebugBridge, AndroidManifest). G9-01, G9-02, G9-05 and G9-10 are directly provable from code; G9-03 and G9-04 rest on Compose's documented hit-test dispatch order (later siblings on top, unconsumed events reaching lower targets) and should be confirmed with the existing `harness/p4_hit_test.sh` instrumented runs before the fixes are called verified.
- PlaybackService.kt, PlaybackQueueManager, SyncOffset/SubtitleSync renderer internals, MainActivity and the library screens were read only where Player4State/Player4Activity call into them; their internal correctness is out of scope for this round.
- Actual A/V sync audibility (the DelayAudioProcessor silence-prefix mechanism), decoder fallback on real codecs, audio-focus behaviour and PiP rendering were not verified on hardware; AudioSync.kt itself marks the rendered result BLOCKED.
- The manifest declares `configChanges="orientation|screenSize|..."` for Player4Activity, so rotation keeps the same activity and `remember { Player4State }`; I did not verify subtitle pad fraction and chrome geometry across a live rotation (systemBarPaddingDp is computed once per composition), only noted that the insets array is remembered and would not refresh without recomposition.
- No tests were executed; per the audit rules no file other than this report was modified.

## End
AUDIT-DONE
