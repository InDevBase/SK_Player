# SK PLAYER 4.1.0 — VERIFICATION REPORT

Branch `develop/4.1`, created from the verified 4.0 baseline `79391cd`. `main` (`2d60862`) and
`release/3.5.1-playstore` are untouched; the published Play app (3.5.1 / versionCode 26) is
unaffected. The development package is `com.skplayer.app.debug`, so a develop build can never
replace the published app.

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

## What was delivered

| Area | State |
|---|---|
| **P1 — Download-folder access blocker** | **FIXED at source** (D-01…D-05), regression-tested, folder navigation captured on the emulator |
| **P2 — sorting/settings redesign** | **DONE** — one toolbar Sort control + compact drop-down replaced five permanent Settings rows; the duplicated "Library" block and the second sorting card are gone |
| **P3 — premium UI/UX + performance** | **DONE for what is measurable without a screen**: window-derived rail sizing (V03), a measured WCAG legibility gate, one orientation owner (V06), lint 35 → **0 warnings** |
| **P4 — emulator QA + screenshots** | **PARTIAL — 28** manifest-backed, guard-verified, pixel-distinct captures (run `47292414534`); 3 states recorded N/A with reasons. **Not 40+** |
| 13-layer audits | **12 PASS, L13 FAIL** in rounds 1–3 — **0/2 clean rounds**. L13 needs a green CI run and the emulator harness still races at the lock chapter |

## Defects found and fixed

| ID | Severity | Defect | Fix |
|---|---|---|---|
| **V07** | Critical (playback crash) | `DelayAudioProcessor.queueInput` ended both branches with `out.put(inputBuffer)`. The audio pipeline can hand the processor a buffer that *is* its own output buffer, and `ByteBuffer.put` on itself throws `IllegalArgumentException: The source buffer is this buffer` — surfaced as `ExoPlaybackException: Unexpected runtime error` → **"Cannot play this video"**. Playback failed outright whenever the delay processor was in the sink chain, even at offset 0 | `AudioBufferCopy` encapsulates both copy rules and never writes a buffer onto itself; the silence-prefix path stages its samples first, and the sample count is explicit because a grown aliased buffer's `remaining()` also covers the prefix. 4 new JVM regression tests (aliased/distinct × pass-through/prefix) fail on the old code with the production exception |
| **V06** | High | `requestedOrientation` had two writers: the mode-driven `LaunchedEffect` and a `DisposableEffect(Unit)` that forced `SENSOR_LANDSCAPE` unconditionally. Portrait could be silently overridden, and the window stayed landscape after leaving the player | the `DisposableEffect` only keeps the screen awake and the bars hidden; orientation has exactly one owner and the library's portrait lock is restored on exit |
| **V01** | Medium | The library toolbar title collapsed to "SK Pl…" because the text column used `weight(1f, fill = false)` beside the logo and three action icons | column owns the remaining width, `titleMedium` |
| **V02/V05** | Medium | The Settings sheet opened with a second "Library" heading and repeated the sort order as a full card | both removed; sorting has one home (the toolbar) |
| **V03** | Medium | The resume rail used a fixed 164 dp card: on a 320 dp screen barely 1.5 cards were visible, so the rail read oversized and half empty | `Sizes.railCardWidthDp()` derives the width from the window (≥ 2.2 cards, 96–148 dp, clamped, monotonic) — `RailCardWidthTest` holds it to those properties |
| D-01 | Critical | A failed rescan discarded a usable library and showed a full-screen error | error state only when there is no data; failed refresh keeps the list with an inline retry banner |
| D-02 | Critical | `getColumnIndexOrThrow` on optional MediaStore columns aborted the whole scan (the reported "Download has 2 videos but cannot be opened") | only `_ID` required, all other columns optional with defaults, per-row isolation |
| D-03 | High | One generic "check storage permission" message for every failure | typed reasons `PERMISSION` / `QUERY_FAILED` / `UNAVAILABLE` |
| D-04 | High | `runCatching { }.getOrNull()` threw the exception type away | `LibraryScanException` + pure `LibraryFailures.reasonFor()` |
| D-05 | Medium | `IS_PENDING` rejection was handled by a second query that also lost its cause | explicit fallback query that rethrows a classified failure |

Dev-APK signing (BUG18) remains untouched: no key was created, replaced or published, and the
normal release build is still unsigned on purpose.

## Harness defects found and fixed (evidence integrity)

These are not product defects, and they matter as much: each one made the QA output claim
something it had not observed.

| ID | Defect | Fix |
|---|---|---|
| H0 | `tools/emulator_qa.sh` counted the **committed** screenshots as fresh captures when the pull failed: a run that captured nothing still logged `png-count: 7` | the evidence directory is emptied first, `NOTHING PULLED` is printed when the device has none, and the manifest is pulled too |
| H1 | `atLibraryRoot()` matched the text `SK Player`, which the About/legal dialog also prints, so it reported "at the root" over a dialog | the root needs **two** controls that only exist with no folder/sheet/dialog open: `Settings` + `Sort videos` |
| H2 | the chrome auto-hides, so a tap meant to open a menu could merely re-show the chrome | `showChrome()` verifies the deck and retries; every menu opener verifies a real row first |
| H3 | `driveNetworkStream`/`driveSorting`/`driveSearch` returned silently when a precondition failed | every precondition records the step in `missing.txt` |
| H4 | a failed capture left no trace of what was on screen | `recordFailure()` dumps the hierarchy and publishes `missing-<step>.xml` — this is what exposed V07 |
| H5 | the test's own 300 s cap was inherited from a 20-capture plan; the 40-capture set timed out after three images | 900 s budget, and the probe/swipe costs were cut so the budget is not spent on gestures that find nothing |
| H6 | `dismissPopup()` pressed system back unconditionally; at the library root the BackHandler is disabled, so it finished the activity and every later step failed | never press back at the root; close a drop-down by tapping empty space |
| H7 | six planned captures were byte-identical (the same deck satisfied four guards) | `capture()` hashes every PNG and **refuses** a duplicate, recording which earlier image it matched |

## Verification actually executed

| Check | Result |
|---|---|
| `testDebugUnitTest` | **319 / 319 PASS** |
| `lintDebug` | **0 errors / 0 warnings** (was 35 warnings) |
| `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest` | exit 0 |
| 16 KB ELF segments | all `PT_LOAD` aligned to ≥ 0x4000 |
| APK packaging alignment | `zipalign -c -P 16` OK; identity `com.skplayer.app.debug` versionCode 28 |
| Native allow-list | 4 packaged `.so`, all allow-listed, libass **not** packaged |
| Secret sweep | no keystore, password literal, private key or token in the tree |
| Dependency advisories | 16 coordinates, **0** OSV advisories |
| Licence compliance | no GPL/AGPL/SSPL coordinate |
| Documentation consistency | `versionName` 4.1.0 vs `AboutLegal.VERSION` 4.1.0 |

## PASS / FAIL / BLOCKED / N/A

Counts are recorded per audit round in `verification/audit-round-*.md`; the newest round is the
authoritative one. Device-dependent rows — notification, lock-screen, Bluetooth routing,
screen-off/Doze, lip-sync audibility, equalizer audibility, thumbnail latency/memory, PiP, FGS
timing, install/upgrade over 3.5.1 — are **BLOCKED**: there is no physical device here and no
hardware acceleration locally.

Visual inspection is **BLOCKED** in this environment (`look_at_image` returns HTTP 403), so no
image is ever marked visually PASS. Screenshots are published for the owner to inspect.

libass stays **experimental** (N/A for the shipped APK). NAS/SMB/FTP/SFTP/DLNA, AdMob, billing,
cloud sync and analytics are out of scope for this mission.

## Reproducing

```bash
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
    testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest
python3 tools/check_16kb.py app/build/outputs/apk/debug/app-debug.apk
python3 tools/check_no_experimental_native.py app/build/outputs/apk/debug/app-debug.apk
python3 tools/audit_13_layers.py --round N
gh workflow run android-verify.yml --ref develop/4.1     # emulator QA + screenshots
python3 tools/pull_qa_evidence.py --run <run-id>         # lay the artefacts out as evidence
```

## Remaining external blockers

1. No physical device → every runtime/device row stays BLOCKED.
2. No image inspection (`HTTP 403`) → the visual audit stays BLOCKED.
3. BUG18: no upload keystore was created for 4.x; the normal release APK is unsigned on purpose.
4. Store graphics, hosted privacy URL verification, Data Safety and content rating remain owner
   actions; nothing is published to Play from here.
