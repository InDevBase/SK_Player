# GLM audit round 6
model: GLM
scope: ui/player4 (Player4State, Player4Activity, PlayerScreen, PlayerGestures, Dialogs, ChromeTap, AudioEnhance) and playback/PlaybackEngineHolder, read against their supporting files (Metrics, SeekBar, PipPolicy, Player4Prefs, Media3Backend, PlaybackService, DebugBridge, ToolbarMath, PlayerMath, SyncOffsets, DecoderInfo)
## Findings

No critical findings. High, medium and low findings below.

### G6-01 | high | Player4State.kt:514-519
- evidence: `open()` ends with `runCatching { exo.audioSessionId }.getOrDefault(0).takeIf { it != 0 }?.let { audioSessionId = it; audioFx.attach(it) }`. The `externalAudioFx` guard that protects the process engine's session exists only in the two listener callbacks (`Player4State.kt:444` and `:456`: `if (externalAudioFx) audioFx.markExternal() else audioFx.attach(...)`), not here. `Player4Activity.kt:136` sets `st.externalAudioFx = true` before `st.open(clip)` at `:165`, so the very first open runs with the guard set but the attach path ignores it.
- repro: Enable background audio (process-owned engine). Play a clip (holder's `PlatformEqualizer` attaches to the session via `PlaybackEngineHolder.kt:96-99`). Tap Next (`nextClip()` → `open()`) or re-enter the player: the session id is unchanged, so `onAudioSessionIdChanged` never fires again, and `open()`'s unconditional `audioFx.attach(it)` creates a second `Equalizer` (enabled=true) and `LoudnessEnhancer` on the same session id the holder already owns.
- expected: In process-owned mode the screen must never create audio effects (`markExternal()`), matching the G4-10 comment at `Player4State.kt:445-447`.
- actual: Two effects compete for one audio session. `AudioEnhance`'s always-enabled Equalizer takes the session from the holder's equalizer and the Sound Boost/Equalizer dialogs report and drive effects that fight the background engine's.
- suggested fix: In `open()`, replace the attach with `if (sid != 0 && sid != audioSessionId) { audioSessionId = sid; if (externalAudioFx) audioFx.markExternal() else audioFx.attach(sid) }` — the same rule the listener applies.
- verification requirement: On a device with background audio on, open a clip, open the Equalizer dialog, tap Next, reopen the Equalizer dialog: it must still read "managed by the background engine", and `audioFx.sessionId` must remain 0 (assertable via the debug bridge `report` command's `eq=` field).

### G6-02 | high | Player4State.kt:424 / Player4State.kt:903-908
- evidence: `init { exo.addListener(object : Player.Listener { ... }) }` is the only listener registration in the file (`grep` finds no `removeListener`). `detach()` — the teardown used when the engine is process-owned — cancels the jobs and releases audioFx but never removes this listener, and the player is not released in that mode (`Player4Activity.kt:245`).
- repro: With background audio on, enter the player, leave, and re-enter (or toggle any engine-rebuild setting, which calls `recreate()` at `Player4Activity.kt:230-234`). Each activity instance leaves one anonymous `Player.Listener` registered on the shared `ExoPlayer`, holding the dead `Player4State`, its `Player4Prefs`, its `AudioEnhance` and its cancelled `rememberCoroutineScope`.
- expected: The screen must unregister exactly what it registered when it stops driving a player it does not own.
- actual: Listeners accumulate for the life of the process. Each stale listener keeps firing `onPlaybackStateChanged`/`onTracksChanged`/`onAudioSessionIdChanged` on the dead screen: it writes snapshot state nobody reads, and on every future `STATE_READY` every accumulated stale `onReady` callback calls `startService()` again (`Player4Activity.kt:150-158`).
- suggested fix: Keep the listener in a field (`private val playerListener = object : Player.Listener {...}`), add it in `init`, and call `exo.removeListener(playerListener)` first thing in `detach()` (and in `release()` for symmetry).
- verification requirement: With background audio on, re-enter the player three times and assert via a debug log or test hook that `exo`'s listener count (or a counter incremented in the listener) is 1, not 3; and that `startService` is invoked once per `STATE_READY`.

### G6-03 | high | Player4Activity.kt:102-108
- evidence: `val engine = holder?.backend ?: Media3Backend(applicationContext, ..., onFailure = { f -> failures.set(f.message(isNetwork = false)) })`. The `onFailure` lambda is an argument of the elvis-right-hand `Media3Backend(...)` constructor only. When background audio is on, `engine = holder?.backend`, which was built in `PlaybackEngineHolder.kt:89` with `Media3Backend(appContext, subtitleOffsetMs = ..., audioOffsetMs = ...)` and therefore uses `Media3Backend.kt:39`'s default `onFailure: (PlaybackFailure) -> Unit = {}`.
- repro: Enable background audio, then open a broken/unreadable clip (e.g. corrupt asset). `Media3Backend`'s `onPlayerError` invokes a no-op; the `failures` AtomicReference polled by `Player4Activity.kt:213-221` is never set.
- expected: The G4-08 behaviour the file itself documents ("a broken clip used to fail into a no-op. The screen now says what went wrong") must hold in both engine-ownership modes.
- actual: With background audio on, a decode failure is silent: black screen, no toast, no diagnostic.
- suggested fix: Give the screen a failure channel that works for both engines — e.g. `Media3Backend.onFailure` settable after construction, or have `Player4Activity` register its own `Player.Listener`/`AnalyticsListener` on `holder.backend.exoPlayer` (remembering G6-02: remove it in `onDestroy`).
- verification requirement: With background audio on, point the player at an invalid uri and assert the failure toast appears (the same assertion the screen-owned path passes); with a good clip, assert no toast.

### G6-04 | medium | Player4State.kt:289 / PlayerScreen.kt:132-137
- evidence: `var brightness by mutableFloatStateOf(0.5f); private set` is the initial value, and `LaunchedEffect(state.brightness) { activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = state.brightness.coerceIn(0.02f, 1f) } } }` runs on first composition with that 0.5. The gesture base is only ever this state (`onGestureBegin` at `Player4State.kt:760-763`), never the window's actual brightness, and brightness is absent from `Player4Prefs`.
- repro: Open the player with the system brightness at 100% and touch nothing.
- expected: The player opens at the system brightness; the override applies only after a user brightness gesture (and `BRIGHTNESS_OVERRIDE_NONE` on exit, which `PlayerScreen.kt:139-146` does correctly).
- actual: Every player session starts with the window forced to 50% brightness, and the first brightness gesture computes from the invented 0.5 rather than the real level. The value is also lost on every reopen.
- suggested fix: Initialise `brightness` from `window.attributes.screenBrightness` when it is an override, else from `Settings.System.SCREEN_BRIGHTNESS` normalized (or 0.5 only as last resort); or gate the first `LaunchedEffect` run on a "user changed brightness" flag.
- verification requirement: On a device, set system brightness to max, open the player, and measure `window.attributes.screenBrightness` == `BRIGHTNESS_OVERRIDE_NONE` (or the system value) before any gesture; then perform a brightness drag and assert the window follows the HUD value.

### G6-05 | medium | Player4State.kt:162 and Player4State.kt:514
- evidence: `init { exo.playWhenReady = true }` and, in `open()`, `exo.playWhenReady = true` after `prepare()`. In process-owned mode `exo` is the shared engine (`Player4State.kt:176`: `val exo: ExoPlayer = backend.exoPlayer`).
- repro: With background audio on, pause playback from the media notification, then re-open the player screen (or toggle "prefer software decoder", which routes through `recreate()` at `Player4Activity.kt:230-234` and builds a fresh `Player4State` on the same engine).
- expected: Re-entering the screen restores the chrome around the state the engine is in; only an explicit user action starts playback.
- actual: The screen force-starts playback of the shared engine on construction, overriding the user's paused state chosen from the notification.
- suggested fix: Remove both forced `playWhenReady = true` writes; instead set `playWhenReady` once at the point where a genuinely new item is opened by user intent (keep it in `open()`, drop the `init` one), or seed it from `exo.isPlaying` in process-owned mode.
- verification requirement: With background audio on, pause from the notification, re-open the activity, and assert `exo.playWhenReady == false` / `isPlaying == false` immediately after construction; then open a fresh clip and assert it auto-plays.

### G6-06 | medium | Player4State.kt:422-423 and Player4State.kt:772-779
- evidence: `volume` is initialised once from `audioManager.getStreamVolume(STREAM_MUSIC)`; `onVolume` computes `volume = (baseVolume + delta)...` from `baseVolume` captured in `onGestureBegin` (`:760-763`), then `audioManager.setStreamVolume(STREAM_MUSIC, (volume * max).roundToInt(), 0)`. Nothing listens for external stream-volume changes (no `VOLUME_CHANGED_ACTION` receiver, no re-read on resume).
- repro: Open the player, press a hardware volume key (or let audio focus/another app change media volume), then perform a vertical volume gesture.
- expected: The gesture is relative to the current real media volume, and the HUD shows it.
- actual: The gesture computes from the value captured when the screen was created (or last gesture), so the first drag jumps the volume to a stale level; the HUD percent can disagree with the actual stream volume. Additionally `flags = 0` on `setStreamVolume` lets the system volume overlay pop over the player's own HUD on every drag step on many builds.
- suggested fix: Re-read `getStreamVolume` in `onGestureBegin` (and/or listen for `VOLUME_CHANGED_ACTION` while foregrounded), and pass `AudioManager.FLAG_SHOW_UI = 0`-equivalent i.e. `flag 0` is already the flag that allows UI — use `AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE`-free combination or simply keep flags 0 but suppress the overlay by using `Adjust` APIs; at minimum refresh the base value.
- verification requirement: With the player open, change media volume with hardware keys, then start a volume drag and assert the HUD's initial percent equals `currentStreamVolume/maxVolume` and the first small delta changes the stream by that delta only (log both).

### G6-07 | low | Player4State.kt:402-403
- evidence: `var resumePrompt by mutableStateOf<Long?>(null); private set` is never assigned anywhere (grep over `app/src/main` finds only the declaration) and `var hasChromeHint by mutableStateOf(true); private set` is written once in `showChrome()` (`:664`) but never read.
- repro: Static inspection; no runtime path touches either property.
- expected: Dead state should not exist: either a resume prompt is shown from persisted position, or the fields are removed.
- actual: Two snapshot states that suggest behaviour (a resume prompt, a first-run chrome hint) that the UI never implements; misleading for the next maintainer and cost-free but pointless invalidation risk.
- suggested fix: Delete both properties, or wire `resumePrompt` to `prefs.resumeAt(clip.asset)` in `open()` when resume is available.
- verification requirement: `grep -rn "resumePrompt\|hasChromeHint" app/src` returns no matches after the fix (or the feature demonstrably works on device).

### G6-08 | low | Dialogs.kt:330-341
- evidence: The "Apply to all videos" Checkbox binds `checked = state.prefs.aspectForAll == state.aspect.name`, where `prefs.aspectForAll` is a plain `var` backed by SharedPreferences (`Player4Prefs.kt:63-67`) — not snapshot state. `onCheckedChange` writes the pref and calls `state.showToast(...)`; the only reason the checkbox visually updates is that the toast state change recomposes the screen and re-reads the pref.
- repro: Toggle the checkbox: it works today, but only as a side effect of the toast. Any refactor that stops recomposing (or a code path that writes the pref without a toast) leaves the checkbox showing the old value while the pref changed.
- expected: Checkbox state derives from observable state, not from a recomposition accident.
- actual: Fragile one-frame-late binding; the preference is saved before the UI reflects it.
- suggested fix: Mirror the value into a `mutableStateOf` in `Player4State` (like `keepScreenOn`/`seekStepS` are mirrored) and persist from the setter.
- verification requirement: With the toast removed (test change), toggling the checkbox must still flip it on screen in the same frame.

### G6-09 | low | Dialogs.kt:221, Dialogs.kt:530, Dialogs.kt:567, Dialogs.kt:608-609
- evidence: `OptionRow("Active decoder", true, trailing = kind.label) {}` renders a checkmark on a row whose onClick is empty (in DecoderDialog, where the trailing text already says the prototype does not switch decoders); Settings has `OptionRow("Auto-hide controls", false, ...) {}` (`:530`), `OptionRow("Audio output", false, trailing = "PCM stereo") {}` (`:567`), and `OptionRow("Prototype build", ...) {}` / `OptionRow("Geometry source", ...) {}` (`:608-609`). All use `OptionRow`, which applies `.clickable(onClick = onClick)` (`Dialogs.kt:189-197`) even with an empty handler.
- repro: Open Settings with TalkBack: each of these rows is announced as a clickable control that does nothing when activated.
- expected: Non-actionable informational rows should not be clickable (no `clickable`, no ripple), or should be disabled with a reason.
- actual: Five rows look and are announced as buttons but are no-ops — the exact "control that looks functional but does nothing" pattern the earlier audits (G4-12) removed elsewhere.
- suggested fix: Add a `clickable: Boolean = true` parameter to `OptionRow` (or an `InfoRow` composable) and use it for these rows; drop the misleading `selected = true` on the decoder row (the trailing label already carries the fact).
- verification requirement: TalkBack pass over the Settings sheet lists no clickable row whose activation has no effect; a UI test asserting the info rows have no click action.

### G6-10 | low | PlayerScreen.kt:742-748
- evidence: `UnlockChip` sizes its box `.size(MX.LockWidth, MX.Transport)` (56.8 × 46 dp) and fills an `IconButton` inside it. `LabeledIcon` in the same file enforces `.heightIn(min = 48.dp)` for exactly this reason (G5-10 comment: "the transport band is 46 dp tall, below the 48 dp touch floor").
- repro: Measure the unlock chip's touch bounds while locked (geometry audit or TalkBack focus rectangle): 46 dp tall.
- expected: Every touch target ≥ 48 dp, per the code's own G5-10 rule.
- actual: The only control available while the screen is locked is below the floor the rest of the file enforces.
- suggested fix: Apply `.heightIn(min = 48.dp)` to the UnlockChip's box (keep the 46 dp visual background in an inner Box, as `LabeledIcon` does).
- verification requirement: Geometry audit of the locked state reports the unlock target height ≥ 48 dp.

### G6-11 | low | SeekBar.kt:66-90
- evidence: The `SeekBar` composable carries two `pointerInput(total)` blocks (`detectTapGestures` onPress at `:66-72`, `detectHorizontalDragGestures` at `:74-90`). The full-screen gesture layer declared after the chrome in `PlayerScreen.kt:358-363` sits above it and consumes taps (`detectTapGestures.onTap` → resolver) and horizontal drags (`Mode.SEEK_ABS`, consuming changes at `PlayerGestures.kt:157-159`), so the bar's own handlers never fire — acknowledged in `PlayerGestures.kt:127-128` ("the bar's own handlers never fire behind this layer"). The two mappings also disagree: the dead handler maps x over `size.width` inset by a 14 dp thumb radius in the drawing (`SeekBar.kt:98-104`), while the live `Mode.SEEK_ABS`/`chromeTap` mapping uses `seekBarLeftPx/RightPx` with no thumb inset.
- repro: Static; also compare a TalkBack `setProgress` (live, via `SeekBar.kt:48-58`) result with a touch drag to the same x on the bar: they land a few hundred ms apart for the same fraction near the edges.
- expected: One seek mapping used by every input path; dead gesture code removed.
- actual: Duplicate, unreachable gesture handlers with a slightly different time mapping; a maintenance trap and an input-path inconsistency (TalkBack vs touch).
- suggested fix: Delete the two `pointerInput` blocks from `SeekBar` (keep the semantics), or make the drawn track and the live mapping share the same inset constant.
- verification requirement: Unit test that `PlayerMath`/gesture mapping and any remaining bar mapping agree within 1 ms at x = 0, centre, and max; grep shows no unreachable pointer handlers in SeekBar.

### G6-12 | low | Player4Activity.kt:245-252
- evidence: In screen-owned mode `onDestroy` runs `state?.release()` — whose last line is `exo.release()` (`Player4State.kt:916`) where `exo` is `backend.exoPlayer` — and then `runCatching { backend?.release() }` (`:252`), which calls `player.release()` a second time on the same instance (`Media3Backend.kt:216-224`).
- repro: Open the player with background audio off, press back; inspect logs: two `ExoPlayerImpl` "Release" log lines for the same identity hash (the release() prologue seen in the 1.4.1 bytecode logs unconditionally and has no `playerReleased` early-return — verified by disassembling `media3-exoplayer-1.4.1-runtime.jar`).
- expected: One teardown path owns the release; the second call should be a no-op.
- actual: The same player is torn down twice. Media3 1.4.1 makes post-release calls mostly no-op/`IllegalStateException`-safe, so this is currently latent, but the double release re-runs internal release steps and depends on undocumented library behaviour.
- suggested fix: Make the ownership explicit: `state.release()` should not release the engine (rename to `close()` and only cancel jobs/save position), leaving `backend.release()` in the activity as the single release point — or the activity should skip `backend?.release()` when it delegated to `state.release()`.
- verification requirement: Instrument `Media3Backend.release()` with a one-shot flag and a test asserting it is called exactly once per screen-owned session.

### G6-13 | low | Player4Activity.kt:201-208
- evidence: `val insetsDp = remember { if (Build.VERSION.SDK_INT >= 30) { ... windowManager.currentWindowMetrics.windowInsets ... } else ... }` has no keys, and the manifest declares `android:configChanges="orientation|screenSize|..."` (`AndroidManifest.xml:94`), so a rotation does not recreate the activity or the composition — the remembered array survives with the old orientation's insets.
- repro: Open in portrait, rotate to landscape (no recreation happens): `systemBarPaddingDp` still holds the portrait measurement.
- expected: Insets used for chrome placement must follow the current window metrics on configuration change.
- actual: The chrome's status/nav insets are stale after any handled configuration change. Today the impact is small (status/nav heights are usually orientation-invariant in dp), but the arrays also carry left/right, and any future inset-affecting change (foldable posture, cutout) silently keeps the old numbers.
- suggested fix: Key the remember on `LocalConfiguration.current` (or compute insets with Compose `WindowInsets.systemBars`/`WindowInsets.ime` APIs instead of a one-shot `currentWindowMetrics` read).
- verification requirement: Rotate the device and log `systemBarPaddingDp` before/after; the values must equal the fresh `currentWindowMetrics` insets for the new orientation.

### G6-14 | low | PlayerScreen.kt:219-269
- evidence: The `AndroidView` `update = { view -> ... }` lambda re-executes on every recomposition of its enclosing scope and unconditionally: re-binds `view.player`, re-runs the resizeMode `when`, recomputes the caption style key, `setFractionalTextSize`, the `PlayerMath.subtitlePadFraction` call, `setBottomPaddingFraction`, `setPadding`, and writes `state.subtitlePadFraction = fraction` (`:269`) — a snapshot write from inside update. The enclosing scope recomposes on chrome-visibility alpha animation frames (`chromeAlpha` is read in the same body scope at `:315`), HUD show/hide, toast changes, etc.
- expected: A PlayerView update lambda should touch only what changed (the file already learned this pattern for the caption style — G5-12's `appliedSubStyle` guard — but applies it to nothing else in the lambda).
- actual: During the 220 ms chrome fade the whole subtitle/pad computation, including a snapshot write, runs per frame; `subtitlePadFraction` has no UI reader (only the debug report), so each write is pure invalidation overhead.
- suggested fix: Hoist the subtitle-padding logic into a `LaunchedEffect(state.subtitleSize, state.subtitleRaised, state.chromeVisible, state.chromeTopPx, state.videoBottomPx, ...)` (or apply only changed values in `update`), and stop writing `subtitlePadFraction` from the update path (keep it for the debug report via the same effect).
- verification requirement: Recomposition counter (e.g. `SideEffect` log) on the AndroidView scope shows no recomposition-per-frame churn during the chrome fade, and the debug report's `pad=` value still tracks chrome visibility changes.

## Not audited / limits
- No device or emulator run in this round: all findings are from source inspection plus disassembling `media3-exoplayer-1.4.1-runtime.jar` (used only for the G6-12 release-re-entrancy claim). Runtime severities (G6-01, G6-02, G6-04, G6-05, G6-06) are reasoned, not measured; each carries a device-level verification requirement.
- Files outside the declared scope were read only where needed to prove or refute a finding (Media3Backend, PlaybackService, SyncOffsets, PipPolicy, Player4Prefs, Metrics, SeekBar, DebugBridge, ToolbarMath, PlayerMath, DecoderInfo, manifest). Their internals were not audited: `SyncAwareRenderersFactory`, `AudioSync`, `AbRepeat`, `PlaybackQueueManager`, `PlatformEqualizer`, `DecoderPolicy`, and the `ui/PlayerScreen.kt` (non-4.2 player) are out of scope.
- The debug bridge (`DebugBridge.kt`) was read for wiring but its adb security posture (RECEIVER_EXPORTED in debug builds) was accepted in a previous round (G4-11) and not re-judged.
- Gesture timing behaviour (double-tap window, hold-to-2x under real input latency) cannot be proven without a device; only the state machine in `PlayerGestures.kt` was reviewed.
- Build and existing test suite were not executed; nothing in this round was compiled or run.
## End
AUDIT-DONE
