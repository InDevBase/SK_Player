# SK PLAYER 3.5.2 — RELEASE NOTES

Closed-testing maintenance release — **prepared, not published**.
Await owner approval before uploading to Google Play.

## Release identity

| Item | Value |
|---|---|
| Package | `com.skplayer.app` (unchanged) |
| `versionName` | **3.5.2** |
| `versionCode` | **27** (3.5.1 was 26; the next available code after production 26) |
| Baseline source | Exact Google Play 3.5.1 source: `release/3.5.1-playstore` at `b9f21a255ceb4896ea740e65eb39c9be693e3ff5` (tag `v3.5.1-signed-rc` = `688609d`; app source is identical; baseline signed APK `967eae573dca8e569af17cf442a2118c5faa57e9bec53389b95d20b61572259f`, versionCode 26 / versionName 3.5.1) |
| Branch / worktree | `release/3.5.2-maintenance` in `/home/ubuntu/SK-3.5.2`; the ongoing `develop/4.2` and `feat/4.1-monetization` worktrees were not modified |
| Signing | Same upload key as 3.5.1 (`CN=SK Player Upload`, certificate SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`). No key was created, rotated or printed. Play App Signing is unchanged. |
| Upgrade | In-place upgrade from 3.5.1 (versionCode 26, same upload signature); preferences and session formats unchanged. |
| Permissions / SDK | No new permissions. `minSdk 26`, `targetSdk 36`, `compileSdk 37.1`. |
| Toolchain | AGP **9.5.3**, Gradle **9.6.1**, built-in Kotlin / Compose plugin **2.2.20**, JDK 17. |
| Libraries | Compose BOM **2026.12.00** (UI 1.13.1 / Material3 1.5.0 / icons 1.7.8), Media3 **1.11.2**, core-ktx **1.20.0**, activity-compose **1.13.1**, lifecycle-runtime-compose **2.11.1**, coroutines **1.11.0** |

## Fixes in 3.5.2

All four defects below were reproduced on the 3.5.1 release APK on **Android 11 (API 30)** and **Android 16 (API 36)** before changing code, then rechecked on the final signed 3.5.2 build.

### 1. External WebVTT / ASS subtitles silently showed no captions
The subtitle picker accepted `.vtt`, `.ass` and `.ssa`, but the MIME type was guessed only from `Uri.lastPathSegment`. Android's DocumentsUI/Downloads provider returns opaque document IDs such as `msf%3A48` and reports `application/octet-stream`, so every external subtitle fell back to the SubRip parser. SRT happened to work; WebVTT and ASS/SSA produced a selectable track with no rendered cues.
**Fix:** resolve the subtitle MIME from the provider's display name, URI hint, provider MIME, then a short content sniff (`WEBVTT`, `[Script Info]`/`Dialogue:`), with SubRip as the final fallback. The external track is labelled with its real file name (for example `external.vtt`) instead of a generated “Subtitle 2”.

### 2. Loading an external subtitle after “Off” or an embedded track did not select it
With an embedded subtitle track, choosing **Off** disables the text track type and records an override. Loading an external file added the track to the list (and set the sheet header to **On**), but the old “text disabled” state remained, so no row was checked and no captions appeared.
**Fix:** loading or restoring an external subtitle now clears old text overrides, re-enables the text track type, and selects the new external track once when the provider reports it. Manual Off/embedded selections are still respected afterwards.

### 3. Subtitles were obscured by the transport deck while controls were visible
Captions sat behind the play button/seek bar when the controls were shown. WebVTT and ASS cues carry explicit line positions, which ignore `SubtitleView`'s bottom-padding fraction, so a fraction-only adjustment did not cover them either.
**Fix:** while controls are visible the subtitle viewport reserves the transport-deck height (plus a margin); when controls auto-hide, captions return to their normal position. Verified with embedded SRT, external WebVTT and external ASS on both OS versions.

### 4. A restored paused session showed 00:00 and an empty seek bar
When a paused playback session survived process death, the video frame was at the restored position, but the elapsed clock and timeline stayed at `00:00`/0 until the user pressed Play, because `positionMs` was only updated while `player.isPlaying` was true.
**Fix:** initialise the timeline from the restored start position, update it on `STATE_READY`, and refresh the timeline while prepared (unless the user is dragging the seek bar). The restored paused screen now matches the video frame, and pressing Play continues from that position.

## R8, Google Play DEX compliance and 16 KB pages

- **Play Console findings fixed:** the 3.5.1 baseline had 46,182,100 bytes (46.2 MB) uncompressed DEX, 0 % obfuscation, Low DEX optimisation and no R8 configuration metadata because it was built without R8 on AGP 8.9.2. The 3.5.2 final build produces **3,982,452 bytes (3.98 MB)** DEX and a bundled `r8.json` (R8 9.5.29): noObfuscation **1.76 %**, noOptimization **2.58 %**, noShrinking **1.84 %**.
- **R8 `VerifyError` root cause fixed:** the earlier candidate hit an R8 8.9.35 full-mode verifier/outliner bug in Compose `PlayerScreenKt.PlayerScreen` and used a broad `-keep class com.skplayer.app.** { *; }` workaround. Upgrading to AGP 9.5.3 brings the fixed R8 line (AGP 9.3 fixed issues #551348855 and #514117718). The broad app keep rule is **removed**; only the XML-inflated `androidx.media3.ui.PlayerView` constructors are kept explicitly.
- **Resulting signed release size:** APK **2,661,958 B** (3.5.1 release APK 13,757,192 B, **80.7 % smaller**), AAB **6,267,221 B**. Mapping is included compressed (`artifacts/3.5.2/mapping.txt.gz`) for crash deobfuscation; 170 / 171 app classes are renamed in the mapping.
- **R8 Configuration Analyzer:** report generated during the release build (app/build/outputs/mapping/release/configanalyzer.html); no broad app keep rule remains in `configuration.txt`. R8 full mode (shrinking + optimisation + obfuscation + optimised resource shrinking) is enabled by default on AGP 9.5.3.
- **16 KB page size readiness (Play requirement 1 Feb 2027):** all four ABI copies of `libandroidx.graphics.path.so` have ELF `LOAD` alignment `0x4000` (16 KiB), APK passes `zipalign -c -P 16`, and the AAB requests `PAGE_ALIGNMENT_16K`. No NDK/app native code is present.
- **Android 15/16 edge-to-edge:** targetSdk 36 already enforces edge-to-edge on Android 15/16; Material 3 `Scaffold`/`TopAppBar`, `safeDrawing` on Permission/Network screens, Player immersive controls and the Settings sheet were verified on the Android 16 device with UI bounds/screenshots and passed on both OS versions.

## Toolchain modernisation and deprecated API cleanup

- Upgraded AGP 9.5.3, Gradle 9.6.1, built-in Kotlin/Compose plugin 2.2.20, compileSdk 37.1, Compose BOM 2026.12.00, Media3 1.11.2 and current stable AndroidX libraries (see full version matrix in `verification/3.5.2/COMPLIANCE_MODERNIZATION_AUDIT.md`).
- Removed the standalone `org.jetbrains.kotlin.android` plugin and migrated `kotlinOptions` to the built-in `kotlin.compilerOptions` DSL.
- Removed all old lint supply suppression (`GradleDependency`, `OldTargetApi`). Final lint is **0 errors / 2 warnings** (AndroidGradlePluginVersion, OldTargetApi), with **0 compiler warnings**:
  - migrated deprecated `LocalLifecycleOwner` to `androidx.lifecycle.compose.LocalLifecycleOwner`;
  - replaced `Locale(String)` with `Locale.forLanguageTag`;
  - replaced `rememberModalBottomSheetState` with unified Material3 1.5 `rememberBottomSheetState` keeping Hidden/Expanded-only behavior;
  - replaced deprecated `Configuration.screenWidthDp/screenHeightDp` with `LocalWindowInfo.containerSize`;
  - fixed all 22 KTX warnings (`SharedPreferences.edit`, `String.toUri`, `createBitmap`);
  - replaced `Icons.Filled.Sort` with `Icons.AutoMirrored.Filled.Sort`;
  - limited deprecated legacy thumbnail and history-key compatibility paths to justified, targeted fallbacks.
- The two retained lint advisories are intentional and documented: targetSdk 36 is the current Google Play requirement (Android 17 runtime behavior not opted into without an API 37 device), and Gradle 9.6.1 is the documented minimum/default AGP 9.5 line.

## Playback audit coverage (real media, both OS versions)

Real, locally generated media files (ffmpeg 6.1.1; hashes in the change report) were used on both `redroid11_arm64` (Android 11, API 30) and `redroid16_arm64` (Android 16, API 36):

- Local formats: H.264/AAC MP4, HEVC/AAC MP4, VP9/Opus WebM, AV1/Opus MP4, 640×360 landscape and 360×640 portrait, rotation-metadata MP4, MKV with two audio tracks + embedded SRT.
- Subtitles: embedded SRT, external SubRip (.srt), external WebVTT (.vtt), external ASS (.ass); Off/switch flows; restoration after process death; readability with controls visible/hidden.
- Transport: play/pause, seek bar, ±10 s, speed 1.5×, aspect cycle, orientation cycle, queue next/previous, lock screen, screenshot capture, Picture-in-Picture, completed-video replay from start.
- Session restore: paused position/clock/seek bar after process death; press Play continues from the restored point; restored external subtitle selection.
- Network: direct MP4, HLS (`.m3u8` with query token), DASH (`.mpd`), insecure-HTTP warning, 404 error with token redaction. (Extensionless HLS remains a documented limitation: the engine treats a URL without a media extension as progressive; HLS with `.m3u8`, including query strings, works.)
- Error handling: broken MP4 shows “Cannot play this video” with Retry/Close; truncated MP4 shows the same error UI instead of hanging; no crash.
- Android 16 specifics checked: edge-to-edge layout, immersive first-run prompt, PiP/auto-PiP, orientation and targetSdk 36 playback path.

## Evidence and artefacts

- Release notes (this file), change report `docs/MAINTENANCE_CHANGE_REPORT_3.5.2.md`, compliance audit `verification/3.5.2/COMPLIANCE_MODERNIZATION_AUDIT.md`.
- Device audit report and selected screenshots/logs: `verification/3.5.2/DEVICE_AUDIT_REPORT.md`, `verification/3.5.2/`, compliance before/after metrics under `verification/3.5.2/compliance/`.
- Signed artefacts and checksums: `artifacts/3.5.2/SHA256SUMS.txt`.
- Unit tests: **176 / 176 pass** (170 baseline + 6 subtitle MIME tests).
- Lint: **0 errors, 2 warnings** (compiler warnings 0).
- Build: clean debug APK, androidTest APK, signed release APK and signed release AAB all build successfully.
- Instrumentation (`NetworkStreamScreenTest`): **2/2 pass on Android 11 and 2/2 pass on Android 16**.
- Upgrade check: in-place 3.5.1 (26) → 3.5.2 (27) passed on both devices with preferences/permissions preserved and playback restored.
- Device regression: Android 11 **26/29 raw** (rechecks 3/3 PASS, effective **29/29**); Android 16 **29/29 raw** (rechecks 0 (none needed), effective **29/29**). Raw logs and recheck JSONs are under `verification/3.5.2/`.
- Edge-to-edge audit: Android 11 **5/5**, Android 16 **6/6** checks pass.
- AAB: `bundletool validate` passed; manifest `com.skplayer.app` versionCode 27 / versionName 3.5.2; signer certificate matches the 3.5.1 upload certificate.
- APK: `zipalign -c -P 16 -v 4` verification successful; v2/v3 signatures verified; signer certificate matches the 3.5.1 upload certificate.
- R8: `BUNDLE-METADATA/com.android.tools/r8.json` present in AAB; R8 9.5.29; noObfuscation 1.76 %, noOptimization 2.58 %, noShrinking 1.84 %; 170/171 app classes renamed; `configuration.txt` contains no app-wide keep rule; R8 Configuration Analyzer report generated.
- 16 KB: ELF `LOAD` alignment `0x4000` for all 4 ABIs, `zipalign -P 16` pass, AAB `PAGE_ALIGNMENT_16K` configuration present.

| Artefact (`artifacts/3.5.2/`) | Size | SHA-256 |
|---|---:|---|
| `SK-Player-3.5.2-release.aab` (signed) | 6,267,221 B | `1303585539200760dcc854417fcfb330ce10a9341c11feef7f441024950a0a6e` |
| `SK-Player-3.5.2-release.apk` (signed) | 2,661,958 B | `c5a71856313e81ac52085188060711b358fbfc3900d979bc683617a4b857906c` |
| `SK-Player-3.5.2-debug.apk` | 24,042,453 B | `c690a8bce82d2fa1061ab2adc39aab40244de6fc2cb14e765524d0a939b334f7` |
| `SK-Player-3.5.2-androidTest.apk` | 1,117,662 B | `ab613e84eec9a481eed63b6dd87431008d777c6f31ba8885cc1b89f84515e5ca` |
| `mapping.txt.gz` (R8 retrace) | 3,800,022 B | `3b55b383f3cb9a8cfb1a1dd0b05889746d37dc9db1d5dc4d23e8b165745f48e1` |

## Known limitations / not claimed

- Play Console is not accessible in this environment (no credentials), so its own parsing of `r8.json`/DEX metrics cannot be observed; local AAB metadata, R8 Configuration Analyzer, mapping, DEX size and `bundletool`/signing checks are provided instead.
- This audit ran on rooted `redroid` ARM64 Android 11/16 containers with software codecs (`OMX.google.*`) on a 4 KB host kernel; no physical phone, hardware codec, audible-output measurement, 16 KB-page kernel device or Play Console closed-testing feedback was available.
- No new closed-testing feedback was accessible here (no Play Console credentials). Existing genuine feedback from the earlier device-feedback issue (#8, gestures/chrome) was already part of the 3.5.1 baseline and is preserved unchanged.
- Extensionless HLS URLs without a `.m3u8` path are not auto-detected; use a `.m3u8` URL. This is documented in the change report.
- targetSdk remains 36 (Google Play requirement); Android 17 (API 37) runtime behavior was not opted into without an API 37 device. Gradle 9.6.1 is the documented AGP 9.5 default/minimum line.
- Play Store upload/rollout is intentionally **not** performed. Owner approval is required.
