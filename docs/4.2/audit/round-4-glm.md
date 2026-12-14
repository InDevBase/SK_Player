# GLM audit round 4
model: GLM (glm-4.7)
scope: Integrated 4.2 player (app/src/main/java/com/skplayer/app/ui/player4/**, playback/PlaybackEngineHolder.kt, playback/SyncOffsets.kt, app/build.gradle.kts, IntegrationPolicyTest.kt, playerdemo ChromeTap/PlayerState), read in full; Media3Backend.kt, BackgroundPlayback.kt, PlatformEqualizer.kt, SyncOffset.kt and AndroidManifest.xml read as dependencies of the in-scope files.

## Findings

### G4-01 | critical | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:92-108
- evidence: Three independent pieces of wiring are missing, so "background audio" never actually works in the 4.2 screen. (1) `Player4State.kt:354` invokes `onReady?.invoke()` with the comment "the activity uses it to promote the media service", and `onReady` is declared at `Player4State.kt:452` — but a repo-wide grep shows no file ever assigns `onReady`; `Player4Activity.onCreate` never sets it and never starts `PlaybackService`. (2) `PlayerScreen.kt:152` pauses the player on every `ON_STOP` (`if (event == Lifecycle.Event.ON_STOP) state.onPause()`), regardless of who owns the engine, so leaving the player pauses playback even in background-audio mode. (3) `Player4Activity.onDestroy:186` does `if (!holder.serviceActive) runCatching { holder.release() }` — since the service is never started, `serviceActive` is always false and the process-owned engine is released on the first destroy anyway.
- repro: Enable "Background audio" in Settings (recreates the activity, engine becomes `PlaybackEngineHolder.get`), play, press Home without PiP.
- expected: Playback keeps decoding with a foreground `PlaybackService` and a media notification, per the comment at `Player4Activity.kt:92-95`.
- actual: `ON_STOP` pauses playback immediately (PlayerScreen lifecycle observer); no service is ever started so no notification appears; even if the pause were removed, the next `onDestroy` releases the engine because `serviceActive` is false.
- suggested fix: In `onCreate`, when `holder != null`, set `playerState.onReady = { startForegroundService(Intent(applicationContext, PlaybackService::class.java)) }` (matching how the shipped `ui/PlayerScreen.kt:394` starts the service); skip the `ON_STOP → onPause()` path when the engine is process-owned; and in `onDestroy` only release the holder when `serviceActive` is false *after* giving the service a chance to start — or better, let the service own the release.
- verification requirement: Device run: background audio on, play, Home (no PiP) → position advances while backgrounded, media notification visible, `dumpsys activity services` shows `PlaybackService` foreground; then background audio off → leaving the screen stops playback and releases the engine.

### G4-02 | high | app/src/main/java/com/skplayer/app/ui/player4/PlayerGestures.kt:76
- evidence: The drag/pinch gesture layer is `pointerInput(state.locked, state.zoomScale, state.durationMs)`, and inside that same gesture `state.setZoom(next)` writes `zoomScale` (snapshot state). Changing a `pointerInput` key cancels and restarts the coroutine, so the first zoom update kills the gesture that produced it.
- repro: Pinch outward on the video: the first ratio step is applied, then the gesture coroutine restarts and the remaining pinch moves are ignored until the fingers are lifted and re-touched.
- expected: Continuous pinch zoom across the whole gesture, with `onTwoFingerEnd()` firing on release (its toast at `Player4State.onTwoFingerEnd` never fires either, because the cancellation skips the trailing `when (mode)` block).
- actual: Zoom moves once per pinch and the end-of-gesture toast is lost.
- suggested fix: Key the modifier on stable values only — `pointerInput(state.locked)` — and read `state.zoomScale`/`state.durationMs` through `rememberUpdatedState` inside the lambda (the file already uses that pattern for `chromeVisible` at lines 48-49).
- verification requirement: Device harness: inject a two-finger pinch, assert `zoomScale` reaches the expected value in one gesture and that the "Zoom Nx" toast appears; unit-test cannot cover this.

### G4-03 | high | app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt:193-205
- evidence: The subtitle `CaptionStyleCompat` (colour, background, edge) is applied only inside the `AndroidView` `factory` lambda, which runs once. The `update` lambda (lines 210-232) re-applies only `setFractionalTextSize` and padding, never the style.
- repro: Open Subtitle → Style, choose "Yellow" or background "Box".
- expected: The subtitle colour/background changes immediately (`Player4State.chooseSubtitleColor` writes `subtitleColorIndex`, which the factory reads only at creation).
- actual: The checkmark moves in the dialog but the on-screen subtitle keeps the old colour/background until the activity is recreated.
- suggested fix: Move the `subtitleView?.setStyle(CaptionStyleCompat(...))` block into the `update` lambda (or key the `AndroidView` on the two indexes), so style changes are applied on recomposition.
- verification requirement: Device screenshot before/after picking Yellow with the same frame shown, colours visibly different; debug report `SKSTATE` unchanged is not sufficient.

### G4-04 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:51,100-106
- evidence: The activity creates its own `SyncOffsets` (line 51) and passes it to `Player4State` (line 118). Without background audio the engine is built with lambdas reading that object (lines 102-103) — fine. With background audio on, the engine is `holder.backend`, which `PlaybackEngineHolder.kt:71-75` built with lambdas over the *holder's* private volatile `subtitleOffsetMs`/`audioOffsetMs` fields. `Player4State.nudgeSubtitleOffset/nudgeAudioOffset` (`Player4State.kt:295-305`) write only the activity's `offsets` object; `PlaybackEngineHolder.setOffsets` is never called from the player4 package (grep confirms), and nothing persists under `SyncOffsetPolicy.key`.
- repro: Background audio on → open "AV sync" → tap +250 ms. The toast and dialog value update; audio timing does not change.
- expected: The A/V and subtitle sync dialogs change real playback timing in both ownership modes, as `Dialogs.kt` SyncDialog's doc comment claims ("applied by the renderer through playback.SyncOffsets ... not a label").
- actual: In background-audio mode the dialog is a label: the holder engine keeps reading 0 ms.
- suggested fix: Route the writes through ownership: `Player4State` should call `holder.setOffsets(...)` when the engine is process-owned, or `PlaybackEngineHolder` should expose its offsets in a shared `SyncOffsets` object that the activity passes in instead of creating its own.
- verification requirement: Device: background audio on, nudge audio offset, verify via debug `report`/audible check that the renderer receives the value (e.g. `Media3Backend` offset lambda readback in the debug report).

### G4-05 | medium | app/src/main/java/com/skplayer/app/ui/player4/ChromeTap.kt:83-89
- evidence: Toolbar action index is computed as `((overflowLeft - x) / actionW).toInt()` with no lower bound, and resolved via `order.getOrElse(index) { PlayerDialog.Queue }`. The visual action row ends at `w - 48dp` (PlayerScreen `TopBand` pads the Row by `overflowVisual`), so any x left of `w - 48dp - n*48dp` — i.e. the whole title area — yields index ≥ 4 and falls into the default.
- repro: With the chrome visible, tap anywhere on the toolbar title text (between the Back button and the leftmost action).
- expected: Nothing (the title is not a control, matching the reference).
- actual: The Queue dialog opens.
- suggested fix: Return `false` (or swallow and return true without action) when `x < overflowLeft - order.size * actionW`, instead of the `getOrElse` default.
- verification requirement: Harness hit-test: taps across the title strip assert no dialog opens; taps on each of the four landscape actions still open the right dialog.

### G4-06 | medium | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:493-515
- evidence: Four Settings controls are dead or non-persistent. (1) `state.autoHideMs = ms` (line 496) and `state.seekStepS = s` (line 502) are never written to `Player4Prefs`, yet `applyPreferences` (`Player4State.kt` doc: "the Settings sheet writes these values, so they must come back on the next visit", citing audit G1-08/G1-09) reads `prefs.autoHideMs`/`prefs.seekStepS` — the choices are lost on recreation. (2) "Keep the screen on" (line 510) toggles `state.keepScreenOn`, which nothing reads: `Player4Activity.kt:155` adds `FLAG_KEEP_SCREEN_ON` unconditionally and `prefs.keepScreenOn` is never written. (3) The Orientation chips (lines 513-515) set `state.orientationLock`, which is only read by the debug report (`DebugBridge.kt:110`); no `requestedOrientation` call exists anywhere in the package.
- repro: Set seek step 30 s, keep-screen-on off, orientation Portrait; leave and reopen the player.
- expected: The settings survive and take effect (keep-screen-on off actually allows the screen to sleep; Portrait pins the orientation).
- actual: All three revert or never had an effect; the screen never sleeps in the player.
- suggested fix: Write `prefs.autoHideMs`/`prefs.seekStepS`/`prefs.keepScreenOn` on change; apply `keepScreenOn` by adding/removing `FLAG_KEEP_SCREEN_ON` from the activity (LaunchedEffect on `state.keepScreenOn`); either implement `orientationLock` via `requestedOrientation` or label the row as not wired like the drawer's SpecOnly rows do.
- verification requirement: Toggle each setting, kill and relaunch the process, assert persisted values; screen-off test for keep-screen-on; rotation test for orientation.

### G4-07 | medium | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:537-545
- evidence: The "Prefer software decoder" row promises "Software decoder ordered first for the next video". The pref is read only in `Media3Backend(...)` construction (`Player4Activity.kt:105`), and `open()` (`Player4State.kt`) only calls `setMediaItem` on the same `ExoPlayer` — renderers and the codec selector are fixed at construction. In background-audio mode the holder engine may predate the toggle entirely, and `recreateForPrefs` is set only by `setBackgroundAudio`, so no rebuild path exists for this pref at all.
- repro: Background audio on → toggle "Prefer software decoder" → next/previous clip.
- expected: Per the row text, the next video uses the software-first order.
- actual: Nothing changes in this session; the pref only takes effect after a process restart (or a background-audio toggle that happens to rebuild the engine).
- suggested fix: Set `recreateForPrefs = true` (with the same user notice used for background audio), or change the row text to "after reopening the player".
- verification requirement: Device: toggle the pref, play next clip, assert via the Decoder dialog/debug report that the selected component changes (or that the screen recreated).

### G4-08 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:100-106
- evidence: The screen-owned `Media3Backend` is constructed without `onFailure`, so the backend's default `onFailure: (PlaybackFailure) -> Unit = {}` is used and `Media3Backend.kt`'s `onPlayerError → onFailure(PlaybackFailureClassifier.classify(...))` reports into a no-op. The 4.2 screen has no error surface (no `Player.Listener` for `onPlayerError` in `Player4State` either).
- repro: Launch the screen with a clip whose URI fails to decode (or an unreachable stream).
- expected: The user sees an error state instead of an indefinite spinner/black surface.
- actual: Playback fails silently; the chrome keeps showing position 0.
- suggested fix: Pass an `onFailure` that maps `PlaybackFailure` to a toast/dialog (the state already has `showToast`), at minimum surfacing the classified failure text.
- verification requirement: Device test with a broken asset: error message visible within the failure path; no silent stall.

### G4-09 | medium | app/src/main/java/com/skplayer/app/ui/player4/SeekBar.kt:53-70
- evidence: `SeekBar` carries its own `detectTapGestures` and `detectHorizontalDragGestures`, but it sits inside the chrome Box which is composed *before* the full-screen gesture Box (`PlayerScreen.kt:314`); the gesture layer is in front, consumes the up for taps and consumes moves for `Mode.SEEK`, so the bar's handlers never fire. The bar's `dragging` thumb state is therefore unreachable, and a drag that starts on the bar is reinterpreted as the gesture-layer's fixed 60 s-per-screen-width seek instead of an absolute scrub to the finger position.
- repro: Drag on the seek bar from its middle to the right edge on a 45 s clip.
- expected: Absolute scrub to the finger position (the bar's own `onScrub(target)` mapping, and the behaviour the bar's KDoc describes: "it scrubs live").
- actual: Position advances by the 60 s-window delta only; the tap-to-seek path still works because `chromeTap` handles taps on the bar's band.
- suggested fix: Either remove the dead `pointerInput` handlers and document that scrubbing is gesture-layer-owned, or place the gesture layer behind the seek row so the bar handles its own drags and maps absolute fraction.
- verification requirement: Device drag on the bar: end position equals the finger's fraction of the bar (not start ± 60 s window); add a harness assertion comparing final position to the release x-fraction.

### G4-10 | medium | app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt:87
- evidence: In background-audio mode two equalizer effects are created on the same audio session: the holder's `PlatformEqualizer` (attached in `onAudioSessionIdChanged`, `PlaybackEngineHolder.kt:107-110`) and `Player4State`'s `AudioEnhance` (`Player4State.kt:372-375` creates `android.media.audiofx.Equalizer(0, sessionId)`). A session's equalizer effect admits one controller; the second instance takes control and the first reports `CONTROL_LOST` (PlatformEqualizer's control-status listener). The 4.2 screen's EQ dialog then fights whatever the shipped player's equalizer model had set, and the shipped player's EQ state is silently overridden.
- repro: Background audio on, set an EQ preset in the 4.2 screen, then check the holder equalizer's status/state.
- expected: One owner per audio session; either the 4.2 screen reuses the holder's `PlatformEqualizer` or the holder's is detached for this screen.
- actual: Two competing `Equalizer` instances on one session; whichever attached last controls the sound.
- suggested fix: When `engineHolder != null`, bind the EQ dialog to `holder.equalizer` (or call a detach API on it) instead of instantiating a second effect; also route `LoudnessEnhancer` ownership explicitly.
- verification requirement: Device: background audio on, `audioEffect` dump or effect status readback shows exactly one enabled Equalizer per session, and both dialogs agree on the live levels.

### G4-11 | low | app/src/main/java/com/skplayer/app/ui/player4/DebugBridge.kt:33
- evidence: The debug bridge receiver is registered with `ContextCompat.RECEIVER_EXPORTED` on an implicit-action filter built from the package name. Any installed app can send an explicit broadcast with that action and drive the player (`open`, `seek`, `pause`, `bg` — which flips the persisted background-audio pref), on every debug build. Debug-only gating mitigates it, but `RECEIVER_EXPORTED` is wider than needed; adb-originated broadcasts are delivered to `RECEIVER_NOT_EXPORTED` receivers on rooted/userdebug test devices.
- repro: From another app (or `adb shell am broadcast` against an exported-accepting build): `am broadcast -a com.skplayer.app.debug.DEBUG --es cmd pause`.
- expected: Only the test harness/system shell can drive the bridge.
- actual: Any third-party app can control playback and toggle prefs on debug builds.
- suggested fix: Register with `RECEIVER_NOT_EXPORTED` and send via `am broadcast` as shell (which bypasses the not-exported check for shell/root), or guard with a signature-level custom permission.
- verification requirement: Instrumented test: third-party context broadcast does not reach the receiver; adb shell broadcast still does.

### G4-12 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:380
- evidence: The audio-track dialog footer renders `Checkbox(checked = false, onCheckedChange = null)` next to "Use SW audio decoder" — a disabled, inert control with no explanation, inside a dialog whose other rows are all functional.
- repro: Open Audio Track dialog.
- expected: Either the checkbox works (switching the audio decoder preference) or the row is explicitly marked unwired, like the drawer's SpecOnly rows.
- actual: A greyed checkbox that looks like a pending feature.
- suggested fix: Remove the row or replace the checkbox with the SpecOnly-style "not wired in this prototype" text used elsewhere.
- verification requirement: Visual check that no unlabelled disabled control remains in the track dialogs.

### G4-13 | low | app/src/main/java/com/skplayer/app/ui/player4/ChromeTap.kt:42
- evidence: `Log.i("SKTAP", "resolve ...")` runs on every resolved tap, plus `PlayerGestures.kt:67` on every tap and `PlayerScreen.kt:524,531` inside the lock/play click handlers — in the production (non-debug) source set with no `BuildConfig.DEBUG` guard (unlike the debug bridge, which is guarded).
- repro: Any tap logs.
- expected: Chatty per-input logging is debug-gated or removed for release.
- actual: Log spam on every user interaction in release builds.
- suggested fix: Wrap in `if (BuildConfig.DEBUG)` or delete; keep the harness assertions on state, not logcat.
- verification requirement: Release build: `adb logcat -s SKTAP` empty during a scripted interaction.

### G4-14 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:806-813
- evidence: Both `detach()` and `release()` cancel jobs and save position but never call `audioFx.release()`. In the holder path (`Player4Activity.onDestroy:181` → `state?.detach()`), the screen's `LoudnessEnhancer`/`Equalizer` stay attached to the engine's live audio session after the activity is destroyed; `AudioEnhance` is only re-released lazily if a new screen attaches a different session. In the screen-owned path, `state.release()` releases the player but the effects linger until GC of the backend.
- repro: Background audio on, set boost +6 dB, exit the player; the engine session still carries the effect with no owner UI.
- expected: The screen's audio effects are released when the screen's state is torn down (or deliberately kept with ownership documented).
- actual: Effects outlive the screen; a later session change is the only thing that releases them.
- suggested fix: Call `audioFx.release()` in `detach()` only if the engine is being released, and always in `release()`; in the holder path decide explicitly whether boost should persist and document it.
- verification requirement: Debug report after exit shows `boostDb=0` on a fresh attach, or documented persistence with a single effect instance per session.

### G4-15 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:210-211
- evidence: The PiP `RemoteAction` always uses `Icon.createWithResource(..., android.R.drawable.ic_media_play)` while its label/content description switches between "Pause" and "Play" based on `state?.isPlaying`. The icon never matches the action when playing. Additionally the params are only rebuilt when entering PiP or when the broadcast receiver fires (`onStart` receiver, line ~222), so the label can also go stale after playback state changes inside PiP from other causes.
- repro: Playing video, enter PiP: the system PiP shows a play glyph labelled "Pause".
- expected: Pause icon while playing, play icon while paused, refreshed on state change.
- actual: Play glyph always; label correct only at param-build time.
- suggested fix: Pick the icon (`ic_media_pause`/`ic_media_play`) from `playing`, and call `setPictureInPictureParams(pipParams())` from the existing player-state listener on `onIsPlayingChanged` while `pipActive` is true.
- verification requirement: Screenshot of PiP in playing and paused states with matching icon/label.

### G4-16 | low | app/src/main/java/com/skplayer/app/ui/player4/Metrics.kt:88-89
- evidence: `Behaviour.RESUME_MIN_MS = 20_000L` and `RESUME_END_GUARD_MS = 10_000L` are dead constants that disagree with the values actually used (`Player4Prefs.RESUME_MIN_MS = 5_000L`, `END_GUARD_MS = 5_000L`, enforced by `IntegrationPolicyTest`). A future reader tuning "the" resume threshold in `Behaviour` changes nothing.
- repro: Change `Behaviour.RESUME_MIN_MS` and rebuild: resume behaviour is unchanged.
- expected: One source of truth for the resume policy numbers.
- actual: Two conflicting definitions, one of them unused.
- suggested fix: Delete the unused `Behaviour` constants or make `Player4Prefs` reference them.
- verification requirement: Grep shows a single definition; existing `IntegrationPolicyTest` resume tests still pass.

### G4-17 | low | app/src/main/java/com/skplayer/app/ui/player4/SeekBar.kt:49-51
- evidence: The seek bar exposes `contentDescription` and `stateDescription` but no `setValue`/adjustable semantics and no `onClick` action, and because of the tap-resolver architecture (G4-09) no Compose click handler exists for TalkBack to invoke either.
- repro: TalkBack focus the seek bar: it announces position but offers no action to seek.
- expected: An accessibility action that seeks (e.g. `ProgressBarRangeInfo` + `setValue` action, or at minimum click-to-open a position entry point).
- actual: Read-only node.
- suggested fix: Add `semantics { progressBarRangeInfo(...); setValue { ... } }` wired to `state.seekTo`, consistent with the resolver owning touch.
- verification requirement: TalkBack/Uiautomator audit shows an actionable seek node; accessibility test asserts the action performs a seek.

No critical findings beyond G4-01; severity levels high/medium/low are all represented above.

## Not audited / limits
- No device or emulator was available in this session: nothing here was executed, so all findings are static-analysis conclusions from source; runtime-only items flagged in the findings (pinch restart, dead seek-bar handlers, equalizer control conflict) should be confirmed on the device harness before fixing.
- `Media3Backend.kt`, `SyncAwareRenderersFactory`, `PlaybackService.kt`, `PlaybackQueueManager.kt`, `OwnerRegistry.kt`, `PlatformEqualizer.kt` (beyond its constructor surface) were read only far enough to verify the wiring claims of the in-scope files; their internal correctness is round-P3 territory.
- The `playerdemo` module's `ChromeTap.kt`/`PlayerState.kt` were read as the duplication source of G4-05; the demo module was not otherwise audited.
- Actual audio output (boost audibility, EQ sound), TalkBack behaviour, and PiP visuals are device-only and BLOCKED here.
- Media3 1.4.1 exact `onAudioSessionIdChanged`/`audioSessionId` semantics were taken from the code and Media3 knowledge, not re-verified against 1.4.1 release notes.

## End
AUDIT-DONE
