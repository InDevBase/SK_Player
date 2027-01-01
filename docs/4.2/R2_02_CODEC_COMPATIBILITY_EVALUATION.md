# SK Player 4.2 — `R2-02` AC-3 / E-AC-3 Audio Compatibility & Legal Software-Decoder Evaluation

**Date:** 2027-01-01  
**Branch:** `design/4.2-ux-sprint`  
**Commit:** `067d74a1805a9f40873bcb7e4e1febfa1577e9af`  
**Related QA Cases:** `R2-T067` (`R2QA-HEVC-AC3.mkv`), `R2-T068` (`R2QA-4K-HEVC-EAC3.mkv`)

---

## 1. Root Cause Confirmed on Both Supplied MKV Fixtures

Both Kobiton reproduction fixtures were verified locally with `ffprobe` and live on Android 11 (`com.skplayer.app.preview`):

| Fixture | Video | Audio Stream | Container Track Discovery | Device Built-in Decoder |
|---|---|---|---|---|
| `R2QA-HEVC-AC3.mkv` | 1080p HEVC (`1920x1080`) | Stream #0:1 `ac3` (`audio/ac3`), mono, 48 kHz, lang=`eng` | Discovered by `MatroskaExtractor` (`tracks=audio=1`) | Absent on stock Android AOSP / Pixel 6 (`C.FORMAT_UNSUPPORTED_SUBTYPE`) |
| `R2QA-4K-HEVC-EAC3.mkv` | 4K HEVC (`3840x2160`) | Stream #0:1 `eac3` (`audio/eac3`), mono, 48 kHz, lang=`tam` | Discovered by `MatroskaExtractor` (`tracks=audio=1`) | Absent on stock Android AOSP / Pixel 6 (`C.FORMAT_UNSUPPORTED_SUBTYPE`) |

**Root Cause of the UI Bug (Fixed in `067d74a`):**
- `Player4State.refreshTracks()` previously executed `if (!group.isTrackSupported(i)) continue`, silently discarding valid container tracks whenever the device lacked a built-in `MediaCodec` decoder or HDMI/passthrough sink for `audio/ac3` or `audio/eac3`.
- That caused `AudioTrackDialog` to display *"No audio tracks in this clip"* and the top HUD chip to display *"AUD · OFF"*, misleading users into believing the file had no audio stream.

**Implemented Remediation (`067d74a`):**
1. `Player4State.refreshTracks()` preserves ALL discovered container audio and subtitle tracks, tagging each `TrackChoice` with `supported: Boolean` and `unsupportedReason: String?`.
2. `Player4MediaPolicy` maps Dolby/surround MIME types to explicit human labels (`AC-3 (Dolby Digital)`, `E-AC-3 (Dolby Digital Plus)`, `E-AC-3 JOC (Dolby Atmos)`, `DTS`, `DTS-HD`, `Dolby TrueHD`) and compact warning tags (`EN · AC3!`, `TA · EAC3!`).
3. `AudioTrackDialog` renders an amber compatibility notice banner explaining that the codec is not supported by the device's built-in decoders, lists every detected container track clearly marked *"Unsupported on this device"*, prevents selecting unplayable tracks or marking *"Disable audio"* checked when unsupported, and never reports *"No audio tracks in this clip"* when tracks exist.
4. Platform OEM AC-3 / E-AC-3 decoders (e.g., licensed Samsung Galaxy / TV / HDMI passthrough devices) continue to work automatically via Media3 `DefaultAudioSink` + `MediaCodecAudioRenderer` without any code changes or interference.

---

## 2. Software Decoder Fallback Evaluation (Technical, Legal & Security)

Why SK Player 4.2 does **not** silently bundle an unapproved FFmpeg `.so` library in this branch:

| Criterion | Media3 FFmpeg Extension (`media3-exoplayer-ffmpeg` / `libffmpegJNI.so`) | Jellyfin `media3-ffmpeg-decoder` (Prebuilt AAR) | Current Stock Media3 (`EXTENSION_RENDERER_MODE_OFF`) |
|---|---|---|---|
| **Google Maven distribution** | Not published on Google Maven (Google requires each app to compile from FFmpeg source after its own legal review) | Community Maven Central artifact (third-party binary `.so`) | Official Google Maven (`androidx.media3:media3-exoplayer:1.4.1`) |
| **Open-source license** | **LGPL v2.1+** (requires dynamic linking, full license notice, and corresponding FFmpeg source offer / relinking compliance) | **LGPL v2.1 / GPL** depending on build flags | **Apache 2.0** (zero copyleft obligations) |
| **Patent licensing (AC-3 vs E-AC-3)** | **AC-3** US patents expired March 2017; **E-AC-3 (Dolby Digital Plus)** patents remain commercially enforced by Dolby Laboratories for commercial/monetized Play Store apps | Same patent risk for E-AC-3 commercial distribution | Relies on OEM-licensed Android platform decoders & passthrough |
| **16 KB page-size gate (`tools/check_16kb.py`)** | Must be compiled from source with Android NDK r27+ (`-Wl,-z,max-page-size=16384`) for `arm64-v8a` & `x86_64` | Must audit every `.so` ELF `PT_LOAD` alignment (`0x4000`) | **PASS** (zero custom native `.so`; only `libandroidx.graphics.path.so`) |
| **Repo safety gate (`tools/check_no_experimental_native.py`)** | **BLOCKED by design** unless explicitly approved by owner & updated with license/security review | **BLOCKED by design** (untrusted third-party native binary) | **PASS** |
| **APK size & attack surface** | +4–8 MB per ABI; C/C++ memory-safety attack surface on untrusted media files | +4–8 MB per ABI; unverified binary provenance | 0 B overhead; Android MediaCodec sandboxed process |

---

## 3. Truthful Codec Support Statement & Owner Decision Path

- **Truthful claim today:** SK Player 4.2 discovers and displays AC-3 / E-AC-3 / DTS / TrueHD container tracks accurately on all devices, plays AC-3 / E-AC-3 wherever the Android device provides an OEM `MediaCodec` decoder or passthrough audio sink, and clearly informs the user when the device lacks a built-in decoder (never claiming decoding that did not happen).
- **Optional future path (requires explicit Owner Legal & Scope Approval):**
  1. **Option A — AC-3-only LGPL FFmpeg build (lowest patent risk):** Compile Media3's official `decoder_ffmpeg` module from pinned FFmpeg source with `--disable-everything --enable-decoder=ac3` (AC-3 patents expired 2017) using Android NDK r27+ with 16 KB ELF alignment, add LGPL v2.1 attribution + source-offer notice in Settings → About / Licenses, and wire `EXTENSION_RENDERER_MODE_ON` strictly as a fallback (`DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON` prefers platform HW first).
  2. **Option B — Full AC-3 + E-AC-3 commercial playback:** Requires owner legal review / Dolby Digital Plus licensing clearance before commercial Play Store distribution.
  3. **Option C — Keep zero-native Apache-2.0 posture (recommended for 4.2.0 release):** Ship the truthful track discovery + clear device-decoder compatibility messaging implemented in `067d74a` without delaying 4.2.0 or introducing LGPL / Dolby patent exposure.
