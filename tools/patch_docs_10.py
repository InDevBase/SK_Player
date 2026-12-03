import io

# ---------- WORK_PROGRESS ----------
p = 'WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()
anchor = "## Session 9 — integration review fixes (1–5) + feature foundations"
block = """## Session 10 — second integration review + working features

### Integration defects fixed

| Finding | Fix | Evidence |
|---|---|---|
| Media replacement paths diverged | One `replaceMedia()` in `PlayerScreen` calls `backend.setMedia(...)` for the first load, the state-preserving retry and the manual Retry button, so the decoder reset, analytics generation and pending restore are reset by exactly one code path | `SubtitleMime` shared by all paths; compile + review |
| Analytics used `currentMediaItem`, not the event | The decoder callbacks now resolve the media id from the event's **own** timeline window (`eventTime.timeline.getWindow(eventTime.windowIndex, …).mediaItem.mediaId`) and drop the event when it is absent or does not match the generation | review + policy tests |
| A-B bounds for short/live/non-seekable media | `AbRepeatPolicy.canLoop(duration, isLive, isSeekable)`; `AbRepeatController.onMediaReady` disarms and clears on live/non-seekable/short media; marks clamp to a *known* duration; the menu item shows "not available" and is disabled | 4 new tests |
| Pending restore could be consumed by a stale timeline | `pendingRestoreMediaId` binds the parked snapshot to its media; a mismatch drops it | review + coordinator tests |

### Working features (not policy-only)

| Feature | Implementation | Verified by |
|---|---|---|
| **Platform equalizer** | `playback/PlatformEqualizer.kt` — real `android.media.audiofx.Equalizer` on the Media3 audio session (`onAudioSessionIdChanged`), effect re-created per session and released on detach/player dispose, every `AudioEffect` call guarded (it throws in normal use), curve persisted; sheet with 6 presets + 5 band sliders reachable from the More menu | compile + preset/band/mapping tests |
| **Seek-bar thumbnails** | `playback/ThumbnailExtractor.kt` — `MediaMetadataRetriever` on `Dispatchers.IO`, `ensureActive()` cancellation, byte-bounded `LruCache` (16 MB), retriever reuse/release; the scrub preview shows the frame and the `LaunchedEffect` key cancels stale extractions | policy tests + compile |
| **Subtitle sync** | `playback/SubtitleSync.kt` — Media3-compatible offset through `TextRenderer`'s `SubtitleDecoderFactory`: `ShiftingSubtitleDecoder` + `ShiftedSubtitleOutputBuffer`, installed by `SkRenderersFactory.buildTextRenderers` (both members verified against the 1.4.1 jars). Offset read live per cue; sheet from the More menu; persisted per media | compile + offset/arithmetic tests |
| **Audio sync** | `playback/AudioSync.kt` — real `DelayAudioProcessor` (`BaseAudioProcessor`) inserting a sample-exact silence prefix, installed via `DefaultAudioSink` with a custom `AudioProcessorChain`. Negative offsets are reported as unsupported, never faked | **5 JVM tests driving the production PCM path** (`AudioSyncTest`) |
| **Background audio / MediaSession** | **Not implemented** — see below | — |

### Why background playback is still the one open feature

`MediaSessionService` requires the **service to own the player** and the UI to talk
to it through a `MediaController`; otherwise two players exist. That is a rewrite of
the player screen's lifecycle — the largest structural change in 4.0 — and every
acceptance criterion (notification, audio focus, lock-screen, PiP interaction) is
device-only. Shipping it half-wired, or shipping it and calling it verified, would
break the project's own rule. It needs its own milestone with device access.
`docs/4.0_FEATURE_RESEARCH.md` §4 records the exact design and the dependency
(`androidx.media3:media3-session:1.4.1`, Apache-2.0).

### Verified

- `testDebugUnitTest`: **237 tests, 0 failures** (232 → 237).
- `lintDebug`: **0 errors, 0 warnings** (27 informational).
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease`:
  **BUILD SUCCESSFUL** (`verification/4.0-features-build.log`).
- Debug APK 19,680,449 B `fd8bb3e3…`; release unsigned 13,824,678 B `a990c77e…`;
  androidTest unchanged.

### Self-audit of this session

- The first `markA` change broke marking without a known duration; caught by the
  suite (7 failures) and fixed with "refuse only when the duration is *known* and
  too short".
- `DelayAudioProcessor.queueInput` was rewritten to emit one contiguous buffer
  (silence + samples) instead of two `replaceOutputBuffer` calls.
- `SkRenderersFactory` had a placeholder constructor from scaffolding; removed.

### Still BLOCKED

Audible equalizer result, thumbnail latency/memory, lip-sync, decoder fallback and
HDR remain device-only. Background playback: not started (structural + device).

"""
assert anchor in s
s = s.replace(anchor, block + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('WORK_PROGRESS updated')

# ---------- checklist ----------
p2 = 'docs/SK_PLAYER_4.0_CHECKLIST.md'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("| C-03 | Subtitle sync ±5 s | offset applied live, reset | device |",
 "| C-03 | Subtitle sync ±5 s | offset applied live, reset | device | PARTIAL — implemented through a `SubtitleDecoderFactory` wrapper (`ShiftingSubtitleDecoder`); offset bounded/quantised and unit tested; lip-sync BLOCKED |")
t = t.replace("| D-01 | Audio sync offset | ±5 s, persisted per file | device |",
 "| D-01 | Audio sync offset | ±5 s, persisted per file | device | PARTIAL — real `DelayAudioProcessor` (silence prefix) in the sink chain, 5 JVM tests on the production PCM path; audible result BLOCKED. Negative offsets reported unsupported |")
t = t.replace("| E-01 | Seek-bar thumbnails | p95 ≤ 150 ms, memory ≤ 24 MB | macrobenchmark |",
 "| E-01 | Seek-bar thumbnails | p95 ≤ 150 ms, memory ≤ 24 MB | macrobenchmark | PARTIAL — `ThumbnailExtractor` (MediaMetadataRetriever, IO dispatcher, cancellation, 16 MB LruCache) wired to the scrub preview; latency/memory BLOCKED |")
io.open(p2, 'w', encoding='utf-8').write(t)
print('checklist updated')

# ---------- research doc status ----------
p3 = 'docs/4.0_FEATURE_RESEARCH.md'
u = io.open(p3, encoding='utf-8').read()
u = u.replace("**BLOCKED:** applying the wrapper to a live renderer and confirming lip-sync.",
 "**Implemented in session 10:** the wrapper is now real code (`playback/SubtitleSync.kt`) installed through `SkRenderersFactory.buildTextRenderers`, with the decoder factory, the decoder and the shifted output buffer all verified against the 1.4.1 API. **BLOCKED:** lip-sync on hardware.")
u = u.replace("**BLOCKED:** the PCM-delay processor and its drift measurement.",
 "**Implemented in session 10:** `DelayAudioProcessor` inserts a sample-exact silence prefix and is installed through `DefaultAudioSink` + `AudioProcessorChain`; 5 JVM tests drive the real PCM path. **BLOCKED:** audible sync and underrun behaviour on hardware.")
u = u.replace("**Decision:** scheduled as its own milestone *after* device verification of P1e,\nwith the service as a thin wrapper over the existing `Media3Backend`. Not started.",
 "**Decision (session 10):** still not started. The blocker is structural, not only\ndevice access: the session requires the service to own the player, i.e. a rewrite of\nthe player screen's lifecycle. It is scheduled as its own milestone.")
u = u.replace("**BLOCKED:** actual extraction latency (target p95 < 150 ms) and memory behaviour on\na device.",
 "**Implemented in session 10:** `ThumbnailExtractor` (retriever on IO, cancellation,\nbyte-bounded LruCache) is wired to the scrub preview. **BLOCKED:** latency and\nmemory on a device.")
io.open(p3, 'w', encoding='utf-8').write(u)
print('research doc updated')
