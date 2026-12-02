# VERIFICATION MANIFEST — SK Player 3.5 (MX-2025 polish round)

Every value below was read back from the built files after the command in §2.

## 1. Provenance

| Item | Value |
|---|---|
| Branch | `feat/mx-2025-polish` |
| Base commit | `5f0d85f` |
| Remote | `https://github.com/officialfoneerp-tech/SK_Player` |
| Build finished | 2026-12-02T02:45Z (container clock) |
| Host | arm64 Linux container, JDK 17, Gradle 8.7, Android SDK 34 / build-tools 34.0.0 |
| Device | **none in this environment** — no screenshot or runtime comparison was possible here |

## 2. Command

```
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
  clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assembleRelease
```

Result: `BUILD SUCCESSFUL in 2m 51s` (log: `verification/mx-polish-build.log`).

## 3. Test evidence

| Class | Tests | Failures |
|---|---:|---:|
| AspectModeTest | 3 | 0 |
| DataPolicyTest | 45 | 0 |
| PermissionPolicyTest | 3 | 0 |
| PlaybackPolicyTest | 24 | 0 |
| PlaybackSessionTest | 36 | 0 |
| PlayerMathTest | 23 | 0 |
| SessionWriterTest | 6 | 0 |
| StreamLinksTest | 17 | 0 |
| TransportPlanTest | 13 | 0 |
| **Total** | **170** | **0** |

Instrumented: 2 Compose tests compiled, **not executed** (no device).

## 4. Lint evidence

`lintDebug`: **0 errors, 0 warnings**, 24 informational notes.

## 5. Artefacts

| File | Size (bytes) | SHA-256 |
|---|---:|---|
| `artifacts/SK-Player-3.5-debug.apk` | 19,582,087 | `4edaf69a8f137faf04efc4fddf9b5fc36a17b4c3d76205a0a4c5b6b859732fd0` |
| `artifacts/SK-Player-3.5-release-unsigned.apk` | 13,759,142 | `b4c1dbbd0e860dbcc767bdbca442f1d1ccf244a177438d08c142cbab54f6a319` |
| `artifacts/SK-Player-3.5-androidTest.apk` | 1,061,289 | `2c5c127b3ff114b227683c4650f954264071d02ccd866158635f4b628a98cdc1` |

`artifacts/SHA256SUMS.txt` verifies all three. Debug cert `044a7cd3…90c2`
(v2 scheme). The release APK is **unsigned** (no keystore).

Reproducibility, measured: a repeat `assembleDebug` reports `UP-TO-DATE` and
produces a byte-identical debug APK (same SHA-256 as above), so the shipped and
pre-released binary provably matches this source tree. The **unsigned** release
APK is not byte-reproducible across runs — zip entry timestamps differ — so its
recorded hash identifies the artefact in `artifacts/`, not a rebuild.

## 6. What this build does NOT claim

- **No visual equivalence with MX Player 1.99.1.** The 2025 UI was studied through
  published documentation and feature lists (see the PR body for the sources); no
  screenshot comparison was possible in this environment, and no device was
  available to observe the result.
- No runtime claim for the gesture work of the previous round (approved by the
  user on their phone, not measured here).
- 73 checklist items remain BLOCKED (PiP, TalkBack, media formats, performance,
  upgrade path).

## 7. Checklist reconciliation

197 PASS / 73 BLOCKED / 1 N/A of 271. No checklist item was promoted this round:
every change is UI polish that only a device can accept.
