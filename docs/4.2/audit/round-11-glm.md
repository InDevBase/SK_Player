# GLM audit round 11
model: GLM-4.6
scope: Player4State.kt, Player4Activity.kt, MediaEntry.kt, Player4NotificationService.kt, Dialogs.kt, MainActivity.kt, PlaybackEngineHolder.kt (cross-checked against Media3Backend.kt, PlaybackQueueManager.kt, QueueIndexPolicy.kt, AudioEnhance.kt, Player4Prefs.kt, PlayerGestures.kt, ChromeTap.kt, SeekBar.kt, PlayerScreen.kt, AndroidManifest.xml)

## Findings

### G11-01 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:977-980
- evidence: `toggleShuffle()` is `shuffle = !shuffle; showToast(if (shuffle) "Shuffle on - Next picks a random clip" else "Shuffle off")`. Nothing else reads the `shuffle` field (only DebugBridge's report string), and `exo.shuffleModeEnabled` / `queue.setShuffle(...)` are never called from it. `PlaybackQueueManager` has a real `setShuffle(enabled)` that mirrors `state.shuffle` and drives Media3, and its own listener would even echo engine-side shuffle changes back — but the 4.2 drawer never reaches it.
- repro: open a queue of 3+ clips, tap overflow → Play → Shuffle ("Shuffle on - Next picks a random clip"), tap Next repeatedly.
- expected: with shuffle on, Next lands on a random/unordered item (`queue.setShuffle(true)` sets `player.shuffleModeEnabled = true`).
- actual: Next always advances in list order; only the toast lies.
- suggested fix: in `toggleShuffle()` call `queue.setShuffle(shuffle)` (or set `exo.shuffleModeEnabled`) after flipping the field; the manager's listener keeps the durable state in sync.
- verification requirement: JVM/robolectric-style test or device harness: enable shuffle, call `nextClip()` over a fixed 5-item queue, assert the visited order differs from 1,2,3,4,5 across runs, and that `queue.state.shuffle` equals `state.shuffle`.

### G11-02 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:959-976 (with 719-725)
- evidence: `chooseLoop(LoopMode.ALL)` maps to `Player.REPEAT_MODE_OFF` "so Loop All is enforced over the real queue in the end-of-item branch instead" — but the only end-of-item branch is the `STATE_ENDED` listener at lines 719-725, which does exactly one thing: `if (loopMode != LoopMode.ALL) showToast("End of ...")`. When `loopMode == ALL` it does nothing: no `seekToNext`, no wrap to index 0, no A-B/ticker enforcement (the ticker's only loop is the A-B branch at line 756). Mid-queue auto-advance works because Media3 walks a playlist under `REPEAT_MODE_OFF`, but after the last item the player stops.
- repro: queue of 3 clips, choose Loop All, seek to the end of clip 3.
- expected: playback wraps to clip 1 and continues (the row is labelled "Loop All").
- actual: playback stops at the end of the last clip; the UI shows a paused player with no "Loop" honoured.
- suggested fix: set `exo.repeatMode = Player.REPEAT_MODE_ALL` for `LoopMode.ALL` (Media3 wraps a multi-item playlist itself and never loops a single item onto itself the way `REPEAT_MODE_ONE` does — the G7-02 premise only holds for one-item timelines, where "Loop All" is indistinguishable from ONE anyway), or in the `STATE_ENDED` branch call `queue.next()`/`exo.seekTo(0)` when `loopMode == ALL`.
- verification requirement: harness that reaches `STATE_ENDED` on the last item of a 3-item queue with Loop All and asserts `currentMediaItemIndex == 0` and playback resumes.
- note: the in-code comment claims enforcement exists where it does not — that is also a feature-honesty defect, not just behaviour.

### G11-03 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:910-918 + app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:124-131,343-358
- evidence: `setBackgroundAudio(false)` only writes the preference and sets `recreateForPrefs`; nothing hides `Player4NotificationService` and nothing releases the process engine. The activity is recreated (`Player4Activity.kt:226-230`), and in `onDestroy` (lines 343-358) the old instance takes the `holder != null` branch: `state.detach()` only, `holder.detach(ownerKey)`, and `holder.release()` **only when notifications are not grantable**. With POST_NOTIFICATIONS granted (the normal case) the old `PlaybackEngineHolder` singleton keeps playing and its foreground notification stays up. The new activity instance now evaluates `useBackground == false` and builds a **second** `Media3Backend`/ExoPlayer and starts the same content again.
- repro: background audio on → play a clip → overflow → Settings → General → Background audio → off.
- expected: the process engine is stopped/released (or handed over) before the screen rebuilds engine-free; one audio stream.
- actual: two ExoPlayers decode the same (or overlapping) audio simultaneously, and the 4.2 notification with Play/Pause/Next/Stop controls remains, targeting the now-orphaned engine.
- suggested fix: in `setBackgroundAudio(false)` call `Player4NotificationService.hide(context)` and release the holder (`PlaybackEngineHolder.get(context).release()`) before setting `recreateForPrefs`; symmetric to what `setPreferSoftwareDecoder` already does at lines 896-900.
- verification requirement: device harness: toggle background audio off during playback, assert only one active `ExoPlayer` (e.g. holder `isClosed()` is true afterwards) and no notification; assert the new screen's `engineOwner() == "screen"`.

### G11-04 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4NotificationService.kt:57-63 (+ app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:746-772)
- evidence: `ACTION_STOP` runs `holder.release()`. The notification is posted on the first `STATE_READY` via `st.onReady` (Player4Activity.kt:187-193) — i.e. while the player screen is still in the foreground, so the user can tap Stop while the activity is visible and attached. `PlaybackEngineHolder.release()` closes the singleton engine; the live activity's `state.exo` now points at a released player and `Player4State`'s 200 ms ticker (lines 746-772) keeps calling `exo.currentPosition` / `refreshDecoder()` on it with no `runCatching` guard. Media3 explicitly documents that a player must not be used after `release()`; at best every control becomes dead, on several versions calls throw.
- repro: background audio on, open player, let the notification appear, tap the notification's Stop while watching.
- expected: the screen learns the engine died (release hook/callback), stops its ticker and exits to the library — or Stop is only offered once no screen is attached.
- actual: a visible player whose engine no longer exists; ticker and UI keep polling a released instance (undefined behaviour).
- suggested fix: add a release notification on the holder (listener or shared flow) that `Player4State` observes to stop its jobs and report/exit; or have `ACTION_STOP` detach screens first and let the last owner release.
- verification requirement: device test: tap Stop with the activity foreground; assert no crash, the screen either exits or shows the failure, and no further engine calls occur (hook a canary call and assert it is not made after release).

### G11-05 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:782-799 (with 478-489, 434-447)
- evidence: `openRequested()`'s process-owned branch only re-attaches (`adopt`) when the engine's current media id is in **this screen's** `entries`. If the user reopened the player from a different folder, the guard falls through to `setQueue(entries, index, initialStartMs)` (line 792), and `setQueue` unconditionally does `exo.playWhenReady = true` (line 488). That overrides a pause the user set from the notification — the exact case the G6-05 comment at line 188-192 claims is prevented. Same forced play happens in `afterDelete()` (434-447) → `setQueue(...)` after deleting the current file while paused.
- repro: background audio on, open folder A, pause from the notification, return to library, open folder B, reopen the player.
- expected: the engine stays paused; the new queue is loaded but `playWhenReady` is left as the user set it.
- actual: playback starts immediately.
- suggested fix: capture `exo.playWhenReady` before `setAll`/`prepare` in `setQueue` (or add a `playWhenReady` parameter) and restore it; in `afterDelete` preserve the paused state explicitly.
- verification requirement: harness: pause via the notification path, trigger `setQueue` with a new list, assert `exo.playWhenReady == false` and `isPlaying == false` after reopen.

### G11-06 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:180-185 vs app/src/main/java/com/skplayer/app/ui/player4/Player4NotificationService.kt:142-148
- evidence: the activity comment says "startService (not startForegroundService) is deliberate", but `Player4NotificationService.show()` calls `ContextCompat.startForegroundService(...)` (line 145). The service does call `startForeground` first in `onStartCommand`, so the deadline is met and the manifest declares `foregroundServiceType="mediaPlayback"` — the code is right and the comment is wrong.
- repro: read the two sites.
- expected: comment matches the mechanism (the G4-01 rationale was rewritten when `show()` moved to `startForegroundService`).
- actual: a future maintainer "fixing" the code to match the comment would reintroduce the `startForegroundService`-vs-`startService` confusion the comment warns about, in either direction.
- suggested fix: rewrite the comment to state that `startForegroundService` is used and the deadline is met because `onStartCommand` promotes to foreground before any player work.
- verification requirement: comment review only; no runtime change.

### G11-07 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4NotificationService.kt:75-84
- evidence: `refresh()`'s doc says "(the next ticker update also does this)" — the service has no ticker; it has no `Player.Listener` at all. Title/glyph refresh happens only on notification actions and incidentally on each `STATE_READY` (via `show()` from `onReady`). If the engine ends the last item in the background (repeat off), the notification keeps saying "Playing in the background" with a pause glyph indefinitely.
- repro: background audio on, single-item queue or last item, let it finish while backgrounded, look at the notification.
- expected: notification reflects the paused/ended state.
- actual: stale "Playing in the background" + pause glyph until the user taps an action.
- suggested fix: register one `Player.Listener` on `holder.backend.exoPlayer` in the service (`onIsPlayingChanged`, `onMediaItemTransition`) that calls `refresh()`, and drop the false comment; release the listener in `onDestroy`.
- verification requirement: device harness: end playback in the background and assert the notification text becomes "Paused".

### G11-08 | low | app/src/main/java/com/skplayer/app/ui/player4/SeekBar.kt:33,38,43,107-108
- evidence: `var dragging by remember { mutableStateOf(false) }` is never written anywhere in the file (scrub handling moved to `PlayerGestures` per the G10-03 comment), so `drawCircle(color = if (dragging) Color.White ...)` can never fire; the parameter `onScrubStart` is also never invoked. The thumb-highlight-during-scrub behaviour the code describes is a no-op.
- repro: scrub the bar; the thumb stays cyan.
- expected: either the state is driven (e.g. by `onScrubStart`/`onScrubEnd` from the gesture layer) or the dead state/parameter are removed.
- actual: permanently false `dragging`; unused parameter.
- suggested fix: route the gesture layer's seek start/end into the bar (a `previewing: Boolean` state owned by the parent), or delete `dragging` and `onScrubStart`.
- verification requirement: harness asserts the thumb renders white while `seekPreviewMs >= 0`, or the file compiles without the dead symbols and tests pass.

### G11-09 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:495 (+ app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:403)
- evidence: `var inPlayer by mutableStateOf(false)` is declared and documented as PiP input but is never assigned anywhere (`true` is hardcoded at the `PipPolicy.shouldEnter(inPlayer = true, ...)` call site). The field is dead state that suggests a wiring that does not exist.
- repro: grep for `inPlayer =` — only the declaration.
- expected: either the activity sets it in `onStart`/`onStop`, or the field is removed and the PiP policy call keeps its constant with a comment.
- actual: dead mutable state.
- suggested fix: remove `inPlayer` from `Player4State` and keep the hardcoded `true` at the call site, or set `state.inPlayer = true` in `onCreate` for symmetry.
- verification requirement: grep shows no unreferenced mutable state; existing PiP tests still pass.

### G11-10 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:574,611,647-648
- evidence: Settings rows are built with `OptionRow(label, selected, trailing) { }` — an empty `onClick` on a 48 dp `clickable` row. "Auto-hide controls" (574), "Audio output" (611), "Prototype build"/"Geometry source" (647-648) are focusable, ripple and announce as actionable to TalkBack but do nothing. (Some sibling rows that only display state, like "Active decoder" at 222, share the pattern.)
- repro: TalkBack focus any of those rows and activate it.
- expected: a display-only row is not clickable/announced as a button (static text), or it opens the relevant control.
- actual: a control that consumes the activation and does nothing.
- suggested fix: add a non-clickable `InfoRow` variant (no `clickable`, no onClick semantics) for display-only rows.
- verification requirement: accessibility audit/UI-automator: activating those rows produces no ripple and no focus-as-actionable node.

### G11-11 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:664-672 (and 286-299)
- evidence: `Chip` is `Box.clickable().padding(horizontal = 12.dp, vertical = 7.dp)` around 12 sp text — roughly 30 dp tall, well under the 48 dp minimum touch target (Material/Android accessibility guidance). The speed-preset texts at lines 291-297 (`padding(6.dp)` around 13 sp) are ~25 dp. Contrast with the rest of the player, which deliberately enforces ≥48 dp (LabeledIcon coerces height to 48.dp).
- repro: measure the "1.5 s"/"10 s" chips and the 0.5×/1×/1.5×/2× preset row hit areas.
- expected: ≥48×48 dp touch targets (or minimum-touch-target padding on a smaller visual).
- actual: ~25-30 dp targets; adjacent chips nearly touch, raising mis-tap risk.
- suggested fix: give Chip/quick presets a `Modifier.minimumInteractiveComponentSize()`-equivalent (e.g. wrap the clickable in a 48 dp-high box) while keeping the visual size.
- verification requirement: geometry audit measuring every clickable dialog control ≥48 dp in at least one axis (or documented minimumInteractiveComponentSize compensation).

### G11-12 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Prefs.kt:31-41
- evidence: per-item subtitle/audio offsets are keyed `"sub_off:${itemKey.hashCode()}"`. `String.hashCode()` is 32-bit and collisions are routine across a real library (thousands of content URIs); a collision silently applies one file's stored A/V offset to an unrelated file. The resume/history keys use the raw key and do not have this problem.
- repro: two URIs whose `hashCode()` values coincide (constructible deterministically); set a subtitle offset on one, open the other.
- expected: the second file starts at 0 ms offset.
- actual: it inherits the first file's offset.
- suggested fix: key on the raw item key (`"sub_off:$itemKey"`), matching the `pos:`/`dur:` keys; SharedPreferences handles long keys fine. If size matters, store a hash **plus** length, or migrate with a versioned key.
- verification requirement: unit test on Player4Prefs with two distinct colliding keys asserting independent read/write.

### G11-13 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:756 (vs reset only at 834)
- evidence: the A-B loop in the ticker (`if (abStartMs >= 0 && abEndMs > abStartMs && p >= abEndMs) exo.seekTo(abStartMs)`) is not cleared on `onMediaItemTransition`/`syncQueueState` (261-289); only the manual `open()` path resets it (834). When the playlist auto-advances, the marks from the previous item carry onto the next one and the loop seeks to a stale position (Media3 clamps to the new duration, so the loop degenerates to "restart from old A-point near the end of the new item").
- repro: set A-B in the middle of clip 1 of a 2-item queue, let clip 1 finish.
- expected: A-B is per-item; the next clip plays through (or the marks are visibly cleared).
- actual: clip 2 is immediately pulled back to the old A point.
- suggested fix: clear `abStartMs/abEndMs` (and toast/refresh the AbRepeat dialog if open) inside `syncQueueState()` when `entry.key != clip.key`.
- verification requirement: harness: auto-advance with marks set, assert `abStartMs == -1` on the new item.

### G11-14 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:146-208
- evidence: `remember { Player4State(...).also { ... st.applyPreferences(); if (holder != null) st.onReady = {...}; st.openRequested() } }` performs engine work, `SharedPreferences` reads/writes, `requestedOrientation` writes (via `orientationWriter` inside `applyPreferences`), and a foreground-service start as composition-calculation side effects. Compose allows `remember` calculations to be discarded and re-executed (abandoned composition, recomposition retry after a later exception in the same pass), which would re-run `openRequested()` → `setQueue` → restart playback and re-post the service.
- repro: hard to trigger deterministically; structurally visible — any exception thrown later in the same composition pass retries the calculation.
- expected: construction in `remember`, side effects in `LaunchedEffect(playerState) { playerState.applyPreferences(); ...; playerState.openRequested() }`.
- actual: side effects entangled with the snapshot system.
- suggested fix: split construction (`remember`) from effects (`LaunchedEffect`), keeping the `.also{}` wiring idempotent or moving it into the effect.
- verification requirement: a test/instrumented run asserting `openRequested` executes exactly once per screen instance (counter or engine `setAll` call count).

### G11-15 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:365-366
- evidence: `pipParams()` hardcodes `setAspectRatio(Rational(16, 9))`. The 4.1 player in `MainActivity.enterPipFromActivity()` (MainActivity.kt:536-546) computes the ratio from the real video dimensions via `pipRatio`; the 4.2 player ignores the video (including the bundled 4:3 demo and any portrait video).
- repro: play the 4:3 demo clip, trigger PiP (home gesture while playing).
- expected: PiP window matches the source aspect, as the shipped player does.
- actual: 16:9 window with pillarboxing for non-16:9 content.
- suggested fix: reuse `pipRatio(width, height)` from the engine's `videoFormat` (fallback 16:9) in `pipParams()`.
- verification requirement: device screenshot of PiP for a 4:3 clip showing no pillarbox (or an accepted documented limitation).

### G11-16 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:64-66 (launchMode) + no `onNewIntent` override
- evidence: the manifest declares Player4Activity `launchMode="singleTop"`, but the activity never overrides `onNewIntent`. If a second `intentFor(...)` is delivered while the activity is already on top (e.g. an external `ACTION_VIEW` handled by MainActivity's `onNewIntent` → `launchPlayer4` in the preview build), the system calls `onNewIntent` with the new extras; nothing reads them, `intent`/state keep the old queue, and the requested video never plays.
- repro: preview build, player open, fire a VIEW intent for a different video at the task.
- expected: the player switches to the newly requested entry (or the intent is explicitly rejected).
- actual: nothing happens; the old video keeps playing.
- suggested fix: override `onNewIntent`, rebuild `requestedEntries()` and call `state.open(...)` for the new entries (guarded against re-entry), or drop `singleTop` so a fresh instance handles the new queue.
- verification requirement: instrumented test delivering a second intent while the player is on top and asserting the new clip becomes current.

No critical findings. No findings this round in MediaEntry.kt (the file is straightforward data mapping; its `ofUri` query path and `canModify` gating are consistent with the rename/delete guards in Player4State) beyond what is already covered above.

## Not audited / limits
- No device/emulator run in this session: everything above is static analysis plus cross-file reading. Runtime-only claims (e.g. Media3 post-`release()` call behaviour in G11-04, double-audio in G11-03) are reasoned from the code and Media3 1.4.1 docs, not executed here; both carry explicit device verification requirements.
- PlayerScreen.kt, PlayerGestures.kt, ChromeTap.kt, SeekBar.kt, Metrics/Theme/Tokens, Player4MediaPolicy.kt, PipPolicy.kt, DecoderInfo.kt, AudioEnhance.kt, DebugBridge.kt and the `playback/` package were read as evidence for wiring claims but are not the primary audit scope; deep re-review of their gesture math and layout constants was out of budget for this round.
- The actual rendered A/V result of the audio-delay processor (AudioSync.kt) is device-only and remains BLOCKED as in previous rounds; I did not re-derive its clock arithmetic.
- Visual/semantics quality of the full chrome (touch-target geometry beyond Dialogs.kt, TalkBack traversal order) was sampled, not exhaustively measured.
- Build/tests were not executed (report-only round; rules forbid modifying anything but the report).

## End
AUDIT-DONE
