# Open-source codec and subtitle capability research (4.2 hardening)

Date: 2026-12-24
Decision: **Do not add a new native dependency in this checkpoint.** The measured gaps are
primarily Emuly emulator/hardware limits, not missing parsers in the app. Keep the documented
Media3 + platform MediaCodec stack and record the licensed options for a future owner decision.

## Measured gaps that motivated the research

- H.264 / HEVC (8-bit) / VP9 / AV1 (software `c2.android.av1-dav1d.decoder`) decode in MP4/WebM/MKV.
- HDR10 HEVC Main10 (10-bit, `smpte2084`/`bt2020`) fails on Emuly's decoder; the emulator display
  reports `supportedHdrTypes=[]` and `supportedColorModes=[0]`. This is an emulator capability
  limit, not a missing app parser; no app claim of HDR output is made.
- 4K H.264 decodes at 3840×2160 but sustains visible frame drops/audio underruns on Emuly while
  remaining playable. The 720×1440/60 Hz emulator display and emulated codec are the bottleneck.
- SRT/WebVTT and embedded MKV subtitle tracks render; multi-audio selects tracks; audio/subtitle
  rescue paths recover. Complex ASS/SSA styling and missing platform decoders would require a
  native extension, not a UI change.

## Candidate solutions and verified licenses

All license files were fetched from the upstream project repositories on 2026-12-24 and hashed
locally (full files are not vendored). No candidate was added to the APK.

| Capability | Candidate | License (verified upstream file) | Integration / risk assessment |
|---|---|---|---|
| Video/audio codecs missing from platform (e.g., additional HEVC profiles, containers) | **FFmpeg** (`FFmpeg/FFmpeg`, HEAD `38cef8716c56` at research time) | `LICENSE.md`: most files LGPL-2.1+; GPL-2.0+ if built with `--enable-gpl`; some codecs/optimisations are GPL | Proven decoder set, but native libraries per ABI add ~10–30 MB and LGPL/GPL compliance, build and patent review. Media3 has an FFmpeg decoder extension path; would need a separate owner decision. License file sha256 `e6dc72d5665a1ebd…` |
| AV1 software decode | **dav1d** (`videolan/dav1d`, HEAD `5d6387559f48`) | BSD-2-Clause (`COPYING`, sha256 `dd92c3c2247c5651…`) | Already effectively available through Android's `c2.android.av1-dav1d.decoder` on Emuly; no new dependency needed. |
| VP8/VP9 | **libvpx** (`webmproject/libvpx`, HEAD `58d53b38c782`) | BSD-3-Clause (`LICENSE`, sha256 `8267348d5af1262c…`) | Android platform decoder already played VP9 WebM; no new dependency needed. |
| Alternative full media engine | **VLC / libVLC** (`videolan/vlc`) | VLC app `COPYING` is GPL-2.0 (sha256 `8177f97513213526…`); libVLC core is offered under LGPL-2.1+ | Mature container/codec coverage, but large native ABI footprint and licensing/redistribution review; not justified while Media3 works. |
| Rich ASS/SSA subtitles, fonts, styling | **libass** (`libass/libass`, HEAD `cd8fce77b7d7`) | ISC (`COPYING`, sha256 `f7e30699d0279835…`); optional FreeType (FTL/GPL-2.0, `FTL.TXT` sha256 `5a5ee54c5001bbad…`) and HarfBuzz (Old MIT, sha256 `4bd8beed1fd1783d…`) | Best-proven solution for full ASS styling/fonts; requires JNI + font config + native ABI size. Current SRT/WebVTT/MKV text paths already work; defer unless rich ASS becomes a required feature. |
| Subtitles (SRT/WebVTT/embedded text) | Existing **Media3 1.4.1** (Apache-2.0) | Already in dependency tree, no new license | Handles SRT/WebVTT, embedded text tracks, multi-audio, DASH/HLS/MP4/MKV/WebM; all tested paths use this stack. |

## Recommendation

1. Keep the current Media3 1.4.1 + platform MediaCodec implementation; do not bundle FFmpeg,
   libass or libVLC merely to compensate for Emuly's missing HDR/main10 decoder or 4K performance.
2. If owner later prioritises **full ASS/SSA styling**, evaluate `libass` (ISC) plus FreeType/HarfBuzz
   as an isolated native module with license notices and ABI size measured; it does not solve
   missing video decoding.
3. If owner later prioritises **codec coverage beyond platform decoders**, evaluate the Media3
   FFmpeg decoder extension or libVLC only after legal review of LGPL/GPL obligations and APK ABI
   growth; record the chosen build flags and source hashes in this file.

## Sources checked

- https://github.com/FFmpeg/FFmpeg (LICENSE.md, HEAD 38cef8716c56)
- https://github.com/videolan/dav1d (COPYING, HEAD 5d6387559f48)
- https://github.com/webmproject/libvpx (LICENSE, HEAD 58d53b38c782)
- https://github.com/libass/libass (COPYING, HEAD cd8fce77b7d7)
- https://github.com/freetype/freetype (docs/FTL.TXT)
- https://github.com/harfbuzz/harfbuzz (COPYING)
- https://github.com/videolan/vlc (COPYING)
- Local Media3 1.4.1 dependency in Gradle cache (Apache-2.0).
