# GLM audit round 18
model: Particle-1 (Particle AI), free-pi coding agent
scope: app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt (read in full, 1471 lines) and app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt (read in full, 523 lines). Cross-checked against playback/Media3Backend.kt, playback/PlaybackEngineHolder.kt, playback/PlaybackQueueManager.kt, playback/MediaItems.kt, service/PlaybackService.kt, ui/player4/AudioEnhance.kt, Player4Prefs.kt, Player4NotificationService.kt, Dialogs.kt, PlayerScreen.kt, PipPolicy.kt, MediaEntry.kt, data/VideoRepository.kt and AndroidManifest.xml. Line numbers are from the files as they exist now.

## Findings

### G18-01 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1098
- evidence: `seekBy` computes `val target = (live + seconds * 1000L).coerceIn(0L, durationMs.coerceAtLeast(0L))`. `durationMs` is only assigned when the engine reaches `STATE_READY` (line 786) or from `exo.duration` coerced with `coerceAtLeast(0L)` (lines ~265, ~834), so before readiness — and permanently for any stream whose duration is `C.TIME_UNSET` — `durationMs == 0` and the clamp interval is `[0, 0]`. Round 17 fixed exactly this in `seekTo` (line 1084 now guards `if (durationMs > 0L)`), but `seekBy` still uses the unguarded form.
- repro: Open a clip and double-tap the right third of the video during the first few hundred milliseconds (before `STATE_READY`), or open a source with an unknown duration (growing MP4 / live HLS) at any time. Debug bridge: `seek:-...`/double-tap right is enough.
- expected: A forward seek of one step from the real position.
- actual: Target is clamped to 0, so the player jumps back to the start, and `flashSeek` (line 1100) shows the lie "+10 s · 0:00". The two double-tap zones are therefore unusable until the duration is known.
- suggested fix: Mirror the clamp already used by `seekTo`: `val target = if (durationMs > 0L) (live + step).coerceIn(0L, durationMs) else (live + step).coerceAtLeast(0L)`.
- verification requirement: JVM test over the clamp rule with `durationMs = 0L` and with `C.TIME_UNSET`, plus a device double-tap during the initial buffer asserting `positionMs >= live + step` and the HUD text matching the real target.

### G18-02 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1152 (with the ticker guard at line 826)
- evidence: `setAbEnd()` sets `abEndMs = positionMs` with no comparison against `abStartMs` and no check that a B mark after A is even reachable, then toasts "A-B ${format(abStartMs)} - ${format(abEndMs)}" as if the loop were armed. The only enforcement is `if (abStartMs >= 0 && abEndMs > abStartMs && p >= abEndMs)` at line 826, which is simply false when `abEndMs <= abStartMs`.
- repro: Drawer → Play → A - B Repeat → set A at 0:30, drag the seek bar back to 0:10, press Set B. The panel/toast reports "A-B 0:30 - 0:10".
- expected: Either reject B before A with a message ("Set B after A"), or swap the marks.
- actual: The UI claims an armed A-B loop; the ticker never seeks, so playback runs straight past B and out of the file. Nothing else reports the failure (`lastError` stays null).
- suggested fix: In `setAbEnd`, validate `positionMs > abStartMs + MIN_AB_MS`; on failure keep `abEndMs = -1` and toast the reason. Optionally also validate in `setAbStart` against an existing B.
- verification requirement: Unit test of the A-B state machine (B before A rejected, B after A accepted) plus a device run that seeks back to 0:30 twice and logs the ticker seeks.

### G18-03 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1398 and app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1413
- evidence: `TrackChoice` stores `groupIndex` captured when the dialog list was built (`refreshTracks`, lines 1362-1387). `selectAudio`/`selectSubtitle` then index the *current* track list: `val group = exo.currentTracks.groups[choice.groupIndex]`, with no bounds check and no identity check against the stored group.
- repro: Open Drawer → Audio → Audio Track; while the dialog is open let the current item end so the engine advances (Loop all / next), then tap an entry from the now-stale list. The new item has a different number of track groups (e.g. 2 audio tracks → 1), so `groupIndex` is out of range.
- expected: A rejected selection with a toast, or a re-resolved group.
- actual: `IndexOutOfBoundsException` thrown from a Compose click handler on the main thread → crash.
- suggested fix: `val group = exo.currentTracks.groups.getOrNull(choice.groupIndex) ?: return showToast("Track list changed")`, and dismiss the dialog with `refreshDialog()` when `onTracksChanged` arrives while a track dialog is open.
- verification requirement: Instrumented test that opens the track dialog, forces a media-item transition with fewer groups, and taps a row: process must survive and report the toast.

### G18-04 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:42 (with 43 and the unused helper at 1471)
- evidence: `DrawerSection.AUDIO` and `DrawerSection.SUBTITLE` both contain the row label `"Synchronization"` (lines 42 and 43). The dispatch that consumes these rows switches on the bare label — Dialogs.kt:158 `"Synchronization" -> state.showDialog(PlayerDialog.SubtitleSync)` — and `PlayerDialog.SubtitleSync` maps to `SyncDialog(state, subtitle = true)` (Dialogs.kt:197), i.e. `nudgeSubtitleOffset`. The section-aware key helper `fun rowKey(section, row)` exists at Player4State.kt:1471 but is never called anywhere in the module.
- repro: Drawer → Audio → "Synchronization" → press +100 ms. The toast reads "Subtitle +0.1s" and the earlier "AV sync" row is the only way to reach audio timing.
- expected: The row under Audio changes the audio offset (or the duplicate label is removed so one row cannot mean two things).
- actual: A control inside the Audio section silently edits subtitle timing; a user who cannot hear the audio track cannot fix it from where the UI says they can.
- suggested fix: Make the row labels unique (`"Subtitle timing"` / `"Audio timing"`), or dispatch on `rowKey(section, row)` in `onDrawerRow` so the section disambiguates, and delete the now-redundant duplicate.
- verification requirement: Composition/semantics test asserting Audio → Synchronization lands on the audio-offset dialog (assert `onDrawerRow` result), plus a device check that the toast says "Audio".

### G18-05 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:862 (called from app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:322)
- evidence: `adoptIfPlaying()` returns false unless the engine's media id is found in `entries`: `val entry = entries.firstOrNull { it.key == id || it.uri == id } ?: return false`. With `EXTRA_ADOPT` (Player4NotificationService.kt:119-127) the activity passes no queue, so `requestedEntries()` falls through to the MediaStore scan (Player4Activity.kt:379) and `entries` becomes the library list. The activity then takes the fallback branch: `st.setQueue(newEntries, newIndex, ...)` at line 330 with `newIndex = 0`.
- repro: Turn background audio on; open a file that is not in the library list — an `ACTION_VIEW` external clip, a share-sheet file, or a demo/asset clip (debug `open:1`). Press Home, then tap the notification body.
- expected: The player re-attaches to what is playing, whatever its origin (G17-02's own stated rule).
- actual: `adoptIfPlaying()` fails, `setQueue(library, 0)` rebuilds the engine timeline and `exo.prepare()` runs, so the background item is replaced by library item 0 and the user loses both item and position. The notification title then changes under the user.
- suggested fix: When the intent says `EXTRA_ADOPT`, resolve the current item from the engine and only fall back to a queue when the engine is empty — e.g. build the entry from `exo.currentMediaItem` (`MediaEntry(key = mediaId, title = metadata.title, uri = localConfiguration.uri)`) instead of requiring membership in the scanned list.
- verification requirement: Device test: background audio on, open an `ACTION_VIEW` file (not in MediaStore library), Home, tap notification body; assert `currentMediaItem.mediaId` is unchanged and playback continues from the same position.

### G18-06 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:889-897
- evidence: The KDoc says "Re-attaches this screen to what the engine is already playing, **without touching it**", but the body immediately does `if (exo.playbackState == Player.STATE_IDLE) { exo.prepare(); exo.playWhenReady = true }`. The second comment claim — "The process engine restores its persisted timeline at construction" — is not supported anywhere: `PlaybackQueueManager.restoreIntoPlayer()` (PlaybackQueueManager.kt:60) has exactly one caller, `service/PlaybackService.kt:122`, and this screen never starts `PlaybackService` (it starts `Player4NotificationService`, Player4NotificationService.kt:183). The holder constructor (PlaybackEngineHolder.kt:89-113) does not restore anything.
- repro: Read the comments against `exo` usage; behaviourally, adopt an IDLE engine whose `playWhenReady` was deliberately false (e.g. a restored timeline that was never prepared) — the screen starts playback.
- expected: A comment that matches the behaviour, or behaviour that matches the comment (adopt without forcing play, and only prepare).
- actual: A reviewer or a later maintainer is told two things the code does not do; the "restored at construction" assumption is also what makes the adopt path silently miss the `PlaybackService`-only restore.
- suggested fix: Correct the KDoc to state that the screen prepares an IDLE engine and forces `playWhenReady = true`, and that the timeline is restored by `PlaybackService`, not by the holder.
- verification requirement: Comment/code review against `grep -rn "restoreIntoPlayer"`; no behaviour change required, but the text must match the code paths.

### G18-07 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:546 and app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:541
- evidence: `var isPlaying by mutableStateOf(true)` starts as *playing* before anything has been prepared, and `var inPlayer by mutableStateOf(false)` is never assigned anywhere in the module (only read by `PipPolicy`, which the activity calls with the literal `inPlayer = true` at Player4Activity.kt:462 and 480). Consequences: (a) the chrome shows Pause and `scheduleHide()` treats the screen as playing for the first frames; (b) `refreshAutoEnterPip` (called once in the launch `LaunchedEffect`, Player4Activity.kt:186) evaluates `PipPolicy.shouldEnter(inPlayer = true, isPlaying = true, locked = false)` before a frame is decoded, so leaving the app during initial buffering opens a PiP window on a black player.
- repro: Start the player and immediately press Home before `STATE_READY`; a PiP window opens with nothing playing. Alternatively read the initial chrome state in a screenshot test taken before readiness.
- expected: "Playing" is only claimed after the engine reports it, and `inPlayer` is real state rather than a hard-coded `true`.
- actual: State initialised optimistically and never corrected until the first listener callback; the `inPlayer` half of `PipPolicy` is dead because the argument is a constant.
- suggested fix: Initialise `isPlaying` to `exo.playWhenReady && exo.mediaItemCount > 0`, set `inPlayer = true` in `openRequested()`/`adopt()` and use `state.inPlayer` at the two PiP call sites.
- verification requirement: Compose test asserting the transport icon before READY is Play, and a device check that Home during buffering does not enter PiP.

### G18-08 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:825
- evidence: The ticker's only engine read is `val p = runCatching { exo.currentPosition }.getOrNull() ?: return@launch`. Once the engine throws (released engine, transient IllegalStateException), the coroutine ends and nothing restarts it: no retry, no `lastError`, no log. Everything the ticker owns then stops for the rest of the screen's life — `prefs.savePosition` (line 831), the A-B enforcement (826-828), the position/buffer clock (829-838) and `refreshDecoder()` (821).
- repro: Any single failed read during a screen lifetime (e.g. a release race between `detach()` and a rebuild, or a stale read inside the window G17-01 describes) — after that the seek bar freezes while audio keeps playing and the resume position stops being saved.
- expected: A failed read skips the tick or ends the ticker *and* tells the user/harness (report to `lastError`), instead of a silent permanent stop.
- actual: Silent functional loss of the clock, the A-B loop and resume saving.
- suggested fix: `val p = runCatching { exo.currentPosition }.getOrNull(); if (p == null) { lastError = "engine position unavailable (ticker stopped)"; return@launch }` — and prefer restarting the ticker from `onPlaybackStateChanged(STATE_READY)` if it has died (track a `tickerActive` flag).
- verification requirement: Unit/instrumented test that makes `currentPosition` throw once and asserts the failure is reported; device logcat showing the ticker recovers after a rebuild.

### G18-09 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:1160-1172 (cancelled at 1440)
- evidence: The sleep timer is a screen-scoped coroutine (`sleepJob = scope.launch { delay(minutes * 60_000L); exo.pause() ... }`) and `detach()` cancels it unconditionally (line 1440). `detach()` runs on every `onDestroy` (Player4Activity.kt:395), including the `recreate()` that `setPreferSoftwareDecoder` (line 1017) and `setBackgroundAudio` (line 1074) trigger. Nothing in the UI or the toast warns that arming a timer and then changing that setting drops it. (This is the recreate case on top of the background-audio case already reported as G17-04.)
- repro: Drawer → Tools → Sleep Timer → 30 min, then Settings → toggle "Background audio" (or the decoder preference). The screen reopens with the timer disarmed and the drawer still offering "Sleep Timer: 0".
- expected: The timer either survives the rebuild (it is a playback rule, not a view rule) or the user is told it was cleared.
- actual: Silent expiry of a control the user armed, with audio continuing past the promised time.
- suggested fix: Persist the deadline (`SystemClock.elapsedRealtime()` end time in `Player4Prefs`) and re-arm it in `applyPreferences()`, or refuse to arm it while a rebuild-triggering setting is pending and say so.
- verification requirement: Device test: arm a 1-minute timer, force a preference rebuild, assert pause still happens at ~60 s (or that a toast says the timer was cleared).

### G18-10 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:472-481
- evidence: `afterDelete()` handles the empty case with `if (remaining.isEmpty()) { entries = emptyList(); return }` — no `queue.setAll(emptyList())`, no `exo.stop()/clearMediaItems()`, and `clip` is left pointing at the deleted entry. The engine timeline still holds the deleted item, so `nextClip()`/`previousClip()` (lines 262-269, guarded only by `exo.mediaItemCount == 0`) keep operating on it, `openRequested()`/`adoptIfPlaying()` still resolve it through `clip.key`, and the Queue dialog shows "0 items" (Dialogs.kt:472) while audio is playing.
- repro: Library containing exactly one video → Drawer → Tools → Delete → confirm the system delete. Audio continues, the queue sheet is empty, and the properties sheet still names the deleted file.
- expected: The player stops and clears the timeline when nothing is left in the queue.
- actual: `entries` and the engine disagree permanently; the user is shown an empty queue over playing media.
- suggested fix: In the empty branch, `exo.stop(); exo.clearMediaItems(); exo.playWhenReady = false`, then `showToast("Queue empty")` and exit or show an empty state.
- verification requirement: Instrumented test deleting the last queue item asserting `mediaItemCount == 0` and no playback position advance afterwards.

### G18-11 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:499 (with `pipParams`, line 417-422)
- evidence: `pipParams(autoEnter: Boolean? = null)` only calls `setAutoEnterEnabled` when `autoEnter != null`. The PiP broadcast receiver calls `setPictureInPictureParams(pipParams())` (line 499) with `autoEnter = null`, i.e. a `PictureInPictureParams` whose auto-enter flag is the builder default (`false`). On API 31+ that replaces the params previously installed by `refreshAutoEnterPip` (line 480-486).
- repro: API 31+ device: enter PiP, tap the Pause action, then resume and press Home — auto-enter was reset to `false` by the receiver's params update, so the app no longer enters PiP on leave (on API 31+ `onUserLeaveHint` returns early at line 460-461, so nothing else compensates).
- expected: The PiP action refresh should preserve the auto-enter policy for the current play state.
- actual: PiP auto-enter silently stops working after any in-PiP action, until a play/pause transition re-runs `refreshAutoEnterPip` — a play→pause→play sequence masks it, a plain pause-then-leave does not.
- suggested fix: Pass the policy value in the receiver path too: `setPictureInPictureParams(pipParams(autoEnter = PipPolicy.shouldEnter(inPlayer = true, isPlaying = st.isPlaying, locked = st.locked)))`, or make `autoEnter` default to that computed value instead of `null`.
- verification requirement: Device test on Android 12+: play, enter PiP, tap Pause, resume, press Home → PiP window must open; assert via `onPictureInPictureModeChanged` logs.

### G18-12 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:119 (call site of the scan at line 379)
- evidence: `onCreate` calls `requestedEntries()` on the main thread; when the intent carries no `EXTRA_URIS`/`EXTRA_URI`/`EXTRA_DEMO` (the launcher and the notification-reopen paths), that method executes a full `MediaStore` query — `VideoRepository.loadVideos(this)` (VideoRepository.kt:68, projection of 9 columns, sorted by `DATE_ADDED DESC`, plus a `contentResolver.query` cursor walk). `runCatching` wraps it but does not move it off the main thread, and `onNewIntent` repeats the scan (Player4Activity.kt:329).
- repro: Launch the player with an empty intent on a device with a few thousand videos (or a slow/cold storage volume) and watch the first frame: layout is delayed by the whole query, and ANR is possible on large libraries.
- expected: The queue is resolved off the main thread (or handed in by the caller, as `intentFor` already does); the player shows its chrome while the scan runs.
- actual: Blocking provider query inside `onCreate` before `setContent` — the window cannot draw until it finishes.
- suggested fix: Resolve the library list in a coroutine started from the composition/`LaunchedEffect` (and call `state.setQueue(...)` when it arrives), or require callers to pass the queue and show an empty state for the index-less case.
- verification requirement: Macrobenchmark or a strict-mode trace of `onCreate` showing no `contentResolver.query` on the main thread, plus a launch-time measurement on a large library.

## Not audited / limits
- No build or device run: the findings above come from reading the code plus the cross-referenced helpers; G18-11 and G18-12 in particular need on-device confirmation because they depend on platform behaviour (PiP params default, storage speed) rather than on a visible code contradiction.
- Dimension 4 (gestures and accessibility) produced no finding I can point at inside these two files: all touch targets, content descriptions and gesture arbitration live in PlayerGestures.kt, PlayerScreen.kt, SeekBar.kt and ChromeTap.kt, which are outside this round's scope. I did check that the PiP `RemoteAction` (Player4Activity.kt:432-448) carries a title and content description, and it does.
- I could not verify runtime claims that need the MediaStore/MediaCodec state: whether a rename/delete actually succeeds for a non-owned file, and whether the decoder read-back reports the component actually in use (that path depends on `Media3Backend` analytics callbacks, checked by reading only).
- Prior-round issues I re-read and left out of the numbered list because they are unchanged and already recorded: G17-04 (sleep timer dies with the screen in background-audio mode — line 1440 still cancels it), G17-06 (the stale `detach()` comment about the A-B loop staying).
- Not verified: the `PlaybackService`/media-session path (lock-screen and system resumption controls). This screen never starts it, so in 4.2 those controls rest on `Player4NotificationService`; that service is out of this round's scope.

## End
AUDIT-DONE
