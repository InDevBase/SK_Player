# GLM audit round 10
model: glm-5.3-flash
scope: app/src/main/java/com/skplayer/app/ui/player4/ — Player4State.kt, Player4Activity.kt, PlayerScreen.kt, PlayerGestures.kt, Dialogs.kt (supporting files Media3Backend.kt, PlaybackEngineHolder.kt, SyncOffsets.kt, AudioSync.kt, AudioEnhance.kt, Metrics.kt, ChromeTap.kt, ToolbarMath.kt, SeekBar.kt, Player4Prefs.kt, AndroidManifest.xml read to verify claims)

## Findings

### G10-01 | medium | Player4Activity.kt:201-208
- evidence: `val insetsDp = remember { ... windowManager.currentWindowMetrics.windowInsets ... }` has no configuration key, but AndroidManifest.xml:94 declares `configChanges="orientation|screenSize|..."`, so rotation does NOT recreate the activity or the composition — `remember` keeps the portrait array after rotating to landscape. The array is `floatArrayOf(left, top, right, bottom)` and PlayerScreen.kt consumes `systemBarPaddingDp[3]` as the navigation inset (PlayerScreen.kt:118, 346, 355) and `systemBarPaddingDp[1]` as the status inset (PlayerScreen.kt:356-357); those swap meaning/size between orientations.
- repro: open the player in portrait, rotate to landscape (activity is not recreated because of configChanges). The top band stays padded by the portrait status-bar inset and the bottom band by the portrait navigation inset, and the subtitle reserve (PlayerScreen.kt:118, 348-354) is computed from the stale bottom inset.
- expected: insets recomputed whenever the configuration changes (e.g. keyed on `LocalConfiguration.current`), so the bands and the subtitle reserve sit on the real edges in both orientations.
- actual: the first-orientation insets are reused for the lifetime of the composition; chrome bands and subtitle bottom padding are offset by the wrong inset after any rotation.
- suggested fix: compute the array in a `remember(configuration) { ... }` (or derive it from `WindowInsets` inside composition instead of `currentWindowMetrics`), and also divide by the *current* density rather than the captured `density` at line 201.
- verification requirement: on-device/instrumented check that `state.topBandBottomPx`, `seekRowTopPx` and the subtitle `setBottomPaddingFraction` change correctly across a portrait→landscape→portrait cycle, compared against the laid-out band positions.

### G10-02 | medium | Dialogs.kt:430-431
- evidence: PropertiesDialog builds `"Video" to "H.264 / avc1"` as a literal and `"Audio" to "${state.audioGroups.size.coerceAtLeast(1)} track(s)"` — a clip with zero audio groups is reported as "1 track(s)", and the video codec is claimed to be H.264/avc1 regardless of what the engine reports. The neighbouring "Decoder" row was already fixed to read the real decoder (line 435, comment "the old literal claimed a hardware surface for every clip"), so the sheet mixes real and invented facts. Dialogs.kt:567 adds a hardcoded `OptionRow("Audio output", false, trailing = "PCM stereo") {}`.
- repro: open the Properties dialog on `demo_multitrack.mkv` (or any clip) and read the Video/Audio rows; open Settings → Decoder and read "Audio output".
- expected: values derived from `state.exo.videoFormat`/`audioFormat` (as VideoInfoDialog in PlayerDialogsExtra.kt:198-212 already does), and `audioGroups.size` shown as-is; a non-configurable row should not present an invented value as fact.
- actual: "H.264 / avc1" and "PCM stereo" are static strings; a no-audio clip claims one track.
- suggested fix: replace the literals with values from `state.exo.videoFormat?.sampleMimeType` / `audioFormat`, drop `coerceAtLeast(1)`, and either read the audio sink's real encoding or label the row "fixed in this build".
- verification requirement: Properties rows match `exo.videoFormat`/`currentTracks` for all three demo clips, including a case with zero audio groups.

### G10-03 | medium | PlayerScreen.kt:543-551 (with SeekBar.kt:66-90 and PlayerGestures.kt:126-128)
- evidence: the seek bar has two independent, live touch paths. (a) PlayerGestures.kt:128 routes a horizontal drag starting on the seek row to `Mode.SEEK_ABS`, and ChromeTap.kt (reached via the resolver at PlayerScreen.kt:301-313) handles taps on the bar. (b) The `SeekBar` composable passed at PlayerScreen.kt:543-551 also installs its own `pointerInput` handlers (SeekBar.kt:66-73 `onPress = { onScrubStart(); onScrub(target); onScrubEnd(true) }`, SeekBar.kt:74-90 horizontal drag). The codebase's own evidence (PlayerScreen.kt:435-438) says a second pointer handler on the same spot *is* delivered ("a second clickable on the same spot made every toggle fire twice"), which contradicts PlayerGestures.kt:126-127's comment that "the bar's own handlers never fire behind this layer". SeekBar's `onPress` commits a full seek (`onScrubEnd(true)` → `state.onSeekEnd(true)` → `exo.seekTo`) on touch-DOWN, before any drag.
- repro: with the chrome visible, touch the seek bar at 90 % while playing from 10 % and immediately drag back to 30 % — playback jumps to ~90 % the instant the finger lands, then the drag preview/commit runs on top of it; a plain tap seeks twice (down-commit from SeekBar, up-commit from chromeTap).
- expected: one owner per surface; a tap/drag on the bar previews the target and commits on release (the behaviour SeekBar.kt:14-16 documents: "it scrubs live").
- actual: two seek engines with two geometry models run on the same bar; touching it commits a seek at the touch-down position.
- suggested fix: remove SeekBar's two `pointerInput` blocks (keep the semantics `setProgress` for TalkBack) and make the gesture layer/chromeTap the single touch owner; if SeekBar must keep its handlers, drop the resolver's seek-row branch and let SeekBar own it — not both.
- verification requirement: instrumented test that a tap on the bar produces exactly one `exo.seekTo`, and a press-and-drag does not seek until release (or matches the committed preview exactly).

### G10-04 | medium | Player4State.kt:560-572
- evidence: `adopt()` (process-owned re-entry path, called from `openRequested` at 547) sets `clip/queueIndex/durationMs/positionMs/isPlaying` and refreshes tracks, but never calls `showChrome()`/`scheduleHide()`. The auto-hide job is armed only by `onIsPlayingChanged` (483) and `showChrome` (766-771); Media3 listeners do not replay current state, and the listener was registered in `init` before the engine transitioned, so on a re-entry where the engine is already playing no callback fires. `chromeVisible` starts `true` (251) with no `hideJob` scheduled.
- repro: enable background audio, start a clip, leave the player (engine keeps playing via the service), re-open the player screen → the chrome stays on screen indefinitely; it only hides after a manual toggle that starts a fresh hide cycle.
- expected: re-entry arms the auto-hide exactly like a fresh `open()` does (`open()` ends with `showChrome()` at 611).
- actual: chrome remains visible with no scheduled hide until user input.
- suggested fix: end `adopt()` with `showChrome()` (or `if (isPlaying) scheduleHide()`).
- verification requirement: test that after adopt with a playing engine, the chrome hides after `autoHideMs` without any touch.

### G10-05 | low | app/src/main/AndroidManifest.xml:96 + Player4Activity.kt:74-232
- evidence: `Player4Activity` is declared `launchMode="singleTop"` but has no `onNewIntent` override; `EXTRA_CLIP` is read only in `onCreate` (line 84). A second launch intent delivered while the activity is on top updates nothing. The `EXTRA_URI`/`EXTRA_TITLE` extras are declared in the companion (73-74) and explicitly unused (comment at 87-89), so the only extra that matters is also dropped on the singleTop path.
- repro: with Player4Activity at task top, `startActivity` it with `EXTRA_CLIP=2` — no `onCreate` runs, and the player keeps showing clip 0.
- expected: `onNewIntent` re-reads the extras and calls `state.openRequested(DEMO_CLIPS[newIndex])`, or the manifest drops `singleTop`.
- actual: silent no-op for the new intent.
- suggested fix: override `onNewIntent`, map the clip index and call `state?.openRequested(...)`; or set `launchMode="standard"`.
- verification requirement: a test that relaunching with a different `EXTRA_CLIP` while on top switches the playing clip.

### G10-06 | low | PlayerScreen.kt:441-443 (with PlayerScreen.kt:565, 580 and Metrics.kt:27)
- evidence: `LabeledIcon` claims "The control itself is the 48 dp touch target" (comment, G9-02) via `.size(width, height.coerceAtLeast(48.dp))`, but in the transport row `height` is `MX.Transport` and the parent Row/Box is `.height(MX.Transport)` = 46 dp (PlayerScreen.kt:565, 580; Metrics.kt:27 `val Transport = 46.dp`). `Modifier.size` is coerced into the incoming 46 dp max-height constraint, so the fixed target measures 46 dp, not 48. Same for UnlockChip (PlayerScreen.kt:756-758): `.size(MX.LockWidth, MX.Transport).heightIn(min = 48.dp)` — the `heightIn` minimum is clamped by the 46 dp max from `size`, and its comment claims "same 48 dp touch floor".
- repro: measure the transport-row icon bounds in a layout/geometry audit — every transport control is 46 dp tall.
- expected: the documented 48 dp accessibility floor actually enforced (e.g. transport row raised to 48 dp, or the claim corrected).
- actual: 46 dp targets while three separate comments assert 48 dp.
- suggested fix: raise `MX.Transport` to 48 dp (and re-check the measured MX geometry it came from), or fix the comments and the G6-10/G9-02 claims to state 46 dp.
- verification requirement: a geometry test asserting min touch-target height ≥ the documented floor for every `LabeledIcon` in the transport row and the unlock chip.

### G10-07 | low | Dialogs.kt:221, 530, 567, 614-615
- evidence: several `OptionRow(..., onClick = {})` rows are fully clickable but perform nothing: "Active decoder" (221), "Auto-hide controls" (530), "Audio output" (567), "Prototype build" (614), "Geometry source" (615). They look/act like the working rows next to them (`OptionRow` applies `.clickable(onClick = onClick)` at 193) and TalkBack announces them as clickable.
- repro: tap "Audio output" or "Prototype build" in Settings — nothing happens; TalkBack reads them as buttons.
- expected: informational rows should not be clickable (or should state their limitation like the SpecOnly rows do).
- actual: dead interactive affordances in the main settings sheet.
- suggested fix: add a `clickable: Boolean = true` parameter to `OptionRow` (or a non-clickable `InfoRow`) and use it for the informational rows.
- verification requirement: no `OptionRow` with an empty `onClick` remains in Dialogs.kt; accessibility scan shows these rows without a click action.

### G10-08 | low | Player4State.kt:284 (with Player4Activity.kt:303), 447/760, 597, 970, 985; PlayerScreen.kt:615; Dialogs.kt:155
- evidence: dead and no-op code: `var inPlayer by mutableStateOf(false)` (284) is never written anywhere (grep across the module shows only its declaration; the PiP policy call hardcodes `inPlayer = true` at Player4Activity.kt:303); `hasChromeHint` is written at 760 but never read; `(backend as? com.skplayer.app.playback.Media3Backend)?` (597) is a redundant cast — the constructor parameter is already typed `com.skplayer.app.playback.Media3Backend` (line 100), so the `as?` can never fail and `noteMediaId` can silently be skipped if the type ever changes; `exo.currentTracks.groups.forEach { params.clearOverridesOfType(...) }` (970, 985) calls `clearOverridesOfType` once per group, which only needs to run once; `TransportButton` (PlayerScreen.kt:615-622) has no callers; the second `"Speed" ->` case (Dialogs.kt:155) is unreachable after line 137.
- repro: static — grep for usages.
- expected: no dead state fields or unreachable branches that suggest behaviour that does not exist.
- actual: five dead/no-op constructs that a future reader can mistake for wired features.
- suggested fix: delete `inPlayer` (or pass it into `PipPolicy.shouldEnter`), delete `hasChromeHint` or read it, call `backend.noteMediaId(...)` directly, hoist `clearOverridesOfType` out of the `forEach`, delete `TransportButton` and the duplicate case.
- verification requirement: grep proves no unreferenced members remain; a debug-bridge run still records the correct media id after `open()`.

### G10-09 | low | Player4State.kt:513-535 (with Player4Activity.kt:183-191)
- evidence: the ticker runs an unconditional `while(true) { delay(200); ... }` for the whole composition lifetime; even when paused with the chrome hidden it still calls `refreshDecoder()` every 200 ms (519) and evaluates the save condition. In the activity, `LaunchedEffect(playerState) { while(true) { ...; delay(500) } }` (183-191) polls the failure `AtomicReference` at 2 Hz forever instead of using the existing `onFailure`/`externalFailure` callbacks to push the message.
- repro: pause, hide the chrome, background the app — the ticker and the poll loop keep waking the process (5 Hz + 2 Hz) although nothing can change.
- expected: callback-driven failure reporting and a ticker that idles (or stops) when the only remaining work (A-B loop, position save) cannot progress because playback is paused and no loop is armed.
- actual: permanent 5 Hz + 2 Hz wakeups for the screen's lifetime, including while backgrounded (composition survives ON_STOP).
- suggested fix: replace the poll with a direct `playerState.showToast(msg)` inside the existing `onFailure` lambda; gate the ticker body on `isPlaying || abStartMs >= 0` before doing per-tick work.
- verification requirement: a battery/trace check (e.g. `adb shell dumpsys alarm` or a choreographer counter) showing no 200 ms wakes while paused with the chrome hidden and no A-B loop armed.

### G10-10 | low | Player4Activity.kt:265-293 (with 313-328)
- evidence: `pipParams()` builds the play/pause `RemoteAction` from `state?.isPlaying` at build time; the icon/label are refreshed only after the PiP toggle receiver itself acts (321-325) and when `setPictureInPictureParams` is called there. If the playback state changes inside PiP by any other path (clip reaches STATE_ENDED and stops, sleep timer fires `exo.pause()`), the PiP window keeps showing a stale glyph/label.
- repro: enter PiP while playing, let the 20-45 s demo clip end — the PiP action still shows "Pause" with the pause glyph, and pressing it runs `st.pause()` on a paused/ended player instead of restarting.
- expected: `onIsPlayingChanged` re-publishes the params while `pipActive` is true (or the action handler handles STATE_ENDED like `togglePlay()` does).
- actual: stale RemoteAction after any non-user playback-state change in PiP.
- suggested fix: observe `state.isPlaying` and call `setPictureInPictureParams(pipParams())` when in PiP, and route the receiver through `state.togglePlay()` so STATE_ENDED restarts from 0.
- verification requirement: a test that the PiP action icon flips when playback ends inside the PiP window.

### G10-11 | low | Player4State.kt:1011-1016 (also PlayerScreen.kt:372-377, 465-468; PlayerGestures.kt:126-127; Metrics.kt:63)
- evidence: comments contradict the code they document: (a) detach()'s first comment (1011-1012) says "the ticker stays when a loop is armed", but 1016 cancels it unconditionally; (b) PlayerScreen.kt:372 claims "The gesture surface covers the video only" while line 377 is `.fillMaxSize()` (the whole screen, chrome included, routed through the resolver); (c) PlayerScreen.kt:465-466 says the overflow hit box "overlaps the audio slot by 8 dp (see ToolbarMath)" but ToolbarMath.kt:28-30 now returns a 48 dp/48 dp non-overlapping pair and its own doc says "nothing overlaps"; (d) PlayerGestures.kt:126-127 asserts "the bar's own handlers never fire behind this layer", contradicted by PlayerScreen.kt:435-438 (see G10-03); (e) `MX.DOUBLE_TAP_MS = 280` (Metrics.kt:63) is referenced nowhere — the real double-tap window is Compose's `detectTapGestures` default (~400 ms), so the documented timing is not the implemented one.
- repro: read the comments against the cited lines.
- expected: comments describe the shipped behaviour.
- actual: five stale claims, including two audit-fix notes (G7-04 wording, ToolbarMath D-2') that no longer match.
- suggested fix: rewrite each comment to state what the code does (ticker always cancelled; gesture surface full-screen with resolver routing; ToolbarMath 48/48 no overlap; double-tap uses the platform default or pass `viewConfiguration.doubleTapTimeoutMillis` into `detectTapGestures`).
- verification requirement: a re-read of the five sites shows comment and code agree; if the 280 ms window is intended, a test pins `doubleTapTimeout`.

### G10-12 | low | PlayerScreen.kt:406-412
- evidence: the custom toast (`state.toast?.let { ... Pill(text = message) }`) is purely visual and carries no semantics; unlike the LabeledIcon/overflow/SeekBar nodes there is no `liveRegion`/`contentDescription`, so TalkBack users never hear any of the player's feedback ("Loop this clip", "Subtitle +0.1 s", decoder failures surfaced via `showToast` from Player4Activity.kt:186-189).
- repro: enable TalkBack, tap the loop row — the announcement is the row label only; the confirmation toast is silent.
- expected: a transient message region (`Modifier.semantics { liveRegion = LiveRegionMode.Polite }`) so state changes are announced.
- actual: all player feedback is invisible to accessibility services.
- suggested fix: add `semantics { liveRegion = LiveRegionMode.Polite }` to the toast Box, or expose `state.toast` through a `Toast.makeText` on the real Android toast channel.
- verification requirement: an accessibility audit shows the toast node publishing a live-region event when `state.toast` changes.

### Severity summary
- critical: none found.
- high: none found.
- medium: G10-01, G10-02, G10-03, G10-04.
- low: G10-05, G10-06, G10-07, G10-08, G10-09, G10-10, G10-11, G10-12.

## Not audited / limits
- Runtime behaviour could not be exercised: no device/emulator run, no screenshot or DOM/geometry measurements were taken in this round; all findings are from reading source. G10-03's exact pointer-dispatch outcome (both handlers firing) is inferred from the codebase's own recorded evidence (PlayerScreen.kt:435-438) plus Compose's multi-node hit-test model, and must be confirmed with an instrumented tap test.
- Files outside the five in scope (ChromeTap.kt, SeekBar.kt, DebugBridge.kt, PlayerDialogsExtra.kt, Media3Backend.kt, AudioSync.kt, PlaybackEngineHolder.kt, PlaybackService, MainActivity/library flow) were read only to verify claims made inside the in-scope files; their own defects are out of scope for this report.
- Audio/video sync as actually heard/seen (AudioSync.kt itself marks the rendered result "BLOCKED" as device-only), codec behaviour on real hardware, and the MediaSession/notification path of PlaybackService were not verified.
- The demo assets under `demo42/` (track counts of demo_multitrack.mkv, subtitle presence) were not inspected, so G10-02's "zero audio groups" case is reasoned from code, not from the assets.
- No build or test suite was run; nothing in the repository was modified except this report.

## End
AUDIT-DONE
