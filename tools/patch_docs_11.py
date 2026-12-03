import io

# ---------- WORK_PROGRESS ----------
p = 'WORK_PROGRESS.md'
s = io.open(p, encoding='utf-8').read()
anchor = "## Session 10 — second integration review + working features"
block = """## Session 11 — third audit: clock, subtitle path, threading, effect status

### The four audit findings

| # | Finding | Fix | Evidence |
|---|---|---|---|
| 1 | PCM silence insertion does not prove A/V sync | `DelayAudioProcessor` now declares its longer output duration (`getDurationAfterProcessorApplied`) and `DelayAudioProcessorChain.getMediaDuration` subtracts the inserted amount, so the sink's playback-head position maps back to the correct media time. Without this the reported position ran ahead by exactly the offset. Arithmetic in `AudioDelayClock`, tested for inverse-consistency | 5 new tests |
| 2 | Subtitle sync output-buffer flags/EOS/timestamps/seek/flush | The output-buffer wrapper is **gone**. The shift is applied to the **input** buffer time stamp and to `setPositionUs` (both through tested `SyncOffsetPolicy` helpers), so flags, end-of-stream, buffer recycling and seeking stay Media3's own. Also verified in the 1.4.1 jars that `DefaultMediaSourceFactory.setSubtitleParserFactory(SubtitleParser.Factory)` exists — recorded as the alternative path and deliberately not used, to avoid double-shifting | 2 new tests + review |
| 3 | Thumbnail cancellation/release could block the main thread; full-res allocation | `release()` detaches immediately, evicts the cache and closes the retriever on `Dispatchers.IO`; `getScaledFrameAtTime` (API 27+) decodes straight to preview size so a 4K frame is never allocated, with the old path kept for API 26 and the bitmap recycled | review + policy tests |
| 4 | Equalizer lifecycle / inaccurate failure reporting | Explicit `EqualizerStatus` (NOT_STARTED / ATTACHED / UNSUPPORTED / CONTROL_LOST / FAILED), `setControlStatusListener` for control loss, and messages derived from the real `AudioEffect` error codes (`EqualizerFailure`) | 1 test (distinct messages) |

### Added this session

- **Advanced subtitle styling** — real Media3 `SubtitleView` control:
  `setStyle(CaptionStyleCompat)`, `setFixedTextSize`, `setBottomPaddingFraction`,
  `setApplyEmbeddedStyles`, `setApplyEmbeddedFontSizes`, persisted, reachable from
  the More menu ("Subtitle style"). Embedded ASS/SSA styling keeps working when the
  file-style toggle is on.
- **Audio focus and headphone disconnection** — `setHandleAudioBecomingNoisy(true)`
  and `setWakeMode(C.WAKE_MODE_LOCAL)` on the engine; focus handling was already
  enabled through the audio attributes. These are Media3's own behaviours, not a
  custom implementation.

### Not implemented (stated plainly)

- **Background audio + MediaSessionService, notification and lock-screen controls.**
  This needs the service to own the player and the UI to talk to it through a
  `MediaController`; anything less creates two players. That is a rewrite of the
  player screen's lifecycle and every acceptance criterion is device-only. It is the
  next architectural milestone, not something to ship half-wired.
- **Playlist management improvements.** The queue currently lives in the library's
  next/previous callbacks; a real queue (reorder, shuffle, persisted order) needs a
  queue model owned across the library and the player, which is a separate
  milestone. No placeholder was added.

### Verified

- `testDebugUnitTest`: **247 tests, 0 failures** (244 → 247).
- `lintDebug`: **0 errors, 0 warnings** — 8 `UnsafeOptInUsageError` findings from the
  new `SubtitleView` calls were fixed by marking the styling object
  `@UnstableApi`, not by suppressing lint.
- `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
  assembleRelease`: **BUILD SUCCESSFUL** (`verification/4.0-audit11-build.log`).
- APKs: debug 19,696,833 B `9026170c…`, release unsigned 13,841,062 B `5ecded9e…`,
  androidTest unchanged.
- Security review: no new dependency, no new permission, no new network or file
  access; the new code touches only the audio session, already-granted media URIs
  and SharedPreferences with fixed keys. Secret scan clean.

### Still BLOCKED

Lip-sync, thumbnail latency/memory, audible equalizer result and the visual result of
the subtitle styling need hardware. Decoder fallback and HDR remain device-only.

"""
assert anchor in s
s = s.replace(anchor, block + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('WORK_PROGRESS updated')

# ---------- checklist ----------
p2 = 'docs/SK_PLAYER_4.0_CHECKLIST.md'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("| C-04 | Styling (size/colour/outline/position) | persisted, applies immediately | Compose + device |",
 "| C-04 | Styling (size/colour/outline/position) | persisted, applies immediately | Compose + device | PARTIAL — implemented against Media3 `SubtitleView` (`SubtitleStyling`): size, colour, bold, box, height, embedded-style toggle; visual result BLOCKED |")
io.open(p2, 'w', encoding='utf-8').write(t)
print('checklist updated')

# ---------- research doc ----------
p3 = 'docs/4.0_FEATURE_RESEARCH.md'
u = io.open(p3, encoding='utf-8').read()
u = u.replace("**Implemented in session 10:** the wrapper is now real code (`playback/SubtitleSync.kt`) installed through `SkRenderersFactory.buildTextRenderers`, with the decoder factory, the decoder and the shifted output buffer all verified against the 1.4.1 API. **BLOCKED:** lip-sync on hardware.",
 "**Implemented:** `playback/SubtitleSync.kt`, installed through `SkRenderersFactory.buildTextRenderers`. Session 11 moved the shift from the *output* buffer to the **input** buffer time stamp and `setPositionUs`, so flags, end-of-stream, recycling and seeking stay Media3's own. `DefaultMediaSourceFactory.setSubtitleParserFactory(SubtitleParser.Factory)` exists in 1.4.1 and is recorded as the alternative (not used: it would double-shift). **BLOCKED:** lip-sync on hardware.")
u = u.replace("**Implemented in session 10:** `DelayAudioProcessor` inserts a sample-exact silence prefix and is installed through `DefaultAudioSink` + `AudioProcessorChain`; 5 JVM tests drive the real PCM path. **BLOCKED:** audible sync and underrun behaviour on hardware.",
 "**Implemented:** `DelayAudioProcessor` inserts a sample-exact silence prefix through `DefaultAudioSink` + a custom `AudioProcessorChain`. Session 11 added the clock accounting both ways (`getDurationAfterProcessorApplied` and `getMediaDuration`), because inserting samples lengthens the output timeline and would otherwise make the reported position run ahead by the offset. **BLOCKED:** audible sync on hardware.")
io.open(p3, 'w', encoding='utf-8').write(u)
print('research doc updated')
