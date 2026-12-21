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
`OMX.google.*` software decoders.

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

Additional baseline/non-defect observations: H.264/HEVC/VP9/AV1/MKV played on
both devices; broken/truncated files reached error UI; direct MP4, HLS with
query token, DASH and 404-redaction worked; extensionless HLS showed clean
“Stream unavailable” (documented limitation, UI promise is HLS `.m3u8`).

## 3. Final signed 3.5.2 R8 build — regression matrix

The final signed release APK was installed on both devices and exercised with
the 29-case automated matrix (raw logs/JSON preserved). After the raw
runs, timing-sensitive cases that missed an auto-hiding control or read a 12 s
clip before it reached `ENDED` were re-run with deterministic paused/ENDED
waits; those rechecks are in `recheck-android11.json` and
`recheck-android16-completed.json`.

### Case groups (29 cases per OS)

1. **Codecs / containers (7):** H.264/AAC MP4, HEVC/AAC MP4, VP9/Opus WebM,
   AV1/Opus MP4, portrait H.264, rotation metadata, MKV 2 audio + SRT.
2. **Audio (1):** audio-track sheet lists English 440 Hz + Hindi 880 Hz; select
   Hindi; header/selection updates.
3. **Subtitles (4):** embedded English SDH above deck; Off then load external
   `.srt`; external `.vtt`; external `.ass`.
4. **Controls (3):** seek bar to 50%, ±10 s forward/rewind (0.5 → 0.5833 → 0.5);
   aspect Fit→Crop; orientation Auto/Landscape→Portrait→Auto (rot 1→0→1);
   speed 1.5× meta label.
5. **Queue (1):** Next then Previous (Android 16 raw: 5→6→5; Android 11 recheck:
   6→7→6, `long_120s.mp4 → multitrack.mkv → long_120s.mp4`).
6. **Restore (2):** paused position clock/seek bar after process death
   (Android 11 saved 1904 ms → clock 00:01/frac 0.0164; Android 16 saved
   7866 ms → clock 00:07/frac 0.0656; Play advances forward); restored external
   VTT selected and displayed.
7. **History (1):** completed 12 s video keeps Watched marker, replays from
   `00:00` (Android 11 passed raw; Android 16 targeted recheck:
   ended `00:12`, Watched badge, replay `00:00`, frac 0.0279).
8. **Errors (2):** broken file → “Cannot play this video” + Retry/Close;
   truncated real MP4 → same error UI, no hang/crash.
9. **Network (5):** direct MP4, HLS `.m3u8?token=…`, DASH `.mpd`, 404 with token
   redaction (no token shown), extensionless HLS clean error (no token shown).
10. **Features (3):** screenshot saved to `Pictures/SK Player Captures`; lock
    screen survives Back and unlocks; manual PiP enters pinned stack.

### Results

| Build / OS | Raw automated | Rechecks | Effective |
|---|---|---|---|
| Android 11, signed 3.5.2 (27), R8 | 26 / 29 (3 script-timing misses: Off→external, queue control auto-hide, PiP menu auto-hide) | 3 / 3 PASS (`recheck-android11.json`) | **29 / 29 PASS** |
| Android 16, signed 3.5.2 (27), R8 | 28 / 29 (completed-replay check read 12 s clip before `ENDED` at 13 s) | 1 / 1 PASS (`recheck-android16-completed.json`, repeated twice) | **29 / 29 PASS** |

Raw logs/JSON: `device-audit-android11-raw.log`, `device-audit-android11.json`,
`device-audit-android16-raw.log`, `device-audit-android16.json`,
`recheck-android11.json`, `recheck-android16-completed.json`.
No `VerifyError` or fatal crash occurred on the final R8 build.

Visual verification of after screenshots (`evidence/after/`): embedded SRT,
external VTT and external ASS captions are fully readable above the transport
deck on both OS; restored paused clock matches frame; restored external VTT
persists; error UI is readable.

## 4. Instrumentation, upgrade and build verification

| Check | Result | Evidence |
|---|---|---|
| JVM unit tests (`testDebugUnitTest`) | **176 / 176 PASS**, 0 failures, 0 skipped (170 baseline + 6 `SubtitleMimeTest`) | `build-debug-final-source.log`, `build-debug-regression.log` |
| Lint (`lintDebug`) | **0 errors, 22 warnings** (same deprecated API set as baseline) | `build-debug-final-source.log`, lint XML |
| Debug + androidTest build | BUILD SUCCESSFUL | `build-debug-final-source.log` |
| Signed R8 release APK + AAB build | BUILD SUCCESSFUL (17m20s); APK 2,500,567 B; AAB 5,479,104 B | `build-release-r8.log` |
| Instrumentation `NetworkStreamScreenTest` | **2/2 PASS Android 11**, **2/2 PASS Android 16** | `instrumentation.log` |
| Upgrade 3.5.1 (26) → 3.5.2 (27), in place, same upload key | **PASS both OS**: install update, version 27/3.5.2, permissions/preferences preserved, saved session restored | `upgrade-results.json`, `upgrade-check.log` |
| AAB validation | `bundletool validate` exit 0; `com.skplayer.app`, `versionCode=27`, `versionName=3.5.2`; signer matches 3.5.1 upload cert | command output recorded in change report |
| APK signing/alignment | `apksigner`: v2/v3 verified; `zipalign -c -P 16 -v 4`: successful; signer matches 3.5.1 upload cert | command output recorded in change report |
| R8 compatibility | default full R8 caused `VerifyError` in Compose `PlayerScreenKt.PlayerScreen` on both OS; conservative keep rules (`com.skplayer.app.**`, `PlayerView`) eliminated it; full R8 device regression passes | `app/proguard-rules.pro`, change report §5 |
| Upload key | `CN=SK Player Upload`, cert SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`, identical to 3.5.1; no key created/rotated/printed | `apksigner`, `keytool` outputs |

## 5. Artifacts

From `artifacts/3.5.2/SHA256SUMS.txt`:

```
21d03f5009c34db2019b8b44704b6cf6ee0353a759750aa745f114b4e05fc181  SK-Player-3.5.2-release.aab
21962cc2e305f64630b9480f4652f714dd2c220becf166824f2eb2cf9611a684  SK-Player-3.5.2-release.apk
1c7c85073af5c92d56e7028935c50f6be4961324fec377df477dde7eae35207b  SK-Player-3.5.2-debug.apk
fabc4a6cd700c09606f99874048a7238893c9b302ddbea8d10f80b1f6207e93c  SK-Player-3.5.2-androidTest.apk
b23dea5fe65458842956ff2f1731a34ce09b4d43343a90832dd68f1517293d88  mapping.txt.gz
```

## 6. Isolation and publication state

- `/home/ubuntu/SK-4.2` (`develop/4.2`) and `/home/ubuntu/SK`
  (`feat/4.1-monetization`) were not modified by this task; no 4.1/4.2 refs were
  changed or pushed.
- No upload, rollout or Play Console change was performed. Owner approval is
  required before Play closed-testing upload.
- GitHub pre-release asset (if published for owner download) is a distribution
  convenience only; it is not a Google Play publication.
