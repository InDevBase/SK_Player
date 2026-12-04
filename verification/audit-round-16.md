# Audit round 16 — SK Player 4.1

- Commit: `026af9086d348e0783cf2dc85ec31dfc505c3f6f`
- Layers defined in: `docs/AUDIT_13_LAYERS.md`
- Verdict: **CLEAN**
- PASS 13 · FAIL 0 · BLOCKED 0 · N/A 0

| Layer | Check | Verdict | Evidence |
|---|---|---|---|
| L1 | Static analysis (lint) | **PASS** | 0 errors, 0 warnings, 0 issues of any severity |
| L2 | Unit tests | **PASS** | 333 tests, 0 failures, 0 errors, 0 skipped |
| L3 | Build (debug/release/androidTest) | **PASS** | gradle exit 0: 109 actionable tasks: 1 executed, 108 up-to-date |
| L4 | 16 KB page alignment | **PASS** |   OK   lib/x86_64/libandroidx.graphics.path.so (all PT_LOAD aligned to >= 0x4000) |
| L5 | No experimental native code | **PASS** | OK: 4 native library/libraries packaged, all on the allow-list |
| L6 | Secret sweep | **PASS** | no secret material in the tree |
| L7 | Dependency advisories (OSV) | **PASS** | 16 coordinates, 0 advisories |
| L8 | Licence compliance | **PASS** | no copyleft licence attached to a shipped component |
| L9 | APK identity and integrity | **PASS** | com.skplayer.app.debug versionCode 28 4.1.0-dev; 16 KB aligned=True |
| L10 | Documentation consistency | **PASS** | versionName 4.1.0 vs AboutLegal.VERSION 4.1.0 |
| L11 | Version-code monotonicity | **PASS** | 4.1 build has versionCode 28; 3.5.1=26 < 4.0=27 < 4.1=28 holds |
| L12 | Runtime evidence | **PASS** | 43 verified screenshots, 47 manifest rows, 0 missing steps, 0 unlisted images, 10 unverified on this device, 1 N/A |
| L13 | CI (android-verify) | **PASS** | run 47403807284 on 026af90 (current) -> success |

A round is clean only when no layer is FAIL or BLOCKED (see the rules in `docs/AUDIT_13_LAYERS.md`).
