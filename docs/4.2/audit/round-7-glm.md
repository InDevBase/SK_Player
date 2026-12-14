# GLM audit round 7
model: GLM
scope: ui/player4 (Player4State, Player4Activity, PlayerScreen, PlayerGestures, Dialogs, AudioEnhance) + playback (PlaybackEngineHolder, Media3Backend), read with supporting files (ChromeTap, Metrics, SeekBar, PipPolicy, Player4Prefs, SyncOffsets, AudioSync, PlaybackService) for cross-checks. Static review; no device run.

## Findings

### G7-01 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:502-531 (with Player4Activity.kt:167, Player4State.kt:174)
- evidence: `open()` unconditionally does `exo.setMediaItem(item, resume)` / `exo.prepare()` / `exo.playWhenReady = true` (lines 528-531). It is called from the activity's `remember { Player4State(...)...st.open(clip) }` initializer (Player4Activity.kt:167) with the intent's clip, default index 0. The init block's G6-05 guard (`if (!processOwned) exo.playWhenReady = true`, line 174) is therefore defeated on every screen open: in process-owned mode (background audio on) the screen replaces whatever the service/notification is playing and force-starts it.
- repro: enable Background audio, open clip "demo_multitrack", press Home (audio keeps playing via the notification), relaunch the player.
- expected: reopening the player screen reattaches to the item the process engine is playing (adopt its media id/position, leave playWhenReady alone when paused from the notification).
- actual: the engine is reset to `demo_16x9` at its resume position, playback un-pauses, and `queueIndex` (still 0) no longer matches what is playing, so Next/Previous start from the wrong base.
- suggested fix: in `open()`, when `processOwned` and the engine already has a current media item, resolve `clip`/`queueIndex` from `exo.currentMediaItem.mediaId`/`exo.currentPosition` and skip `setMediaItem`/`prepare`/`playWhenReady`; only take the setMediaItem path for a genuinely new request.
- verification requirement: device/log run: background audio on, start clip 2, Home, relaunch player; the SKSTATE debug report must show the same clip, position advancing, and unchanged playWhenReady when it was paused.

### G7-02 | high | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:528, 628-641, 228-237
- evidence: the queue is never a Media3 playlist — `open()` uses `exo.setMediaItem(item, resume)` (single item) and next/previous are manual (`nextClip()` line 228). `chooseLoop(ALL)` maps to `Player.REPEAT_MODE_ALL` (line 628) and `toggleShuffle()` sets `exo.shuffleModeEnabled` (line 640) — both act on a one-item timeline. `nextClip()`/`previousClip()` ignore `shuffle` entirely.
- repro: (a) select "Loop All" and wait for the clip to end — the same clip restarts; (b) toggle "Shuffle" (toast "Shuffle on") and tap Next — the order is unchanged.
- expected: Loop All cycles the three-clip queue; shuffle randomises the next clip.
- actual: Loop All is indistinguishable from Loop One (single-item REPEAT_MODE_ALL repeats that item), and Shuffle is a no-op control behind a confirming toast.
- suggested fix: either build the real playlist (`exo.setMediaItems(DEMO_CLIPS.map{...})`) so REPEAT_MODE_ALL/shuffle are engine-real and next/previous use `seekToNext/PreviousMediaItem`, or drop the Media3 calls and implement loop/shuffle over `queueIndex` manually — but not the current mix of both.
- verification requirement: test that with Loop All the second clip starts after the first ends, and that shuffle changes the succession order over several Next presses.
- note: the "A - B Repeat" ticker loop (line ~483) is real and unaffected.

### G7-03 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:486, 606-611, 825-831
- evidence: the ticker only publishes position while `visible` (`if (!visible) continue`, line 486), so with the chrome hidden `positionMs` freezes at the last visible tick. `onDoubleTap` (825) calls `seekBy` (606) which computes `positionMs + seconds*1000` from that frozen value; unlike the drag path (`onSeekStart()`, line 753, re-reads `exo.currentPosition`), the double-tap path never resyncs.
- repro: play, let the chrome auto-hide (1.5-3 s), double-tap the right zone → the seek lands from up to ~3 s behind the real position, and the `DoubleTapFlash` text shows a wrong target time.
- expected: a double-tap seek is relative to the engine's actual position.
- actual: it is relative to a `positionMs` snapshot that stopped updating when the chrome hid.
- suggested fix: in `onDoubleTap` (or at the top of `seekBy` when the chrome is hidden), resync `positionMs = exo.currentPosition` before computing the target — i.e. reuse `onSeekStart()`.
- verification requirement: device run with the SKTAP/SKSTATE logs: hide chrome, wait 3 s, double-tap; asserted delta between pre-tap `exo.currentPosition` and the flash target must be exactly ±seekStepS.

### G7-04 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:926-934 (with Player4Activity.kt:247)
- evidence: `detach()` cancels `ticker` and `sleepJob`; the activity calls `state?.detach()` whenever the holder is non-null (Player4Activity.kt:247), i.e. exactly in background-audio mode where playback continues after the screen is destroyed. The A-B loop is enforced inside the now-cancelled ticker, and the sleep timer coroutine is cancelled with it.
- repro: background audio on, set a 15-min sleep timer (or set A-B marks), leave the player screen → audio keeps playing, the timer never fires and A-B stops looping.
- expected: playback rules (sleep timer, A-B repeat) survive the screen that created them while the engine keeps playing; the notification is the active surface then.
- actual: both silently die with the activity's composition scope; the A-B/Sleep dialog state is also lost, so reopening the screen shows them unset.
- suggested fix: move sleep-timer and A-B enforcement into `PlaybackEngineHolder` (process scope, holder-attached listener) or into `PlaybackService`, and have `Player4State` only display the values.
- verification requirement: background audio on, set a short sleep timer (debug "sleep 1"), finish the activity; playback must pause after the delay with no activity alive; A-B must keep looping across screen destroy/recreate.

### G7-05 | medium | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:137-145
- evidence: `decoderName`/`decoderKind` are plain getters over `backend.activeDecoder()` (`decoderStatus` StateFlow `.value`). Media3Backend documents the flow as "observable so the UI reacts to real decoder changes (audit item 3)", but nothing in ui/player4 collects it (the only `collectAsState` of `decoderStatus` is in the old `ui/PlayerScreen.kt:533`). Reads are therefore composition-time snapshots with no invalidation trigger of their own.
- repro: open the Decoder dialog (or Settings > Active decoder) immediately after launching, before the first frame is decoded — it shows "not started yet" and does not change while open, even though the decoder initializes behind it.
- expected: a live read of the decoder the engine initialised, updating while the dialog is open.
- actual: the value is frozen until an unrelated state write recomposes the dialog (toast, scrub, etc.).
- suggested fix: in Player4State expose `val decoderStatus by backend.decoderStatus.collectAsState()` (needs a composition scope or pass the StateFlow into the dialogs and collect there), and derive `decoderName`/`decoderKind` from it.
- verification requirement: open the Decoder dialog before READY; it must flip from "not started yet" to the real component name without user input.

### G7-06 | medium | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:650-690 (with Player4State.kt:333-339, playback/AudioSync.kt:161)
- evidence: the A/V offset dialog offers negative steps (`listOf(-5L, -1L, 1L, 5L)`, Dialogs.kt) and `nudgeAudioOffset` accepts -5 000..+5 000 ms, with the text "Positive values delay the audio" implying negative advances it. The renderer-side mechanism cannot do that: `AudioDelayClock.delayUs` returns 0 for any non-positive request and `DelayAudioProcessor` marks it `unsupportedRequest` ("this mechanism cannot advance audio").
- repro: A/V offset dialog, tap "-50"/"-250" repeatedly to -250 ms → no audible/behavioural change and no error; the label happily counts down.
- expected: either real negative delay or an honest "not supported in this direction" state (the code is already explicit about the limitation internally).
- actual: a silent no-op control for half its advertised range.
- suggested fix: clamp the UI to 0..5 000 ms and show a one-line "negative offsets are not supported by the audio sink" note, or surface `unsupportedRequest` from the processor.
- verification requirement: setting -250 ms must either change A/V alignment on device or show a visible "unsupported" indication; neither exists today.

### G7-07 | low | app/src/main/java/com/skplayer/app/ui/player4/PlayerGestures.kt:118-131
- evidence: the mode decision special-cases only *horizontal* drags starting on the seek row (`abs(dx) > abs(dy) && state.isOnSeekRow(startY) -> Mode.SEEK_ABS`). A *vertical* drag that starts anywhere in the bottom chrome band falls through to the thirds rule (`startX < width/3 -> BRIGHTNESS`, `> 2*width/3 -> VOLUME`) because the gesture surface covers the whole screen, chrome included.
- repro: with the chrome visible, touch the transport row in the left third and drag vertically — the brightness HUD moves the window brightness from under the buttons.
- expected: gestures that begin on the chrome bands are swallowed (taps on empty band area already are — ChromeTap returns true), like the reference.
- actual: they control brightness/volume.
- suggested fix: when `startY` is inside the chrome band (reuse `isOnSeekRow` extended to the whole band, or compare against `seekRowTopPx`), force `Mode.NONE` for non-seek gestures.
- verification requirement: automated gesture test starting a vertical drag on the transport row asserts no `hudBrightness`/`hudVolume` is published.

### G7-08 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:424-434
- evidence: PropertiesDialog hardcodes `"Video" to "H.264 / avc1"` and labels the clip's marketing string as `"Size" to "${state.clip.description}"` (which is "854 × 480 · 45 s · H.264 + AAC + SRT" — resolution/duration, not a size). VideoInfoDialog in the same package reads the real `exo.videoFormat`, so the two dialogs can disagree.
- repro: open Properties on any clip; the Video row claims H.264/avc1 regardless of the actual stream, and "Size" shows no size.
- expected: properties read from the playing format (or be marked informational), like the honest decoder row added by G5-08 in the same list.
- actual: literals presented as file facts.
- suggested fix: source Video/Audio rows from `exo.videoFormat`/`exo.audioFormat` (as VideoInfoDialog does) and rename the description row "Media".
- verification requirement: Properties and Video information show identical codec strings for the same clip.

### G7-09 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:265 (with Player4Activity.kt:304)
- evidence: `var inPlayer by mutableStateOf(false)` is declared ("so the debug bridge can open a clip deterministically") but never written anywhere in the codebase; `onUserLeaveHint` hardcodes `PipPolicy.shouldEnter(inPlayer = true, ...)`.
- repro: n/a — dead state; grep shows no writer.
- expected: either the field drives the PiP decision or it does not exist.
- actual: a piece of state that never updates, with the real decision duplicated as a literal.
- suggested fix: delete `inPlayer`, or set it in `init`/on first composition and pass `state.inPlayer` at Player4Activity.kt:304.
- verification requirement: compile after removal; PiP entry behaviour unchanged.

### G7-10 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:532
- evidence: comment in `open()`: "attach the audio effects to the session of this item (a new item gets a new one)". Within one ExoPlayer instance the audio sink normally keeps the same session across item transitions; the code itself only works because `AudioEnhance.attach()` early-returns on the same id and the listener re-attaches on `onAudioSessionIdChanged`. The claim is also inconsistent with the G1-06 restore logic (which exists precisely because a *new effect instance* — not a new session — is what happens per attach).
- repro: read-only comment finding; behaviour is correct today (attach() is idempotent), the comment misleads future maintenance.
- expected: comment states that the session is typically reused across items and that attach() is idempotent.
- actual: claims a per-item session.
- suggested fix: reword the comment; no code change required.
- verification requirement: n/a (documentation-only); confirm with a log of `onAudioSessionIdChanged` across `nextClip()` that the id does not change.

### G7-11 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:186-193
- evidence: decoder/source failures are surfaced by a `LaunchedEffect { while(true) { poll failures; delay(500) } }` loop, although `Media3Backend.onPlayerError` already calls back on the app thread. The poll runs forever for the lifetime of the composition (2 wakes/second even when nothing ever fails).
- repro: n/a — static; visible as a permanent polling coroutine.
- expected: push on failure (`externalFailure`/`onFailure` already exist) — e.g. write into a `mutableStateOf` from the callback and render it.
- actual: busy-poll that duplicates a channel the backend already provides and adds latency up to 500 ms.
- suggested fix: replace the AtomicReference+poll with a Compose `mutableStateOf` (or SharedFlow) written from `onFailure`/`externalFailure`.
- verification requirement: failure injection (broken asset) still shows the toast immediately; no periodic recomposition while idle.

### G7-12 | low | app/src/main/java/com/skplayer/app/ui/player4/Dialogs.kt:625-634, 672-686, 290-297
- evidence: several dialog controls are well below the 48 dp touch floor the codebase itself enforces elsewhere (G5-10): `Chip` is a text with `padding(horizontal = 12, vertical = 7)` (≈30 dp tall), the SyncDialog +/- buttons `padding(horizontal = 12, vertical = 8)` on 13 sp text (≈31 dp), and the SpeedDialog preset texts `padding(6.dp)` on 13 sp (≈26 dp).
- repro: inspect the Settings chips / A-V offset buttons in layout inspector or via the geometry harness.
- expected: ≥48 dp targets, consistent with `LabeledIcon`'s `heightIn(min = 48.dp)` rationale.
- actual: ~26-31 dp targets for the very controls (seek step, orientation, offsets) where a mis-tap changes behaviour.
- suggested fix: add `Modifier.heightIn(min = 48.dp)` (and width where needed) to `Chip`, the SyncDialog buttons and the speed presets, keeping the visual box as-is.
- verification requirement: geometry audit reports ≥48 dp height for every clickable in those dialogs.

### G7-13 | low | app/src/main/java/com/skplayer/app/ui/player4/PlayerGestures.kt (whole file) / PlayerScreen.kt (HUDs)
- evidence: brightness (vertical drag left third), volume (vertical drag right third), pinch zoom/pan, hold-for-2× and the double-tap zone actions exist only as pointer input; no semantics/custom accessibility actions or settings fallback exist for them (transport and seek bar are properly covered by `LabeledIcon`/`SeekBar` semantics). The HUD overlays (`VerticalHud`) carry no liveRegion either, so a TalkBack user gets no announcement of the value being changed.
- repro: enable TalkBack, try to change brightness or zoom — no reachable control.
- expected: every state-changing input has an accessible path (custom accessibility actions on the surface, or settings entries), and the transient HUDs announce their value.
- actual: gesture-only features are unreachable without sighted fine-motor input.
- suggested fix: add `customActions` on the video surface semantics ("Brightness up/down", "Zoom in/out", "2× speed toggle") and `liveRegion` on the HUD value text.
- verification requirement: TalkBack pass lists and activates each action; HUD value is announced while dragging via the custom action.

### G7-14 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4State.kt:765-770
- evidence: `onSeekEnd(commit = true)` calls `exo.seekTo(target)` but does not publish `positionMs = target` (unlike `seekTo()`/`seekBy()` which do). The SeekBar and clock read `positionMs` once `seekPreviewMs` resets, so they revert to the pre-scrub value for up to one 200 ms ticker period before jumping forward.
- repro: scrub the bar slowly to 50 % and release — the thumb/time visibly snap back and then forward.
- expected: the chrome shows the committed target immediately, as the other seek paths already ensure.
- actual: one-tick regression to the stale position.
- suggested fix: `if (commit && target >= 0) { exo.seekTo(target); positionMs = target }`.
- verification requirement: frame capture right after release shows the thumb at the release position with no back-jump.

### G7-15 | low | app/src/main/java/com/skplayer/app/ui/player4/Player4Activity.kt:51 (with playback/PlaybackEngineHolder.kt setOffsets / SyncOffsets.kt:13)
- evidence: in screen-owned mode the sync offsets live only in the activity's `private val offsets = SyncOffsets()` (fresh per activity) — `nudgeSubtitleOffset`/`nudgeAudioOffset` write that object and are lost on process/activity restart. In holder mode the same dialog writes are persisted per media id via `holder.setOffsets` → `syncPrefs`. The two modes therefore behave differently for the same control, and screen mode silently loses the user's timing corrections.
- repro: background audio off, set subtitle offset +1.5 s, leave and reopen the player → 0.0 s. With background audio on the value comes back.
- expected: offsets persist per clip in both modes (the per-media key store already exists).
- actual: persistence depends on an unrelated settings toggle.
- suggested fix: in screen-owned mode write the offsets through `SyncOffsetPolicy` keys keyed by `clip.asset` (mirroring `PlaybackEngineHolder.setOffsets`), or route both modes through one writer.
- verification requirement: set an offset with background audio off, destroy/recreate the activity, assert the dialog seeds the stored value.

No critical findings were identified in this round.

## Not audited / limits
- No build, unit-test run or device/emulator run was performed: this is a static review only. Behavioural claims (G7-01, G7-02, G7-03, G7-04) are derived from code paths, not from a reproduced run; each carries a verification requirement.
- I could not verify from source alone the Compose constraint behaviour of `LabeledIcon`'s `.size(width, 46.dp).heightIn(min = 48.dp)` ordering (whether the 48 dp floor actually wins over the fixed 46 dp size) — G5-10's claim is taken as reported, not re-proven.
- The claim in comments that the native PlayerView swallows touches and that button `pointerInput` is "not reliably reached" (PlayerGestures.kt header, ChromeTap.kt header) was not re-tested; the single-resolver design is audited as-is, including the deliberate blanket `change.consume()` at PlayerGestures.kt:158-160.
- Files outside the listed scope (SkRenderersFactory/SkPlayer subtitle-offset application, PlaybackQueueManager, PlatformEqualizer, PlaybackFailure classifier, manifest/PiP activity attributes, DebugBridge harness scripts) were read only as supporting evidence for in-scope findings and were not audited themselves.
- Media3 1.4.1 runtime behaviour asserted in G7-02 (single-item REPEAT_MODE_ALL) and G7-10 (audio-session reuse) is from knowledge of Media3 semantics, not from a device log; both are stated with the corresponding verification step.
- PiP notification-action delivery (PendingIntent → RECEIVER_NOT_EXPORTED receiver) and the holder/service attach race when the activity is destroyed between STATE_READY and the async `startService` (Player4Activity.kt:247-255) were considered but not provable statically; flagged here rather than as findings.

## End
AUDIT-DONE
