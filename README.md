# SK Player 3.5 — release candidate

A local-first Android video player: Kotlin, Jetpack Compose, Media3 (ExoPlayer).
Package `com.skplayer.app`, minSdk 26, targetSdk 34. No backend, no accounts, no
analytics, no ads.

**Status: CONDITIONAL — external verification required.** Everything a build
container can verify passes; anything that needs a real device has not been run
and is not claimed. See [docs/FINAL_AUDIT_REPORT.md](docs/FINAL_AUDIT_REPORT.md).

| | |
|---|---|
| Version | 3.5 (`versionCode 25`) |
| Unit tests | 134, 0 failures |
| Lint | 0 errors, 0 warnings |
| Checklist | 196 PASS / 74 BLOCKED / 1 N/A of 271 |
| Findings | 67 total — 66 fixed, 1 documented (signing identity, BUG18) |

## Build and test

```bash
# needs JDK 17, Android SDK platform 34, build-tools 34.0.0
# on an arm64 host, point aapt2 at a native build (AGP ships x86-64 only):
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
  testDebugUnitTest lintDebug assembleDebug
```

The release APK is **unsigned** — no release keystore is part of this repository,
and signing keys are deliberately excluded by `.gitignore`.

## What is verified, and what is not

Verified in this environment: clean build, 134 JVM tests, lint, debug,
instrumentation and unsigned release APKs, APK metadata, archive integrity and
checksums.

Not verified (BLOCKED, needs hardware): gestures, Picture-in-Picture, TalkBack,
media-format playback, performance budgets, install/upgrade. The exact 53-step
device run is in [DEVICE_ACCEPTANCE_CHECKLIST.md](DEVICE_ACCEPTANCE_CHECKLIST.md).
Upgrading in place over 3.4 is blocked until the original signing key is supplied
(BUG18); debug keys are generated per machine, so uninstall any earlier build
before installing.

## Documentation

| Document | Contents |
|---|---|
| [docs/FINAL_AUDIT_REPORT.md](docs/FINAL_AUDIT_REPORT.md) | thirteen-layer audit, verification evidence, limitations, verdict |
| [docs/UI_UX_AUDIT.md](docs/UI_UX_AUDIT.md) | all 67 findings with root cause, fix and test |
| [docs/UI_UX_CHECKLIST.md](docs/UI_UX_CHECKLIST.md) | all 271 requirements with per-item evidence |
| [docs/TEST_MATRIX.md](docs/TEST_MATRIX.md) | test inventory, defect→test map, device matrix |
| [docs/SECURITY_AUDIT.md](docs/SECURITY_AUDIT.md) | exposure, data at rest, network policy, licences, signing |
| [DEVICE_ACCEPTANCE_CHECKLIST.md](DEVICE_ACCEPTANCE_CHECKLIST.md) | the hardware run this build still needs |
| [ARCHITECTURE.md](ARCHITECTURE.md) | 4.0 architecture and the `PlaybackBackend` seam |
| [SK_PLAYER_4.0_MASTER_PLAN.md](SK_PLAYER_4.0_MASTER_PLAN.md) | 4.0 vision, phases, acceptance, risks |
| [docs/RELEASE_NOTES_3.5.md](docs/RELEASE_NOTES_3.5.md) | user-facing changelog |
| [WORK_PROGRESS.md](WORK_PROGRESS.md) | durable progress, blockers and next action |

## Design rules that the code follows

- Every policy (gestures, seek, layout, history, sanitising, session restore,
  permissions) is pure Kotlin with no Android imports, so it is unit tested on the
  JVM.
- A diagnostic URL keeps only `scheme://host[:port]/path`: the query, fragment,
  encoded introducers, matrix parameters and in-path assignments are removed, so
  no provider-specific token name can leak into an error, a log or a clipboard
  preview. Playback URLs are never modified.
- Playback history is keyed by SHA-256, never by a raw URI; hidden folder state is
  keyed by MediaStore `BUCKET_ID`.
- No GPL/AGPL component: the shipped set is Apache-2.0 / platform APIs only
  (`docs/LICENSE_COMPATIBILITY.md`).
