# VERIFICATION MANIFEST — SK Player 3.5 (device-feedback round)

Every value below was read back from the built files after the command in §2.

## 1. Provenance

| Item | Value |
|---|---|
| Source | `06429e6` on branch `feat/device-feedback` |
| Remote | `https://github.com/officialfoneerp-tech/SK_Player` |
| Build finished | 2026-12-02T02:20Z (container clock) |
| Host | arm64 Linux container, JDK 17, Gradle 8.7, Android SDK 34 / build-tools 34.0.0 |
| Device | **none in this environment** — device feedback came from the user's phone, not from here |

## 2. Command

```
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \\
  clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease
```

Result: `BUILD SUCCESSFUL` (log: `verification/device-feedback-build.log`).

## 3. Test evidence

| Class | Tests | Failures |
|---|---:|---:|
| AspectModeTest | 3 | 0 |
| DataPolicyTest | 45 | 0 |
| PermissionPolicyTest | 3 | 0 |
| PlaybackPolicyTest | 22 | 0 |
| PlaybackSessionTest | 36 | 0 |
| PlayerMathTest | 23 | 0 |
| SessionWriterTest | 6 | 0 |
| StreamLinksTest | 17 | 0 |
| TransportPlanTest | 13 | 0 |
| **Total** | **168** | **0** |

Instrumented: 2 Compose tests compiled, **not executed** (no device here).

## 4. Lint evidence

`lintDebug`: **0 errors, 0 warnings**, 24 informational notes.

## 5. Artefacts

| File | Size (bytes) | SHA-256 |
|---|---:|---|
| `artifacts/SK-Player-3.5-debug.apk` | 19,582,087 | `ad3ad074a8edf9f76cee0c86a9390c9a3f0f683d18915f9fac33be8740305b72` |
| `artifacts/SK-Player-3.5-release-unsigned.apk` | 13,759,142 | `267f8762358ab17363a89bc1fc46caf7661fdd564c2553506bcd8b3cefb3a806` |
| `artifacts/SK-Player-3.5-androidTest.apk` | 1,061,289 | `2c5c127b3ff114b227683c4650f954264071d02ccd866158635f4b628a98cdc1` |

`artifacts/SHA256SUMS.txt` verifies all three. Debug cert `044a7cd3…90c2`
(v2 scheme); the release APK is **unsigned** (no keystore).

## 6. What this build does NOT claim

**Gesture smoothness is not verified.** The changes remove the causes that are
visible in the code — one window-brightness transaction and one
\`AudioManager.setStreamVolume\` per pointer move, and a full-player recomposition
per HUD change — but only the user's phone can confirm the feel. The same holds
for every other runtime criterion: 73 checklist items stay BLOCKED.

## 7. Checklist reconciliation

197 PASS / 73 BLOCKED / 1 N/A of 271 (unchanged this round: no checklist item was
promoted without device evidence).
