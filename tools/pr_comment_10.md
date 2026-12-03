## Session 10: integration defects fixed + four working features

Commits: `57d5936` (defects), `aca0fb0` (equalizer, thumbnails, subtitle sync), `77ca020` (audio sync + docs).

### Defects fixed

| Finding | Fix |
|---|---|
| divergent media replacement | one `replaceMedia()` → `backend.setMedia()` for first load, state-preserving retry and manual retry; decoder reset + generation + pending restore reset in exactly one place |
| analytics identity | decoder callbacks resolve the media id from the event's **own** timeline window (`eventTime.timeline.getWindow(eventTime.windowIndex, …).mediaItem.mediaId`), not `currentMediaItem`; events without identity are dropped |
| A-B bounds | `AbRepeatPolicy.canLoop(duration, isLive, isSeekable)`; live / non-seekable / very short media disarm and clear the loop; the menu item is disabled and says "not available" |
| stale track restore | `pendingRestoreMediaId` binds the parked snapshot to its media; a mismatch drops it |

### Working features

| Feature | Mechanism |
|---|---|
| **Equalizer** | real `android.media.audiofx.Equalizer` on the Media3 audio session, re-created per session, released with the player, every `AudioEffect` call guarded; 6 presets + 5 band sliders in a sheet from the More menu; persisted |
| **Seek thumbnails** | `MediaMetadataRetriever` on `Dispatchers.IO`, `ensureActive()` cancellation, 16 MB byte-bounded `LruCache`, retriever reuse/release; frame shown in the scrub preview |
| **Subtitle sync** | Media3-compatible offset via `TextRenderer`'s `SubtitleDecoderFactory` (`ShiftingSubtitleDecoder` + `ShiftedSubtitleOutputBuffer`), installed by `SkRenderersFactory.buildTextRenderers` — both members verified against the 1.4.1 jars |
| **Audio sync** | real `DelayAudioProcessor` (`BaseAudioProcessor`) with a sample-exact silence prefix, installed via `DefaultAudioSink` + `AudioProcessorChain`; negative offsets reported unsupported, never faked |

### Verification

- 237 tests / 0 failures — 5 of them drive the **production PCM path** in `AudioSyncTest`.
- lint 0 errors, 0 warnings (27 informational).
- clean `assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`.

### Self-audit caught and fixed

A `markA` regression for unknown durations (7 test failures → fixed), a two-buffer `queueInput` (rewritten to one contiguous buffer), and scaffolding left in `SkRenderersFactory`.

### Not implemented: background audio / MediaSession

The blocker is structural, not only device access. `MediaSessionService` requires the service to own the player and the UI to use a `MediaController`; that rewrites the player screen's lifecycle, and every acceptance criterion (notification, audio focus, lock-screen, PiP) is device-only. Design and dependency recorded in `docs/4.0_FEATURE_RESEARCH.md` §4; scheduled as its own milestone instead of being shipped half-wired.

**Still BLOCKED:** audible EQ, lip-sync, thumbnail latency/memory, decoder fallback, HDR. `main` untouched; PR intentionally not merged.
