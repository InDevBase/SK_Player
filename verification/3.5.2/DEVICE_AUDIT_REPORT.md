# SK Player 3.5.2 — Device Audit and Final Test Report

Date: 2026-12-21
Release: **3.5.2** (`versionCode 27`), `com.skplayer.app`
Baseline: `release/3.5.1-playstore` at `b9f21a255ceb4896ea740e65eb39c9be693e3ff5` (app source identical to tag `v3.5.1-signed-rc` `688609d`; baseline APK `artifacts/3.5.1/SK-Player-3.5.1-release.apk`, versionCode 26 / versionName 3.5.1, SHA-256 `967eae573dca8e569af17cf442a2118c5faa57e9bec53389b95d20b61572259f`)
Branch/worktree: `release/3.5.2-maintenance` in `/home/ubuntu/SK-3.5.2`
Status: **verified candidate prepared; not uploaded to Google Play; owner approval pending**

## 1. Test devices and real media

| Device | OS | API | Model | Root |
|---|---|---|---|---|
| `localhost:5555` | Android 11 | 30 | `redroid11_arm64` 1080×1920 420 dpi | userdebug |
| `localhost:5556` | Android 16 | 36 | `redroid16_arm64` 1080×1920 420 dpi | userdebug |

Android 16 required the host `ashmem_linux` module built from redroid-modules
PR #23 (kernel 7.0 compatibility) so `/dev/ashmem` exists; this was environment
setup only. Both devices use real Android media pipeline / SurfaceFlinger and
`OMX.google.*` software decoders on the host's 4 KB kernel (`getconf PAGESIZE` =
4096). No 16 KB kernel device or physical phone was available.

Fixtures were generated locally with ffmpeg 6.1.1 (no downloaded/copyrighted
media) and pushed/indexed on both devices; full hashes are in
`media-fixtures.sha256.txt`. Summary:

- `h264_aac_short.mp4` — 640×360, 12 s H.264 High + AAC stereo
- `long_120s.mp4` — 480×270, 120 s H.264 + AAC
- `portrait_14s.mp4` — 360×640, 14 s portrait H.264 + AAC
- `multitrack.mkv` — 640×360, 25 s, H.264 + 2 AAC tracks (English 440 Hz / Hindi 880 Hz) + embedded SRT
- `hevc_aac.mp4` — 640×360, 10 s HEVC + AAC
- `vp9_opus.webm` — 640×360, 10 s VP9 + Opus
- `av1_opus.mp4` — 320×180, 6 s AV1 + Opus
- `rotated_meta.mp4` — 640×360 with 90° display matrix
- `external.srt`, `external.vtt`, `external.ass` — same 3 cues (0.5–4 s, 4.5–8.5 s, 9–14 s)
- `broken.mp4` (invalid payload), `truncated_real.mp4` (first 20 KB of valid MP4)

Network fixtures were served by a local Range-supporting HTTP server port-forwarded
to each device: direct MP4, HLS `.m3u8` (including `?token=…`), DASH `.mpd`,
404 URL with token, and an extensionless HLS limitation case.

## 2. Baseline defect reproduction (3.5.1 release APK)

Four genuine playback defects were reproduced on both Android 11 and Android 16
before code changes. Before screenshots are in `evidence/before/`:

| ID | Reproducer | Evidence |
|---|---|---|
| 352-01 | External `.vtt`/`.ass` selected from DocumentsUI/Downloads showed no captions (MIME fell back to SubRip because Downloads URI is `msf:NN` + `application/octet-stream`) | `before/ext-vtt-11.png`, `before/ext-vtt2-16.png` |
| 352-02 | On `multitrack.mkv`: Subtitles → Off → Load subtitle file → `external.srt`: header “On”, no checked track, no caption | `before/D2-ext-after-off-11.png`, `before/D2-sheet-11.png`, `before/ext-after-off-seek16.png`, `before/ext-after-off-sheet16.png` |
| 352-03 | Paused session killed/reopened: frame at restored position but clock/seek bar at `00:00`/0 | `before/cold-restore-paused-5555.png`, `before/cold-restore-paused-5556.png` |
| 352-04 | Subtitles hidden behind transport deck/play button when controls visible (also VTT/ASS cues with explicit line positions ignoring `bottomPaddingFraction`) | `before/D4-controls-visible-11.png`, `before/D4-controls-visible-16.png` (hidden controls readable: `before/D4-controls-hidden-*`) |

## 3. Final signed 3.5.2 R8 build — regression matrix

The final signed release APK (R8 9.5.29, narrow PlayerView-only keep rule,
valid manifest/resources produced with AGP 9.5.3's matching aapt2) was installed
on both devices and exercised with the 29-case automated playback matrix
(`final_audit_v2.py` deterministic waits for controls/sheets/completed replay;
real ffmpeg media and local HTTP server).

### Case groups (29 cases per OS)

1. **Codecs / containers (7):** H.264/AAC MP4, HEVC/AAC MP4, VP9/Opus WebM,
   AV1/Opus MP4, portrait H.264, rotation metadata, MKV 2 audio + SRT.
2. **Audio (1):** audio-track sheet lists English 440 Hz + Hindi 880 Hz; select
   Hindi; header/selection updates.
3. **Subtitles (4):** embedded English SDH above deck; Off then load external
   `.srt`; external `.vtt`; external `.ass`.
4. **Controls (3):** seek bar to 50%, ±10 s forward/rewind; aspect Fit→Crop;
   orientation Auto/Landscape→Portrait→Auto; speed 1.5× meta label.
5. **Queue (1):** Next then Previous with queue index restored.
6. **Restore (2):** paused position clock/seek bar after process death; Play
   advances; restored external VTT selected/displayed.
7. **History (1):** completed 12 s video keeps Watched marker and replays from
   start.
8. **Errors (2):** broken file → “Cannot play this video” + Retry/Close;
   truncated real MP4 → same error UI, no hang/crash.
9. **Network (5):** direct MP4, HLS `.m3u8?token=…`, DASH `.mpd`, 404 with token
   redaction, extensionless HLS clean error with token redaction.
10. **Features (3):** screenshot saved to `Pictures/SK Player Captures`; lock
    screen survives Back and unlocks; manual PiP enters pinned stack.

### Results

| Build / OS | Raw automated | Rechecks | Effective |
|---|---|---|---|
| Android 11, signed 3.5.2 (27), R8 9.5.29 | **26 / 29** | 3/3 PASS | **29 / 29 PASS** |
| Android 16, signed 3.5.2 (27), R8 9.5.29 | **29 / 29** | 0 (none needed) | **29 / 29 PASS** |

Raw logs/JSON: `device-audit-android11-raw.log`, `device-audit-android11.json`,
`device-audit-android16-raw.log`, `device-audit-android16.json`; any timing-
sensitive rechecks are in `recheck-*.json` files. No `VerifyError` or fatal crash
occurred on the final R8 build.

Visual verification of after screenshots (`evidence/after/`): embedded SRT,
external VTT and external ASS captions are fully readable above the transport
deck on both OS; restored paused clock matches frame; restored external VTT
persists; error UI is readable.

## 4. Instrumentation, upgrade, edge-to-edge and build verification

| Check | Result | Evidence |
|---|---|---|
| JVM unit tests (`testDebugUnitTest`) | **176 / 176 PASS**, 0 failures, 0 skipped | `build-clean-final.log` |
| Lint (`lintDebug`) | **0 errors, 2 warnings** (AndroidGradlePluginVersion, OldTargetApi); compiler warnings 0 | `build-clean-final.log`, `lint-results-debug.txt` |
| Debug + androidTest + clean signed R8 release APK + AAB build | **BUILD SUCCESSFUL** in clean build | `build-clean-final.log` |
| Release APK / AAB | APK 2,661,958 B (`c5a71856313e81ac52085188060711b358fbfc3900d979bc683617a4b857906c`), AAB 6,267,221 B (`1303585539200760dcc854417fcfb330ce10a9341c11feef7f441024950a0a6e`) | `artifacts/3.5.2/SHA256SUMS.txt` |
| Instrumentation `NetworkStreamScreenTest` | **2/2 PASS Android 11**, **2/2 PASS Android 16** (Compose v2 test rule) | `instrumentation.log` |
| Upgrade 3.5.1 (26) → 3.5.2 (27), in place, same upload key | **PASS both OS**: install update, version 27/3.5.2, permissions/preferences preserved, saved session restored | `upgrade-results.json`, `upgrade-check.log` |
| Edge-to-edge & inset audit | Android 11 **5/5**, Android 16 **6/6** checks pass (Permission, Library, Settings sheet, Network, Player controls, Android 16 large-screen resize smoke test) | `edge-audit-*.json`, `edge-evidence/` |
| AAB validation | `bundletool validate` exit 0; `com.skplayer.app`, `versionCode=27`, `versionName=3.5.2`; signer matches 3.5.1 upload cert | `compliance/after_metrics.json` |
| APK signing/alignment | `apksigner`: v2/v3 verified; `zipalign -c -P 16 -v 4`: successful; signer matches 3.5.1 upload cert | `compliance/after_metrics.json` |
| 16 KB page checks | all 4 ABI copies of `libandroidx.graphics.path.so`: ELF `LOAD` alignment `0x4000`; AAB `PAGE_ALIGNMENT_16K` | `compliance/after_metrics.json` |
| R8 compatibility / metadata | R8 9.5.29, full mode; `r8.json`: noObfuscation 1.76 %, noOptimization 2.58 %, noShrinking 1.84 %; mapping 170/171 app classes renamed; app-package keep rule absent; PlayerView rule keeps 1 class/3 constructors; Configuration Analyzer report generated | `compliance/after_metrics.json`, `COMPLIANCE_MODERNIZATION_AUDIT.md` |
| Upload key | `CN=SK Player Upload`, cert SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`, identical to 3.5.1; no key created/rotated/printed | `apksigner`, `keytool` outputs |

## 5. Artifacts

From `artifacts/3.5.2/SHA256SUMS.txt`:

```
1303585539200760dcc854417fcfb330ce10a9341c11feef7f441024950a0a6e  SK-Player-3.5.2-release.aab
c5a71856313e81ac52085188060711b358fbfc3900d979bc683617a4b857906c  SK-Player-3.5.2-release.apk
c690a8bce82d2fa1061ab2adc39aab40244de6fc2cb14e765524d0a939b334f7  SK-Player-3.5.2-debug.apk
ab613e84eec9a481eed63b6dd87431008d777c6f31ba8885cc1b89f84515e5ca  SK-Player-3.5.2-androidTest.apk
3b55b383f3cb9a8cfb1a1dd0b05889746d37dc9db1d5dc4d23e8b165745f48e1  mapping.txt.gz
```

## 6. Isolation and publication state

- `/home/ubuntu/SK-4.2` (`develop/4.2`, HEAD `532058e`) and `/home/ubuntu/SK`
  (`feat/4.1-monetization`, HEAD `65ad6aa`) were not modified by this task; no
  4.1/4.2 refs were changed or pushed.
- No upload, rollout or Play Console change was performed. Owner approval is
  required before Play closed-testing upload.
- GitHub pre-release asset (if published for owner download) is a distribution
  convenience only; it is not a Google Play publication.
