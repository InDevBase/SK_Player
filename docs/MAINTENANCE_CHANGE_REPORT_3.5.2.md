# SK PLAYER 3.5.2 — MAINTENANCE CHANGE REPORT

**Status: release candidate prepared and verified locally; not published. Owner approval required.**
Date: 2026-12-21

## 1. Scope and baseline isolation

- Baseline: exact Google Play 3.5.1 release source, `release/3.5.1-playstore` at
  `b9f21a255ceb4896ea740e65eb39c9be693e3ff5` (tag `v3.5.1-signed-rc` = `688609d`;
  `b9f21a2` only adds the website distribution zip). The app sources are identical.
- Baseline signed APK verified: `artifacts/3.5.1/SK-Player-3.5.1-release.apk`
  SHA-256 `967eae573dca8e569af17cf442a2118c5faa57e9bec53389b95d20b61572259f`,
  `com.skplayer.app` versionCode 26 / versionName 3.5.1, upload-key certificate
  SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`.
- Worktree for this release: `/home/ubuntu/SK-3.5.2` on branch
  `release/3.5.2-maintenance`.
- The ongoing 4.2 worktree `/home/ubuntu/SK-4.2` (`develop/4.2`, HEAD
  `532058e01034a1db4c9ba4c4dec056888b4d2f91`) and the main working tree
  `/home/ubuntu/SK` (`feat/4.1-monetization`, HEAD
  `65ad6aa3667e776f6d9c2bf098d29ee30cd28134`) were not modified or interrupted.
  Their pre-existing working-set changes and refs stayed unchanged; this audit
  made no writes to either worktree and changed no 4.1/4.2 refs.
- This pass also includes the full Google Play release compliance and
  modernisation audit (R8 root cause, toolchain/dependency modernisation,
  deprecated APIs/lint, Android 15/16 edge-to-edge, 16 KB pages). Detailed
  before/after evidence is in `verification/3.5.2/COMPLIANCE_MODERNIZATION_AUDIT.md`
  and `verification/3.5.2/compliance/`.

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

Both containers share the host 4 KB-page kernel (`getconf PAGESIZE` = 4096).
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

## 5. R8 root cause, fix and Play DEX compliance

- **Play Console findings:** Play reported uncompressed DEX 46.2 MB, obfuscation
  0 %, DEX code optimisation Low, R8 configuration Not reported and recommended
  AGP 9.0. The 3.5.1 AAB contains three DEX files totalling **46,182,100 bytes
  (46.2 MB)** and no `BUNDLE-METADATA/com.android.tools/r8.json` (no R8 on AGP
  8.9.2); this matches the report exactly.
- **Earlier 3.5.2 candidate (R8 8.9.35):** default R8 full optimisation crashed
  on playback on both OS versions with `VerifyError: Verifier rejected class
  V2.A2` (`com.skplayer.app.ui.PlayerScreenKt.PlayerScreen`: register type
  `Reference: k3.a` but expected `Float`). The workaround kept the entire app
  package (`-keep class com.skplayer.app.** { *; }`), which preserved runtime
  behaviour but left app code un-obfuscated (old `r8.json`: noObfuscation
  11.09 %, noOptimization 12.25 %, noShrinking 11.85 %).
- **Root cause and permanent fix:** the crash was an R8 8.9.35 full-mode
  optimizer/verifier bug in large Compose code. AGP 9.3 release notes record the
  fixed R8 verifier issues (#551348855 outliner try-catch/uninitialized register
  and #514117718 invalid DEX verification). Upgrading to **AGP 9.5.3** with its
  bundled **R8 9.5.29**, Gradle 9.6.1 and built-in Kotlin/Compose plugin
  2.2.20 fixes it.
- **Rules now:** the app-package keep rule is **removed**. `app/proguard-rules.pro`
  keeps only the XML-inflated `androidx.media3.ui.PlayerView` constructors; AAPT
  keeps manifest/XML components. R8 full mode, shrinking, optimisation,
  obfuscation and optimised resource shrinking remain enabled
  (`isMinifyEnabled = true`, `isShrinkResources = true`,
  `proguard-android-optimize.txt` + `proguard-rules.pro`).
- **Result:** one DEX of **3,982,452 bytes (3.98 MB)** — **91.4
  % smaller** than 3.5.1. AAB contains `r8.json` (R8 9.5.29):
  noObfuscation **1.76 %**, noOptimization **2.58 %**, noShrinking
  **1.84 %**. Mapping: **170 / 171** app classes
  renamed (4723 total classes); archived compressed as
  `artifacts/3.5.2/mapping.txt.gz`. `configuration.txt` contains no app-package
  keep rule. R8 Configuration Analyzer report generated at
  `app/build/outputs/mapping/release/configanalyzer.html`; its keep-rule impact shows the project's
  PlayerView rule keeps only 1 class and 3 constructors (0 fields).
- **Device verification:** full 29-case playback audit passed on Android 11 and
  Android 16 with no `VerifyError`/fatal exception; instrumentation, session
  restore, subtitle and upgrade paths all passed.
- Size effect: signed release APK **2,661,958 B** vs baseline 13,757,192 B
  (**80.7 % smaller**); signed AAB **6,267,221 B**.

## 6. Toolchain modernisation, deprecated APIs, edge-to-edge and 16 KB audit

### 6.1 Toolchain and dependencies

| Component | Before | After |
|---|---|---|
| AGP / Gradle | 8.9.2 / 8.11.1 | **9.5.3 / 9.6.1** |
| Kotlin / Compose plugin | 2.0.20 + `kotlin-android` | **2.2.20** built-in Kotlin (plugin only) |
| JDK / compileSdk / targetSdk / minSdk | 17 / 36 / 36 / 26 | 17 / **37.1** / 36 / 26 |
| Compose BOM | 2024.09.03 (UI 1.7.3 / M3 1.3.0) | **2026.12.00** (UI 1.13.1 / M3 1.5.0 / icons 1.7.8) |
| Media3 | 1.4.1 | **1.11.2** |
| core-ktx / activity-compose / lifecycle-runtime-compose | 1.13.1 / 1.9.2 / 2.8.6 | **1.20.0 / 1.13.1 / 2.11.1** |
| coroutines | 1.8.1 | **1.11.0** |
| AndroidX Test ext:junit / runner | 1.2.1 / 1.6.2 | **1.3.0 / 1.7.0** |

CompileSdk 37.1 is required by Compose 1.13.1 AAR metadata; platform
`android-37.1` was installed. targetSdk stays 36 (Google Play requirement from
31 Aug 2026; no API 37 runtime device). No new runtime dependency or permission
was added; all shipping dependencies remain Apache-2.0. Details and official
source URLs (accessed 2026-12-21) are in
`verification/3.5.2/COMPLIANCE_MODERNIZATION_AUDIT.md`.

### 6.2 Deprecated APIs and lint

- Removed the prior `lint { disable += setOf("GradleDependency", "OldTargetApi") }`
  block; final lint is **0 errors / 2 warnings**
  (AndroidGradlePluginVersion, OldTargetApi) and **0 compiler warnings**. The two advisories are
  intentional and documented (targetSdk 36 Play requirement; Gradle 9.6.1 is the
  documented AGP 9.5 default/minimum line).
- Fixed deprecated `LocalLifecycleOwner` → `androidx.lifecycle.compose.LocalLifecycleOwner`,
  `Locale(String)` → `Locale.forLanguageTag`, `Icons.Filled.Sort` →
  `Icons.AutoMirrored.Filled.Sort`, `rememberModalBottomSheetState` →
  `rememberBottomSheetState` (Hidden/Expanded-only), and
  `Configuration.screenWidthDp/screenHeightDp` →
  `LocalWindowInfo.current.containerSize`.
- Resolved all 22 KTX warnings (`SharedPreferences.edit`, `String.toUri`,
  `createBitmap`) with equivalent behavior.
- Deprecated legacy `MediaStore.Video.Thumbnails` remains only in the API 26–28
  fallback branch (API 29+ uses `loadThumbnail`) with a targeted rationale
  suppression; deprecated `HistoryKeys` legacy helpers are localized to
  `PlaybackHistory` migration and the explicit rejection test.

### 6.3 Android 15/16 edge-to-edge

targetSdk 36 enforces edge-to-edge on Android 15/16; no opt-out is declared.
Library uses Material3 `Scaffold`/`TopAppBar` insets, settings sheet applies
`WindowInsets.statusBars`, Permission and Network screens use
`WindowInsets.safeDrawing`, and Player uses `WindowInsetsControllerCompat` with
deck-aware subtitle padding. Device inset/bounds checks and screenshots passed
on both devices (Android 11 **5/5**, Android 16
**6/6**), including permission screen, library,
settings sheet, network screen, player controls and an Android 16 large-screen
resize smoke test. Pre-API-35 keeps the existing dark system-bar theme
intentionally; `enableEdgeToEdge()` is not needed when target 35+ enforces it.

### 6.4 16 KB page compatibility

The app has no NDK/native source and ships only AndroidX's prebuilt
`libandroidx.graphics.path.so` for four ABIs. All ELF `LOAD` segments have
alignment **0x4000 (16 KiB)**; APK `zipalign -c -P 16 -v 4` passes; AAB
`BundleConfig` requests `PAGE_ALIGNMENT_16K` for uncompressed native libraries.
No 16 KB-page kernel device is available (devices use 4 KB host kernel), so
runtime 16 KB testing is not claimed.

- **Build-environment correction (tooling only):** the host's inherited
  `android.aapt2FromMavenOverride` pointed to a legacy 8.6.1 `aapt2`; with AGP
  9.5.3 optimised resource shrinking this could omit manifest/resources from
  the release APK (the AAB remained valid). Final builds clear that override so
  AGP uses its matching aapt2 2.20-16666295; the APK is verified by
  `aapt2 dump badging`, `apksigner` and `zipalign`. No app source change is
  needed; normal CI resolves the official aapt2 automatically.

## 7. Verification summary

| Check | Result |
|---|---|
| Baseline device audit (3.5.1 release, real media, both OS) | Completed; four playback defects reproduced (section 4) |
| Clean build: `testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease bundleRelease` (signed) | **BUILD SUCCESSFUL** (`verification/3.5.2/build-clean-final.log`); debug APK, androidTest APK, signed release APK and signed AAB produced |
| JVM unit tests | **176 / 176 PASS**, 0 failures/errors/skipped |
| Lint | **0 errors, 2 warnings** (AndroidGradlePluginVersion, OldTargetApi); compiler warnings 0 |
| Final signed 3.5.2 device audit (Android 11 + Android 16) | Android 11 **26/29 raw**, rechecks 3/3 PASS, effective **29/29**; Android 16 **29/29 raw**, rechecks 0 (none needed), effective **29/29**. `verification/3.5.2/DEVICE_AUDIT_REPORT.md`, raw/recheck JSONs |
| Instrumentation (`NetworkStreamScreenTest`) | **2/2 PASS Android 11; 2/2 PASS Android 16** (`verification/3.5.2/instrumentation.log`) |
| Upgrade install 3.5.1 (26) → 3.5.2 (27), same upload key | **PASS both OS**: update installed, versionCode 27/versionName 3.5.2, permissions/prefs/session preserved, saved playback restored (`upgrade-results.json`) |
| Signed AAB validation and certificate | `bundletool validate` PASS; manifest `versionCode=27 versionName=3.5.2`; signer SHA-256 `D1:87:24:…:9930` matches 3.5.1; AAB SHA-256 `1303585539200760dcc854417fcfb330ce10a9341c11feef7f441024950a0a6e` |
| APK signing/alignment | `apksigner`: v2/v3 verified, same certificate; `zipalign -c -P 16 -v 4` PASS; APK SHA-256 `c5a71856313e81ac52085188060711b358fbfc3900d979bc683617a4b857906c` |
| R8 metadata/mapping | `r8.json` (R8 9.5.29) in AAB; noObfuscation 1.76 %, noOptimization 2.58 %, noShrinking 1.84 %; 170/171 app classes renamed; mapping archived |
| R8 config analyzer | Report generated `app/build/outputs/mapping/release/configanalyzer.html`; no app-package keep rule in configuration |
| 16 KB page size | ELF LOAD alignment 0x4000 all 4 ABIs, `zipalign -P 16` PASS, AAB PAGE_ALIGNMENT_16K |
| Edge-to-edge | Android 11 5/5, Android 16 6/6 checks pass; screenshots in `verification/3.5.2/edge-evidence/` |
| 4.1/4.2 isolation | `/home/ubuntu/SK` (4.1 HEAD `65ad6aa`) and `/home/ubuntu/SK-4.2` (4.2 HEAD `532058e`) unchanged; no refs changed |

## 8. Files changed

- `build.gradle.kts` / `app/build.gradle.kts` — AGP 9.5.3, built-in Kotlin/Compose 2.2.20, Gradle 9.6.1 wrapper, compileSdk 37.1, `kotlin.compilerOptions`, current stable dependencies, removed lint suppressions.
- `gradle/wrapper/*`, `gradlew`, `gradlew.bat` — Gradle 9.6.1 wrapper.
- `app/proguard-rules.pro` — removed broad app keep; kept targeted `PlayerView` XML constructors.
- Source files for deprecated/API/KTX cleanup: `MainActivity.kt`, `PlayerScreen.kt`, `LibraryScreen.kt`, `AspectMode.kt`, `LibrarySort.kt`, `VideoThumbnail.kt`, `data/FolderIdentity.kt`, `data/PlaybackHistory.kt`, `data/SessionStore.kt`, `data/UriSafety.kt`, `test/DataPolicyTest.kt`; `androidTest/.../NetworkStreamScreenTest.kt` migrated to Compose v2 rule.
- `tools/verify_release.sh` — fixed AAB predicate bug and added apksigner SDK fallback; now exits 0 on final artifacts.
- Prior 3.5.2 playback fixes (`ExternalSubtitles.kt`, `PlayerScreen.kt`, `SubtitleMimeTest.kt`) preserved.
- Docs: `docs/RELEASE_NOTES_3.5.2.md`, this report, `docs/LICENSE_COMPATIBILITY.md`, `docs/SECURITY_AUDIT.md`, `docs/CODEC_COMPATIBILITY_MATRIX.md`, `docs/ADR_PLAYBACK_ENGINE.md`, `docs/PLAYBACK_ENGINE_COMPARISON.md`, `docs/store/COMPATIBILITY_REPORT_3.5.2.md`, `docs/store/*` checklist/permissions/data-safety/signing updates, `WORK_PROGRESS.md`.
- Evidence/artifacts: `verification/3.5.2/` (device audit report, screenshots, logs, compliance before/after, edge evidence), `artifacts/3.5.2/` (signed AAB/APK, debug/androidTest, mapping.txt.gz, SHA256SUMS).

## 9. Known limitations and non-defects observed

- Play Console itself is not accessible (no credentials); local `r8.json`, R8
  Configuration Analyzer, mapping, DEX size, `bundletool` and signing evidence
  stand in. Local stats match Play's documented calculation; Play's own console
  display cannot be observed.
- No physical phone/hardware codec/audible output or 16 KB-page kernel device
  was available; both devices are ARM64 redroid containers with `OMX.google.*`
  software codecs on a 4 KB host kernel. Static ELF/zip 16 KB checks pass.
- **Extensionless HLS URL:** `http://127.0.0.1:8123/noext?token=…` (playlist
  served with `Content-Type: application/vnd.apple.mpegurl` but no `.m3u8` path)
  is treated as a progressive source and shows the clean “Stream unavailable”
  UI. HLS with `.m3u8` (including query tokens), DASH `.mpd` and direct MP4 play.
  This is documented in the release notes; no promise was made for extensionless
  HLS in the 3.5.1 UI copy (“HLS (.m3u8)”).
- targetSdk remains 36 (current Play requirement); Android 17 behavior was not
  opted into without an API 37 device. Gradle 9.6.1 is the supported AGP 9.5
  default/minimum line; lint's newer-Gradle advisory is documented.
- PiP, lock screen, screenshot capture, orientation, aspect and all four codecs
  worked on both OS versions in the audit; extensionless HLS and physical
  hardware/audible/16 KB runtime measurements remain unclaimed.
- Play Store upload and rollout are not performed.

## 10. Approval gate

Do not upload. Owner must review the signed AAB, release notes and test
evidence, then approve the closed-testing release and confirm Play Console
rollout details.
