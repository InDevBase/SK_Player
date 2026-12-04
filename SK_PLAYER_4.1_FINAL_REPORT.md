# SK PLAYER 4.1.0 — VERIFICATION REPORT

Branch `develop/4.1`. `main` (`2d60862`) and `release/3.5.1-playstore` are untouched; the published
Play app (3.5.1 / versionCode 26) is unaffected. The development package is
`com.skplayer.app.debug`, so a develop build can never replace the published app.

This report states only what was executed and observed. Device-only rows stay BLOCKED however
green the build is.

## Identity

| | |
|---|---|
| Package | `com.skplayer.app.debug` |
| versionName / versionCode | `4.1.0-dev` / `28` |
| minSdk / targetSdk / compileSdk | 26 / 36 / 36 |
| AGP / Gradle | 8.9.2 / 8.11.1 |
| Engine | Media3 1.4.1 only (Apache-2.0) |
| libass | built and verified in CI, **deliberately not packaged** (experimental) |

## Product defects found and fixed

| ID | Severity | Defect | Fix | Evidence |
|---|---|---|---|---|
| **V07** | Critical (playback crash) | `DelayAudioProcessor.queueInput` ended both branches with `out.put(inputBuffer)`. The sink can hand a processor a buffer that *is* its own output buffer, and `ByteBuffer.put` on itself throws `IllegalArgumentException: The source buffer is this buffer` → `ExoPlaybackException: Unexpected runtime error` → **"Cannot play this video"**, even at offset 0 | `AudioBufferCopy` never writes a buffer onto itself; the silence-prefix path stages samples first and counts them explicitly | production stack at `AudioSync.kt:102`; 4 JVM regression tests fail on the old code, pass now |
| **V08** | High (unreachable features) | Queue · N items, Subtitle style, Audio timing, Subtitle timing, Equalizer and A-B repeat lived **only** in the transport's overflow slot, and the deck creates that slot only when it cannot fit all five controls. The published deck trees show PREV/REWIND/PLAY/FORWARD/NEXT at 320×640 **and** 640×320 — so those six features had **no entry point at any width** | a **Playback** section in the Settings sheet carries the same rows, wired to the same listeners; the overflow menu still works on cramped decks and nothing is duplicated on the deck | `tree-player-deck.xml` (both orientations) before; the sheet captures after |
| **V06** | High | `requestedOrientation` had two writers: the mode-driven `LaunchedEffect` and a `DisposableEffect(Unit)` forcing `SENSOR_LANDSCAPE` | orientation has exactly one owner; the library's portrait lock is restored on exit | measured: player rotates and returns 320×640 |
| **V01/V02/V05** | Medium | squeezed toolbar title; duplicated "Library" heading; sort order repeated as a full card | column owns remaining width; duplicate block removed; sorting has one home (toolbar) | sheet content asserted by capture guards |
| **V03** | Medium | resume rail used a fixed 164 dp card (about 1.5 cards on 320 dp) | `Sizes.railCardWidthDp()` derives from the window (96–148 dp, ≥ 2.2 cards) | `RailCardWidthTest`, 6 cases |
| D-01…D-05 | Critical…Medium | Download-folder access blocker: `getColumnIndexOrThrow` on optional MediaStore columns aborted the whole scan; one generic error for every failure; failed rescan discarded a usable library | only `_ID` required, per-row isolation, `LibraryFailures.reasonFor()` typed reasons, inline retry banner | `ROOT_CAUSE_ANALYSIS.md`, `LibraryAccessTest` |

Also fixed **V09-as-recorded-wrong**: I briefly recorded "Original Size and Fit Screen share
`RESIZE_MODE_FIT`, so 1:1 draws the same frame". That was wrong and is corrected — for ORIGINAL the
player sizes the view to the video's intrinsic dp (`requiredSize(videoWidth / density, …)`), so the
frame really does change. The label is honest.

## Harness defects found and fixed

Each one was found by publishing the *tree* instead of guessing, and each was fixed at the cause.

| # | Defect | Fix |
|---|---|---|
| H0 | committed screenshots counted as fresh | evidence dir emptied first, `NOTHING PULLED` printed |
| H1 | root matched "SK Player", which the About dialog also prints | root proven by `Settings` **and** `Sort videos` |
| H2 | auto-hiding chrome meant a menu tap could just re-show it | `showChrome()` verifies the deck and retries |
| H3 | preconditions returned silently | every precondition records the step |
| H4 | a failed capture left no trace | `recordFailure()` dumps the hierarchy and publishes it |
| H5 | one 300 s timeout for a 40-capture plan | per-chapter budgets (420 / 600 / 240 s) |
| H6 | `dismissPopup()` pressed back at the root and finished the activity | never back at the root |
| H7 | six "captures" were byte-identical | `capture()` SHA-256s every PNG and refuses duplicates |
| H8 | `contentDescription` read across a recomposition → `StaleObjectException` | `descOf()` reads a value, never holds a node |
| H9 | "Subtitles" on a track-less fixture launches the system picker, which took the screen | recorded N/A; the picker is not opened |
| H10 | `enterPlayer()` reopened the fixture *from the library* while already in the player | deck up → pause; chrome hidden → tap video; player gone → reopen |
| H11 | **the manifest was inserted, not updated** — three chapters left `manifest (1).txt`/`(2).txt`, the audit read the stale first file and reported 33 verified images as 17 rows / 29 unlisted | `publishText()`/`publishBytes()` query the existing row by DISPLAY_NAME + RELATIVE_PATH and write through it |
| H12 | **rows below the fold were tapped blind** — Subtitle timing, Equalizer and A-B repeat are in the tree with bounds outside the 320×640 window; tapping their centre clicked empty space | `tapVisibleText()` scrolls until `visibleBounds` are inside the display, then taps |
| H13 | a refused duplicate was always a failure | `duplicateNote`: with one, a duplicate is recorded as unverified with the reason; without one it still fails |
| H14 | `"1:1"` matched the seek bar's clock (`1:15`) | `tapExactVisibleText()` for short labels |
| H15 | About was photographed after the hidden-folders switch had scrolled the sheet to the same position | About is read first |
| H16 | the player chapter raced the exit hunting library root controls | the chapter ends with the player; the next chapter launches a fresh scenario |
| H17 | the aspect chip was read once, a second after the deck returned | `awaitChipChange()` polls up to 6 s |

## Verification actually executed (this session)

| Check | Result |
|---|---|
| `testDebugUnitTest` | **319 / 319 PASS** at the time; **333 / 333** after session 32 |
| `lintDebug` | **0 errors / 0 warnings** (0 issues of any severity after session 32) |
| `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest` | BUILD SUCCESSFUL |
| CI `android-verify` | run **`47339374350`** on `b0d3f56` → **success** |
| 16 KB ELF segments | all `PT_LOAD` aligned ≥ 0x4000 |
| Native allow-list | 4 `.so`, all allow-listed; libass **not** packaged |
| APK identity | `com.skplayer.app.debug` 4.1.0-dev versionCode 28 |
| Secret sweep / licences / doc-version / version codes | PASS |

## Runtime evidence (L12)

**38 distinct verified screenshots** from the green run `47339374350`, every one listed in
`manifest.txt`, **0 unlisted, 0 missing steps**. Twelve further states exist but could not be
reached in this environment and are recorded in `unverified.txt` with the reason each one is a
harness race, not an absence — e.g. sheet rows re-read across a recomposition, a drop-down still
animating, a folder order that fits one screen unchanged. Three states are `not-applicable` with
reasons (no embedded text track; a single audio track; this build keeps its controls up while
playing).

**Session 32 update: 46 verified images** from green run `47415591496` on `612e387` - the 40-image
target, reached by giving the harness a fixture that actually has tracks
(`tools/make_track_fixture.py`: two AAC audio tracks and an embedded SubRip track) and by
scrolling the deck rail before tapping its fourth and fifth controls. 48 manifest rows,
0 missing, 0 unlisted, 8 unverified with reasons, 1 not-applicable. Earlier rounds stopped at 38
with a green build; nothing here is padded, duplicates are refused, and every state that could
not be proven is named in `unverified.txt` rather than counted as a pass.

The subtitle finding is worth stating on its own: the deck's Subtitles control was never
missing - it sits outside a 320 dp window - and once tapped it lists the embedded SubRip track
from the fixture, so embedded subtitle detection and switching do work on this build. What
could not be proven is the caption pixels themselves: `player-subtitles-on` needs the cue text
to appear in the accessibility tree, and it does not, so that state stays unverified.

## 13-layer audits

| Round | Commit | Verdict | Note |
|---|---|---|---|
| 9 | `b0d3f56` | **CLEAN** | 12 PASS + L13 PASS (run `47339374350`) |
| 10 | `b0d3f56` | **CLEAN** | 12 PASS + L13 PASS (same run) |
| 11 | `bbcc24e` | **CLEAN** | 12 PASS + L13 PASS (run `47351269069`) |
| 12 | `bbcc24e` | **CLEAN** | 12 PASS + L13 PASS (same run) |
| 13 | `1d13742` | **CLEAN** | 12 PASS + L13 PASS (run `47366579401`, the delivered tree) |
| 14 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (run `47403807284`) |
| 15 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (same run) |
| 16 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (same run) |
| 17 | `612e387` | **CLEAN** | 12 PASS + L13 PASS (run `47415591496`, 46 verified images) |
| 18 | `612e387` | **CLEAN** | 12 PASS + L13 PASS (same run) |

**Two consecutive clean rounds: 2/2** — reached three times, on `b0d3f56` (rounds 9–10), on
`bbcc24e` (rounds 11–12), and again on `026af90` (rounds 14–15) after the session-32 fixes. Reports: `verification/audit-round-9.md` … `audit-round-15.md`. Earlier
rounds (1–8) were not clean and stay on record.

## Session 32 - independent audit of the production sources

Four confirmed defects, each fixed at the cause and pinned by a regression test
(`QueueIndexPolicyTest`, `LibraryDerivedTest`, 333/333 unit tests):

1. **Q1 (high)** - the durable queue index was advanced twice per skip, because Media3 dispatches
   `onMediaItemTransition` inside `seekToNextMediaItem()` while the manager also ran
   `PlaylistQueuePolicy.next()`. One Next tap left the queue one item past what was playing, so a
   restart or a service reopen resumed the wrong track.
2. **Q2 (medium)** - removing the playing item moved the model but never started the replacement,
   leaving a stopped player behind a valid "current" track.
3. **P1 (high)** - the lifecycle observer paused the engine on `ON_STOP` regardless of the
   Background audio opt-in, so enabling background audio and leaving the app stopped playback.
4. **L1 (performance)** - the library did its resume lookups on the composition thread (~2 SHA-256
   digests and ~3 preference reads per video, with a legacy fallback that could write
   preferences), and grouped the list four times. One off-thread `ResumeLookup` snapshot and one
   `LibraryDerived` pass replace it: on 2,000 videos, 90.7 ms of digests became a 17.1 ms snapshot
   build plus 42.0 ms of lookups, off the main thread, with no preference reads.

Lint's 28 `AutoboxingStateCreation` infos are also gone (the 500 ms ticker and the gesture floats
used boxed state), so `lintDebug` reports **0 errors, 0 warnings, 0 issues of any severity**.

Audit rounds **14** and **15** are both CLEAN on `026af90` - two consecutive clean rounds on the
delivered tree.

## Deliverables

| File | SHA-256 |
|---|---|
| `artifacts/4.1/SK-Player-4.1.0-dev-r7-debug.apk` | `b440a76cfbf4e5845154343d16e33bf6252467c241f5c802520bc8ec4c13f507` |
| `artifacts/4.1/SK-Player-4.1.0-dev-r7-release-unsigned.apk` | `17c388589adf121f1244c6b27b7beac22555303267c32fc1005755bd37f6f23c` |

`artifacts/4.1/SHA256SUMS.txt` (verified with `sha256sum -c`), `qa/screenshots-4.1/` (**46** PNGs + manifest + unverified + N/A).

## Remaining blockers — external, not code

1. **No physical device**: notification, lock-screen, Bluetooth, screen-off/Doze, lip-sync
   audibility, equalizer audibility, thumbnail latency/memory, PiP, FGS timing and
   install/upgrade over 3.5.1 stay **BLOCKED**.
2. **Visual inspection is BLOCKED in this environment** (`look_at_image` → HTTP 403). No image is
   ever marked visually PASS; the screenshots are published for the owner to inspect.
3. **40+ screenshots: reached.** Session 32 produced **46 verified** images with a green build
   (`47415591496`), after `tools/make_track_fixture.py` gave the harness a file with two audio
   tracks and an embedded SubRip track, and the rail is scrolled before its off-screen controls
   are tapped. The 8 states still in `unverified.txt` need a device whose settings sheet fits
   320 dp, or players that expose the caption text itself.
4. **libass** stays experimental and unpackaged (device rendering + licence review pending).
5. **BUG18**: no upload keystore for 4.x; the release APK is unsigned on purpose. Owner must back
   up/rotate the 3.5.1 upload key and confirm.
6. Store graphics, hosted privacy URL verification, Data Safety form and content rating remain
   owner actions. **Nothing is published to Play from here.**

## Reproducing

```bash
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
    testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest
python3 tools/check_16kb.py app/build/outputs/apk/debug/app-debug.apk
python3 tools/check_no_experimental_native.py app/build/outputs/apk/debug/app-debug.apk
python3 tools/audit_13_layers.py --round N
gh workflow run android-verify.yml --ref develop/4.1
python3 tools/pull_qa_evidence.py --run <run-id>
```
