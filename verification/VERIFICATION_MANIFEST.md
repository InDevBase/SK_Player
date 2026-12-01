# VERIFICATION MANIFEST — SK Player 3.5 release candidate

One record that ties the numbers in the documentation to the artefacts they
describe. Every value below was produced by the command in §2 in this
environment, read back from the built files; nothing is estimated.

## 1. Provenance

| Item | Value |
|---|---|
| Source | `9148147` (`fix/audit-round-6`), merged into `main` by the pull request |
| Remote | `https://github.com/officialfoneerp-tech/SK_Player` |
| Build finished | 2026-12-01T20:29Z (container clock) |
| Host | arm64 Linux container, JDK 17, Gradle 8.7, Android SDK 34 / build-tools 34.0.0 |
| Device | **none** — no emulator (`/dev/kvm` absent), no `adb` target |

## 2. Command

```
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
  clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease
```

Result: `BUILD SUCCESSFUL` (full log: `verification/round6-build.log`).

## 3. Test evidence

| Class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| AspectModeTest | 3 | 0 | 0 | 0 |
| DataPolicyTest | 45 | 0 | 0 | 0 |
| PermissionPolicyTest | 3 | 0 | 0 | 0 |
| PlaybackPolicyTest | 20 | 0 | 0 | 0 |
| PlaybackSessionTest | 36 | 0 | 0 | 0 |
| PlayerMathTest | 19 | 0 | 0 | 0 |
| SessionWriterTest | 6 | 0 | 0 | 0 |
| StreamLinksTest | 17 | 0 | 0 | 0 |
| TransportPlanTest | 8 | 0 | 0 | 0 |
| **Total** | **157** | **0** | **0** | **0** |

Instrumented: 2 Compose tests **compiled**, not executed (no device).

## 4. Lint evidence

`lintDebug`: **0 errors, 0 warnings**, 24 informational notes
(`app/build/reports/lint-results-debug.xml`).

## 5. Artefacts

| File | Size (bytes) | SHA-256 | Signed |
|---|---:|---|---|
| `artifacts/SK-Player-3.5-debug.apk` | 19,565,703 | `e6a82c06a503c4d5bc71782e64d89e0324df85af2f53bb73bf68cdf57dd1ca8a` | debug key `044a7cd3…90c2`, v2 scheme |
| `artifacts/SK-Player-3.5-release-unsigned.apk` | 13,759,142 | `8ffe212b4cd3babff32602796b82c396fb38a0ac1e956ae653554a56bf547cb3` | **none** (no release keystore) |
| `artifacts/SK-Player-3.5-androidTest.apk` | 1,061,289 | `2c5c127b3ff114b227683c4650f954264071d02ccd866158635f4b628a98cdc1` | debug key |

`artifacts/SHA256SUMS.txt` verifies all three (`sha256sum -c` → 3× OK).

APK identity: `com.skplayer.app`, versionName `3.5`, versionCode `25`,
minSdk 26, targetSdk 34. `unzip -t`: no errors in all three APKs.

## 6. What this manifest does NOT claim

- No runtime behaviour on a device: gestures, PiP, TalkBack, media formats,
  performance, install/upgrade. 73 checklist items remain BLOCKED.
- No release signature and no in-place upgrade path (BUG18).
- No dependency CVE scan (no scanner or advisory database offline).
- No screenshots or rendered-pixel verification.

## 7. Checklist reconciliation

| Phase | Items | PASS | BLOCKED | N/A |
|---|---:|---:|---:|---:|
| 1 — Player stability | 72 | 68 | 4 | 0 |
| 2 — Responsive UI/UX | 38 | 34 | 4 | 0 |
| 3 — Library and security | 57 | 56 | 1 | 0 |
| 4 — QA and release | 104 | 39 | 64 | 1 |
| **Total** | **271** | **197** | **73** | **1** |

197 PASS + 1 N/A = 198 of 198 non-blocked items verified (100 %);
197 of 271 total (72.7 %).
