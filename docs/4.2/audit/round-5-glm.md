# GLM audit round 5
model: Particle-1 (Particle AI)
scope: SK Player 4.2 integrated player screen — playback/PlaybackEngineHolder.kt and the twelve ui/player4 sources (engine ownership, chrome geometry, gestures, dialogs, audio effects, prefs, debug bridge, device evidence commit `d0fde87` plus the uncommitted round-4 fixes). Read from source; `./gradlew :app:compileDebugKotlin --offline` passes, so nothing below is a compile error.

## Findings

### G5-01 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:139
- evidence: `decoderName` is read from `backend.activeDecoder().codecName`. `Media3Backend` only publishes an `ACTIVE` decoder from `onVideoDecoderInitialized`, and that callback returns early unless `eventMediaId(eventTime) == generationMediaId` (Media3Backend.kt:123, 137). `generationMediaId` is assigned in exactly one place, `Media3Backend.setMedia` (Media3Backend.kt:168). The 4.2 screen never calls `setMedia`: `open()` builds its own `MediaItem` (Player4State.kt:479‑487) and drives `exo.setMediaItem(...)` directly (Player4State.kt:490). `MediaItem.DEFAULT_MEDIA_ID` is `""` (verified with `javap` on media3-common-1.4.1), so the event carries `""` while `generationMediaId` is still `null`; `"" != null` and every decoder event is dropped.
- repro: open the player (either engine mode), play any demo clip to STATE_READY, then Drawer → Display → Video information or the toolbar Decoder dialog, or `adb shell am broadcast -a <pkg>.DEBUG --es cmd dialog:decoder`; also read `report` in logcat (`decoder=none kind=unknown`).
- expected: the component Media3 really initialised, e.g. `OMX.google.h264.decoder · software` — which is what `docs/4.2/COMPLETE_FEATURE_INVENTORY.md:46` claims as “FULLY WORKING — reports the live component”.
- actual: `decoderStatus` stays `unknown`, so `decoderName` is `null` and the Decoder dialog prints “not started yet” (Dialogs.kt:216) with kind `unknown`, Video information prints “— · unknown”, and Settings prints “unknown · —”. The one honest-looking decoder readout in the app is permanently empty.
- suggested fix: give the item a media id and make the engine know it — either call `backend.setMedia(MediaRequest(uri = "asset:///${clip.asset}", …))` instead of `exo.setMediaItem`, or add `MediaItem.Builder().setMediaId(clip.asset)` **and** set `generationMediaId` from the same value (e.g. expose `Media3Backend.setMediaIdForTest`/`noteMediaId(id)`, or recompute `generationMediaId` in the `onMediaItemTransition` listener).
- verification requirement: on a device, `adb logcat -s SKSTATE` after `dialog:decoder` must print `decoder=<real component> kind=hardware|software`, and the Decoder dialog must show that same string; a JVM/robolectric test asserting the analytics gate matches the media id the screen actually sets.

### G5-02 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:371
- evidence: `var externalAudioFx: Boolean = false` is never assigned anywhere in the tree (`grep -rn externalAudioFx app/src` returns only the declaration and the two reads at Player4State.kt:427 and :439). `open()` attaches the screen’s own effects unconditionally (Player4State.kt:495‑498), and `onAudioSessionIdChanged` also only *reads* the flag (Player4State.kt:437‑440). With background audio on, the engine is `PlaybackEngineHolder.backend`, whose holder already owns `val equalizer = PlatformEqualizer(appContext)` (PlaybackEngineHolder.kt:87) attached on `onAudioSessionIdChanged` (PlaybackEngineHolder.kt:101) to the same session. So `AudioEnhance.attach()` (AudioEnhance.kt:52‑88) builds a second `LoudnessEnhancer` (line 64) and a second `Equalizer(0, sessionId) { enabled = true }` (line 76) on a session that already has one of each, and the “managed by the background engine” path (`AudioEnhance.markExternal()`, AudioEnhance.kt:126‑131) is unreachable dead code.
- repro: Settings → General → Background audio = on (the activity recreates), play a clip with background audio on, then open Sound Boost / Equalizer, leave the screen (back), re-enter, and repeat.
- expected: one effect owner per session — the process engine — and the screen reporting that (the G4-10 comment at Player4State.kt:423‑427).
- actual: two effect stacks per session; worse, the process-owned teardown path calls `detach()` (Player4Activity.kt:240), and `detach()` (Player4State.kt:882‑885) cancels jobs but never calls `audioFx.release()` (only `release()` does, Player4State.kt:891). Every visit therefore leaves a `LoudnessEnhancer` + `Equalizer` to the deprecated `AudioEffect` finaliser instead of releasing them.
- suggested fix: set `st.externalAudioFx = holder != null` in the same `.also { }` block in Player4Activity.kt:124, and add `audioFx.release()` at the end of `detach()` (or make `detach()` call `markExternal()`); guard `open()`’s attach with the same flag.
- verification requirement: instrumented test that constructs the screen with a process-owned backend and asserts `audioFx.boostAvailable == false` and `audioFxError() == "managed by the background engine"`, plus a `dumpsys media.audio_flinger`/`AudioEffect` log check that only the holder’s two effects exist after two enter/leave cycles.

### G5-03 | medium | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:141
- evidence: the drawer row “A - B Repeat” opens `PlayerDialog.SpecOnly("A - B Repeat", "Tap Set A to mark the start, then Set B. The prototype loops between them.")`. `SpecDialog` (Dialogs.kt:466‑477) renders two `Text`s and a close button — there is no Set A / Set B control anywhere. The only callers of `setAbStart()`/`setAbEnd()`/`clearAb()` (Player4State.kt:607‑618) are `DebugBridge.kt:103`. The loop itself is real and runs in the ticker (Player4State.kt:451), but a user cannot arm it.
- repro: Drawer → Play → A - B Repeat.
- expected: a dialog with Set A / Set B / Clear that calls the existing state methods, or a row marked as not wired.
- actual: a row that looks like a feature, a promise of two buttons that do not exist, and a dialog with no way out except Close. Only `adb … --es cmd ab` can reach the implemented loop.
- suggested fix: add a `PlayerDialog.AbRepeat` case with three `OptionRow`s calling `state.setAbStart()/setAbEnd()/clearAb()` (the state and the ticker already support it), or change the row to the standard “Specified … not wired” wording and drop the Set A/Set B sentence.
- verification requirement: a UI test that opens the drawer row, taps Set A, seeks, taps Set B, and asserts playback wraps (`positionMs` returns to `abStartMs`); if the row stays spec-only, the dialog text must no longer mention taps that do not exist.

### G5-04 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:479
- evidence: the `MediaItem` built in `open()` (Player4State.kt:479‑487) has no `setMediaId`, so `mediaItem.mediaId` is `""`. `PlaybackEngineHolder` caches that as `mediaId` (PlaybackEngineHolder.kt:106) and `refreshOffsets`/`setOffsets` key the persisted offsets by `SyncOffsetPolicy.key(id, …)` (PlaybackEngineHolder.kt:123‑148), i.e. by a SHA-256 of `""` — one key for every clip in the queue. `Player4Prefs` and the resume path, by contrast, key on `clip.asset` (Player4State.kt:470, 489), so the two per-media stores disagree about what “this media” means.
- repro: enable background audio, open clip 1, Drawer → Audio → AV sync → +500 ms, close the player, open clip 2, Drawer → Audio → AV sync; or read the `sk_player_sync` SharedPreferences after one nudge.
- expected: one offset per clip, restored only for the clip it belongs to (the documented promise at PlaybackEngineHolder.kt:136‑139: “the offset comes back with the video”).
- actual: every clip shares the `""` key, so an offset tuned on one clip silently applies to all of them, and the entry can never be attributed to a title.
- suggested fix: `.setMediaId(clip.asset)` in the `MediaItem.Builder` chain (and, for the screen-owned path, persist through `Player4Prefs` keyed by `clip.asset` so the two stores agree).
- verification requirement: unit test calling `SyncOffsetPolicy.key(clipA,…) != SyncOffsetPolicy.key(clipB,…)` after `open()`, plus a device check that a nudge on clip 1 leaves clip 2 at 0.

### G5-05 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:363
- evidence: the `orientationLock` setter only writes the in-memory state and calls `orientationWriter` (Player4State.kt:363‑368); nothing in the tree assigns `prefs.orientationLock = …` (`grep -rn "orientationLock" app/src/main/java` shows the property in Player4Prefs.kt:81 is only ever read, at Player4State.kt:180‑181). Consequently `applyPreferences()` always restores `0` and never re-applies a pinned orientation, and the comment three lines above the neighbouring settings — “each write is persisted here, so the sheet and Player4Prefs cannot drift apart” (Player4State.kt:335) — is false for this setting. `landscapeSeekButtons` (Player4State.kt:377) has no preference at all.
- repro: Settings → Playback → Orientation = Landscape, back out of the player, reopen it: the chip is back to “Auto” (window orientation is whatever the device does), and `prefs` contains no `orientation_lock` key.
- expected: a pinned orientation survives a reopen, as the G4-06 follow-up comment at Player4State.kt:178‑181 describes.
- actual: the choice is lost on every reopen; the restore path is dead code.
- suggested fix: `prefs.orientationLock = value` inside the setter, and persist `landscapeSeekButtons` the same way (add `landscape_seek_buttons` to `Player4Prefs` and read it in `applyPreferences()`).
- verification requirement: instrumented test toggling each chip, then constructing a fresh `Player4State`/`Player4Prefs` and asserting the values come back; device check that a Landscape pin still pins after leaving and re-entering the player.

### G5-06 | medium | app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt:327
- evidence: `state.chromeTopPx` is written in the bottom band’s `onGloballyPositioned` (PlayerScreen.kt:327) and read as the subtitle anchor (PlayerScreen.kt:248: `val top = if (state.chromeTopPx > 0f) state.chromeTopPx else …`). Nothing ever resets it when the chrome hides: `hideChrome()` (Player4State.kt:647‑651) only clears `chromeVisible`, and the `AndroidView` `update` lambda keeps using the last measured band top. The dialog text promises the opposite: “it sits above the bottom band while the chrome is up, and **drops toward the bottom when it hides**” (Dialogs.kt:413).
- repro: play the 16:9 demo with subtitles on, wait for the 2 s auto-hide, compare the caption baseline before and after the chrome disappears.
- expected: with the chrome hidden the subtitle moves down into the space the band freed (MX reference: 1733‑1885 instead of 1390‑1542), as the text says.
- actual: the bottom padding fraction is computed from the stale `chromeTopPx`, so the caption stays parked where the visible chrome was — measured behaviour is “the subtitle never follows the chrome”.
- suggested fix: reset `chromeTopPx = 0f` in `hideChrome()`/when the band leaves composition (e.g. in the `if (chromeAlpha > 0.01f)` else-branch), or compute the pad fraction from `chromeVisible` directly instead of from a measured rect.
- verification requirement: screenshot pair (chrome up / chrome down) with `debugPlayerView` subtitle box read back via the debug bridge, asserting the box’s bottom moved down by ~96 dp + nav inset; plus the existing `subtitlePadFraction` unit test extended with the hidden case.

### G5-07 | medium | app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt:284
- evidence: the G4-09 fix publishes the seek-row geometry *inside the tap resolver*: `state.seekRowTopPx = …; state.seekRowHeightPx = seekPx; state.seekBarLeftPx = …; state.seekBarRightPx = …` (PlayerScreen.kt:284‑287). That lambda is only invoked from `PlayerGestures.onTap` (PlayerGestures.kt:66‑72), i.e. after a successful tap on the visible chrome. `isOnSeekRow()` (Player4State.kt:331‑333) requires `seekRowHeightPx > 0f`, so the absolute-seek branch `abs(dx) > abs(dy) && state.isOnSeekRow(startY) -> Mode.SEEK_ABS` (PlayerGestures.kt:125) cannot trigger until the user has first tapped the chrome at least once in this composition. Before that the drag falls through to `Mode.SEEK`, the relative 60 s window.
- repro: open the player fresh (chrome visible, never tapped), press on the seek bar and drag horizontally: the position moves by the drag distance (60 s per screen width), and the thumb does not follow the finger. Tap the chrome once, then repeat: now `Mode.SEEK_ABS` runs and the thumb tracks the finger.
- expected: “a drag that starts on the bar can scrub to the finger” from the first gesture (the comment at PlayerScreen.kt:280‑282 and PlayerGestures.kt:123‑124).
- actual: the first drag is relative; the fix only works after an unrelated tap.
- suggested fix: publish the four values in the bottom band’s `onGloballyPositioned` (the same place chromeTopPx is measured), or derive them from the same `hpx/wpx` in a `LaunchedEffect`/`onSizeChanged` on the band, not from the tap handler.
- verification requirement: instrumentation/UI test that drags on the bar as the very first interaction after `open()` and asserts `seekPreviewMs` equals `durationMs * fraction`; the debug report (`hud:seek`/`report`) must show non-zero `seekRowHeightPx` before any tap.

### G5-08 | medium | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:430
- evidence: `PropertiesDialog` hardcodes `"Decoder" to "Media3 ExoPlayer, hardware surface"`. The app’s own evidence says the decode path in this build is software (`docs/4.2/PERFORMANCE_REPORT.md:4,45` — `OMX.google.h264.decoder`), `DecoderInfo.classify` returns `SOFTWARE` for that name, and the neighbouring Decoder dialog is explicitly honest about not guessing (Dialogs.kt:214‑231).
- repro: Drawer → Tools → Properties.
- expected: the same real, read-back component the Decoder dialog uses (`state.decoderName` + `state.decoderKind.label`), which is what `VideoInfoDialog` already does (PlayerDialogsExtra.kt:211).
- actual: the properties sheet asserts “hardware surface” for every clip regardless of what Media3 selected — a fabricated value in a sheet whose other rows (duration, track counts) are real.
- suggested fix: replace the literal with `state.decoderKind.label + " · " + (state.decoderName ?: "not reported")`, matching `VideoInfoDialog`.
- verification requirement: screenshot of the Properties sheet on a software-decoding device showing a software/unknown label, and a unit test that the row text comes from `decoderName`.

### G5-09 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:127
- evidence: with a process-owned engine the activity copies the holder’s stored offsets into the shared `SyncOffsets` (Player4Activity.kt:127‑133) but never into `Player4State.subtitleOffsetMs`/`audioOffsetMs`, which stay at their `0L` initialisers (Player4State.kt:294‑297). `SyncDialog` (Dialogs.kt:615‑630) renders exactly those two fields, and `nudgeSubtitleOffset` recomputes from them (`subtitleOffsetMs + deltaMs`, Player4State.kt:308‑312).
- repro: enable background audio, apply +500 ms subtitle timing, leave and re-enter the player (or rotate), then open Subtitle timing.
- expected: the dialog shows the offset that is actually being applied (+0.5 s).
- actual: the dialog shows “+0.0 s” while the renderer applies +500 ms; the next +100 ms tap writes `0 + 100 = 100 ms` to the holder and silently discards the 500 ms the user had set.
- suggested fix: seed the state fields from the holder in the same `.also { }` block (`st.restoreOffsets(sub, aud)` or set the private fields), and have `applyPreferences()` do it for the screen-owned case from prefs.
- verification requirement: instrumented test — write offsets to the holder, construct the screen, assert `state.subtitleOffsetMs == stored`; device check that the dialog and `report`’s `subOffset=` agree with `currentOffsets()` after a re-entry.

### G5-10 | low | app/src/main/java/com/skplayer/app/ui/player4/Metrics.kt:27
- evidence: `val Transport = 46.dp` is the height given to every transport control: `LabeledIcon(…, slot, MX.Transport, …)` in `TransportRow` (PlayerScreen.kt:536‑580), and the `UnlockChip` box is `size(MX.LockWidth, MX.Transport)` (PlayerScreen.kt:720). The toolbar actions are 48 × 48, the overflow hit box 48 dp, the seek row 50 dp — the transport row is the only band below the 48 dp minimum.
- repro: measure the accessibility bounds of “Play”, “Previous”, “Next”, “Lock screen” (uiautomator dump) in portrait and landscape.
- expected: ≥ 48 dp touch height (the claim in the 52fd074 commit and in PlayerScreen.kt:78‑88).
- actual: 46 dp tall targets; the transport row is the most-used control group in the app.
- suggested fix: keep the 46 dp visual band but give each `LabeledIcon` a 48 dp minimum touch height (e.g. `heightIn(min = 48.dp)` on the semantics box, or extend the hit rect by 1 dp above/below in `chromeTap`).
- verification requirement: `uiautomator dump` bounds for all five transport controls reporting ≥ 48 dp in both orientations, with the geometry audit re-run.

### G5-11 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:214
- evidence: the comment says “G4-06: the flag follows the setting instead of being forced on forever”, but the line right after `setContent` is an unconditional `window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)`; the setting-driven logic is the separate `LaunchedEffect(playerState.keepScreenOn)` (Player4Activity.kt:168‑175) that clears it. The two lines only agree because the first composition happens to run after `onCreate` returns.
- repro: Settings → Playback → Keep the screen on = off, leave and re-enter the player; then check `dumpsys window` for `KEEP_SCREEN_ON` on the activity window during the first frames.
- expected: with the preference off the flag is never set.
- actual: the flag is set unconditionally and later cleared by the effect, so the behaviour depends on composition timing rather than on the setting; the contradictory line is dead-at-best and a race at-worst.
- suggested fix: delete line 214 and rely on the `LaunchedEffect`, or move the effect’s body into a small `applyKeepScreenOn()` called from both places.
- verification requirement: a test that flips the preference and asserts the window flags (via `Activity.window.attributes`/`dumpsys`) without any composition-timing assumption.

### G5-12 | low | app/src/main/java/com/skplayer/app/ui/player4/PlayerScreen.kt:226
- evidence: the `AndroidView` `update` lambda re-applies the whole caption configuration on every recomposition: a new `CaptionStyleCompat` allocation, `setStyle` (PlayerScreen.kt:226‑239), `setFractionalTextSize` (241), `setBottomPaddingFraction` (253) and `setPadding` (255). `PlayerScreen` recomposes on every ticker publish (`positionMs`, Player4State.kt:452‑461, 200 ms while the chrome is visible), so this runs ~5×/s and each `setPadding`/`setBottomPaddingFraction` requests layout on the caption view.
- repro: play with subtitles on and the chrome up; `adb shell dumpsys gfxinfo` / a Layout Inspector recomposition count on `PlayerScreen`.
- expected: the caption style and padding change only when `subtitleColorIndex`, `subtitleBackgroundIndex`, `subtitleSize`, `subtitleRaised`, `chromeTopPx`, `videoBottomPx` or `videoHeightPx` change.
- actual: a `CaptionStyleCompat` allocation and a caption re-layout 5×/s for unchanged values.
- suggested fix: hoist the style into a `remember(...)` keyed on the three indices, and gate `setFractionalTextSize`/`setPadding`/`setBottomPaddingFraction` on the values actually changing (keep them in `remember`ed locals and compare).
- verification requirement: recomposition/layout count for the caption view over 5 s of playback before and after the change (target: near-zero when nothing changes), with the existing subtitle-anchoring screenshots unchanged.

### G5-13 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:591
- evidence: `chooseLoop(ALL)` sets `exo.repeatMode = Player.REPEAT_MODE_ALL` and `toggleShuffle()` sets `shuffleModeEnabled`, but the timeline always holds exactly one item: `open()` calls `exo.setMediaItem(item, resume)` (Player4State.kt:490) and “Next/Previous” replace that item (`nextClip`/`previousClip`, Player4State.kt:214‑224). There is never a second item for `REPEAT_MODE_ALL` to advance to or for shuffle to reorder.
- repro: Drawer → Play → “Loop All”, let the clip end: playback restarts the same clip (identical to “Loop one”); “Shuffle” then “Next” plays clips in list order, unchanged.
- expected: the two playlist modes behave differently from `Loop one`, or the rows say they need a playlist.
- actual: three toggles with two distinct behaviours; the toast claims “Loop All” / “Shuffle on”.
- suggested fix: drive the queue through `PlaybackQueueManager`/`setMediaItems(DEMO_CLIPS…)` so the timeline really has items, or hide Shuffle and Loop All until the queue path is used.
- verification requirement: a test that, with `LoopMode.ALL` and a multi-item timeline, `nextClip()`/natural end advances to item 2; a UI check that the toast only appears when the mode can actually differ.

### G5-14 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:620
- evidence: `setSleepTimer` launches into the screen’s composition scope (`scope.launch`, Player4State.kt:624) and `detach()`/`release()` cancel `sleepJob` (Player4State.kt:883, 888). With background audio on, leaving the player detaches the screen while playback continues, so the timer dies with the screen it was set from. It also pauses via `exo.pause()` only—the toast “Sleep timer: paused” never appears if the job was cancelled.
- repro: background audio on, Drawer → Tools → Sleep Timer → 15 min, press Back (playback continues), wait 15 min.
- expected: either the timer pauses playback at the deadline, or the setting is refused/announced as screen-only.
- actual: nothing happens; the timer is silently dropped together with the composition.
- suggested fix: run the timer on a process-scoped dispatcher (or in the holder/service) when `processOwned`, and keep the screen-scoped cancellation only for the screen-owned case.
- verification requirement: test that with `processOwned = true`, `detach()` does not cancel the timer and that the pause fires at the deadline.

### G5-15 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:458
- evidence: the queue dialog opens a clip with `state.open(clip)` directly instead of `state.playQueueItem(index)` (Player4State.kt:242‑246), so `queueIndex` is not updated.
- repro: open the queue, pick the third clip, then press “Next” once.
- expected: Next moves from clip 3 to clip 1.
- actual: `queueIndex` is still whatever it was before (e.g. 0), so `nextClip()` jumps to clip 2 and the user skips a clip.
- suggested fix: call `state.playQueueItem(index)` (the dialog already knows the index via `forEachIndexed`) or set `queueIndex` inside `open()`.
- verification requirement: a test asserting `queueIndex` equals the picked index after a queue selection, and that Next advances by one.

### G5-16 | low | app/src/main/java/com/skplayer/app/playback/PlaybackEngineHolder.kt:154
- evidence: `release()` clears both owner registries *before* it takes `LOCK` and before it checks `closed`: `owners.clear(); serviceOwners.clear(); synchronized(LOCK) { if (closed) return; … }` (lines 154‑166). Two consequences, both visible in this file: (a) the registries are mutated outside the lock while `attach`/`detach` (lines 61‑71) mutate them from other threads, so `ownerCount()`/`serviceActive` (lines 73‑81) can be read between the `clear()` and the `closed = true` write and report 0 owners for a holder that is still live; (b) a second `release()` call still runs the two `clear()` calls and only then hits the `if (closed) return` early exit, so the early-exit path is not side-effect free. The class comment above `release()` (lines 145‑153) claims it “releases the engine and every effect exactly once, then clears the singleton”, i.e. it does not describe the unconditional registry wipe.
- repro: unit test — thread A calls `release()`, thread B calls `attach(key)` then `serviceActive`/`ownerCount()`; repeat, and observe reads of `0` / `false` on an instance for which `isClosed()` is still `false`.
- expected: the registry state and the `closed` flag change atomically, and a no-op `release()` leaves state untouched.
- actual: the owner bookkeeping and the closed flag can disagree; the second `release()` path is not idempotent in its side effects.
- suggested fix: move `owners.clear()`/`serviceOwners.clear()` inside the `synchronized(LOCK)` block, after the `if (closed) return`, and make `attach`/`detach`/`attachService`/`detachService` no-ops once `closed` is true.
- verification requirement: a concurrency test with N threads calling `release()`/`attach(key)`/`serviceActive` asserting no instance ever reports `ownerCount() == 0` while `isClosed()` is false, plus a test that `release()` twice leaves the registries of a freshly `get()`-created holder untouched.

### G5-17 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:259
- evidence: the PiP `RemoteAction` block is guarded by `if (Build.VERSION.SDK_INT >= 33)`, although `PictureInPictureParams.Builder.setActions` and `RemoteAction` exist since API 26. On API 26–32 the PiP window therefore has no play/pause action, and the post-toggle `setPictureInPictureParams(pipParams())` refresh (Player4Activity.kt:307) updates nothing.
- repro: run on an API 29/30 device, enter PiP, look for the pause chip.
- expected: a play/pause action in PiP from API 26 up.
- actual: none below 33 — a silent feature gap that the code comment (“G4-15: the glyph must match the action”) implies is present everywhere.
- suggested fix: change the guard to `>= 26` (or to the low end of whatever the min SDK is) and keep the icon logic unchanged.
- verification requirement: PiP screenshot on an API 26–32 emulator showing the action chip, and the action toggling playback.

Severity counts: 0 critical, 2 high, 7 medium, 8 low.

## Not audited / limits
- I did not run the app on a device or emulator. Everything above is read from source plus `./gradlew :app:compileDebugKotlin --offline` (passes). No runtime evidence, no screenshots, no logcat in this round; G5-01/G5-02/G5-06/G5-09 are static deductions that need the device checks listed in their verification lines.
- Out of scope by the file list but touched by the findings: `playback/Media3Backend.kt` (G5-01), `playback/PlatformEqualizer.kt` (G5-02), `ui/player4/Player4DialogsExtra.kt` (used only to compare honesty of the decoder/format rows), `ui/PlayerScreen.kt` (the 4.1 player — the only caller of `Media3Backend.setMedia`). I read them, I did not audit them.
- The `harness/`, `tools/`, `qa/` scripts and the `research/4.2-evidence` screenshots were not re-run or re-verified; I could not confirm that the evidence images correspond to commit `d0fde87`. The changed screenshot binaries in the working tree were not inspected.
- Accessibility review is limited to the code-visible surface: touch-target sizes (G5-10), `contentDescription`/`onClick` semantics on `LabeledIcon` (PlayerScreen.kt:388‑412), `progressBarRangeInfo`/`setProgress` on the bar (SeekBar.kt:52‑63). TalkBack traversal order, focus rings, contrast ratios, font scaling at 200 % and RTL were not tested.
- Performance: no measurement. G5-12 is a code-level observation about the `update` lambda; jank numbers were not reproduced, and the existing `docs/4.2/PERFORMANCE_REPORT.md` claims were not re-validated.
- Not checked at all: hardware decoder selection on a real phone, HDR, Bluetooth/headphone routing, the `PlaybackService`/media-session notification surface, `PipPolicy` on a device, and the 4.2 unit-test suite (I did not run `:app:test`).
- Gesture behaviour under real multi-touch (pinch, hold-to-2×, the interaction between `detectTapGestures` and the `awaitEachGesture` block sharing one modifier chain) was reasoned about statically only; the two overlapping pointer loops remain unverified on hardware.

## End
AUDIT-DONE
