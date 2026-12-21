# ADR — PLAYBACK ENGINE FOR SK PLAYER 4.0

- **Status:** Accepted for 4.0 planning (implementation gated on device evidence)
- **Date:** 2026-12-01
- **Decision owner:** SK Player engineering
- **Related:** `PLAYBACK_ENGINE_COMPARISON.md`, `OPEN_SOURCE_REUSE_AUDIT.md`,
  `LICENSE_COMPATIBILITY.md`

## Context

3.5.2 uses Media3 1.11.2 (3.5.1 used 1.4.1) with the Android platform decoders.
It is stable, small, battery-efficient and fully covered by the current test
suite, but codec coverage
is limited by what each device's `MediaCodec` offers: AC-3/E-AC-3, DTS, 10-bit
HEVC and some MKV/AVI corner cases can fail. The product goal is "VLC-level
practical compatibility" while keeping MX-familiar playback UX.

Four options were evaluated: A (Media3 + extensions), B (Media3 primary +
secondary engine), C (libmpv), D (libVLC).

## Decision

**Adopt Option A now.** Design the code so Option B is possible later behind a
`PlaybackBackend` seam, and only add a secondary engine after a *measured*
codec-gap list from real devices proves a user-facing gap.

Specifically:

1. Keep Media3 as the only engine in 3.5 and in the first 4.0 milestone.
2. Add a pure `DecoderPolicy` and a `PlaybackBackend` interface so a fallback can
   be introduced without touching the UI.
3. Do **not** adopt libmpv or libVLC as the primary engine. Do **not** ship any
   GPL component without explicit user approval.
4. Revisit the decision with data from `CODEC_COMPATIBILITY_MATRIX.md` device
   runs. If a fallback is required, choose exactly one of mpv-LGPL or libVLC
   (LGPL core) and record a superseding ADR.

## Rationale

| Criterion | Why this decision |
|---|---|
| Licence | Media3 is Apache-2.0; the app keeps zero reciprocal obligations. mpv/VLC builds can force GPL. |
| Stability | 94 automated tests and the whole 3.5 audit are written against Media3 behaviour. |
| Power | MediaCodec hardware path is the most efficient on phones. |
| Size | No new native libraries: APK stays ~19.5 MB debug. |
| UX | PiP, MediaSession, Compose integration and the gesture layer already work. |
| Maintenance | AndroidX is the best-supported engine on Android. |
| Evidence | No device measurement currently demonstrates a gap that requires 15–35 MB and a native toolchain. |

## Consequences

Positive: lowest risk, smallest package, no licence work, current performance
kept.

Negative: exotic audio codecs and some containers remain unsupported until a
fallback exists. That is accepted and tracked as a device-evidence task, not
papered over.

Neutral: the `PlaybackBackend` seam adds one abstraction layer; it is small and
enables the future decision.

## Rejected alternatives

- **C libmpv as primary:** licence uncertainty (GPL build flags), heavy NDK
  build, higher battery use, loss of Media3 integration and test coverage.
- **D libVLC as primary:** GPL app code, EAP-only 4.0 Maven artefact, +20–35 MB
  per ABI, LGPL compliance overhead.
- **Direct FFmpeg:** would require a custom JNI player or a large LGPL build;
  FFmpegKit is retired, so packaging is now the project's own burden.

## Implementation guardrails

- No second engine in the 3.5 stability release.
- Any fallback must be lazily loaded, feature-flagged and removable.
- Any new native library must pass `LICENSE_COMPATIBILITY.md` §4 before merge.
- A superseding ADR is required to change this decision.
