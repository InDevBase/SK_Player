# ANDROID COMPATIBILITY AND PLAY COMPLIANCE REPORT — 3.5.2

Supersedes `COMPATIBILITY_REPORT_3.5.1.md` for the 3.5.2 maintenance release
(2026-12-21). Official sources and date-stamped decisions are recorded in
`verification/3.5.2/COMPLIANCE_MODERNIZATION_AUDIT.md`.

## Toolchain and SDK migration (executed, verified by a clean signed build)

| Item | 3.5.1 baseline | 3.5.2 final | Reason |
|---|---|---|---|
| Android Gradle Plugin | 8.9.2 | **9.5.3** | Latest stable; moved R8/Compose verifier bug fixes; emits Play `r8.json` metadata; built-in Kotlin; R8 config analyzer |
| Gradle | 8.11.1 | **9.6.1** | Patched minimum/default Gradle 9.6 line required by AGP 9.5 |
| Kotlin compiler / Compose plugin | 2.0.20 | **2.2.20** | AGP 9 built-in Kotlin (2.2.10 minimum, aligned to 2.2.20 used by Compose 1.13.1); no standalone `kotlin-android` plugin |
| JDK | 17 | 17 | AGP 9.5 minimum/default |
| compileSdk | 36 | **37.1** | Compose BOM 2026.12.00 requires compileSdk 37.1; platform `android-37.1` installed |
| targetSdk | 36 | **36** | Meets Google Play requirement from 31 Aug 2026; Android 17 runtime behavior is not opted into without an API 37 device |
| minSdk | 26 | **26** | unchanged |
| Compose BOM | 2024.09.03 | **2026.12.00** | Compose UI 1.13.1, Material3 1.5.0, icons 1.7.8 |
| Media3 | 1.4.1 | **1.11.2** | Latest stable in Google Maven on 2026-12-21 |
| core-ktx / activity-compose / lifecycle-runtime-compose | 1.13.1 / 1.9.2 / 2.8.6 | **1.20.0 / 1.13.1 / 2.11.1** | Latest stable compatible with compileSdk 37.1 |
| kotlinx-coroutines-android | 1.8.1 | **1.11.0** | Latest stable |
| AndroidX Test ext:junit / runner | 1.2.1 / 1.6.2 | **1.3.0 / 1.7.0** | Latest stable (androidTest only) |
| versionCode / versionName | 27 / 3.5.2 | **27 / 3.5.2** | Unchanged pre-upload candidate |

No new runtime dependency or permission was introduced. All shipping libraries
remain Apache-2.0; JUnit remains test-only EPL-1.0.

## R8 and Google Play DEX findings

The Play Console findings (uncompressed DEX 46.2 MB, obfuscation 0 %, DEX code
optimisation Low, R8 configuration Not reported) match the **3.5.1** baseline
exactly: its AAB had 46,182,100 bytes of uncompressed DEX and no
`BUNDLE-METADATA/com.android.tools/r8.json` because no R8 build ran.

The earlier 3.5.2 candidate used R8 8.9.35 with an app-wide keep rule to work
around `VerifyError` in `PlayerScreenKt.PlayerScreen`. That workaround is
removed. AGP 9.5.3 bundles the fixed R8 line (AGP 9.3 fixed the R8 outliner /
verification issues), so the final build keeps only the XML-inflated
`androidx.media3.ui.PlayerView` constructors. Exact final DEX size, `r8.json`
statistics, mapping obfuscation and analyzer output are recorded in
`verification/3.5.2/compliance/after_metrics.json`.

## Android 15 / 16 behaviour changes

| Change | Impact on SK Player | State |
|---|---|---|
| Edge-to-edge enforced on target 35+ | `Scaffold`/`TopAppBar` insets in Library, `safeDrawing` in Permission and Network screens, immersive `PlayerScreen` with `WindowInsetsControllerCompat`; no edge-to-edge opt-out | Verified on Android 16 device with UI hierarchy bounds and screenshots |
| `statusBarColor`/`navigationBarColor` deprecated on API 35+ | Theme values remain for pre-API-35 devices only; ignored/enforced edge-to-edge on Android 15/16 | Verified on Android 16; no overlap |
| Orientation on large screens (API 36 ignores fixed orientation ≥600 dp) | Manifest keeps portrait for phones; activity is resizeable and layout is window-size aware; large-screen resize smoke tested on Android 16 | Smoke tested; no physical tablet |
| Predictive back | `BackHandler`/activity finish; no opt-out | Code-reviewed; device Back checks pass |
| Picture-in-picture | Existing PiP flow; no foreground service | 2/2 instrumentation and 29-case device checks pass |
| Predictive permission / partial media access | Same permission policy; no new permissions | Unit tests + device install/upgrade pass |
| 16 KB page size (Play requirement 1 Feb 2027) | Bundled `libandroidx.graphics.path.so` in all four ABIs has ELF `LOAD` alignment `0x4000` (≥ 2**14), APK passes `zipalign -c -P 16`, AAB requests 16 KB page alignment | Verified statically; no 16 KB kernel device available |
| No NDK/native app code | Only AndroidX prebuilt graphics path library is bundled | Verified from APK/AAB |

## Deprecated APIs and lint

Compiler deprecations: removed `LocalLifecycleOwner` (Compose UI → lifecycle),
`Locale(String)`, `rememberModalBottomSheetState` (Material3 1.5 unified
`rememberBottomSheetState`), and `Configuration.screenWidthDp/screenHeightDp`
(`LocalWindowInfo.containerSize`). KTX warnings (22) are resolved. The pre-API
29 `MediaStore.Video.Thumbnails` branch remains only as the required legacy
fallback and carries a targeted justification comment/suppression. Lint's
`GradleDependency` and `OldTargetApi` suppressions are removed; the remaining
lint warnings are reviewed and documented (targetSdk 36 is intentional; Gradle
9.6.1 is AGP 9.5.3's documented default/minimum line).

## Not verified here

- Play Console itself is unavailable (no credentials); local `r8.json`, R8
  Configuration Analyzer, mapping, `bundletool` and `apkanalyzer`/DEX metrics
  were used instead.
- No physical phone/hardware codec or 16 KB-page kernel device is available;
  both devices are ARM64 redroid containers with `OMX.google.*` software codecs
  on a 4 KB host kernel.
- Upload to Google Play is not performed; owner approval is required.
