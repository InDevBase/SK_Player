# SK PLAYER — OPEN SOURCE REUSE AUDIT

Purpose: decide which open-source components SK Player 4.0 may reuse, without
introducing incompatible licensing, unmaintained dependencies or silent security
risk. Repository facts below were fetched on **2026-12-01** from the GitHub REST
API and Maven Central; revisions are the latest commit on the default branch at
that moment.

No repository was cloned, and no third-party code, assets or scripts were
executed during this audit.

## 1. Candidates

| # | Component | Repository / artefact | Revision | Licence | Maintained | Archived | Role |
|---|---|---|---|---|---|---|---|
| C1 | AndroidX Media3 | `androidx/media` | `8c6678b657ed` (2026-09-08) | Apache-2.0 | yes | no | playback engine, HLS/DASH/RTSP, subtitles |
| C2 | Just Player | `moneytoo/Player` | `87e148a0b8f2` (2026-11-29) | Unlicense | yes | no | reference for Media3 player UX/architecture |
| C3 | mpv-android | `mpv-android/mpv-android` | `1d3d90ab7c4f` (2026-11-29) | repo metadata: MIT; bundled libmpv binaries carry their own licence | yes | no | full-featured alternative engine |
| C4 | libmpv | part of `mpv-player/mpv` | n/a (not fetched) | LGPL-2.1-or-later **only** when built without GPL-only features; GPLv2+ otherwise | yes | no | native engine behind mpv-android |
| C5 | libVLC | `videolan/vlc-android`, Maven `org.videolan.android:libvlc-all` | `5a0b0f660903` (2026-11-30) | libVLC core LGPL-2.1+; the VLC Android **app** is GPL-2.0 | yes | no | alternative engine with wide codec coverage |
| C6 | FFmpeg | `FFmpeg/FFmpeg` | n/a (not fetched) | LGPL-2.1+ or GPLv2+ depending on build flags | yes | no | decoder library, not an Android player |
| C7 | FFmpegKit | `arthenica/ffmpeg-kit` | `97760a313494` (2026-07-02) | LGPL-3.0 (project) | **no — retired** | **yes** | former FFmpeg packaging for Android/iOS |
| C8 | libass | `libass/libass` | `841c52561c39` (2026-11-21) | ISC | yes | no | ASS/SSA subtitle rendering |
| C9 | libass-android | no upstream repository with that name | — | — | — | — | would have to be built from C8 with the NDK |

## 2. Adoption decisions

| Component | Decision | Rationale |
|---|---|---|
| C1 Media3 | **ADOPT (already in use, 1.4.1 pinned)** | Apache-2.0, official AndroidX, hardware decode, HLS/DASH/RTSP, lifecycle integration, best long-term support. |
| C2 Just Player | **REFERENCE ONLY (no code copied)** | Unlicense would permit reuse, but it is a complete player app; copying it would replace SK's architecture. Its Media3 patterns (player service, PiP, decoder selection) are useful reading. |
| C3/C4 mpv + libmpv | **EVALUATE as secondary engine (not adopted yet)** | GPL risk depends entirely on how libmpv is built. Only acceptable as a **separate optional module** with an LGPL-only build (no `--enable-gpl`). Needs device benchmarks before adoption. |
| C5 libVLC | **EVALUATE as secondary engine (not adopted yet)** | LGPL core allows dynamic linking, but `libvlc-all` 4.0 is currently **EAP** (`4.0.0-eap20`); stable 3.x AARs are older. APK grows by ~20–30 MB per ABI and its build/licence surface is larger. |
| C6 FFmpeg | **NOT ADOPTED directly** | Static LGPL builds on Android require relinkable object files or dynamic linking. A custom FFmpeg build is a major maintenance project. |
| C7 FFmpegKit | **REJECT** | Repository is **archived/retired**; depending on it would be an unmaintained supply-chain risk. |
| C8 libass | **ADOPT for 4.0 subtitle phase** | ISC licence, small, the reference ASS/SSA renderer. Build via NDK (16 KB page-size aligned) and call through JNI; no GPL dependency. |
| C9 | **DO NOT USE the name as a dependency** | There is no official `libass-android` upstream; any binary claiming that name is third-party and must be reviewed before use. Build from C8. |

## 3. Integration notes per adopted component

### Media3 (C1)

- Already pinned at `1.4.1`; 4.0 evaluates a controlled upgrade with regression
  playback tests. Media3's `Transformer`/`Effect` modules are Apache-2.0 and can
  later provide clipping and equalizer audio processors.
- Media3 has no built-in ASS styling; it renders SRT/VTT/SSA via `SubtitleView`.
  Advanced ASS styling is the reason to add libass.

### libass (C8)

- Licence ISC → compatible with the existing Apache-2.0 project, no reciprocal
  obligation.
- Build: CMake + NDK per ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`), with
  FreeType2 + HarfBuzz + FriBidi (all permissive: FTL/GPLv2-with-FTL-exception,
  MIT, LGPL-2.1+ respectively). **HarfBuzz and FriBidi licences must be reviewed
  before shipping binaries** — recorded as an open item, not assumed.
- APK impact: roughly 1.5–3 MB per ABI for the libraries plus fonts.

### Secondary engine gate (mpv / libVLC)

Before any secondary engine is adopted, the project must demonstrate, on real
devices, that Media3 fails a required codec/container that the candidate plays
and that the candidate's licence position is acceptable. No engine is added on
speculation.

## 4. Security review of candidates

| Risk | Assessment |
|---|---|
| Unmaintained dependency (FFmpegKit) | Rejected; archived upstream |
| Native code attack surface (mpv/VLC/libass/FFmpeg) | Large C/C++ parsers; must be updated with upstream security releases and fuzzed inputs; only added if a concrete user benefit exists |
| Build scripts from third parties | Never executed unreviewed; any adopted build recipe is rewritten and pinned in-repo |
| Transitive Maven dependencies | Enumerated for current deps (docs/SECURITY_AUDIT.md §6); new ones reviewed per PR |
| Branding/assets | No MX Player, VLC or mpv branding/artwork is copied; SK Player keeps original identity |

## 5. Outcome

- **Adopted now:** Media3 (existing); nothing new is added to
  the 3.5 stability build.
- **Adopted for 4.0 (planned):** libass for ASS subtitles; Media3 extensions for
  codec gaps where the device supports them.
- **Evaluated, not adopted:** mpv/libmpv, libVLC, direct FFmpeg.
- **Rejected:** FFmpegKit (retired).
