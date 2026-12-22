# Phase 2 functional fixes and regression-test review

Date: 2026-12-22 · Branch `develop/4.2` · Checkpoint recovered: `370ffec` (latest pushed before this design pass)
Fix commit reviewed: `1c497ae fix(4.2): unify resume history, bound thumbnails, selection mode and R8 release`
Scope: review only — no application code changed in this design pass.

## 1. What the fix commit delivered

| Fix | Implementation (source) | Test / evidence |
|---|---|---|
| Unified resume history | `ui/player4/Player4State.kt` now writes through `data/PlaybackHistory.kt` (hashed `h_<sha256>` keys). `data/ResumeMigration.kt` safely migrates legacy raw `pos:`/`dur:` entries from `sk_player_p4.xml`, preserving newer unified entries and player settings (`resume`, `auto_hide_ms`, `seek_step_s`). | `Phase2FixTest` (`legacyPlayerPositionsMigrateOnlyWhenUnifiedEntryIsMissing`, `legacyDurationsMigrateIndependentlyAndInvalidValuesAreIgnored`, `legacyMigrationKeysAreExactlyTheRawResumeKeys`, `hashedStoreNeverStoresRawUrisAndDurationKeysAreNotPositions`, `legacyEntriesFromBothStoresProduceOneUnifiedRecord`). |
| Library resume precomputation | `ResumeLookup` / `LibraryDerived` precompute resume points outside the UI thread; `unknownResumePointIsAbsentFromDerivedMap`. | `Phase2FixTest` tests `libraryDerivedPrecomputesResumePointsForTheList`, `unknownResumePointIsAbsentFromDerivedMap`. |
| Bounded thumbnails | `VideoThumbnail.kt`: decode jobs capped to 3 concurrent IO workers, byte-bounded cache, separate small and row sizes. | Jank evidence TSVs under `research/4.2-evidence/phase2/jank/` (`perf-fixed-*.tsv`, `perf-rc1-paired.tsv`). |
| Decoder read-back | `Media3Backend.kt` / `Player4State.kt` preserve decoder read-back across repeat-one same-media transitions. | Source review; device observation still shows `decoder=none` after some system dialogs on Android 16 (separate honesty finding in `PHASE2_JANK_RESUME_INVESTIGATION.md` §3). |
| Folder selection mode | Long-press selects folders (`FolderSelection.kt`); Hide remains an explicit action in the selection bar and folder menu. | `Phase2FixTest` `longPressSelectsAndTogglesFoldersWithoutHiding`; Android device harness section E (selection tests). |
| Version metadata | `AboutLegal.kt` derives version from `BuildConfig.VERSION_NAME`; preview build reports `4.2.0-preview`, versionCode 29. | `Phase2FixTest` `versionIsThe42BuildVersion`; device harness `version-package` PASS. |
| R8 shrinking | `app/build.gradle.kts`, `proguard-rules.pro`: code + resource shrinking enabled; unsigned release APK 19.38 MB → 7.83 MB. | `app/build/outputs/apk/release/app-release-unsigned.apk` 7,825,612 bytes (2026-12-21 08:57). |
| JVM suite | Full unit suite 375 tests, 0 failures, 0 errors. | 29 XML files in `app/build/test-results/testDebugUnitTest/` dated 2026-12-21 18:50 (`Phase2FixTest` 9 tests). |

## 2. Jank measurements (from committed TSVs, local redroid Android 11)

- RC1 baseline (Phase 2 audit): 61.36 % janky frames on a 300-file stress library.
- Paired baseline `perf-rc1-paired.tsv`: 14.29 / 22.45 / 26.00 / 8.70 % (4 reps).
- Fixed runs: `perf-fixed-paired.tsv` 10.34 / 8.62 / 23.33 / 10.91 %; `perf-fixed-c2.tsv` 23.53 / 16.00 / 10.20 / 19.57 %; `perf-fixed-nogate.tsv` 12.77 / 12.00 / 32.00 / 12.77 %; `perf-fixed-v1.tsv` 28.09 / 100.00 / 23.33 / 21.31 % (first, noisier iteration).
- Read: clear improvement over 61 % but high variance; one `perf-fixed-v1` 100 % sample shows the harness/environment is sensitive. **Open item:** re-measure the final build with the same paired protocol before claiming a stable target.

## 3. Device regression harness status (OPEN)

`harness/phase2_device_test.py` targets the local redroid Android 11 emulator (`localhost:5555`) and writes `research/4.2-evidence/phase2/fixes/device-tests.tsv` (currently untracked, from a run on the 18:50 preview APK).

Recorded results in that run:

| check | result | detail |
|---|---|---|
| version-package | PASS | `versionCode=29 versionName=4.2.0-preview` |
| legacy-migration-safe | **FAIL** | `ui_continue=False flag=True raw_left=False h53=18089 h54=2355 h22=3486 dur53=60000` |
| player-resumes-migrated-position | **FAIL** | `livePos=19061 clip=…media/53 decoder=OMX.google.h264.decoder` |
| player-writes-unified-history-and-library-updates | PASS | `saved_h53=25967 raw_left=False home_ui=True` |

Harness-condition analysis (source read):
- The migration itself ran: flag set, raw keys removed, hashed entries present (`h53=18089`, `h54=2355`, existing `h22=3486` preserved, `dur53=60000`). The FAIL combines that with `ui_ok=False` — the Home tree did not show `Continue watching` within the fixed 4 s wait after `am start`. Likely timing/state of the launcher screen rather than migration data loss, but **unproven**.
- `player-resumes-migrated-position` compares the live player position to the migrated value; `livePos=19061` vs migrated 18089 is ~0.97 s of playback later. Likely a tolerance bug in the harness (it reads after playback starts), not a resume failure, but **unproven**.
- Both rows are stale (untracked, generated before the integration docs commit) and must be re-run and triaged; do not cite them as passing.

Other still-open device checks from `ANDROID16_REGRESSION.md`:
- Double-tap seek: NOT VERIFIED on Android 16 (two sequential Emuly input calls fall outside the double-tap window); rule is unit-tested.
- PiP action button tap: PARTIAL on Android 16 (auto-enter, bounds, continuity verified; overlay not exposed to the UI tree).
- Physical-device-only: sensor rotation, TalkBack speech, thermal — NOT VERIFIED.
- Android 10/11/12+? — local redroid API 30 and Emuly API 36 cover two ends; intermediate API levels are not separately regression-tested.

## 4. Audit findings (F1–F12) disposition at `1c497ae`

| Finding | Status at fix commit |
|---|---|
| F1 resume split | **Fixed** (unified store + migration) — regression harness timing check open (above). |
| F2 header subtitle truncation / sort unreadable | **Open** — `subtitleText` still concatenates counts + sort into one `maxLines = 1` line; no separate sort control. Addressed as a design change in the three concepts. |
| F3 version shows 4.1.0 | **Fixed** (BuildConfig + 4.2.0 / code 29). |
| F4 folder view loses sort/search/network | **Open** — `if (folder == null)` gating remains in `LibraryScreen.kt`; concepts keep sort/search inside folders. |
| F5 clipboard dismiss 32 dp | **Open** — 32 dp `IconButton` unchanged; concepts enforce 48 dp targets. |
| F6 no 4.2 mini-player in Library | **Open** — `NowPlayingBar` still early-returns for `preview` build; concepts include a 4.2-aware now-playing strip slot. |
| F7 Settings affordance / clipped About | **Open** — drag handle remains a very low-contrast 44×4 pill; concepts give Settings a visible header/close and explicit sections. |
| F8 badge/thumbnail competition | **Open** (visual) — addressed in concepts with reserved corners and calmer scrims. |
| F9 unknown metadata omitted | **Open** — concepts label unknowns explicitly where shown. |
| F10 9–11 sp overlay type | **Open** — concepts use an 11 px floor and stronger overlay scrims. |
| F11 hide discoverability | **Partially addressed** — selection bar + menu Hide now explicit; long-press selection implemented. |
| F12 edge-to-edge / permissions | **Verified PASS** on Android 16; retained. |

## 5. Recommendation for the implementation phase (after owner approval)

1. Re-run `harness/phase2_device_test.py` with deterministic waits (wait for Home idle instead of fixed 4 s) and a start-position tolerance read at first frame; capture results before code work begins.
2. Implement the approved design concept and the open functional findings together (header summary/sort separation, folder actions, mini-player, Settings layout, 48 dp fix) in one scoped change set, then rerun JVM suite + device harness + jank protocol.
3. Do not touch `v4.2.0-rc1`, `release/3.5.2-maintenance`, or Google Play testing configuration. No plan purchases.
