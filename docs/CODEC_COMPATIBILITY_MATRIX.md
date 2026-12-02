# SK PLAYER — CODEC COMPATIBILITY MATRIX

Two different things are tracked here:

1. **Container/scheme support of the current 3.5 app** — determined by Media3
   extractors plus the Android platform decoders. This is *expected* support,
   not a device test result.
2. **The 4.0 target matrix** — what must be verified on real hardware before a
   release claim.

Nothing in this document is a PASS claim. Verified results only come from the
device matrix in `docs/TEST_MATRIX.md` §5.

## 1. Current 3.5 (Media3 1.4.1 + platform decoders)

| Container | Extractor | Status |
|---|---|---|
| MP4 / M4V | Media3 MP4 | expected supported |
| MKV / WebM | Media3 Matroska/WebM | expected supported (codecs subject to device) |
| TS / M2TS | Media3 TS | expected supported |
| FLV | Media3 FLV | expected supported (deprecated formats may warn) |
| OGG / OGA | Media3 Ogg | expected supported |
| MP3 / AAC / M4A | platform | expected supported |
| HLS (`.m3u8`) | media3-exoplayer-hls | expected supported |
| DASH (`.mpd`) | media3-exoplayer-dash | expected supported |
| RTSP | media3-exoplayer-rtsp | expected supported |
| Progressive HTTP(S) | Media3 default | supported |

## 2. Video codecs

| Codec | 3.5 expectation | 4.0 requirement | Notes |
|---|---|---|---|
| H.264/AVC (8-bit) | hardware on virtually all devices | must pass | baseline for all tests |
| H.265/HEVC 8-bit | hardware on most 2016+ devices | must pass where hardware exists | vendor quirks possible |
| H.265/HEVC 10-bit (Main10) | hardware-dependent; software often absent | must pass on 2020+ flagships | main codec-gap candidate |
| VP8 / VP9 | platform software on modern Android; hardware varies | must pass | WebM |
| AV1 | hardware on 2022+ SoCs; software via extension only | pass where hardware exists | evaluate Media3 AV1 extension |
| MPEG-2 / VC-1 | rarely available | best-effort via fallback engine only | not a 4.0 blocker |
| ProRes / DNxHD | not supported by platform | out of scope | professional NLE formats |

## 3. Audio codecs

| Codec | 3.5 expectation | 4.0 requirement | Notes |
|---|---|---|---|
| AAC-LC / HE-AAC | platform | must pass | |
| MP3, Vorbis, Opus | platform | must pass | |
| FLAC | platform | must pass | |
| AC-3 / E-AC-3 | device-dependent (many phones lack it) | must pass or be documented per device | candidate for fallback engine |
| DTS / DTS-HD | usually absent | must pass or documented | candidate for fallback engine |
| TrueHD / Atmos | absent on phones | out of scope for phone playback | passthrough only if device supports |
| PCM / WAV | platform | must pass | |

## 4. Subtitle formats

| Format | 3.5 | 4.0 plan |
|---|---|---|
| SRT | supported (external file + embedded) | keep |
| VTT | supported (external) | keep |
| SSA/ASS plain text | embedded text rendered without full styling | libass with full styling |
| ASS with effects/fonts | not styled correctly | libass + embedded font attachment |
| PGS / VOBSUB (bitmap) | not supported | evaluate Media3 bitmap subtitle support; otherwise document as unsupported |

## 5. HDR

| Format | 3.5 | 4.0 requirement |
|---|---|---|
| HDR10 | follows device/MediaCodec and display | verify tone-mapping and metadata path per device |
| HLG | device-dependent | verify |
| Dolby Vision | device-dependent; no licence for software DV | document as hardware-only |

## 6. How the matrix becomes verified

Required device runs (per `docs/TEST_MATRIX.md` §5):

1. H.264 720p/1080p/4K MP4.
2. HEVC 8-bit and 10-bit MP4.
3. VP9 WebM, AV1 (if hardware).
4. MKV with H.264 + AC-3, and HEVC + DTS.
5. HLS live + VOD, DASH VOD, RTSP camera.
6. External SRT, embedded SSA, ASS with styling, bitmap subtitle file.
7. Rotate, seek, pause, resume for each item; record `dumpsys media.metrics`
   and `MediaCodec` name used.

Results are recorded in a new `docs/DEVICE_CODEC_RESULTS.md` once hardware is
available; until then every codec row above remains **expected/unverified**.

## 7. 4.0 engine layer — what the app now knows and does

Implemented on `develop/4.0` (`app/src/main/java/com/skplayer/app/playback/`):

| Question | Answer in code | Status |
|---|---|---|
| Which decoders does this device have? | `CodecProbe` walks `MediaCodecList.ALL_CODECS` once and builds `CodecCapability` rows (MIME set, hardware/software flags, max width/height, Main10/VP9P2 profile support). Hardware flags come from the platform on API 29+ and from the `c2.android.*`/`OMX.google.*` naming convention below that. | implemented, device result BLOCKED |
| Does this mime + resolution + bit depth fit hardware? | `DecoderPolicy.decide(request, capabilities)` → `Hardware | Software | Blocked` | JVM tested (8 cases) |
| What happens when the chosen decoder fails to initialise? | `DefaultRenderersFactory.setEnableDecoderFallback(true)` — Media3 retries the next lower-priority decoder. The app adds **one** state-preserving re-prepare at most (`PlaybackRetry`). | settings from documented Media3 behaviour; device proof BLOCKED |
| Is any software **video** decoder packaged? | No. `setExtensionRendererMode(EXTENSION_RENDERER_MODE_OFF)` is explicit; no `media3-decoder-ffmpeg`/`media3-decoder-av1` dependency exists. | implemented |
| Is any software **audio** decoder packaged? | No. Exotic audio (AC-3, E-AC-3, DTS, TrueHD) therefore depends on the device's platform decoders and stays a documented gap (B-06). Software **audio** decoding is **not** the same problem as software video decoding, and is not solved by adding a video engine. | documented, not solved |
| What does the user see? | One informational line in the existing details sheet: `Decoder · Hardware · c2.qti.hevc.decoder` (or `Software · …`, or `No decoder for this format`). No mode switch, no unverifiable claim. | implemented |

Evaluated and **not** adopted in this milestone (evidence in
`docs/PLAYBACK_ENGINE_COMPARISON.md` and `docs/ADR_PLAYBACK_ENGINE.md`): Media3
FFmpeg extension (APK size + ARM64 NDK build + LGPL boundary), libmpv (LGPL/GPL
build split, 15–25 MB per ABI), libVLC (libvlc + deps ~40 MB, LGPL, large surface
area). None is justified until P0 produces a measured codec gap on real hardware,
because adding an engine without that evidence is size, battery and maintenance
cost for no proven benefit.
