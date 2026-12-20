# SK Player 4.2 — RC1 verification record

Commit: `6318248` on `develop/4.2` (plus the final long-run/manifest commits after it; tag
`v4.2.0-rc1`). APK: `sk-player-4.2-rc.1.apk` (built from the preview variant, package
`com.skplayer.app.preview`, versionName `4.1.0-preview`, versionCode 28).

| gate | exact command | result | log / evidence |
|---|---|---|---|
| JVM unit tests | `./gradlew :app:testDebugUnitTest --rerun-tasks --offline` | **366 tests, 0 failures, 0 errors, 0 skipped** (28 classes; 354 existing preserved + 12 new) | `research/4.2-evidence/p6/unit-tests.txt` |
| portrait hit test | `bash harness/p4_hit_test.sh` | **14 / 14 PASS** | `research/4.2-evidence/p6/logs/p4-hit-final.log` |
| landscape toolbar | `bash harness/p4_land_toolbar.sh` | **7 / 8 PASS** — only `land-double-tap-forward`, adb cannot inject real double taps; policy unit-tested | `.../p4-landscape-final.log` |
| real-media suite | `bash harness/p5_media_suite.sh` | **15 / 15 PASS** — formats, library tap, queue, rotation, home/return, offsets, background audio + notification, 60 s stability | `.../p5-media-suite-final.log` |
| preview.6 suite | `bash harness/p6_suite.sh` | **16 / 16 PASS** — real picker, external grant, pending recreation, stored-session restore, settings refresh, all 19 dialogs sweep (no crash), library metadata, delete non-current, background sleep timer, notification actions via real shade, notification body, single-notification background checks, sleep timer after screen exit | `.../p6-suite-final.log`, `research/4.2-evidence/p6/suite.tsv` |
| perf A/B | `bash harness/p6_perf.sh before3/after2`, `before4/after3` | interaction burst janky frames **5.71 % → 2.30 %** and **9.13 % → 3.29 %**; idle frames unchanged; background CPU unchanged (~6.4 %, software decode bound); one contention-outlier run disclosed and excluded | `research/4.2-evidence/p6/perf-*.tsv`, `PERFORMANCE_REPORT.md` |
| 65-min playback | `bash harness/p6_longrun.sh 65` | playing at every sample; 30 min `livePos=1 809 796`, 60 min `livePos=3 617 648`; PSS 198.4→199.8 MB; crashes 0; one 25-min report race disclosed | `research/4.2-evidence/p6/longrun-65min.tsv`, `LONGRUN_REPORT.md` |
| final-build 30-min playback | `bash harness/p6_longrun.sh 30` | **playing at 30 min**, `livePos=1 809 681`, PSS 204.4→205.2 MB, 0 crashes, dropbox crash count unchanged | `research/4.2-evidence/p6/longrun-30min.tsv`, `LONGRUN_REPORT.md` §1b |
| lifecycle stress | `bash harness/p6_lifecycle_stress.sh` | 10 cycles, 0 failures, 0 crashes; background cycles 3/6/9 | `research/4.2-evidence/p6/lifecycle-stress.tsv` |
| 300-file library stress | `bash harness/p6_library_stress.sh` | 300 indexed, cold load 3.9 s / 2.0 s, queue 300 next/prev works, 0 crashes; scroll jank 61.36 % recorded as follow-up | `research/4.2-evidence/p6/library-stress.tsv` |
| crash scan | `dumpsys dropbox --print data_app_crash` + `crash-scan.txt` | 3 old entries from the pre-fix dialog crash; **0 new** crashes/ANRs across the final suites and captures | `research/4.2-evidence/p6/crash-scan.txt` |
| evidence | captures | 39 unique preview.6 screenshots, 17 recaptured preview.4 screenshots, 11 real-media screenshots, walkthrough 75.1 s, picker demo 34.9 s, comparison PDF | `artifacts/4.2/release-rc1/`, `research/4.2-evidence/p6/` |
| GLM audit | `python3 harness/audit_runner.py --round 22 --base 02df8b5` | round 22 failed twice on unavailable model capacity (no report invented); rounds 19/20 findings fixed; local emulator audit found/fixed E6-01..07 incl. 1 critical | `docs/4.2/GLM_AUDIT_FINDINGS.md` |

## Defects found and fixed in this round (all verified on the emulator)

| id | severity | defect | verification |
|---|---|---|---|
| E6-06 | **critical** | Video information / Sound Boost / Equalizer / Subtitle style crashed the app (nested vertical scroll) | 19-dialog sweep, pid unchanged, dropbox unchanged |
| E6-05 | high | background-audio external/library open paused + duplicate legacy notification | 3 `bg-*` checks |
| E6-01 | high | notification Stop unreachable in Android 11 shade (3-action limit) | real shade taps for all 4 actions |
| E6-07 | medium | repeated external VIEW stacked Main/Player4 activities and engines | task stays `[Main, Player4]`, new file plays |
| E6-02 | medium | Settings row kept stale value after a toggle (Compose strong skipping) | `settings-refresh-stays-open` |
| E6-03 | medium | "Play from beginning"/replay resumed | unit test + p4 resume |
| E6-04 | low | sleep timer was screen-scoped | background + after-screen-exit checks |
| G19-01..06, G20-01..11 | high..low | audit findings from the GLM rounds | unit tests + p6 suite |

## Exit criteria not met / stated limitations

* A GLM audit **round on the final code did not run** because free model capacity was unavailable
  (`Waiting for model`, two attempts). This is recorded as a failed round, not a pass.
* No physical device and no Android 12+ device were available; the hardware/API-level items listed
  in `FEATURE_MATRIX_RC1.md` remain NOT VERIFIED.
* Large-library scroll jank (61.36 % in the software container) is a recorded follow-up; the
  shared 4.1 library UI was not changed.
