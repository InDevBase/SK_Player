## Session 11: third audit (clock, subtitle path, threading, effect status) — commits `c514c8f`, `1dad112`

### The four findings

| # | Finding | Fix |
|---|---|---|
| 1 | PCM silence insertion does not prove A/V sync | `DelayAudioProcessor` now declares its longer output duration (`getDurationAfterProcessorApplied`) and `DelayAudioProcessorChain.getMediaDuration` subtracts the inserted amount, so the sink's playback-head position maps back to the correct media **time**. Without that the reported position ran ahead by exactly the offset. Arithmetic in `AudioDelayClock`; 5 new tests including the inverse-consistency invariant. |
| 2 | Subtitle output-buffer flags / EOS / timestamps / seek / flush | The output-buffer wrapper is **removed**. The shift is applied to the **input** buffer time stamp and `setPositionUs`, through the tested `SyncOffsetPolicy` helpers, so flags, EOS, recycling and seeking remain Media3's own. `DefaultMediaSourceFactory.setSubtitleParserFactory` was found in the 1.4.1 jars and recorded as the alternative — deliberately unused, because it would double-shift. |
| 3 | Thumbnail cancellation/release blocking the main thread; full-res allocation | `release()` detaches immediately, evicts the cache and closes the retriever on `Dispatchers.IO`; `getScaledFrameAtTime` (API 27+) decodes straight to preview size, with the API-26 path kept and the bitmap recycled. |
| 4 | Equalizer lifecycle and inaccurate failures | `EqualizerStatus` (NOT_STARTED / ATTACHED / UNSUPPORTED / CONTROL_LOST / FAILED), `setControlStatusListener` for control loss, and messages derived from the real `AudioEffect` error codes. |

### Added

- **Advanced subtitle styling** — real `SubtitleView` control (`CaptionStyleCompat`, fixed size, bottom fraction, embedded style/font toggles), persisted, in the More menu. Embedded ASS/SSA styling keeps working when the file-style toggle is on.
- **Audio focus / headphone disconnect** — `setHandleAudioBecomingNoisy(true)` + `setWakeMode(C.WAKE_MODE_LOCAL)`; focus handling was already on via the audio attributes.

### Not implemented, and why

- **Background audio + MediaSessionService (notification, lock-screen).** Requires the service to own the player and the UI to use a `MediaController`; anything less creates two players. That is a rewrite of the player screen's lifecycle and every acceptance criterion is device-only. Next architectural milestone — not shipped half-wired.
- **Playlist management improvements.** A real queue (reorder/shuffle/persisted order) needs a queue model owned across library and player. No placeholder added.

### Verification

247 tests / 0 failures · lint **0 errors, 0 warnings** (8 new `UnsafeOptInUsageError` findings fixed with `@UnstableApi` on the styling object, not by suppressing lint) · clean debug/release/androidTest build (`verification/4.0-audit11-build.log`) · debug APK 19,696,833 B `9026170c…` · release unsigned 13,841,062 B `5ecded9e…`.

**Security review:** no new dependency, no new permission, no new network/file access; new code touches the audio session, already-granted media URIs and SharedPreferences with fixed keys. Secret scan clean.

**Still BLOCKED:** lip-sync, thumbnail latency/memory, audible EQ, visual subtitle styling, decoder fallback, HDR. `main` untouched; PR not merged.
