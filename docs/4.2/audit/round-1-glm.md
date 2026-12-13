# GLM audit round 1
model: glm-5.3-flash (free-pi)
scope: playerdemo module — MainActivity, PlayerState, PlayerScreen, AudioEnhance, DebugBridge, Dialogs, PlayerDialogsExtra, PipPolicy, build.gradle.kts, AuditRegressionTest; cross-checked against ChromeTap.kt, PlayerGestures.kt, PlayerMath.kt, SeekBar.kt, Metrics.kt, DecoderInfo.kt, AndroidManifest.xml (all read from the repo).

## Findings

### G1-01 | high | MainActivity.kt:141,177-184
- evidence: `AppRoot` reads `val inPlayer = state.inPlayer` once per composition (line 141), then `DisposableEffect(Unit)` (line 177) installs `DebugBridge.handler` whose `"pip-wanted" -> PipPolicy.shouldEnter(inPlayer, state.isPlaying, state.locked)` closes over that captured local `val`. The effect key is `Unit`, so the lambda is never re-installed; `state.isPlaying` and `state.locked` are live delegated reads but `inPlayer` is a frozen Boolean from the first composition (false, library screen).
- repro: launch app (opens into player, inPlayer=true), press Home. `onUserLeaveHint` (MainActivity.kt:81-84) invokes `pip-wanted`, which evaluates `PipPolicy.shouldEnter(false, …)` and returns false, so `enterPipSafely()` is never called.
- expected: leaving the player screen while playing enters Picture-in-Picture, as the class KDoc promises ("enters PiP when the user leaves the player while it is playing").
- actual: PiP never triggers from Home/recents; only the debug-bridge `"pip"` command (which calls `activity.enterPipSafely()` directly) works, so the committed F08/F09 evidence could not have been produced through the user path.
- suggested fix: make the handler read live state: `"pip-wanted" -> PipPolicy.shouldEnter(state.inPlayer, state.isPlaying, state.locked)` (the delegated property, not the captured local), or pass a `() -> Boolean` / use `rememberUpdatedState` and read it inside the handler.
- verification requirement: on-device test — open a clip, press Home while playing, assert `enterPictureInPictureMode` is reached (log or `inPip.value == true`); repeat after Back-to-library → player to prove the flag is read fresh, not from composition time.

### G1-02 | high | PlayerState.kt:341-352
- evidence: the 200 ms ticker computes `val visible = chromeVisible || seekPreviewMs >= 0 || holdSpeed || doubleTapFlash != null` and `if (!visible) continue` (line 345) *before* the A-B repeat check `if (abStartMs >= 0 && abEndMs > abStartMs && p >= abEndMs) exo.seekTo(abStartMs)` (line 352).
- repro: set A then B via the debug bridge (`ab` `ab`), hide the chrome (it auto-hides after 2 s of playback), let playback reach B.
- expected: playback loops back to A when it passes B, chrome visible or not — A-B repeat is a playback behaviour, not a UI behaviour.
- actual: with the chrome hidden and no HUD active the ticker `continue`s every tick and the loop never fires; A-B repeat only works while the controls are on screen or a gesture HUD is showing.
- suggested fix: hoist the A-B check above the `visible` guard, or split the ticker: position publishing gated on visibility, playback rules (A-B) evaluated every tick.
- verification requirement: device test with chrome hidden — play past B, assert `exo.currentPosition` returns to A within one tick (≈200 ms); add a JVM-style regression note documenting the guard order.

### G1-03 | high | ChromeTap.kt:49-54 (contradicts PlayerScreen.kt:515,522)
- evidence: the tap resolver maps the transport trio as `x in trioLeft..(trioLeft + slot) -> state.seekTo(0)` and `x in (trioLeft + slot * 2)..(trioLeft + slot * 3) -> state.seekTo(state.durationMs)`. The rendered buttons at those exact slots are `LabeledIcon("Previous"… { state.previousClip() })` and `LabeledIcon("Next"… { state.nextClip() })` (PlayerScreen.kt:515,522). Because `LabeledIcon` deliberately carries no `clickable` (touch goes only through the resolver, per PlayerGestures.kt:62-73), the resolver is the live behaviour and the button lambdas are accessibility-only.
- repro: tap the "Next" (skip-next) slot in the transport row.
- expected: previous/next clip in the queue, matching the icon, label and the `previousClip()`/`nextClip()` calls the UI declares.
- actual: "Previous" seeks to 0 of the same clip; "Next" seeks to the clip end, which drives the player to `STATE_ENDED`, stops playback and shows "End of …". The control labelled "Next" kills playback.
- suggested fix: change the two resolver branches to `state.previousClip()` and `state.nextClip()` (delete the seekTo(0)/seekTo(durationMs) branches), keeping one source of truth shared with the rendered buttons.
- verification requirement: device test — tap Next, assert the queue index advanced and playback continues; tap Previous, assert the previous clip loads; TalkBack activation of the "Next" node must produce the same result as the touch tap.

### G1-04 | high | ChromeTap.kt:85-91 (contradicts PlayerScreen.kt:371-380)
- evidence: portrait toolbar renders, left→right: Playlist, Decoder, then the overflow at the right edge (PlayerScreen.kt:371-380), so the rightmost action slot is **Decoder**. The resolver builds `order = listOf(PlayerDialog.Decoder, PlayerDialog.Queue)` where index 0 = rightmost, so the rightmost slot resolves to **Queue**. (The landscape list at line 86 is correctly right-to-left: AudioTrack, SubtitleTrack, Decoder, Queue.)
- repro: in portrait, tap the Decoder (memory-chip) toolbar icon.
- expected: the Decoder dialog (that is what the icon shows).
- actual: the Queue dialog opens; tapping the Playlist icon opens the Decoder dialog. Both portrait toolbar actions are swapped.
- suggested fix: portrait order must also be right-to-left: `listOf(PlayerDialog.Decoder, PlayerDialog.Queue)` is wrong — it should map index 0 (rightmost) to Decoder, i.e. swap to `listOf(PlayerDialog.Decoder, PlayerDialog.Queue)` → `listOf(PlayerDialog.Queue, PlayerDialog.Decoder)`… concretely: `order[0]` must be `PlayerDialog.Decoder`, `order[1]` `PlayerDialog.Queue`.
- verification requirement: device test in portrait — tap each toolbar icon and assert the dialog title matches the icon; repeat in landscape as a non-regression check.

### G1-05 | high | AudioEnhance.kt:22-38 (read via PlayerState.kt:163-165, PlayerDialogsExtra.kt:41-133)
- evidence: every observable in `AudioEnhance` (`boostDb`, `boostAvailable`, `boostError`, `eqAvailable`, `eqPreset`, `eqPresetNames`, `eqBandLevels`, `eqBandMin/Max`) is a plain `var`, not `mutableStateOf`. `PlayerState.boostDb` is `get() = audioFx.boostDb` (line 163), so the Sound Boost and Equalizer dialogs read non-snapshot state: writes never invalidate composition.
- repro: open Sound Boost, drag the slider to +4 dB — `setBoostDb` writes only plain fields, so the "+0 dB · gain 1.00×" heading, the dB chips' selection and the availability line do not recompose. Same for the Equalizer: `choosePreset`/`setBandLevel` update plain lists, so the check mark, the band sliders and the "x dB" labels stay frozen at the values from when the dialog was composed.
- expected: the dialogs state they show "real levels from the effect" (AudioEnhance.kt:96) — the UI must reflect the applied value immediately.
- actual: the effect is changed (audio really is altered) but the dialog shows stale numbers until some unrelated snapshot state recomposes that scope; a user cannot see what they just set.
- suggested fix: back `AudioEnhance`'s observable fields with `mutableFloatStateOf` / `mutableStateOf` (or mirror them into snapshot state in `PlayerState`), so `setBoostDb`, `choosePreset`, `setBandLevel` and `attach` all invalidate the reading composables.
- verification requirement: device test — open each dialog, apply a change, and assert (screenshot or semantics tree) the label/selection updates within one frame; debug-bridge `report` values must match the on-screen text.

### G1-06 | medium | AudioEnhance.kt:45-62
- evidence: `attach(newSessionId)` calls `release()` then creates `LoudnessEnhancer(newSessionId).apply { setTargetGain(0); enabled = true }` without re-applying the remembered `boostDb`. `boostDb` is deliberately kept across sessions (only the effect object is recreated).
- repro: set Sound Boost to +4 dB, then `next` (each `open()` gets a new audio session; `onAudioSessionIdChanged` re-attaches). The dialog (once G1-05 is fixed) and `PlayerState.boostDb` still report +4 dB while `readBackDb()` returns 0.
- expected: either the new effect is restored to the previous gain, or the UI state resets to 0 dB with the effect — the shown value and the applied gain must agree (the module's own honesty rule).
- actual: UI claims the old boost; the audio session actually runs at 0 dB.
- suggested fix: in `attach`, after creating the enhancer, apply the retained level: `setTargetGain((boostDb * 100).toInt()); enabled = boostDb > 0f` (and mirror `eqPreset` by re-applying the remembered preset/band levels if continuity is wanted).
- verification requirement: debug-bridge sequence `boost:4` → `next` → `report` must show `boostDb=4.0 readBack=4.0` (or the UI reset to 0/0); assert equality of shown vs read-back value.

### G1-07 | medium | PlayerScreen.kt:128-133
- evidence: `LaunchedEffect(state.brightness) { activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = … } } }` sets a window-level brightness override. `PlayerState.brightness` starts at 0.5f, and nothing on exit (Back / `onExit`) or on dispose resets `screenBrightness` to `BRIGHTNESS_OVERRIDE_NONE` (-1).
- repro: enter the player — the screen jumps to 50 % brightness regardless of the system setting; drag the brightness gesture to 0.8, press Back to the library.
- expected: the override applies to the player only and is cleared when the player is disposed; leaving restores system brightness.
- actual: the last override persists on the library screen (and the player forcibly dims on entry).
- suggested fix: in a `DisposableEffect` around the brightness effect, `onDispose { activity?.window?.attributes = …apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }`; also seed `PlayerState.brightness` from the current window value instead of hard-coded 0.5f.
- verification requirement: device test — read `window.attributes.screenBrightness` after exiting the player and assert it equals -1; entering the player must not change brightness until the user gestures.

### G1-08 | medium | Dialogs.kt:520
- evidence: `OptionRow("Resume prompt", false, trailing = "on") {}` — a non-clickable row asserting the feature is on. In the code, `resumePrompt` (PlayerState.kt:287) is declared and never written, and `Behaviour.RESUME_MIN_MS` / `RESUME_END_GUARD_MS` (Metrics.kt:88-89) are referenced nowhere; `open()` always starts at `startMs = 0L` with no saved position.
- repro: open Settings → Playback → "Resume prompt" shows trailing "on"; stop a clip after 30 s and reopen it.
- expected: either a real resume prompt appears, or the row is honestly labelled as specified-but-not-wired (the pattern the prototype uses elsewhere, e.g. Decoder dialog).
- actual: no resume behaviour exists anywhere; the row claims it is on.
- suggested fix: change the trailing label to "not wired" (and route to a SpecOnly dialog), or implement resume using the already-declared `resumePrompt` state and Behaviour constants.
- verification requirement: string audit — no settings row may claim an unimplemented feature; device check that reopening a partially watched clip behaves exactly as the label states.

### G1-09 | medium | Dialogs.kt:326-327
- evidence: `Checkbox(checked = false, onCheckedChange = { state.showToast("Apply to all videos: remembered in the prototype") })` — the checkbox is permanently unchecked and nothing is stored (no persistence anywhere in the module), yet the toast tells the user the choice was "remembered".
- repro: open Aspect Ratio, tick "Apply to all videos", dismiss, reopen — the checkbox is unchecked again while a toast claimed it was remembered.
- expected: the checkbox either persists the aspect choice across clips (applying `chooseAspect` on `open()`) or says it is not wired.
- actual: a control that looks functional and a message that is factually false.
- suggested fix: either store a `applyAspectToAll` flag in `PlayerState`, apply it in `open()`, and drive `Checkbox(checked = …)` from it; or show the same "specified but not wired" wording used by `SpecDialog`.
- verification requirement: device test — tick the box, choose 4:3, next clip must open at 4:3 (or the toast must be rewritten to the not-wired wording); checkbox state must survive reopen.

### G1-10 | medium | DebugBridge.kt:34-41
- evidence: `ContextCompat.registerReceiver(context.applicationContext, receiver, IntentFilter(DebugBridge.ACTION), ContextCompat.RECEIVER_EXPORTED)` with no permission requirement on the intent filter. The comment justifies it with "`adb shell am broadcast` runs as the shell UID", but `RECEIVER_EXPORTED` allows **any** app to send `com.skplayer.demo42.DEBUG` and drive `handleDebug` (open clips, seek, change volume/boost, toggle lock, exfiltrate state via the `SKSTATE` log).
- repro: from any third-party app: `sendBroadcast(Intent("com.skplayer.demo42.DEBUG").putExtra("cmd", "hud:volume"))`.
- expected: a debug bridge limited to the shell/ADB, e.g. a custom permission with `protectionLevel=signature`, or registration gated on `BuildConfig.DEBUG` / `ApplicationInfo.FLAG_DEBUGGABLE`.
- actual: unauthenticated remote control of the player by any installed app for as long as the activity lives.
- suggested fix: register only when `(context.applicationInfo.flags and FLAG_DEBUGGABLE) != 0` and declare a signature-level custom permission on the receiver; keep RECEIVER_EXPORTED only if the permission is enforced.
- verification requirement: instrumented test that a broadcast without the permission is rejected; verify the harness (shell) still works after the change.

### G1-11 | medium | PlayerGestures.kt:82
- evidence: the drag/pinch handler is `.pointerInput(state.locked, state.zoomScale, state.durationMs)`. Every accepted zoom step writes `state.setZoom(next)` → `zoomScale` changes → the key set changes → Compose **cancels and restarts this pointerInput coroutine mid-gesture**, dropping the ongoing `awaitEachGesture` (and the in-flight pinch distance baseline `pinchDistance`/`lastScale`).
- repro: place two fingers on the video and spread them continuously; zoom advances for roughly one step, then the handler restarts and the gesture is lost until the fingers are lifted and reapplied.
- expected: continuous pinch zoom from 1.0× to 4.0× in one gesture (as documented in the file header: "two fingers -> zoom").
- actual: zoom stutters/stops after the first change; repeated lift-and-pinch is needed. (DurationMs changing once on READY also restarts it, benignly.)
- suggested fix: remove `state.zoomScale` (and `state.durationMs`) from the key list — the handler already reads live state through `state`; keep only `state.locked`. Keep a local `lastScale` as the ratio baseline (it already does).
- verification requirement: device test — one continuous two-finger spread must reach ≥3× without lifting; log `setZoom` calls per gesture and assert the pointerInput coroutine is not restarted (no new `awaitFirstDown` needed mid-pinch).

### G1-12 | low | PipPolicy.kt:13-15
- evidence: `PipPolicy.chromeVisible(chromeWanted, locked, inPip)` is never called anywhere in the module (grep: only the definition). The same logic is re-implemented inline in PlayerScreen.kt:314 (`if (state.chromeVisible && !state.locked && !MainActivity.inPip.value)`), and `FeatureRoundTest.chromeStandsDownInPipAndWhenLocked` tests the dead function, so the test does not cover the code that actually runs.
- repro: change the inline expression in PlayerScreen; the PipPolicy tests stay green.
- expected: the policy function is the single source of truth and the composition uses it (that is why it was made pure and tested).
- actual: tested-but-dead function plus a duplicated, untested inline copy.
- suggested fix: replace the inline condition with `PipPolicy.chromeVisible(state.chromeVisible, state.locked, MainActivity.inPip.value)`.
- verification requirement: grep shows no duplication; the existing FeatureRoundTest then covers the live path.

### G1-13 | low | Metrics.kt:27 (via PlayerScreen.kt:503-524, Dialogs.kt:299-309, PlayerDialogsExtra.kt:60-73)
- evidence: transport icons are `LabeledIcon(…, MX.Transport …)` with `MX.Transport = 46.dp` — every transport touch/semantic target is 46 dp tall, below the 48 dp minimum. Additionally the quick presets (`"0.5×"…` Text clickables with 6 dp padding in SpeedDialog ~26 dp tall; Sound Boost dB chips ~30 dp; subtitle colour/background chips ~30 dp) are well under 48 dp.
- repro: measure the accessibility node bounds for the Play button and for the "+2 dB" chip.
- expected: ≥48×48 dp touch/semantic targets (the module's own P1-1 rule for toolbar actions).
- actual: 46 dp transport height; ~26-30 dp dialog preset chips.
- suggested fix: raise the transport row's hit area to 48 dp (keep the 46 dp visual band and pad the semantics box), and wrap dialog preset chips in 48 dp-min-height clickable boxes.
- verification requirement: accessibility audit (node bounds) asserts ≥48 dp on every clickable node in the transport row and the three dialogs.

### G1-14 | low | Dialogs.kt:438-441 (with PlayerState.kt:206-219, 269-277)
- evidence: `QueueDialog` row click calls `state.open(clip)` — but `open()` never updates `queueIndex`; only `playQueueItem`/`nextClip`/`previousClip` do.
- repro: play clip 0, open the Queue dialog and pick clip 2, then tap "Next".
- expected: next goes to clip 0 (wrap from 2).
- actual: `queueIndex` is still 0, so `nextClip()` opens clip 1 — the queue position and the playing clip disagree.
- suggested fix: have `open()` derive `queueIndex = DEMO_CLIPS.indexOf(clip)` (or have QueueDialog call `playQueueItem(index)`), keeping one writer.
- verification requirement: device test — pick a clip from the Queue dialog, tap Next/Previous, assert the neighbour of the newly playing clip opens.

### G1-15 | low | PlayerScreen.kt:394-398 (with PlayerGestures.kt:62-73 and SeekBar.kt:43-70)
- evidence: the comment above the gesture Box says "The gesture surface covers the video only. The bands own their own taps", but the code is `Box(Modifier.fillMaxSize().playerGestures(...))` — full-screen — and the bands' taps are resolved by `chromeTap`. Consequently the `SeekBar`'s own `detectTapGestures`/`detectHorizontalDragGestures` (SeekBar.kt:43-70) can never fire: the full-screen gesture box is above it in z-order and consumes movement (Mode.SEEK) and taps. That dead handler also means the seek bar's advertised proportional mapping is replaced by chromeTap's fraction mapping and the gesture layer's 60 s-per-screen-width drag mapping — two different scrub semantics with only one live.
- repro: drag horizontally on the seek bar and log: only `SKTAP`/Mode.SEEK path fires; SeekBar's `onScrub` lambda never runs.
- expected: comment matches code, and one seek mapping is live (the other removed).
- actual: misleading comment plus an unreachable duplicate handler inside the seek bar.
- suggested fix: correct the comment, and delete SeekBar's pointerInput handlers (keep the Canvas rendering; input is owned by the gesture layer), or make SeekBar the live input and exclude the band rects from the gesture surface.
- verification requirement: grep/log proof that exactly one seek input path executes; comment updated to describe the real dispatch order.

### G1-16 | low | MainActivity.kt:117,156-160
- evidence: `val startClip = intent?.getIntExtra("clip", 0) ?: 0` (the `?: 0` is unreachable) and `LaunchedEffect(startClip) { if (startClip in DEMO_CLIPS.indices) { state.playQueueItem(startClip); state.inPlayer = true } }`. Any activity recreation (process death restore, relaunch from recents after kill) re-runs this effect with the same intent and force-reopens clip 0 at 0 ms, discarding whatever was playing; `singleTop` relaunches go to `onNewIntent`, which is not overridden, so a new `clip` extra while alive is silently ignored.
- repro: start clip 2 via `clip` extra, background until process death, relaunch from recents → clip 0 restarts at 0:00 despite the launch intent; or send a second intent with `clip=1` while alive → nothing happens.
- expected: recreation honours the persisted playback state (or at least the same clip), and `onNewIntent` re-evaluates the extra.
- suggested fix: only auto-open when the extra was actually present (`intent?.hasExtra("clip") == true`), persist `queueIndex`/position across recreation (ViewModel or saved-state), and override `onNewIntent` to update `startClip`.
- verification requirement: device test — kill/restore mid-clip and assert the same clip (and ideally position) resumes; a second `clip` intent while alive switches clips.

No critical findings: nothing crashes outright, no data loss, and no security hole beyond G1-10's exported receiver.

## Not audited / limits
- Not compiled or run: no Android SDK/device in this environment, so all findings are from source reading; none were verified at runtime. Severity judgements rest on the code paths as written.
- DemoLibrary.kt, Theme.kt, DesignTokens.kt, ToolbarMath.kt internals were not line-audited (outside the requested file list); ToolbarMath is partially covered via AuditRegressionTest.
- Runtime claims I could not confirm: actual Media3 1.4.1 behaviour of `LoudnessEnhancer` per OEM (some devices report success but apply nothing), and whether the in-PiP broadcast PendingIntent delivery to the `RECEIVER_NOT_EXPORTED` activity receiver behaves identically across OEM Android 13+ builds.
- The evidence assets under `research/4.2-evidence/` (screenshots, session_features.sh) were not re-verified against the device; given G1-01 and G1-04, some committed evidence may have been produced through debug-bridge paths that do not match real user input, but I could not prove that from the repository alone.
- Performance was judged statically (per-recomposition work in the `AndroidView.update` block — `setPadding`/`setBottomPaddingFraction`/`view.player =` on every 200 ms tick while the chrome is visible — is redundant but cheap; not raised as a finding without measurement).

## End
AUDIT-DONE
