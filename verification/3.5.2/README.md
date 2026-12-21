# SK Player 3.5.2 verification evidence

Baseline: `release/3.5.1-playstore` (`b9f21a2`, app sources identical to tag `v3.5.1-signed-rc`).
Release branch/worktree: `release/3.5.2-maintenance` / `/home/ubuntu/SK-3.5.2`.

Contents:

- `COMPLIANCE_MODERNIZATION_AUDIT.md` — Play release compliance and modernisation audit (R8 root cause, `r8.json` stats, toolchain/dependency matrix, deprecation/lint cleanup, Android 15/16 edge-to-edge, 16 KB checks, sources).
- `compliance/before_metrics.json`, `compliance/after_metrics.json` — exact before/after DEX, R8, mapping, signing, lint, unit-test, 16 KB and toolchain measurements.
- `DEVICE_AUDIT_REPORT.md` — full playback audit on Android 11 and Android 16 (baseline defects + final signed R8 build regression).
- `device-audit-android11.json`, `device-audit-android16.json` — raw per-case results from the final signed build.
- `device-audit-android11-raw.log`, `device-audit-android16-raw.log` — raw audit console logs.
- `recheck-android11.json`, `recheck-android11.log` — deterministic rechecks of the three timing-sensitive Android 11 raw-run assertions (3/3 PASS).
- `edge-audit-android11.json`, `edge-audit-android16.json`, `edge-audit.log`, `edge-evidence/` — Android 15/16 edge-to-edge/inset UI bounds checks and screenshots.
- `instrumentation.log` — `NetworkStreamScreenTest` on both devices (2/2 each, Compose v2 rule).
- `upgrade-results.json`, `upgrade-check.log` — in-place 3.5.1 (26) → 3.5.2 (27) upgrade on both devices.
- `verify-release.txt` — `tools/verify_release.sh` AAB/APK structure, signing and checksums.
- `build-clean-final.log` — clean build: 176/176 unit tests, lint 0 errors / 2 advisory warnings, debug/androidTest, signed R8 release APK + AAB (BUILD SUCCESSFUL).
- `media-fixtures.sha256.txt` — locally generated real media fixtures (ffmpeg 6.1.1), not downloaded media.
- `evidence/before/` — screenshots from the 3.5.1 release APK reproducers.
- `evidence/after/` — screenshots from the final signed 3.5.2 build (Android 11 + Android 16).

Final runtime: Android 11 **26/29 raw → 29/29 effective**, Android 16 **29/29 raw → 29/29 effective**. R8 9.5.29: DEX 3,982,452 B (3.98 MB), noObfuscation 1.76 %, noOptimization 2.58 %, noShrinking 1.84 %; mapping 170/171 app classes renamed.

The signed artifacts and checksums are in `artifacts/3.5.2/`. Nothing was uploaded to Google Play.
