# SK PLAYER 3.5.2 — MAINTENANCE CHANGE REPORT

**Status: release candidate prepared; not published. Owner approval required.**
Date: 2026-12-21

## 1. Scope and baseline isolation

- Baseline: exact Google Play 3.5.1 release source, `release/3.5.1-playstore` at
  `b9f21a255ceb4896ea740e65eb39c9be693e3ff5` (tag `v3.5.1-signed-rc` = `688609d`;
  `b9f21a2` only adds the website distribution zip). The app sources are identical.
- Baseline signed APK verified: `artifacts/3.5.1/SK-Player-3.5.1-release.apk`
  SHA-256 `967eae573dca8e569af17cf442a2118c5faa57e9bec53389b95d20b61572259f`,
  `com.skplayer.app` versionCode 26 / versionName 3.5.1, upload-key certificate
  SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`.
- Worktree created for this release: `/home/ubuntu/SK-3.5.2` on branch
  `release/3.5.2-maintenance`.
- The ongoing 4.2 worktree `/home/ubuntu/SK-4.2` (`develop/4.2`) and the main
  working tree were not modified or interrupted. The 4.2 worktree received no
  writes from this maintenance task; its own working set continued independently
  (its tracked modified files match the pre-task snapshot; its generated
  `harness/__pycache__` is its own activity).

## 2. Tester feedback reviewed

- No Play Console credentials or closed-testing response export exist in this
  environment, so no new Play Console tester reports could be collected.
- Genuine feedback available in the repository was reviewed: the earlier
  real-device feedback recorded in GitHub issue #8 (gesture lag, brightness/volume
  coalescing, HUD isolation, safe-area layout) is already included in the 3.5.1
  baseline and was kept unchanged. Open repository issues #10/#11 are 4.x
  feature/architecture tracking items, not 3.5.1 playback defects.
- No tester feedback was invented or paraphrased as new evidence.

## 3. Audit environment and real media

Devices (real Android containers, ADB-accessible, playback rendered into real
SurfaceFlinger frames):

| Device | OS | API | Model |
|---|---|---|---|
| `localhost:5555` | Android 11 | 30 | `redroid11_arm64` (1080×1920, 420 dpi) |
| `localhost:5556` | Android 16 | 36 | `redroid16_arm64` (1080×1920, 420 dpi) |

Android 16 needed the host `ashmem_linux` kernel module built from the
redroid-modules PR #23 branch (kernel 7.0 compatibility) and the
`/dev/ashmem` node; this was an environment setup prerequisite, not an app
change.

Media fixtures were generated locally with ffmpeg 6.1.1 (no downloaded or
copyrighted media), pushed to both devices and indexed in MediaStore:

| Fixture | Properties | SHA-256 |
|---|---|---|
| `h264_aac_short.mp4` | 640×360, 12 s, H.264 High + AAC stereo | `3778be963a5279753bf9c0f5949e2bb9245730068c1b4f2b6dd4a27e39dfee66` |
| `long_120s.mp4` | 480×270, 120 s, H.264 + AAC | `116cfc485d86c6df241250a80957de3763880603ac414d858be7df6d9fb8db7e` |
| `portrait_14s.mp4` | 360×640, 14 s portrait H.264 + AAC | `ad662c11b0cdf96f653439e13ed1b5cb36c8051bdd2aea6285c4d9c9888483a2` |
| `multitrack.mkv` | 640×360, 25 s, H.264 + 2 AAC tracks (English 440 Hz / Hindi 880 Hz) + embedded English SRT | `8f23aa814b58050cc2a9377afc04ee1e492cff960b6ad575edf5377c2e9140ae` |
| `hevc_aac.mp4` | 640×360, 10 s, HEVC + AAC | `7e4fd1d442b3f229a8cebcf3df07f719bfb2474868e40d8fe813f30afb6a074d` |
| `vp9_opus.webm` | 640×360, 10 s, VP9 + Opus | `bd6363411f177c3f1ba37a1b5a7acd96a2b7eaaf6a76b8e98f2e5de567b8039a` |
| `av1_opus.mp4` | 320×180, 6 s, AV1 + Opus | `455239bd1fe55dafd3409bc2545e95dca064567d621972f19f7c3e8a1916b223` |
| `rotated_meta.mp4` | 640×360 with 90° display matrix | `48ee9cc55beec026ef1995b47286eaab74824e4fff4e753980d1717f7a714e64` |
| `captions.srt` / `.vtt` / `.ass` | same 3 cues (0.5–4 s, 4.5–8.5 s, 9–14 s) | `4ca7dd3a…` / `f407e67c…` / `69f00e38…` |
| `broken.mp4` | text payload masquerading as MP4 | (invalid fixture) |
| `truncated_real.mp4` | first 20,000 bytes of the 12 s MP4 | (truncated fixture) |

Network fixtures were served over local HTTP with Range support
(`/stream.mp4`, `/hls/index.m3u8`, `/dash/manifest.mpd`, `/missing.mp4`, and an
extensionless `/noext` HLS playlist), port-forwarded to each device.

## 4. Defects reproduced and fixed

| ID | Severity | Defect / symptom | Root cause and fix | Before/after evidence | Tests |
|---|---|---|---|---|---|
| **352-01** | High (playback/subtitles) | Loading `.vtt`, `.ass` or `.ssa` from Downloads showed a selected track but zero captions; SRT worked. Reproduced on Android 11 and 16. | `buildItem()` inferred MIME only from `Uri.lastPathSegment`. DocumentsUI/Downloads returns `…/document/msf%3A48` and MIME `application/octet-stream`, so the code always fell back to `APPLICATION_SUBRIP`. New `ExternalSubtitles.kt` resolves display name extension → URI hint → provider MIME → content sniff (`WEBVTT`, `[Script Info]`, `Dialogue:`) → SubRip fallback, and labels the track with the real file name. | Baseline: `verification/3.5.2/evidence/before/ext-vtt-11.png`, `ext-vtt2-16.png` (no caption). Final: `verification/3.5.2/evidence/after/final-*-external.vtt.png`, `final-*-external.ass.png` (captions visible). | 6 JVM tests in `SubtitleMimeTest`; device checks both OS |
| **352-02** | High (playback/subtitles) | On an MKV with embedded subtitle, choosing Off then loading an external `.srt` showed the sheet header “On”, no checked track, and no captions. Reproduced on Android 11 and 16. | `selectText(null)` sets `TRACK_TYPE_TEXT` disabled and records an override; the picker callback updated `subtitleEnabled` but `LaunchedEffect(uri, subtitleUri)` did not clear text overrides/re-enable the track type. Fix re-enables the type and clears overrides when a new/restored external subtitle is loaded, then selects the external group once in `onTracksChanged` (matched by its file-name label), leaving later manual choices untouched. | Baseline: `before/D2-ext-after-off-11.png`, `before/D2-sheet-11.png`; final: `after/final-*-off-then-external-srt.png` with external selected and caption visible. | Device checks both OS; existing subtitle flows retested |
| **352-03** | Medium (session restore / player UI) | After killing and reopening a paused session, the video frame was at the restored position but elapsed clock read `00:00` and seek bar was at 0. Reproduced on Android 11 and 16. | `positionMs` was only updated while `player.isPlaying`; `STATE_READY` set `durationMs` but not `positionMs`. Fix initialises from `start`, updates on `STATE_READY`, and refreshes while prepared when not dragging. | Baseline: `before/cold-restore-paused-5555.png`, `before/cold-restore-paused-5556.png` (frame 2.79 s/3.79 s vs 00:00); final: `after/final-*-restore-paused.png` (clock/seekbar match restored position; Play continues forward). | Device checks both OS |
| **352-04** | Medium (subtitles / accessibility) | While controls were visible, captions were hidden behind the transport deck/play button; WebVTT/ASS cues with explicit line positions ignored `bottomPaddingFraction`. Reproduced on Android 11 and 16. | Fix reserves the transport-deck height as bottom padding on the subtitle viewport while controls are visible (and restores normal placement when controls auto-hide); works for fraction-positioned SRT and explicit-line VTT/ASS cues. | Baseline: `before/D4-controls-visible-11.png`, `before/D4-controls-visible-16.png`; final: `after/final-*-embedded-subtitle-controls-visible.png`, `final-*-external.vtt.png`, `final-*-external.ass.png` (captions clear above deck). | Device checks both OS |

## 5. R8 optimisation check

- Tried default R8 (`isMinifyEnabled = true`, `isShrinkResources = true`,
  `proguard-android-optimize.txt`) with R8 8.9.35. Build succeeded, but launching
  a video crashed on both OS versions with
  `VerifyError: Verifier rejected class V2.A2` (`com.skplayer.app.ui.PlayerScreenKt.PlayerScreen`),
  a type-verification failure in R8-optimised Compose code.
- Added safe keep rules (`-keep class com.skplayer.app.** { *; }` plus keep for
  XML-inflated `androidx.media3.ui.PlayerView`). Dependency shrinking/resource
  shrinking remains enabled. Rebuilt, installed and ran the full device
  regression on the R8 build (no crash / no regression).
- Size effect: signed release APK **2,500,567 B** vs baseline **13,757,192 B**
  (about 82 % smaller); signed AAB **5,479,104 B**. Mapping is kept compressed as
  `artifacts/3.5.2/mapping.txt.gz`; hashes are in
  `artifacts/3.5.2/SHA256SUMS.txt`.
- The R8 config is intentionally conservative. If closed testing surfaces an
  R8-only issue, the documented rollback is to disable minify/shrink and ship a
  new versionCode.

## 6. Verification summary

| Check | Result |
|---|---|
| Baseline device audit (3.5.1 release, real media, both OS) | Completed; four playback defects reproduced (above) |
| Final signed 3.5.2 device audit (Android 11 + Android 16) | Raw matrix: Android 11 26/29, Android 16 28/29; all 4 misses were timing-sensitive test-script assertions (auto-hide control click / 12 s clip not `ENDED` at 13 s). Targeted rechecks passed 3/3 Android 11 and 1/1 Android 16, including screenshot evidence. Effective final regression: **29/29 cases PASS on both OS** (`verification/3.5.2/DEVICE_AUDIT_REPORT.md`, raw + recheck JSONs). |
| `clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest` (and final-source incremental rerun) | BUILD SUCCESSFUL (clean 7m14s; final-source 4m22s); **176/176 tests, 0 failures**; lint **0 errors, 22 warnings** (`build-debug-regression.log`, `build-debug-final-source.log`) |
| `assembleRelease bundleRelease` (signed, R8, versionCode 27) | BUILD SUCCESSFUL (17m20s); signed APK 2,500,567 B; signed AAB 5,479,104 B |
| Instrumentation (`NetworkStreamScreenTest`) on devices | **2/2 PASS Android 11; 2/2 PASS Android 16** (`verification/3.5.2/instrumentation.log`) |
| Upgrade install 3.5.1 (26) → 3.5.2 (27), same upload key | **PASS both OS**: update installed, versionCode 27 / versionName 3.5.2, media permission and prefs/session preserved, saved playback restored (`verification/3.5.2/upgrade-results.json`, `upgrade-check.log`) |
| Signed AAB validation and certificate | `bundletool validate` PASS; manifest `versionCode=27 versionName=3.5.2`; signer SHA-256 `D1:87:24:…:9930` matches 3.5.1. APK: `zipalign -c -P 16 -v 4` PASS; v2/v3 verified; same signer. SHA-256 AAB `21d03f50…fc181`, APK `21962cc2…1a684`. |
| 4.2 worktree isolation check | `/home/ubuntu/SK-4.2` `develop/4.2` received no maintenance writes; its tracked modified set is unchanged from the pre-task snapshot (check logs in progress doc) |

## 7. Files changed

- `app/build.gradle.kts` — versionCode 27 / versionName 3.5.2; release R8 minify + resource shrink with `proguard-android-optimize.txt` and `proguard-rules.pro`.
- `app/proguard-rules.pro` — safe keep rules documented above.
- `app/src/main/java/com/skplayer/app/data/ExternalSubtitles.kt` — subtitle MIME/sniffing/label resolution.
- `app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt` — external subtitle MIME/label use, reliable selection with overrides, saved/restored timeline position, subtitle viewport inset above transport deck.
- `app/src/test/java/com/skplayer/app/SubtitleMimeTest.kt` — 6 new regression tests.
- Release docs/evidence/artefacts under `docs/`, `verification/3.5.2/`, `artifacts/3.5.2/`, plus `WORK_PROGRESS.md`.

## 8. Known limitations and non-defects observed

- **Extensionless HLS URL:** `http://127.0.0.1:8123/noext?token=…` (playlist served
  with `Content-Type: application/vnd.apple.mpegurl` but no `.m3u8` path) is
  treated as a progressive source and shows the clean “Stream unavailable” UI.
  HLS with `.m3u8` (including query tokens), DASH `.mpd` and direct MP4 all play.
  This is documented in the release notes; no promise was made for extensionless
  HLS in the 3.5.1 UI copy (“HLS (.m3u8)”).
- PiP, lock screen, screenshot capture, orientation, aspect and all four codecs
  worked on both OS versions in the audit; no physical-device/hardware-codec/
  audible-output measurement is claimed.
- Play Store upload and rollout are not performed.

## 9. Approval gate

Do not upload. Owner must review the signed AAB, release notes and test evidence,
then approve the closed-testing release and confirm Play Console rollout details.
