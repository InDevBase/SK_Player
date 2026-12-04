# Audit round 5 — SK Player 4.1

- Commit: `7e2dda18cc3e5d62d0db701feea4e14f451c479d`
- Layers defined in: `docs/AUDIT_13_LAYERS.md`
- Verdict: **NOT CLEAN**
- PASS 11 · FAIL 2 · BLOCKED 0 · N/A 0

| Layer | Check | Verdict | Evidence |
|---|---|---|---|
| L1 | Static analysis (lint) | **PASS** | 0 errors, 0 warnings |
| L2 | Unit tests | **PASS** | 319 tests, 0 failures, 0 errors, 0 skipped |
| L3 | Build (debug/release/androidTest) | **PASS** | reused existing artefacts (--skip-build) |
| L4 | 16 KB page alignment | **PASS** |   OK   lib/x86_64/libandroidx.graphics.path.so (all PT_LOAD aligned to >= 0x4000) |
| L5 | No experimental native code | **PASS** | OK: 4 native library/libraries packaged, all on the allow-list |
| L6 | Secret sweep | **PASS** | no secret material in the tree |
| L7 | Dependency advisories (OSV) | **PASS** | 16 coordinates, 0 advisories |
| L8 | Licence compliance | **PASS** | no copyleft licence attached to a shipped component |
| L9 | APK identity and integrity | **PASS** | com.skplayer.app.debug versionCode 28 4.1.0-dev; 16 KB aligned=True |
| L10 | Documentation consistency | **PASS** | versionName 4.1.0 vs AboutLegal.VERSION 4.1.0 |
| L11 | Version-code monotonicity | **PASS** | 4.1 build has versionCode 28; 3.5.1=26 < 4.0=27 < 4.1=28 holds |
| L12 | Runtime evidence | **FAIL** | 46 verified screenshots, 17 manifest rows, 0 missing steps, 29 unlisted images |
| L13 | CI (android-verify) | **FAIL** | run 47307809789 on 7e2dda1 (current) -> failure |

A round is clean only when no layer is FAIL or BLOCKED (see the rules in `docs/AUDIT_13_LAYERS.md`).
