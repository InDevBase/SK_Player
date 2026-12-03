# SK Player — the 13 audit layers

The 4.0/4.1 missions required "two consecutive clean 13-layer audits", but the thirteen
layers were never written down: every round re-invented what to check, so the counter could
not be reproduced by anyone else and a "clean round" was an opinion rather than a result.

This file fixes that. Each layer below has one command, one machine-readable pass rule and an
honest escape hatch when the check cannot run on this machine. `tools/audit_13_layers.py`
executes every layer that can run locally and writes a round report to
`verification/audit-round-<n>.md`.

A round is **clean** only when every layer is `PASS` or `N/A` with a stated reason, and no
layer is `FAIL` or `BLOCKED`-without-reason.

## The layers

| # | Layer | Command | Clean when |
|---|---|---|---|
| L1 | Static analysis | `./gradlew lintDebug` | `0 errors` in `lint-results-debug.txt`; warning count recorded, not hidden |
| L2 | Unit tests | `./gradlew testDebugUnitTest` | every `TEST-*.xml` has `failures=0 errors=0`, and `tests > 0` |
| L3 | Build | `./gradlew assembleDebug assembleRelease assembleDebugAndroidTest` | exit 0 for all three variants |
| L4 | 16 KB page size | `tools/check_16kb.py app-debug.apk` | no non-compliant ELF segment (Play requires this from Nov 2025) |
| L5 | No experimental native code | `tools/check_no_experimental_native.py app-debug.apk` | only allow-listed `.so` entries are packaged (libass must not be there) |
| L6 | Secret sweep | `tools/audit_13_layers.py --layer L6` | no keystore, `password=`, token or private key in the tree; documented test fixtures are allow-listed by path |
| L7 | Dependency advisories | OSV `querybatch` over the declared coordinates | `0` advisories for the shipped coordinates |
| L8 | Licence compliance | scan of `THIRD_PARTY_NOTICES.md` + packaged deps | no GPL/AGPL coordinate; every new dependency listed with its licence |
| L9 | APK identity and integrity | `aapt2 dump badging`, `zipalign -c -P 16 -v 4`, `apksigner verify` | package `com.skplayer.app.debug`, versionCode `28`, versionName `4.1.0-dev`, aligned, and the signing state is **stated** (debug key or explicitly unsigned) |
| L10 | Documentation consistency | `AboutLegal.VERSION`, `versionName`, store docs | one version string everywhere; no document claims a version the APK does not have |
| L11 | Version-code monotonicity | `build.gradle.kts` history | 3.5.1 = 26 < 4.0.0-dev = 27 < 4.1.0 = 28; `release/3.5.1-playstore` untouched |
| L12 | Runtime evidence | `qa/screenshots-4.1/`, `manifest.txt`, `missing.txt` | every committed screenshot is listed in `manifest.txt`, no image exists for a step reported in `missing.txt`, and the count is reported exactly |
| L13 | CI | `gh run list --workflow=android-verify.yml` | the latest run on the current commit is green, or the failure is an attributable infrastructure fault recorded in the round report |

## Rules that make a round meaningful

1. **A screenshot without a guard is not evidence.** `missing.txt` is part of the evidence:
   a round that hides a missing capture is not clean.
2. **Device-dependent rows are never upgraded by a static check.** They stay `BLOCKED`
   however green the build is.
3. **Two consecutive rounds must run against the same commit** unless a fix was committed
   between them, in which case the second round runs on the new commit and both SHAs are
   recorded.
4. **An infrastructure failure is recorded as infrastructure**, with the HTTP status or the
   runner message — it is not counted as a clean layer and not counted as a product defect.

## Current status

See the newest `verification/audit-round-*.md` and the counter in `WORK_PROGRESS.md`.
