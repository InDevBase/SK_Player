# SK PLAYER — PLAYBACK ENGINE COMPARISON

Comparison of the realistic engine options for SK Player 4.0. All figures marked
**expected** are engineering estimates to be replaced by measurements from
`docs/TEST_MATRIX.md` device runs; nothing here is a fabricated benchmark.

## 1. Options

| Option | Description |
|---|---|
| **A** | Media3 primary + platform decoders + Media3 codec/effect extensions |
| **B** | Media3 primary + a secondary engine for specific files (dual engine) |
| **C** | libmpv-based playback (Media3 only for simple local files, or replaced) |
| **D** | libVLC-based playback |

## 2. Matrix

| Criterion | A: Media3 | B: Media3 + secondary | C: libmpv | D: libVLC |
|---|---|---|---|---|
| Codec coverage (H.264/H.265/VP8/VP9/AV1) | platform decoders; AV1 hardware on newer SoCs, software via extensions | A plus the fallback engine's software decoders | very wide (FFmpeg inside mpv build) | very wide (FFmpeg) |
| Exotic audio (AC-3/E-AC-3/DTS/TrueHD) | device-dependent (often absent) | fallback engine usually covers | wide | wide |
| Hardware acceleration | native `MediaCodec`, best power behaviour | two paths to maintain | `--hwdec=mediacodec` works but less integrated | `--hw-decoding` works, vendor quirks |
| Software fallback | limited (needs FFmpeg extension) | yes | yes | yes |
| Subtitle rendering | SRT/VTT/SSA basic; `SubtitleView` | local file subs in engine A, fallback engine has libass | libass built in (full ASS styling) | libass built in |
| Audio sync | solid for supported streams | two implementations | engine-managed, good | engine-managed, good |
| Battery | best (hardware path, no extra native loop) | worse when fallback used | higher (software decode) | higher |
| Memory | lowest | higher (two stacks loaded per session or lazy) | higher (FFmpeg caches, libass) | higher |
| APK size | current 19.5 MB debug | +15–35 MB | +12–25 MB per ABI | +20–35 MB per ABI |
| Android lifecycle | native (`Player`, `MediaSession`, PiP) | glue needed for engine B | needs a custom surface/lifecycle bridge | needs a custom surface/lifecycle bridge |
| Gesture/UI integration | current Compose layer works unchanged | same | same (surface only) | same (surface only) |
| Licence | Apache-2.0 | depends on engine B | LGPL if built without GPL; GPL otherwise | LGPL core (dynamic link) |
| Build complexity | low (Maven) | medium–high (native toolchain) | high (NDK, submodules) | high (AAR or source build) |
| Long-term maintenance | official AndroidX | two audits per release | community, fast-moving | community, large |
| Existing test coverage | our 170 tests + Media3 suite | must test both engines | metadata only | metadata only |

## 3. Evidence gathered this cycle

| Fact | Source |
|---|---|
| Media3 is actively maintained (commit `8c6678b657ed`, 2026-09-08) and Apache-2.0 | GitHub API, 2026-12-01 |
| Media3 1.4.1 was the 3.5.1 baseline; 3.5.2 modernisation upgrades to 1.11.2 and passes the same device matrix | Gradle dependency report + 3.5.2 device audit |
| mpv-android repository is active (`1d3d90ab7c4f`, 2026-11-29); repo licence metadata MIT, but bundled libmpv licensing depends on build flags | GitHub API |
| libVLC Android Maven artefact `org.videolan.android:libvlc-all` latest is `4.0.0-eap20` (EAP, not stable) | Maven Central search |
| VLC Android **app** is GPL-2.0 | GitHub API |
| FFmpegKit is archived (retired) | GitHub API |
| libass is ISC and active (`841c52561c39`) | GitHub API |

## 4. Option scoring

Weights: codec gap closure 30 %, UX/integration fit 20 %, stability 20 %,
licence risk 15 %, package size/maintenance 15 %.

| Option | Score rationale | Rank |
|---|---|---|
| A | strongest on integration/stability/licence; codec gap remains for exotic audio and some containers | 1 |
| B | closes codec gaps only where A fails; significant complexity; acceptable as a **phase-2 decision after device evidence** | 2 |
| C | strongest codec coverage; licence uncertainty (GPL build risk), NDK build, more battery/memory, replaces the engine we test best | 3 |
| D | strong coverage but EAP 4.0 artefact, large APK, LGPL compliance overhead, GPL app code to avoid | 4 |

## 5. Recommendation

1. Ship 4.0 on **Option A** with a *measured* codec-gap list produced on real
   devices (SMF/audio codecs, 10-bit HEVC, AV1, exotic containers).
2. Only if that list proves a hard user-facing gap, add **one** secondary engine
   behind a `PlaybackBackend` interface (Option B), with:
   - a build that is LGPL-compatible (no GPL flags), or explicit user approval
     for GPL;
   - lazy loading so the primary path keeps current battery/memory figures;
   - a preference to disable it.
3. Do not adopt C or D as the primary engine: it would discard the verified
   Media3 integration, the test suite and the low-power hardware path.

## 6. Open questions for device testing

- Which audio codecs (AC-3/E-AC-3/DTS) fail on the target devices?
- Does 10-bit HEVC play in hardware on the 2020+ devices?
- What is the real seek latency and battery drain difference per engine?
- Do vendor MediaCodec quirks require a fallback for HEVC in software?
