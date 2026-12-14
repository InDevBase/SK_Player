# GLM audit round 8
model: GLM (Z.ai)
scope: SK Player 4.2 integrated player — ui/player4 (Player4State, Player4Activity, PlayerScreen, Dialogs) and playback (Media3Backend, PlaybackEngineHolder), plus the supporting files they reference (AudioEnhance, SyncOffsets, Player4Prefs, AudioSync, Metrics, PlayerGestures, ChromeTap, SeekBar, PlayerMath, PipPolicy, DecoderInfo, AndroidManifest) read to verify the six in-scope files' claims.

## Findings

### G8-01 | high | Player4State.kt:184 (with Player4Activity.kt:125-126)
- evidence: The init block reads `if (!processOwned) exo.playWhenReady = true` and its comment (lines 180-183) says background audio "must not override" a pause. But `processOwned` is a `var` initialised to `false` on the instance, and the only writer — `st.processOwned = holder != null` in `Player4Activity`'s `.also { st -> ... }` (Player4Activity.kt:126) — runs strictly after the constructor (and therefore after both init blocks) has completed. Every construction path therefore sees `processOwned == false` in init and executes `exo.playWhenReady = true` unconditionally, including on a process-owned engine.
- repro: Enable Background audio in Settings, open a clip, pause it from the media notification, then reopen the player screen. `openRequested` correctly adopts the paused item (it checks `processOwned` after the field is set), but init has already forced `playWhenReady = true`, so playback resumes against the user's explicit pause.
- expected: A screen attaching to a process-owned engine must not change `playWhenReady` (that is what the G6-05 comment promises).
- actual: The guard is dead code; the screen always force-plays on open.
- suggested fix: Make `processOwned` a constructor parameter of `Player4State` (or move the `playWhenReady` decision out of init into `openRequested`/`adopt`, where `processOwned` is already correctly set), and add a regression test asserting `playWhenReady` is untouched when adopting a paused process-owned engine.
- verification requirement: A device/emulator run showing: background audio on → pause from the notification → reopen the player → the player shows paused at the same position; plus a JVM/instrumented test covering the adopt path.

### G8-02 | high | PlaybackEngineHolder.kt:89-93 (with Player4Activity.kt:107, Dialogs.kt:573-583)
- evidence: The Settings row "Prefer software decoder" (Dialogs.kt:574) writes `prefs.preferSoftwareDecoder`, shows "Software decoder first - reopening the player" and calls `requestEngineRebuild()`; the activity recreates itself. With background audio off this works, because `Player4Activity.kt:107` passes `preferSoftwareDecoder = prefs.preferSoftwareDecoder` into the freshly built `Media3Backend`. With background audio on, however, the engine comes from `holder?.backend` (Player4Activity.kt:104) and `PlaybackEngineHolder` builds its backend without that parameter at all (PlaybackEngineHolder.kt:89-93, default `preferSoftwareDecoder = false`); `recreate()` reuses the same singleton holder and the same renderers factory.
- repro: Turn Background audio on, open the player, Settings → "Prefer software decoder" → toast promises a rebuild → the activity recreates, but `SyncAwareRenderersFactory`/`DecoderSelectorFactory` are still constructed with `preferSoftwareDecoder = false`; the decoder order never changes, for this video or the next.
- expected: The setting must take effect on the next engine (re)build in both ownership modes, or the row must say it is not applicable in background-audio mode.
- actual: In background-audio mode the control is a silent no-op; the UI claims an effect that cannot happen.
- suggested fix: Give `PlaybackEngineHolder.get(context)` the current `Player4Prefs.preferSoftwareDecoder` and rebuild the holder's backend when the pref flips (ownership change already forces a screen restart), or disable/explain the row when `backgroundAudioEnabled()` is true.
- verification requirement: A run in background-audio mode showing `onVideoDecoderInitialized` reporting a `c2.android.`/`OMX.google.` codec after the setting is enabled and the screen reopens; the existing decoder-report test extended to the holder path.

### G8-03 | medium | Player4State.kt:998-999 (with Player4Activity.kt:117)
- evidence: `detach()` implements the G7-04 claim ("the ticker stays when a loop is armed", Player4State.kt:996-999) via `val keepTicker = processOwned && abStartMs >= 0 && abEndMs > abStartMs; if (!keepTicker) ticker?.cancel()`. The ticker, however, was launched in `scope`, which the activity passes as `androidx.compose.runtime.rememberCoroutineScope()` (Player4Activity.kt:117). That scope is cancelled the moment the composition leaves — i.e. exactly when `onDestroy`/`detach()` runs. Keeping the job is a no-op: it is cancelled by its own scope a moment later regardless of `keepTicker`.
- repro: With background audio on, arm an A-B loop, leave the player screen (back to library). Playback continues, but the A-B loop stops being enforced as soon as the screen's composition is disposed; the code comment claims it continues.
- expected: The A-B rule must be enforced by something that outlives the screen (e.g. the holder/service owning a background scope), or the comment/behaviour must say the loop only runs while the screen is open.
- actual: The keep-ticker branch never keeps anything; the loop silently dies with the composition.
- suggested fix: Move A-B enforcement into a holder-owned coroutine scope (or the service) when `processOwned`, or delete the `keepTicker` branch and fix the comment to state the real behaviour.
- verification requirement: A test/run showing position bouncing between A and B while the player screen is closed and background audio is on; or a comment/behaviour change with a test asserting the ticker stops on detach.

### G8-04 | medium | PlayerScreen.kt:263-264 (with Dialogs.kt:416, PlayerScreen.kt:261-262)
- evidence: In the `AndroidView.update` subtitle block: `val top = if (state.chromeVisible && state.chromeTopPx > 0f) state.chromeTopPx else screenHeightPx - chromePx`. When the chrome is visible, the layout publisher (PlayerScreen.kt:345-347) measured `chromeTopPx = positionInRoot().y` of the bottom band, which is exactly `screenHeight - navInset - (SeekRow + Transport)` — the same value the `else` branch computes (`screenHeightPx - chromePx`, where `chromePx = chromeHeight + navInset`). Both branches therefore produce the same `top`, so the bottom padding fraction never changes when the chrome hides. The G5-06 comment (line 261-262) claims "with the chrome hidden the caption drops into the space the band freed", and SubtitlePanelDialog tells the user "…drops toward the bottom when it hides" (Dialogs.kt:416); the MX reference geometry in Metrics.kt also shows the subtitle box moving down when the chrome hides.
- repro: Play a clip with subtitles, hide the chrome: the caption stays parked at the chrome edge instead of dropping toward the bottom of the frame.
- expected: With the chrome hidden the caption reserve should shrink to (at most) the navigation inset, so the caption drops.
- actual: The caption keeps the full chrome-height reserve in both states; two code comments and one dialog text describe behaviour the code does not have.
- suggested fix: When `!chromeVisible`, compute `top` from the real bottom edge (e.g. `screenHeightPx - navPx`), and add a UI test that reads `subtitlePadFraction` in both chrome states.
- verification requirement: A screenshot/geometry check (the debug bridge already prints `pad=`, DebugBridge.kt:115) showing the fraction differs between chrome-visible and chrome-hidden.

### G8-05 | medium | PlayerScreen.kt:348 vs PlayerScreen.kt:301 (consumed by Player4State.kt:368-369, PlayerGestures.kt SEEK_ABS branch)
- evidence: `seekRowHeightPx` is published with two different meanings. At layout: `state.seekRowHeightPx = seekPx + transportPx` (96 dp, PlayerScreen.kt:348). On every resolved chrome tap: `state.seekRowHeightPx = seekPx` (50 dp, PlayerScreen.kt:301). `isOnSeekRow(y)` (Player4State.kt:368) decides whether a horizontal drag becomes `Mode.SEEK_ABS` (scrub to finger). So until the first tap after a layout, the "seek row" includes the whole transport band: a horizontal drag starting on the lock/play/next buttons scrubs the video; after any tap, the same drag does nothing (falls through to chromeTap's swallow or chrome toggle).
- repro: Fresh screen, chrome visible, press on the transport row and drag horizontally — the video scrubs. Tap once anywhere in the chrome, then repeat the drag — no scrub. Behaviour differs purely depending on whether a tap has happened since layout.
- expected: One definition of the seek-row rect (the 50 dp seek row), used by both publishers, so drag-from-transport never scrubs.
- actual: Two writers disagree; the gesture mode depends on which wrote last.
- suggested fix: Delete the resolver's rewrite of `seekRowTopPx/seekRowHeightPx` (the layout publisher already covers it, G5-07) or make both publish `seekPx` for height and keep transport outside `isOnSeekRow`.
- verification requirement: A gesture test/instrumented run: horizontal drag on the transport row never changes the seek preview; drag on the seek row always scrubs, in both fresh and post-tap states.

### G8-06 | medium | Player4Activity.kt:89-90
- evidence: `val uri = intent.getStringExtra(EXTRA_URI)?.let(Uri::parse) ?: Uri.parse("asset:///${clip.asset}")` and `val title = intent.getStringExtra(EXTRA_TITLE) ?: clip.title` are computed and then never used; only `clip` is passed to `st.openRequested(clip)`. `EXTRA_URI`/`EXTRA_TITLE` are public companion constants (lines 71-72), implying callers can launch the screen with a custom media; whatever they pass is silently ignored and the demo clip plays instead.
- repro: Start `Player4Activity` with `EXTRA_URI = "content://…"` (or any non-demo uri) — the activity plays `DEMO_CLIPS[clipIndex]`.
- expected: Either honour the extras (build the `MediaItem` from the uri, title in metadata) or remove them.
- actual: No-op code that makes the launch contract lie.
- suggested fix: Remove `EXTRA_URI`/`EXTRA_TITLE` and the two locals, or wire them through `openRequested`/`open` as an explicit non-demo clip path.
- verification requirement: Compile after removal; or an instrumented launch with the extras asserting the passed uri is what `exo.currentMediaItem.localConfiguration.uri` holds.

### G8-07 | low | PlayerScreen.kt:594-595
- evidence: `LabeledIcon("Rewind 10 seconds", …, { state.seekBy(-state.seekStepS) }, …)` and the matching "Forward 10 seconds" — the label/content description hardcodes 10 s while the action uses `state.seekStepS`, which the Settings sheet sets to 5/15/30 s (Dialogs.kt Seek step chips). chromeTap's seek pair (ChromeTap.kt) has the same mismatch in behaviour-vs-icon.
- repro: Set Seek step to 30 s, use TalkBack on the rewind button — it announces 10 seconds; the button seeks 30.
- expected: The description must match the actual step (e.g. "Rewind ${state.seekStepS} seconds").
- actual: TalkBack (and any reader of the code) is told the wrong step.
- suggested fix: Build the label from `state.seekStepS`, mirroring what `flashSeek` already renders ("+30 s").
- verification requirement: TalkBack announcement / semantics test asserting the description contains the configured step.

### G8-08 | low | Player4State.kt:284
- evidence: `var inPlayer by mutableStateOf(false)` is never assigned `true` anywhere in the codebase (only read nowhere outside its declaration; `Player4Activity.onUserLeaveHint` passes the literal `inPlayer = true` to `PipPolicy.shouldEnter`, Player4Activity.kt:304). The field is dead state whose name suggests it gates PiP.
- repro: Static: grep shows no writer. If any future caller trusts `state.inPlayer`, PiP gating silently reads `false` forever.
- expected: Either set it in `open()`/`openRequested()` and pass `st.inPlayer` to the policy, or delete it.
- actual: Dead, misleading state.
- suggested fix: Delete the field (or wire it), keeping `PipPolicy` fed from a real source.
- verification requirement: Compile; grep shows no unreferenced `inPlayer` state.

### G8-09 | low | Dialogs.kt:430
- evidence: PropertiesDialog row `"Video" to "H.264 / avc1"` is a literal, while VideoInfoDialog (PlayerDialogsExtra.kt) reads the real `exo.videoFormat`. The dialog otherwise presents itself as a per-file report ("Duration", "Decoder" rows are real).
- repro: Open Properties on any clip — "Video: H.264 / avc1" regardless of what Media3 reports.
- expected: Read `state.exo.videoFormat?.codecs`/`sampleMimeType` like VideoInfoDialog does.
- actual: A hardcoded claim inside an otherwise real report.
- suggested fix: Reuse the VideoInfo values (or drop the row).
- verification requirement: Properties on a non-H.264 source shows the real codec.

### G8-10 | low | Dialogs.kt:625-639 (Chip) and Dialogs.kt:669-684 (SyncDialog offset buttons)
- evidence: `Chip` is a text Box with `padding(horizontal = 12.dp, vertical = 7.dp)` around 12 sp text (≈30 dp tall); the SyncDialog offset buttons use `padding(horizontal = 12.dp, vertical = 8.dp)` with 13 sp text (≈33 dp tall). The code's own touch floor elsewhere is 48 dp (`LabeledIcon` uses `.heightIn(min = 48.dp)`, PlayerScreen.kt; UnlockChip too), so these are inconsistent and below the Android 48 dp minimum.
- repro: Measure the Settings orientation/seek-step chips or the A/V-sync +1/+2/+4/+10 buttons: height ≪ 48 dp; adjacent chips are also close enough to mis-tap.
- expected: ≥48 dp touch targets for all interactive controls.
- actual: ~30 dp targets in dialogs.
- suggested fix: Give Chip and the offset buttons `defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)` (visual size can stay smaller).
- verification requirement: Geometry audit of the dialogs reporting ≥48 dp for every clickable node.

### G8-11 | low | PlayerScreen.kt:358-366 (with PlayerGestures.kt mode selection)
- evidence: The comment says "The gesture surface covers the video only" but the Box is `.fillMaxSize().playerGestures(...)` — it covers the chrome bands and the whole screen. Taps over the bands are rescued by `chromeTap`, but drags are not: a vertical drag starting on the left third of the transport/seek band enters `Mode.BRIGHTNESS` (right third: volume), and a diagonal drag on the seek row can go to brightness/volume instead of scrubbing. So vertical gestures over the chrome alter volume/brightness, which the comment claims cannot happen.
- repro: Chrome visible, place a finger on the transport row's left third and drag vertically — the brightness HUD appears and the window dims, while the finger is over chrome controls.
- expected: Either confine the gesture surface to the video area, or accept the full-screen behaviour and fix the comment.
- actual: Full-screen gesture surface with a comment describing video-only behaviour.
- suggested fix: Restrict non-SEEK_ABS drag modes to y within the video rect (the state already tracks `videoBottomPx`/`videoHeightPx`), or update the comment and accept MX-parity behaviour.
- verification requirement: Instrumented gesture test: vertical drag starting inside the bottom band does not change volume/brightness.

### G8-12 | low | PlayerScreen.kt:222-273
- evidence: The `AndroidView.update` lambda reruns on every recomposition of `PlayerScreen` — the 200 ms ticker publishes `positionMs` while the chrome is visible, so roughly 5×/s it re-executes `setFractionalTextSize`, `setPadding(subSidePx,…)`, the `PlayerMath.subtitlePadFraction` computation and the snapshot write `state.subtitlePadFraction = fraction` (a snapshot-state write inside the update pass). The style rebuild is guarded by `appliedSubStyle`, but the fractional size/padding/fraction work is not.
- repro: Chrome visible during playback; observe update-lambda side effects every 200 ms in a debugger/profile trace.
- expected: Reconfigure the subtitle view only when its inputs change (chrome visibility, video geometry, size, raised, insets).
- actual: Redundant per-tick view mutation and state writes; wasted work, not a visible defect.
- suggested fix: Key the padding/size work on an int key like `appliedSubStyle` (chromeVisible, videoBottomPx, subtitleSize, subtitleRaised), and drop the unconditional `state.subtitlePadFraction` write.
- verification requirement: A recomposition-count test or profiler trace showing the subtitle block runs only when inputs change.

### G8-13 | low | Player4State.kt:561-601 (with PlaybackEngineHolder.kt:104-108)
- evidence: In process-owned mode the holder's `onMediaItemTransition` calls `refreshOffsets(mediaId)` (PlaybackEngineHolder.kt:104-108), so switching clips re-reads the new clip's persisted offsets into the engine. `Player4State.open()` never re-seeds `subtitleOffsetMs`/`audioOffsetMs` from `holder.currentOffsets()` after `setMediaItem` (seeding happens only once, at construction via `restoreOffsets`), so the Subtitle timing / A-V offset dialogs and the Settings trailing values show the previous clip's offsets while the renderer applies the new clip's.
- repro: Background audio on; set subtitle offset +5 s on clip A (persisted per media id); Next to clip B which has 0 stored — the dialog still reads "+5 s" while the renderer applies 0 until the user nudges again.
- expected: The dialogs must display what the engine applies (the file's own G5-09 rule).
- actual: Displayed offsets drift from applied offsets after in-screen navigation in process-owned mode.
- suggested fix: In `open()`, when `processOwned`, re-read `(sub, aud) = syncWriter's source` (expose `holder.currentOffsets()` through a supplier callback) and call `restoreOffsets`.
- verification requirement: Instrumented run: set offset on clip A, Next, open the sync dialog — it must show clip B's stored offset.

## Not audited / limits
- No build, no unit-test run and no device/emulator run was performed in this round: this is a static audit of the source. Every finding above is backed by code reading, but none was reproduced at runtime; the repro steps are predictions to be confirmed by the stated verification requirement.
- Gesture dispatch (G8-05, G8-11) depends on Compose pointer-event pass ordering on the project's Compose version; the failure modes were reasoned from `PlayerGestures`/`ChromeTap`/`SeekBar` code and the code's own comments, not measured on device.
- Out of scope, read only where needed to verify the six files: PlaybackService internals (foreground promotion, session callback), PlaybackQueueManager, SkRenderersFactory/SubtitleSync renderer internals, PlatformEqualizer, OwnerRegistry, DebugBridge command surface, LibraryScreen, the ui/ (non-player4) package, and the demo assets themselves.
- PiP manifest flags were checked (`supportsPictureInPicture`, `configChanges`), but actual PiP transitions and the RemoteAction flow were not exercised; the `configChanges="orientation|screenSize|…"` declaration means rotation does not recreate `Player4Activity`, which I noted but did not audit end-to-end (e.g. insets refresh on rotation uses the one-shot `remember` in Player4Activity.kt).
- Could not verify device-only claims in comments (e.g. the "verified: position advanced 17546 → 31657 ms" note in Player4Activity.onStop, AudioSync's "BLOCKED" rendering claim) — no evidence artefacts were checked.

## End
AUDIT-DONE
