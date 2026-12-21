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
| Branch / worktree | `release/3.5.2-maintenance` in `/home/ubuntu/SK-3.5.2`; the ongoing `develop/4.2` worktree was not modified |
| Signing | Same upload key as 3.5.1 (`CN=SK Player Upload`, certificate SHA-256 `D1:87:24:BE:A8:05:6F:93:4D:D8:98:59:6C:8B:F5:C2:B4:BD:B8:EC:55:55:EB:C8:C4:C4:42:1B:99:6D:99:30`). No key was created, rotated or printed. Play App Signing is unchanged. |
| Upgrade | In-place upgrade from 3.5.1 (versionCode 26, same upload signature); preferences and session formats unchanged. |
| Permissions / SDK | No new permissions. `minSdk 26`, `targetSdk 36` unchanged. |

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

## R8 optimisation compatibility

- **Default R8 8.9.35 optimisation** on this project produced a `VerifyError` in the generated Compose `PlayerScreen` method on both Android 11 and Android 16 (verified on device install/launch).
- **Safe R8 configuration:** keep the small `com.skplayer.app.**` package plus the XML-inflated `androidx.media3.ui.PlayerView` class, while allowing R8 to shrink dependencies and unused resources (`isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-android-optimize.txt` + `app/proguard-rules.pro`).
- The resulting signed release APK is **2,500,567 bytes** (baseline 3.5.1 release APK: 13,757,192 bytes; about 82 % smaller) and passed the same device playback regression on Android 11 and Android 16. The signed AAB is 5,479,104 bytes. The R8 mapping is included compressed (`artifacts/3.5.2/mapping.txt.gz`) for crash deobfuscation; do not lose it.
- If any unexpected R8-only issue is found during closed testing, revert `isMinifyEnabled`/`isShrinkResources` in `app/build.gradle.kts` and rebuild with the same versionCode+1 policy.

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

- Release notes (this file), change report `docs/MAINTENANCE_CHANGE_REPORT_3.5.2.md`.
- Device audit report and selected screenshots/logs: `verification/3.5.2/DEVICE_AUDIT_REPORT.md` and `verification/3.5.2/`.
- Signed artefacts and checksums: `artifacts/3.5.2/SHA256SUMS.txt`.
- Unit tests: **176 / 176 pass** (170 baseline + 6 new subtitle MIME tests).
- Lint: **0 errors, 22 warnings** (same deprecated API set as baseline).
- Build: debug APK, androidTest APK, signed release APK and signed release AAB all build successfully.
- Instrumentation (`NetworkStreamScreenTest`): **2/2 pass on Android 11 and 2/2 pass on Android 16**.
- Upgrade check: in-place 3.5.1 (26) → 3.5.2 (27) passed on both devices with preferences/permissions preserved and playback restored.
- Device regression: all 29 audit cases pass on Android 11 and Android 16 after targeted rechecks of timing-sensitive script assertions (raw audit logs and recheck JSONs are preserved under `verification/3.5.2/`).
- AAB: `bundletool validate` passed; manifest `com.skplayer.app` versionCode 27 / versionName 3.5.2; signer certificate matches the 3.5.1 upload certificate.
- APK: `zipalign -c -P 16 -v 4` verification successful; v2/v3 signatures verified; signer certificate matches the 3.5.1 upload certificate.

| Artefact (`artifacts/3.5.2/`) | Size | SHA-256 |
|---|---:|---|
| `SK-Player-3.5.2-release.aab` (signed) | 5,479,104 B | `21d03f5009c34db2019b8b44704b6cf6ee0353a759750aa745f114b4e05fc181` |
| `SK-Player-3.5.2-release.apk` (signed) | 2,500,567 B | `21962cc2e305f64630b9480f4652f714dd2c220becf166824f2eb2cf9611a684` |
| `SK-Player-3.5.2-debug.apk` | 20,046,049 B | `1c7c85073af5c92d56e7028935c50f6be4961324fec377df477dde7eae35207b` |
| `SK-Player-3.5.2-androidTest.apk` | 1,062,589 B | `fabc4a6cd700c09606f99874048a7238893c9b302ddbea8d10f80b1f6207e93c` |
| `mapping.txt.gz` (R8 retrace) | 3,150,874 B | `b23dea5fe65458842956ff2f1731a34ce09b4d43343a90832dd68f1517293d88` |

## Known limitations / not claimed

- This audit ran on rooted `redroid` ARM64 Android 11/16 containers with software codecs (`OMX.google.*`); no physical phone, hardware codec, audible-output measurement or Play Console closed-testing feedback was available in this environment.
- No new closed-testing feedback was accessible here (no Play Console credentials). Existing genuine feedback from the earlier device-feedback issue (#8, gestures/chrome) was already part of the 3.5.1 baseline and is preserved unchanged.
- Extensionless HLS URLs without a `.m3u8` path are not auto-detected; use a `.m3u8` URL. This is documented in the change report.
- Play Store upload/rollout is intentionally **not** performed. Owner approval is required.
