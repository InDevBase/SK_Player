# SK Player 4.2 — Advanced Media Compatibility & Performance Hardening

Date: 2026-12-24
Branch: `develop/4.2` (based on `8b0864d`)
Device under test: Emuly cloud phone `phone-vivid-whale`, Android 16, x86_64, 720×1440 @ 60 Hz.
Display capabilities from `dumpsys display`: `supportedHdrTypes=[]`, `supportedColorModes=[0]`
(no HDR display support). Raw capture: `research/4.2-evidence/compat/device-capabilities.txt`.

## 1. Compatibility matrix (Emuly, real Player4Activity)

Raw: `research/4.2-evidence/compat/matrix.{json,tsv,log}`, screenshots `compat/screens/*.png`,
recording `compat/emuly-compat-recording.mp4`.

| Fixture | Result | Decoder | Observed |
|---|---|---|---|
| H.264 720p MP4 | PASS | `c2.goldfish.h264.decoder` HW | 1280×720, frames advanced, seek OK |
| H.264 1080p MP4 | PASS | `c2.goldfish.h264.decoder` HW | 1920×1080, frames advanced, seek OK |
| H.264 4K MP4 | FAIL (seek probe) | `c2.goldfish.h264.decoder` HW | 3840×2160 decoded, heavy drops/underruns; seek/responsiveness failed on emulator (see 4K below) |
| HEVC 1080p MP4 | PASS | `c2.goldfish.hevc.decoder` HW | 1920×1080, frames advanced, seek OK |
| VP9 720p WebM | PASS | `c2.goldfish.vp9.decoder` HW | 1280×720, frames advanced, seek OK |
| AV1 720p WebM | PASS | `c2.android.av1-dav1d.decoder` SW | 1280×720, software decode; 27 drops under load, seek OK |
| H.264 MKV | PASS | `c2.goldfish.h264.decoder` HW | 1280×720, frames advanced, seek OK |
| HEVC Main10 HDR10 720p MP4 | FAIL | `c2.goldfish.hevc.decoder` HW | 10-bit HDR unsupported by Emuly decoder; app shows sanitized “could not decode … software decoder” and `sbRescue=failed` |
| H.264 MKV multi-audio + 3 subtitles | PASS | `c2.goldfish.h264.decoder` HW | `audio=2`, subtitle tracks present, seek OK |
| H.264 1080p 12 Mbps MP4 | PASS | `c2.goldfish.h264.decoder` HW | 1920×1080, frames advanced, seek OK |

### 4K findings (emulator limitation, not app crash)
Raw: `compat/4k.json`, `compat/4k25.json`.
- The emulator's H.264 decoder and app both accept 3840×2160 (`sbVid=3840x2160`, no `err`).
- A 25 s 4K/7.5 Mbps clip played continuously on both network and local (`playing=true`), but
  rendered only ~13–18 fps with 58–123 dropped frames and 9–15 audio-output underruns; a
  12 s high-bitrate 4K clip showed 25–51 drops and 3–8 underruns.
- The emulated 720×1440/60 Hz display and emulated 4K decoder cannot sustain 24 fps 4K. No
  application error/crash was observed; do not claim 4K as smooth on this emulator.

### HDR finding (emulator limitation)
- The clip carries HEVC Main10, `smpte2084` / `bt2020` metadata (`sbColor=6,6,10`), and the app
  surfaces an actionable failure after bounded rescue retry. Emuly's decoder has no usable
  10-bit HEVC path and its display has `supportedHdrTypes=[]`; this is not an app parser failure.
  The app makes no HDR-output claim on this device.

## 2. Feature checks

Raw: `research/4.2-evidence/compat/features.{json,log}`, screenshots `compat/screens/`.
- **Multi-audio**: audio dialog shows English AAC and Spanish AAC; selecting Spanish keeps
  playback running (`playing=true`, audio active).
- **Subtitles**: embedded English/Spanish SRT plus WebVTT indexed; selecting English and seeking
  to 0 renders “SK Player subtitle line one” on screen (verified screenshot).
- **PiP**: `cmd:pip` enters PiP (`pinned=true` in activity state) while playback continues.
- **Background playback**: after notification permission is granted (Android 13+ test setup),
  `bg:on` creates/foregrounds `Player4NotificationService` (`owner=process`), HOME keeps
  `playing=true` and position advances; no unrelated apps were touched.
- **Decoder fallback**: debug-only decoder-init fault stops/re-prepares via rescue; decoder
  changes `c2.goldfish.h264.decoder` (hardware) → `c2.android.avc.decoder` (software) and
  playback recovers (`sbRec=1`, frames advancing).
- **Audio/subtitle rescue**: previous checkpoint's fault injection remains PASS; this build
  preserves the same path (see `hardening/emuly-fault-injection.*`).

## 3. High-bitrate benchmarks (1080p, ~12.2 Mbps)

Harness: `harness/b2_highbitrate_bench.py`; raw `research/4.2-evidence/bench/highbitrate.{json,tsv,log}`.
Each run samples 1 s state; valid runs recorded after a clean start (history cleared).

| Run | TTFP | Measured fps | Drops | Underruns | Rebuffers | PSS avg | CPU avg (1-core%) | Buffer avg | A/V drift avg / max |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| local 1 | 7.67 s | 29.5 | 0 | 0 | 0 | 180,023 KB | 17.7% | 32.3 s | -45 / 135 ms |
| local 2 | 10.21 s | 30.1 | 0 | 0 | 0 | 181,132 KB | 17.4% | 31.4 s | -45 / 114 ms |
| network 1 | 9.64 s | 29.2 | 0 | 0 | 0 | 177,252 KB | 17.3% | 31.5 s | -39 / 346 ms |
| network 2 | 7.32 s | 29.4 | 0 | 0 | 0 | 177,330 KB | 17.6% | 32.0 s | -46 / 175 ms |

Both local and network playback sustained the 12 Mbps stream at the 30 fps source rate with no
drops/underruns/rebuffers; CPU was ~17% of one core, PSS ~177–181 MB. One earlier network launcher
attempt started paused at position 0 (`playing=false`); it was rejected from the benchmark set and
re-run cleanly, and the raw rejected sample is in the pre-run log.

### A/V synchronization measurement method
`Media3Backend` (debug builds) attaches `VideoFrameMetadataListener` and samples the actual
`AudioSink.getCurrentPositionUs` against each rendered frame's presentation timestamp. Emuly's
audio sink reports a fixed clock-origin offset (~1e12 µs), so the reported **drift** is the change
of `(audioClock − videoPts)` relative to the first measured frame; this is a real measured A/V
drift (not a fabricated 0), and is exposed as `sbSyncN/sbSyncAvgMs/sbSyncMaxMs`. Compat clips
showed ≤~180–280 ms drift except 4K/AV1 under heavy load. It is timestamp-based, not an
audio-capture/content-analysis comparison; this limitation is stated explicitly.

## 4. Pro-cache startup regression optimization

Root cause found: `CacheRoutingDataSourceFactory.createDataSource()` waited up to 700 ms for the
asynchronous `SimpleCache` even when opening a local file, delaying the first local load when Pro
was enabled. Fix: move the wait into `open()` and only await for HTTP(S) loads that can use the
cache; local files use the default upstream immediately. Cache initialization remains off the
main thread (G26-07).

Repeated startup benchmark (Emuly, 10 cold starts per config, `ClipOne` local; all playing):
- Normal: WaitTime median **2499.5 ms**, p95 2569 ms, PSS median 116,485 KB.
- Pro cache enabled: WaitTime median **2580.5 ms**, p95 2608 ms, PSS median 117,047 KB.
- Difference 81 ms (~3%) within API/emulator noise; the structural 700 ms local-start wait is
  removed. Raw: `research/4.2-evidence/hardening/startup-proopt-{normal,pro}.{json,tsv,log}`.

## 5. Open-source codec/subtitle research
See `docs/4.2/CODEC_SUBTITLE_OPENSOURCE_RESEARCH.md`: FFmpeg (LGPL-2.1+/GPL), dav1d (BSD-2),
libvpx (BSD-3), libass (ISC), FreeType (FTL/GPL), HarfBuzz (MIT), libVLC (GPL/LGPL). No new
dependency added; recorded for owner decision.

## 6. Audit and regression
Round 27 independent audit (`docs/4.2/audit/round-27-glm.md`, model `glm-5.3-flash`) found
8 issues (1 high, 2 medium, 5 low); all 8 were fixed and recorded in
`docs/4.2/AUDIT_FIX_HISTORY.md`. Regression: `./gradlew assemblePreview testPreviewUnitTest`
passed with **401 tests, 0 failures** (`research/4.2-evidence/stream-boost/jvm-tests.log`);
post-audit Emuly smoke verified playback/seek and sync re-baselining
(`compat/post_audit_smoke.txt`); Pro cache re-verified on local Android 16
(`hardening/pro-cache-local-routing.txt`). Final preview APK SHA-256:
`5802596a147b6399b3c0a0265f2dc2ad058c8131390bf3c24f0500c4a900f8c7`.

Transient fixture files hosted under `/var/www/sk-design-preview/media-test/` were removed after
testing (preview root remains unchanged); no stable branch or Play Store release was touched.
