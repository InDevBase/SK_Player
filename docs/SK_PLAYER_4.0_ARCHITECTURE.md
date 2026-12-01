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
├── playback/                     ← new in 4.0
│   ├── PlaybackBackend           interface: prepare/play/pause/seek/state/tracks
│   ├── Media3Backend             default implementation
│   ├── DecoderPolicy             hardware → software → fallback decision (pure)
│   ├── AudioSyncPolicy           delay/offset arithmetic (pure)
│   ├── AbRepeatState             A-B loop model (pure)
│   ├── PlaylistQueue             ordered queue + repeat/shuffle (pure)
│   └── ThumbnailPrefetcher       IO-side seek thumbnails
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

```kotlin
interface PlaybackBackend {
    val state: StateFlow<BackendState>       // idle/preparing/ready/buffering/ended/error
    val positionMs: StateFlow<Long>
    val durationMs: Long
    val videoSize: VideoSize?
    val tracks: TrackCatalog

    fun setMedia(uri: Uri, startMs: Long, subtitle: Uri?)
    fun play(); fun pause(); fun seekTo(ms: Long); fun setSpeed(f: Float)
    fun selectAudio(id: String?); fun selectText(id: String?)
    fun setAbRepeat(aMs: Long?, bMs: Long?)
    fun release()
}
```

Rules:
- All state comes from the backend as flows; the composable observes, never
  polls the engine object.
- Policy objects (decoder choice, A-B boundaries, queue advance) are pure and
  unit-tested.
- The backend must report `isSeekable` and `isLive` explicitly.

## 4. Decoder strategy

```
1. Try hardware decoder for the track's MIME + profile (MediaCodecList query).
2. If the device reports no support or init fails → Media3 software extension
   (AV1/VP9/FFmpeg extension if shipped).
3. If still failing and a fallback backend exists → retry the item there,
   remembering the decision for this file only.
```

`DecoderPolicy` is a pure function of `(mime, profile, level, deviceCapabilities,
user setting)` → `DecoderChoice`. It is tested with synthetic capability tables.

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
