# GLM audit round 20
model: GLM (audit agent, pi)
scope: MainActivity.kt, ui/player4/MediaEntry.kt, ui/player4/Player4State.kt — correctness, feature honesty, lifecycle, gestures/accessibility, performance. UI composables in PlayerScreen/Player4Activity were not in scope (see limits).

## Findings

### G20-01 | high | Player4State.kt:870
- evidence: In `adoptIfPlaying()` the guard `if (entries.none { it.key == it.key })` compares each entry's key with itself, which is always false, so the condition is never true and `entries = entries + it` never runs.
- repro: Launch with a process-owned engine playing an item that is not in this screen's `entries` list (background audio playing a file the reopened screen was launched without); `adoptIfPlaying()` is called with an entries list that does not contain the playing item.
- expected: The playing item is appended to `entries` so the queue dialog and next/previous can show it.
- actual: The entry is never appended. `adopt(entry)` still runs on the locally built entry, but the screen's queue state (`entries`, `queueIndex` mirroring) is missing it; the queue dialog shows a stale list. Worse, the entry added inside `also {}` is not assigned back (the `also` result is the new entry, but the statement `entries = entries + it` inside it is the only mutation and is dead), so the append silently never happens.
- suggested fix: Capture the built entry and append it when absent, e.g. `val built = MediaEntry(...); if (entries.none { e -> e.key == built.key }) entries = entries + built; adopt(built)`. The `known ?: ...` fallback also loses the built value today.
- verification requirement: Unit test: construct Player4State with empty-ish entries and a process engine with a `currentMediaItem` whose mediaId is not in entries; assert `entries` contains the adopted item and `queueIndex` points at it.

### G20-02 | high | Player4State.kt:295/771/822/932 + 270-277
- evidence: `refreshDecoder()` calls `backend.activeDecoder()` and mutates `decoderName`/`decoderKind` snapshot state. In the ticker it runs unconditionally every 200 ms (line 822, before the `runCatching { exo.currentPosition }` guard and before the `if (!visible) continue` fast path). Every call that yields the same name only touches state if it differs (guarded), so state churn is avoided — but the call itself is made 5×/s for the entire screen lifetime even with the chrome hidden and no dialog open, and per the comment at line 822 the "decoder=none while the queue path" bug it patches was fixed via `noteMediaId()` in `onMediaItemTransition` (line ~795), so the polling is now redundant with the event-driven refresh.
- repro: Open the player, hide the chrome, attach a profiler/counter on `Media3Backend.activeDecoder()`; observe a call every 200 ms for the whole session.
- expected: Decoder refresh happens on `onPlaybackStateChanged(READY)` and `onTracksChanged` (both already wired) and is not polled at 5 Hz.
- actual: 5 Hz polling forever, including while the chrome is hidden and nothing can display the value.
- suggested fix: Delete line 822 (`refreshDecoder()` in the ticker) and keep the listener-driven calls; if the decoder can change without a tracks change, refresh only when `state == STATE_READY`.
- verification requirement: Log-based test: run a 10 s playback with chrome hidden, assert `activeDecoder()` call count ≤ number of track/ready events, not ~50.

### G20-03 | medium | Player4State.kt:1438
- evidence: `fun onPause() { exo.pause() }` unconditionally pauses the engine. In `processOwned` mode (background audio), the engine is the process engine and is deliberately not released on background; but if the screen's onPause is wired for a normal activity lifecycle transition (e.g. dialog over the player, PiP enter, or transient overlay), a non-owning pause conflicts with the file's own G11-05 stance that "a new queue must not override a pause the user set elsewhere" and with PiP expectations: entering PiP while playing then going through an activity pause stops the video, while the class claims background playback is preserved.
- repro: Turn background audio on, open the player, trigger any lifecycle path that calls `onPause()` other than real backgrounding (e.g. a permission dialog launched by the screen); audio stops although the process engine should keep playing.
- expected: A screen that does not own the engine must not pause it; only `processOwned == false` (or an explicit user action) should pause.
- actual: Unconditional `exo.pause()`.
- suggested fix: `fun onPause() { if (!processOwned) exo.pause() }`.
- verification requirement: Instrumented test: with processOwned=true, drive onPause and assert `exo.playWhenReady` is unchanged and audio continues; note: the wiring of onPause (in PlayerScreen/Player4Activity) is outside the audited files — the verifier must confirm the caller first.

### G20-04 | medium | Player4State.kt:1238-1242
- evidence: `refreshDialog()` sets `dialog = null` then `dialog = current` to force recomposition of the dialog. This is a self-assignment trick; Compose will see the intermediate null frame (dialog disappears for one frame) and, more importantly, the caller rows that changed a preference already mutate snapshot state read by the dialog, so the re-emit is a workaround that flickers the sheet and can dismiss onDispose side effects twice.
- repro: Open Settings, change a value that routes through `refreshDialog()`; the sheet visibly blinks/closes-reopens one frame.
- expected: Changing preference state alone invalidates the dialog; no re-emit needed.
- actual: One-frame null dialog (visible flicker, and any LaunchedEffect keyed on `dialog != null` re-runs).
- suggested fix: Remove `refreshDialog()` and rely on snapshot-state reads in the dialog content; if a re-emit is genuinely needed, key the dialog on a `mutableIntStateOf` revision counter instead of clearing it.
- verification requirement: Compose UI test: open Settings, bump a pref, assert the dialog's `isShown` stays true across every frame (captureFrames) and no flicker.

### G20-05 | medium | Player4State.kt:298 / 1238 area + 692-756
- evidence: `renameCurrent()`/`applyPendingRename()` rename via `MediaStore.MediaColumns.DISPLAY_NAME` on `clip.uri`, but `MediaEntry.key` and the queue items are keyed on the original URI string. MediaStore content URIs are stable across display-name changes, so `entries` updates are correct — however `afterDelete()` (line ~740) filters `entries` by `key == deletedUri` and then calls `setQueue(remaining, ...)` which rebuilds the engine timeline via `queue.setAll`; `setQueue` re-prepares the player (line ~690 `exo.prepare()`) and resets `wasPlaying` from `playWhenReady`, so deleting a non-current item still stops and re-buffers the currently playing video.
- repro: In a queue of 3 items, delete item 3 while item 1 is playing; item 1's playback visibly re-buffers/restarts.
- expected: Deleting an item that is not playing must not disturb current playback (only the timeline is shortened).
- actual: `setQueue` → `queue.setAll` → `exo.prepare()` re-prepares the live item.
- suggested fix: In `afterDelete()`, when `deletedUri != clip.uri` update only `entries` and rebuild the timeline with `exo.removeMediaItem(index)` (or queue.removeItem) instead of a full `setQueue`; keep the full setQueue only when the deleted item was playing.
- verification requirement: Instrumented test: play item 0, delete item 2, assert `exo.currentMediaItemIndex`, `isPlaying` and `currentPosition` (±1 s) are unchanged.

### G20-06 | medium | Player4State.kt:683-700 (`shareCurrent`)
- evidence: The share intent for a non-asset clip sets `type = "video/*"` and `EXTRA_STREAM`, but for a `content://` URI the app only holds a read grant, not persistable; no `FLAG_GRANT_READ_URI_PERMISSION` issue (it is set), but the chooser extras claim the file type is video even when the entry is an audio-only stream or an HTTP URL: an `http(s)://` `clip.uri` is put into `EXTRA_STREAM` as a bare Uri, which most receiving apps (and the contract for ACTION_SEND) expect to be a `file`/`content` URI with a data stream — an http URL should be `EXTRA_TEXT`.
- repro: Play a network stream (http URL) in the 4.2 player, tap Share; receivers get ACTION_SEND video/* + EXTRA_STREAM(http-uri) and typically fail to load or treat it as a download.
- expected: http(s)/rtsp sources share as text (`EXTRA_TEXT` with the URL), like the asset branch.
- actual: They go through the video/* + EXTRA_STREAM branch.
- suggested fix: Branch on scheme: `uri.scheme` in {"http","https","rtsp","rtmp"} → `EXTRA_TEXT`, else the existing video/* branch.
- verification requirement: Instrumented test asserting the built intent's extras for an http entry; manual verification on a device that the chooser opens a text share.

### G20-07 | medium | Player4State.kt:814-822 / 925-931
- evidence: The ticker reads `exo.currentPosition` every 200 ms and, when the chrome is visible, publishes `positionMs`/`bufferedMs`. The `durationMs` update inside the `p != positionMs` branch (`if (durationMs == 0L) durationMs = ...`) is only reached while the position actually changes; while paused with the chrome visible, a seek sets `positionMs = target` (line ~1000) and afterwards p == positionMs, so `durationMs` can remain 0 after a seek on a live stream whose duration became known later. Minor, but the "seek while paused stays 0 duration" path exists because the listener does set durationMs on READY — so this only bites for streams that go READY→duration known after a track change.
- repro: Open a live/DASH source where duration becomes known after first READY while paused; the seek bar shows length 0 until playback moves.
- expected: durationMs is refreshed on track changes too.
- actual: Only on READY and on position change while the first is still 0.
- suggested fix: In `onTracksChanged`, add `durationMs = runCatching { exo.duration }.getOrDefault(0L).coerceAtLeast(0L)`.
- verification requirement: Unit test with a fake player returning C.TIME_UNSET then a real duration on tracksChanged; assert the state updates.

### G20-08 | low | Player4State.kt:270-296 (`syncQueueState`)
- evidence: `entries.firstOrNull { it.key == uri } ?: entries.getOrNull(index)` maps the engine's current item to an entry by mediaId first, then by index. When the process engine plays an item that was added to the timeline but never to `entries` (restored timeline, adopt path), the index fallback can silently pick the wrong entry, and the subsequent `if (entry != null && entry.key != clip.key)` then mislabels the chrome (`clip` title differs from what is playing).
- repro: Background-audio restored timeline with more items than the launching entries list; reopen the screen; next/previous shows the wrong title after a transition.
- expected: The engine's `currentMediaItemIndex` should be authoritative only when the timeline length matches `entries.size`.
- actual: Index fallback runs unconditionally.
- suggested fix: Use the index fallback only when `exo.mediaItemCount == entries.size`; otherwise leave `clip` unchanged and flag a mismatch.
- verification requirement: Unit test: engine timeline of 2 items, entries list of 1; assert no wrong-clip overwrite and a mismatch is surfaced (lastError or log).

### G20-09 | low | MediaEntry.kt:117-127 (`ofUri`)
- evidence: The DISPLAY_NAME query returns `c.getString(0)` without a null check on the column value; `getString` can return null for malformed providers and the code handles it via `takeIf { it.isNotBlank() }`, but `c.moveToFirst()` false (empty cursor) is also handled — this is fine. The real issue: `runCatching { ... }.getOrNull()` swallows SecurityException for a URI the app cannot query, then falls back to `title`/lastPathSegment — acceptable. However `ofUri` never sets `knownDurationMs`/`width`/`height`, so the properties sheet for an externally opened file will show blanks that the sheet may render as "0 s" (honesty of the description claim in the KDoc: "One-line description for the share sheet" — an external open gets description="" and the sheet shows an empty line, not a lie but a rough edge). Severity low; honesty only.
- repro: Open a shared file via ACTION_VIEW, open Tools → Properties.
- expected: Either real metadata or an explicit "unknown".
- actual: Empty description string.
- suggested fix: In the Properties sheet, render unknown dimensions/duration as "unknown" when description is empty and knownDurationMs == 0.
- verification requirement: Screenshot/snapshot test of the Properties sheet for an ofUri entry.

### G20-10 | low | Player4State.kt:292-296 / 822 (`syncQueueState` per-transition work)
- evidence: `syncQueueState()` runs on every `onMediaItemTransition` and calls `refreshTracks()` + `refreshDecoder()`, and `refreshTracks()` allocates two ArrayLists and walks all track groups. Fine per transition; but the ticker also calls `refreshDecoder()` every 200 ms (see G20-02), and `onSeekStart()` (line ~1305) reads `exo.currentPosition` without `runCatching` while the ticker wraps the same call — inconsistent teardown safety (a released player during a seek-drag start can throw).
- repro: Release the process engine from Settings (decoder pref) while a seek drag starts in the same frame.
- expected: All engine reads during teardown are guarded, as G17-01 established for the ticker.
- actual: `onSeekStart` line: `positionMs = exo.currentPosition` unguarded.
- suggested fix: Wrap with `runCatching { exo.currentPosition }.getOrDefault(positionMs)`.
- verification requirement: Unit/instrumented test that releases the player while a seek drag begins; assert no crash.

### G20-11 | low | Player4State.kt:295 / 544 (clip default fallback)
- evidence: `var clip by mutableStateOf(entries.getOrElse(startIndex) { MediaEntry.demoEntries().first() })` — if the caller passes an out-of-range startIndex with real (non-demo) entries, the screen silently falls back to the bundled demo clip as `clip`, while `queue` is built from the real entries. The chrome then shows "demo_16x9" for a real video until the first transition. `queueIndex` is clamped (`startIndex.coerceAtLeast(0)`, line ~560) but not to `lastIndex`.
- repro: Call the constructor with `startIndex = 99` and a 3-entry library list.
- expected: clip falls back to `entries.last()` (or first), not a demo asset.
- actual: `clip` shows a bundled demo title.
- suggested fix: `entries.getOrElse(startIndex.coerceIn(0, entries.lastIndex)) { entries.firstOrNull() ?: MediaEntry.demoEntries().first() }`.
- verification requirement: Unit test: constructor with startIndex out of range; assert `clip.key` is a real entry key.

## Severity gaps
No critical findings. (The strongest candidates, G20-01 and G20-02, are high: a real dead-code state bug and a permanent 5 Hz poll, but neither crashes or breaks playback outright.)

## Not audited / limits
- `Player4Activity`, `PlayerScreen`, `Player4NotificationService`, `PlaybackEngineHolder`, `PlaybackQueueManager`, `Media3Backend`, `AudioEnhance`, `Player4Prefs`, `SessionRestore` and the XML/build files were not read; findings about wiring (e.g. who calls `onPause()`, whether PiP auto-enter is set) are conditional on those files and marked as such.
- No runtime/instrumented verification was run (no emulator in this environment); all findings are static code reads with exact line evidence.
- Compose UI code in other packages (gesture wiring, touch targets, content descriptions) was not in scope, so dimension 4 (gestures/accessibility) could only be judged for logic in these three files; no concrete a11y finding could be grounded in in-scope code.
- Line numbers refer to the files as read today; if the files change, re-verify before acting.

## End
AUDIT-DONE
