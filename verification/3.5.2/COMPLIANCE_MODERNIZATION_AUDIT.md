# SK Player 3.5.2 — Play Compliance & Modernisation Audit

**Date:** 2026-12-21
**Release:** 3.5.2 (`versionCode 27`), `com.skplayer.app`
**Branch/worktree:** `release/3.5.2-maintenance` / `/home/ubuntu/SK-3.5.2`
**Status:** final signed candidate prepared and verified locally; **not uploaded to Google Play** — owner approval required.

## 1. Executive summary

The Google Play Console findings reported for the currently released build
(3.5.1) match the 3.5.1 AAB exactly: **46,182,100 bytes (46.2 MB) uncompressed
DEX** across three DEX files and **no `BUNDLE-METADATA/com.android.tools/r8.json`**
because 3.5.1 was built with AGP 8.9.2 and no R8 minification/obfuscation.
Consequently Play reported Low DEX code optimisation, 0 % obfuscation and no R8
configuration statistics.

The 3.5.2 candidate now:

- Runs full R8 (shrinking, optimisation, obfuscation, optimised resource
  shrinking) with **no app-package keep rule**; only the XML-inflated
  `androidx.media3.ui.PlayerView` constructors are kept explicitly.
- Produces a single DEX of **3,982,452 bytes (3.98 MB)** — a
  **91.4 % reduction** from 3.5.1 — with `r8.json` metadata
  (`R8 9.5.29`): **noObfuscation 1.76 %**, **noOptimization
  2.58 %**, **noShrinking 1.84 %**, i.e. **98.24 % /
  97.42 % / 98.16 %** eligible/optimised coverage — far above
  Play's 25 % minimum threshold (the new DEX is also below Play's 10 MB
  enforcement floor, so the improvement is informational but real).
- Ships app code obfuscated: **170 / 171** app classes in
  the R8 mapping have an obfuscated name (total mapped classes
  4723); mapping preserved for retrace.
- Uses AGP **9.5.3**, Gradle **9.6.1**, built-in Kotlin / Compose plugin
  **2.2.20**, compileSdk **37.1**, targetSdk **36** and current stable compatible
  AndroidX/Compose/Media3 versions.
- Passes a clean build, **176/176** JVM tests, lint **0
  errors / 2 warnings** (AndroidGradlePluginVersion, OldTargetApi), all playback
  device audits on Android 11 and Android 16, instrumentation, upgrade and
  signing/AAB/16 KB checks.

The earlier 3.5.2 candidate's broad `-keep class com.skplayer.app.** { *; }` rule
was a workaround for an R8 8.9.35 `VerifyError` in Compose
`PlayerScreenKt.PlayerScreen`; AGP 9.5.3 bundles the fixed R8 line and removes
the need for that workaround (section 2).

## 2. R8 Compose `VerifyError` root cause and fix

| Item | Evidence / decision |
|---|---|
| Previous failure (3.5.2 pre-audit candidate) | Default R8 8.9.35 full mode built successfully, but launching playback crashed on both Android 11 and Android 16 with `java.lang.VerifyError: Verifier rejected class V2.A2` … `PlayerScreenKt.PlayerScreen` … `register v334 has type Reference: k3.a but expected Float`. |
| Previous workaround | `-keep class com.skplayer.app.** { *; }` + `PlayerView` constructors; R8 could not optimise or obfuscate app code (old `r8.json`: noObfuscation 11.09 %, noOptimization 12.25 %, noShrinking 11.85 %; app package un-obfuscated). |
| Root cause | R8 8.9.35 (AGP 8.9.2 generation) full-mode optimizer/outliner generated invalid register types in the very large Compose `PlayerScreen` method. Google's AGP 9.3 release notes list the fixed R8 verifier defects: issue **#551348855** “VerifyError: Outliner incorrectly extends try-catch region, causing uninitialized register” and issue **#514117718** “AGP intermittently produces dex files that fail verification and crash app on launch”. The modern R8 line fixes this class of failure. |
| Fix | Upgraded AGP to **9.5.3** (latest stable on 2026-12-21) with its bundled R8 (9.5.29), Gradle 9.6.1, built-in Kotlin/Compose plugin 2.2.20. Removed the broad app keep rule. Kept only the targeted `androidx.media3.ui.PlayerView` XML constructors in `app/proguard-rules.pro`. |
| Verification | Clean signed release build succeeded; both Android 11 and Android 16 ran the full 29-case playback audit with **no `VerifyError`/fatal exception**; instrumentation, restore, subtitle and upgrade paths passed. |
| Analyzer / metadata | R8 Configuration Analyzer report generated during release build (app/build/outputs/mapping/release/configanalyzer.html); AAB carries `BUNDLE-METADATA/com.android.tools/r8.json`. Mapping shows app classes obfuscated (170 / 171). Analyzer keep-rule impact confirms the project's PlayerView rule keeps only **1 class + 3 constructors (0 fields)**; no app-package keep rule is present (105 rules are mostly library consumer rules). |

### Play Console findings reconciliation

| Play finding | 3.5.1 baseline cause | 3.5.2 result |
|---|---|---|
| Uncompressed DEX: 46.2 MB | 3 × DEX: 31,705,588 + 8,690,884 + 5,785,628 = **46,182,100 B**; no R8 | **3,982,452 B** (3.98 MB), 1 DEX |
| DEX code optimisation: Low | No R8 optimisation; unminified debug-like release | `r8.json` noOptimization **2.58 %** (97.42 % optimised); full mode enabled |
| Obfuscation: 0 % | No obfuscation | `r8.json` noObfuscation **1.76 %** (98.24 % obfuscated); mapping confirms app classes renamed |
| R8 configuration: Not reported | AGP 8.9.2 produced no statistics metadata | AGP 9.5.3 emits `r8.json`; R8 Configuration Analyzer report present |
| AGP 9.0 recommendation | AGP 8.9.2 / Gradle 8.11.1 / Kotlin 2.0.20 | AGP 9.5.3 / Gradle 9.6.1 / built-in Kotlin 2.2.20 |

Note: Play's DEX bad-behavior threshold (minimum 25 % optimisation,
obfuscation and shrinking) applies to apps with ≥ 10 MB uncompressed DEX (games
≥ 50 MB), with store visibility impact possible from 15 Feb 2027. The 3.5.2
DEX is below the size floor and its computed scores (100 − noX) are far above
25 %; `r8.json` statistics are locally verified via
`BUNDLE-METADATA/com.android.tools/r8.json`, mapping and the analyzer report.

## 3. Toolchain and dependency modernisation

All versions checked against official Maven metadata and Android documentation
on 2026-12-21. Only compatible stable releases were chosen; no new runtime
dependency was added.

| Component | Before (3.5.1 / old 3.5.2 candidate) | After | Official source / reason |
|---|---|---|---|
| Android Gradle Plugin | 8.9.2 | **9.5.3** | `about-agp`: latest stable; supports API 37; built-in Kotlin; R8 fixes/analyzer |
| Gradle | 8.11.1 | **9.6.1** | AGP 9.5 compatibility table: minimum/default 9.6.0; 9.6.1 is patched release |
| Kotlin / Compose compiler plugin | 2.0.20 | **2.2.20** | AGP 9 built-in Kotlin (2.2.10 min, aligned with Compose 1.13.1's Kotlin 2.2.20); removed `org.jetbrains.kotlin.android`, migrated `kotlinOptions` to `kotlin.compilerOptions` |
| JDK | 17 | 17 | AGP 9.5 minimum/default JDK 17 |
| compileSdk | 36 | **37.1** | Compose 1.13.1 AAR metadata requires compileSdk ≥ 37.1; platform `android-37.1` installed; AGP 9.5 supports API 37 |
| targetSdk | 36 | **36** | Google Play requires API 36 from 31 Aug 2026; Android 17 behavior not opted into without an API 37 device |
| minSdk | 26 | 26 | unchanged |
| Compose BOM | 2024.09.03 (UI 1.7.3 / Material3 1.3.0) | **2026.12.00** (UI 1.13.1 / Material3 1.5.0 / icons 1.7.8) | Latest stable BOM |
| Media3 | 1.4.1 | **1.11.2** | Latest stable on Google Maven |
| core-ktx | 1.13.1 | **1.20.0** | Latest stable |
| activity-compose | 1.9.2 | **1.13.1** | Latest stable |
| lifecycle-runtime-compose | 2.8.6 | **2.11.1** | Latest stable; provides new `LocalLifecycleOwner` |
| kotlinx-coroutines-android | 1.8.1 | **1.11.0** | Latest stable |
| androidx.test ext:junit / runner | 1.2.1 / 1.6.2 | **1.3.0 / 1.7.0** | Latest stable (androidTest only) |
| Android SDK build-tools | 36.0.0 default | 36.0.0 default / 37.0.0 verification tooling | AGP 9.5 default 36.0.0; 37.0.0 installed for zipalign/apksigner checks |

Licenses: all shipping dependencies remain Apache-2.0 (JUnit is EPL-1.0 test
only). Details updated in `docs/LICENSE_COMPATIBILITY.md` and
`docs/SECURITY_AUDIT.md`.

## 4. Deprecated APIs and lint cleanup

- Removed the old `lint { disable += setOf("GradleDependency", "OldTargetApi") }`
  suppression entirely. Lint now reports **0 errors, 2
  warnings**: AndroidGradlePluginVersion, OldTargetApi.
  - `OldTargetApi`: intentional — targetSdk 36 is the current Play requirement
    and no Android 17 runtime device is available; documented rather than
    suppressed.
  - `AndroidGradlePluginVersion` (Gradle 9.6.1 vs 9.9.4 advisory): intentional
    supported AGP 9.5 default/minimum line is 9.6.x; not blindly moved to an
    untested newer Gradle minor.
- Compiler deprecations fixed:
  - `androidx.compose.ui.platform.LocalLifecycleOwner` → `androidx.lifecycle.compose.LocalLifecycleOwner`.
  - `Locale(String)` → `Locale.forLanguageTag` (ISO-3 `eng`/`hin` display names preserve English/Hindi behavior).
  - `Icons.Filled.Sort` → `Icons.AutoMirrored.Filled.Sort` (RTL).
  - `rememberModalBottomSheetState` (deprecated in Material3 1.5.0) → `rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(Hidden, Expanded))` for Library Settings and Player More/Track sheets (same initial/expanded-only behavior).
  - `LocalConfiguration.current.screenWidthDp/screenHeightDp` → `LocalWindowInfo.current.containerSize` converted with density (resolves the new Compose `ConfigurationScreenWidthHeight` warnings).
  - KTX warnings (22 UseKtx warnings in 3.5.1) resolved via `androidx.core.content.edit`, `String.toUri()`, and `createBitmap`; behavior unchanged.
  - Legacy `MediaStore.Video.Thumbnails` API remains only in the required
    API 26–28 fallback branch (API 29+ uses `ContentResolver.loadThumbnail`),
    annotated with targeted `@Suppress("DEPRECATION")` and rationale.
  - Deprecated legacy `HistoryKeys` migration helpers are confined to
    `PlaybackHistory` (migration-aware object) and the explicit rejection test
    with localized suppressions.
- Final compiler output has **0 Kotlin warnings**.

## 5. Android 15 / 16 edge-to-edge audit

- `targetSdk 36` enforces edge-to-edge on Android 15/16 (API 35+). No
  `windowOptOutEdgeToEdgeEnforcement` is declared.
- Main screens already apply insets:
  - Library: Material 3 `Scaffold` + `TopAppBar` (insets), settings sheet uses `WindowInsets.statusBars`.
  - Permission screen and Network screen: `WindowInsets.safeDrawing` + `imePadding`.
  - Player: immersive `WindowInsetsControllerCompat` hide/show, `WindowCompat.setDecorFitsSystemWindows` for player-only handling, subtitle deck inset logic; system bar restore on dispose.
- Device verification on Android 16 (`verification/3.5.2/edge-audit-android16.json` and `edge-evidence/` screenshots): permission screen, library top bar, settings sheet, network screen, player controls and a large-screen resize smoke test all render without obscured UI; Android 11 equivalents also pass (`edge-audit-android11.json`). Raw results:
  - Android 11: **5 / 5** checks.
  - Android 16: **6 / 6** checks.
- Pre-API-35 keeps the existing dark system-bar theme intentionally; no
  deprecated `statusBarColor`/`navigationBarColor` code is used at runtime and
  no edge-to-edge opt-out was added. `enableEdgeToEdge()` is not required for
  target 35+ (enforcement is automatic) and changing pre-35 system-bar behavior
  was avoided to preserve the audited UI.

## 6. 16 KB page size compatibility

Official Play requirement: apps targeting Android 15+ must support 16 KB page
sizes on 64-bit devices for updates from **1 Feb 2027**. The app has no NDK/C++
source and ships only AndroidX's prebuilt `libandroidx.graphics.path.so`
(Compose graphics path) for four ABIs. Static verification:

| Check | Result |
|---|---|
| ELF `LOAD` alignment for all 4 ABIs | **0x4000 (16 KiB)**, all ≥ 2**14 (`readelf -lW`, recorded in `after_metrics.json`) |
| APK zip alignment | `zipalign -c -P 16 -v 4` verification successful |
| AAB native library packaging | `BundleConfig` `uncompressNativeLibraries.enabled=true`, alignment `PAGE_ALIGNMENT_16K` |
| RELRO / writable data | AndroidX prebuilt library; `GNU_RELRO` inspected; no app native code |
| Runtime 16 KB device | Not available in this environment (redroid containers use host 4 KB kernel); static ELF/zip checks pass |

## 7. Verification evidence

| Check | Result | Evidence |
|---|---|---|
| Clean build: unit tests, lint, debug, androidTest, signed release APK + AAB | **BUILD SUCCESSFUL** | `build-clean-final.log` |
| JVM unit tests | **176 / 176 PASS**, 0 failures, 0 skipped | `build-clean-final.log` + test XML summary |
| Lint | **0 errors, 2 warnings**, 24 informational hints | `lint-results-debug.txt` |
| Instrumentation `NetworkStreamScreenTest` | **2/2 Android 11, 2/2 Android 16** | `instrumentation.log` |
| Device playback audit (29 cases per OS) | Android 11 **26/29 raw** (rechecks 3/3 PASS), effective **29/29**; Android 16 **29/29 raw** (rechecks 0 (none needed)), effective **29/29** | `device-audit-android11.json`, `device-audit-android16.json`, recheck JSONs |
| Upgrade 3.5.1 (26) → 3.5.2 (27) same upload key | **PASS both OS** | `upgrade-results.json` |
| Signing / bundle identity | AAB `bundletool validate` PASS; manifest `com.skplayer.app` versionCode 27 / versionName 3.5.2; upload certificate SHA-256 `D1:87:24:…:9930`; APK v2/v3 verified, `zipalign -P 16` PASS | `after_metrics.json` rc checks |
| R8 metadata / mapping | `r8.json` in AAB; R8 9.5.29; noObfuscation 1.76 %, noOptimization 2.58 %, noShrinking 1.84 %; 170/171 app classes renamed; mapping archived `mapping.txt.gz` | `after_metrics.json`, `artifacts/3.5.2/mapping.txt.gz` |
| R8 Configuration Analyzer | Report generated (`app/build/outputs/mapping/release/configanalyzer.html`); no broad app keep rule in `configuration.txt` | `after_metrics.json` |
| 4.1 / 4.2 isolation | `/home/ubuntu/SK` (`feat/4.1-monetization`, `65ad6aa`) and `/home/ubuntu/SK-4.2` (`develop/4.2`, `532058e`) untouched; refs unchanged | git worktree/HEAD checks |

### Build-environment correction (tooling only)

The host's inherited `~/.gradle/gradle.properties` contained
`android.aapt2FromMavenOverride=/opt/android-aapt2/aapt2`, a legacy 8.6.1
`aapt2`. Under AGP 9.5.3's optimised resource shrinking this produced a valid
AAB but a release APK that silently omitted `AndroidManifest.xml` and
`resources.arsc` (detected by `aapt2 dump badging`/`apksigner`). The warning was
not ignored: the final build clears that inherited override so AGP resolves its
own matching **aapt2 2.20-16666295** artifact (native `linux_arm64`). The
resulting APK contains manifest/resources, passes `aapt2 dump badging`,
`apksigner` v2/v3 verification and `zipalign -c -P 16 -v 4`. This is an
environment tooling correction only; no project source change is required.

### Artifacts

| Artifact (`artifacts/3.5.2/`) | Size | SHA-256 |
|---|---:|---|
| `SK-Player-3.5.2-release.aab` | 6,267,221 B | `1303585539200760dcc854417fcfb330ce10a9341c11feef7f441024950a0a6e` |
| `SK-Player-3.5.2-release.apk` | 2,661,958 B | `c5a71856313e81ac52085188060711b358fbfc3900d979bc683617a4b857906c` |
| `SK-Player-3.5.2-debug.apk` | 24,042,453 B | `c690a8bce82d2fa1061ab2adc39aab40244de6fc2cb14e765524d0a939b334f7` |
| `SK-Player-3.5.2-androidTest.apk` | 1,117,662 B | `ab613e84eec9a481eed63b6dd87431008d777c6f31ba8885cc1b89f84515e5ca` |
| `mapping.txt.gz` | 3,800,022 B | `3b55b383f3cb9a8cfb1a1dd0b05889746d37dc9db1d5dc4d23e8b165745f48e1` |

## 8. Sources (official documentation and Maven metadata, accessed 2026-12-21)

- AGP 9.5 release notes / compatibility: <https://developer.android.com/build/releases/agp-9-5-0-release-notes>
- AGP API-level support: <https://developer.android.com/build/releases/about-agp>
- Built-in Kotlin migration: <https://developer.android.com/build/migrate-to-built-in-kotlin>
- AGP 9.3 R8 fixed issues: <https://developer.android.com/build/releases/agp-9-3-0-release-notes> (issues #551348855, #514117718)
- R8 Configuration Analyzer: <https://developer.android.com/topic/performance/app-optimization/r8-configuration-analyzer>
- Enable app optimisation / R8 full mode: <https://developer.android.com/topic/performance/app-optimization/enable-app-optimization>
- Play DEX code optimisation thresholds and `r8.json` parsing: <https://developer.android.com/google/play/vitals/code-optimization>
- Play target API requirement (API 36 from 31 Aug 2026): <https://developer.android.com/google/play/requirements/target-sdk>
- 16 KB page sizes: <https://developer.android.com/guide/practices/page-sizes>
- Edge-to-edge and Android 15 behavior changes: <https://developer.android.com/develop/ui/views/layout/edge-to-edge> and <https://developer.android.com/about/versions/15/behavior-changes-15>
- Compose BOM mapping and compileSdk compatibility: <https://developer.android.com/develop/ui/compose/bom/bom-mapping> and <https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler>
- Media3 release notes: <https://developer.android.com/jetpack/androidx/releases/media3>
- Maven metadata (versions checked 2026-12-21): `dl.google.com/dl/android/maven2/.../maven-metadata.xml`, `repo.maven.apache.org/maven2/.../maven-metadata.xml`, Gradle releases `services.gradle.org/versions/all` / `current`.

## 9. Limitations and approval gate

- Play Console is not accessible in this environment (no credentials); Google
  Play's own parsing of `r8.json`/DEX metrics cannot be observed here. Local
  AAB `r8.json`, mapping, R8 analyzer report, `bundletool` validation and
  signing checks are provided as the verifiable equivalent.
- No physical phone, hardware codec, audible-output measurement, or 16 KB
  kernel device is available; redroid Android 11/16 ARM64 containers use
  `OMX.google.*` software decoders on a 4 KB host kernel.
- No upload/rollout to Google Play was performed. Owner must review the signed
  AAB and evidence and explicitly approve closed-testing upload.
