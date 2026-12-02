# SK PLAYER 4.0 — ARCHITECTURE

## 1. Constraints

- Kotlin + Jetpack Compose, minSdk 26, single-activity app.
- Media3 remains the primary engine (see `ADR_PLAYBACK_ENGINE.md`).
- No backend, no accounts, no telemetry.
- All policy must be unit-testable on the JVM (this is what made 3.5 auditable).
- Package `com.skplayer.app` and preference files must stay compatible.

## 2. Module layout (single Gradle module, package-partitioned)

```
com.skplayer.app
├── MainActivity                  routing, PiP owner, session restoration
├── playback/                     ← new in 4.0 (P1e implemented)
│   ├── PlaybackBackend           interface: prepare/play/pause/seek/tracks/release
│   ├── PlaybackFailure           structured failure + classifier (pure)
│   ├── DecoderPolicy             hardware → software → fallback decision (pure)
│   ├── CodecProbe                MediaCodecList → CodecCapability (thin, Android)
│   ├── Media3Backend             the Media3 implementation of the contract
│   ├── AudioSyncPolicy           delay/offset arithmetic (pure)   ← P3, not yet
│   ├── AbRepeatState             A-B loop model (pure)            ← P4, not yet
│   ├── PlaylistQueue             ordered queue + repeat/shuffle (pure) ← P4, not yet
│   └── ThumbnailPrefetcher       IO-side seek thumbnails          ← P4, not yet
├── data/                         history, folders, session, repository
├── ui/
│   ├── player/                   chrome, deck layout, gesture surface
│   ├── library/                  folders, search, sorting, settings
│   ├── subtitles/                libass bridge + styling model
│   └── theme/                    tokens, colours, typography
└── service/
    └── PlaybackService           MediaSession + background audio
```

`PlaybackBackend` is the only seam a secondary engine may implement. The UI
never talks to ExoPlayer directly after the refactor.

## 3. Playback backend contract

The contract is **implemented** in `app/src/main/java/com/skplayer/app/playback/`.
It was deliberately designed so the pure parts are testable on the JVM and the
Android part stays thin:

```kotlin
interface PlaybackBackend {
    val name: String                       // "Media3 1.4.1"
    fun setMedia(request: MediaRequest)     // uri, start, subtitle, mime/size hint
    fun play(); fun pause(); fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun selectAudio(trackId: String?); fun selectText(trackId: String?)
    fun release()
    fun activeDecoder(): DecoderDecision?
}
```

Rules actually enforced:
- **No invented decoder modes.** A `DecoderDecision` names a codec that exists in
  the device's `MediaCodecList`, or it is `Blocked`. There is no"HW+/SW" switch in
  the UI, and none will be added without a real engine behind it.
- **Policy is pure.** `PlaybackFailureClassifier`, `DecoderPolicy`,
  `PlaybackRetry` and `PlaybackTransition` contain no Android imports and are
  covered by `PlaybackEngineTest` (19 cases).
- **The Android edge is thin and documented.** `Media3Backend` and `CodecProbe`
  map framework calls; they are verified by compilation and device tests, not by
  a JVM test, and that limit is recorded here on purpose.
- **Transition state is captured explicitly** (`PlaybackSnapshot`), so a decoder
  re-prepare resumes at the last position, and a position inside the last 3 s
  restarts from the beginning instead of instantly ending.

### 3.1 Current binding in the UI (honest status)

`ui/PlayerScreen.kt` creates the engine through `Media3Backend`, releases it through
`backend.release()`, classifies failures with `PlaybackFailureClassifier`, and
delegates retry decisions to `RetryCoordinator` (media-bound budget, one automatic
re-prepare per video, real state restored by `PlaybackTransition`).

**It is still not an engine-independent architecture.** The composable drives the
`ExoPlayer` handle directly for the PlayerView binding, track selection, and
position/duration reads. Moving those calls onto the interface is tracked as
`docs/SK_PLAYER_4.0_CHECKLIST.md` B-11 and is the remaining part of P1e. Until that
lands, the seam exists and is used for the lifecycle and failure paths only — stated
plainly rather than claimed as finished.

### 3.2 What a retry is, and is not

- **Is:** a re-prepare of the same `MediaItem`, at the same position, restoring
  playWhenReady, speed, audio/subtitle track ids and the external subtitle file.
  Media3 re-runs decoder selection and, with `setEnableDecoderFallback(true)`,
  tries its next priority decoder when the first fails.
- **Is not:** an app-chosen software decoder. There is no `MediaCodecSelector`
  override on that path, so the code never says "software fallback".
  `DecoderPolicy.selectionOrder()` provides the tested order that such an override
  would need (B-12).

### 3.4 Engine ownership (P3)

`playback/PlaybackEngineHolder` owns the single `Media3Backend` (one `ExoPlayer`), the
equalizer and the sync-offset providers for the whole process.
`service/PlaybackService` wraps that engine in a `MediaSession` and runs as a
`mediaPlayback` foreground service. Activity and service share the process, so they
share the player instance: there is no handover and no second engine.

Ownership is **opt-in** (`playback/BackgroundPlayback`, default off). With it off, the
player screen creates and releases its own engine exactly as in 3.5; with it on, the
holder owns it and the screen merely borrows it. The toggle deliberately applies when
the next video opens, because migrating a live engine between owners has no benefit and
would risk the accepted playback behaviour.

### 3.3 Decoder reporting

`DecoderStatus` has three states: **ACTIVE** (from
`AnalyticsListener.onVideoDecoderInitialized`, i.e. a decoder Media3 really
initialised), **AVAILABLE** (a prediction from `CodecCapability`), **UNKNOWN**.
The details sheet shows the active decoder when known and otherwise labels the
prediction as available, because describing a prediction as the decoder in use is
exactly the kind of false claim this project avoids.

## 4. Decoder strategy (as implemented)

```
1. MediaCodecSelector (platform) picks the primary decoder.
2. DefaultRenderersFactory.setEnableDecoderFallback(true) → Media3 retries the
   next lower-priority decoder (normally the platform software decoder) when
   initialisation fails. This is the only fallback the app performs.
3. setExtensionRendererMode(OFF) is set explicitly: no Media3 extension decoder
   is packaged (no FFmpeg/AV1 extension — see LICENSE_COMPATIBILITY §2).
4. DecoderPolicy.decide(request, capabilities) explains, for the settings sheet
   and the failure path, whether hardware fits (resolution + 10-bit) or only a
   platform software decoder does.
5. PlaybackRetry allows at most ONE automatic re-prepare per video, then gives up
   with a structured message. No silent looping, no repeated battery burn.
```

`DecoderPolicy` is a pure function of `(mime, width, height, tenBit,
capabilities)` → `Hardware(codec) | Software(codec) | Blocked`, tested with
synthetic capability tables (`PlaybackEngineTest`).

**Software audio vs software video** are not conflated: the platform software
decoder of an audio MIME is an audio capability, and no Media3 audio extension is
shipped, so exotic audio (AC-3/DTS) stays a documented device gap (B-06) instead
of being "solved" by a second engine.

## 5. Subtitles

- Text formats: Media3 `SubtitleView` for SRT/VTT.
- ASS/SSA: libass (ISC) rendered into a `TextureView` overlay or into the video
  surface, with embedded font attachments.
- Timing offset is a signed millisecond value applied at render time; the model
  is pure and tested.
- Styling model: font scale, bold/outline/background, position, secondary
  language — persisted per app, not per file.

## 6. Audio

- Equalizer: `android.media.audiofx.Equalizer` attached to the audio session,
  with 5–10 band presets. Disabled by default; never applied to PiP-only audio
  without a session.
- Audio delay: applied via Media3 `AudioProcessor` (or the backend's pipeline)
  and stored per file in history.
- Background playback: `MediaSessionService` with a foreground notification;
  the Activity becomes a controller. Prerequisite: 3.5's lifecycle-pause rule is
  replaced by an explicit "continue in background" preference.

## 7. MediaSession

- `MediaSession` with `MediaSessionService`; metadata = title, duration,
  artwork from the video thumbnail cache.
- Actions: play/pause, seek ±10 s, next/prev (playlist), stop.
- Audio focus and becoming-noisy handling move into the service.

## 8. Data model changes

| Data | 3.5 | 4.0 |
|---|---|---|
| Resume history | prefs `h_`/`ht_` hashed keys, max 500 | unchanged (migration-safe) |
| Session | saved instance state only | unchanged + optional "restore last video" preference |
| Subtitles style | none | new prefs namespace `sk_subtitles` |
| Playlists | none | `sk_playlists` JSON, versioned, additive |
| A-B repeat | none | per-session, not persisted |

All new stores are additive and namespaced; no 3.5 key is renamed.

## 9. Performance budgets

| Metric | Budget |
|---|---|
| Cold start to first frame | ≤ 1.2 s mid-range |
| Seek latency p95 (local) | ≤ 250 ms |
| Seek preview thumbnail p95 | ≤ 150 ms |
| Janky frames | < 1 % during control animation |
| Memory (1080p playback) | ≤ 250 MB PSS |
| Memory growth over 30 min | < 5 % |
| Thumbnail cache | ≤ 24 MB (unchanged) |
| APK size | ≤ 60 MB with a fallback engine, ≤ 30 MB without |

## 10. Failure handling

Every backend error maps to a typed `PlaybackFailure` (source, codec, network,
permission) with a retry/cancel action and a sanitised message. Error strings are
always passed through `UriSafety.sanitize`.

## 11. Migration and rollback

- Preferences are versioned (`prefs_version`); migrations are additive and run
  once, with the legacy keys removed only after a successful read.
- The backend seam allows shipping 4.0 with Media3 only and enabling a fallback
  engine in a later release without UI changes.
- Rollback = reinstall the 3.5 stability APK; data written by 4.0 is readable by
  3.5 because no 3.5 key is rewritten.

## 12. Testability

- Every policy class is pure Kotlin, no Android imports.
- Each backend implementation has a fake for UI tests.
- Instrumented tests cover surface rendering, MediaSession and PiP only.
