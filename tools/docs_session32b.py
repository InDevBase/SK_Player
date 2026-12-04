"""Refreshes the 4.1 final report and the screenshot README to the session-32 measurements."""

FINAL = "SK_PLAYER_4.1_FINAL_REPORT.md"
src = open(FINAL).read()

src = src.replace(
    "| `artifacts/4.1/SK-Player-4.1.0-dev-r6-debug.apk` | `3d988a2c2680288c5ff5c1dc012f5600ee67b956bac074c4d313628430866028` |",
    "| `artifacts/4.1/SK-Player-4.1.0-dev-r7-debug.apk` | `b440a76cfbf4e5845154343d16e33bf6252467c241f5c802520bc8ec4c13f507` |",
)
src = src.replace(
    "| `artifacts/4.1/SK-Player-4.1.0-dev-r6-release-unsigned.apk` | `24acaf223e6630d420a61182941ef5906ea2ae0cad42b0520765c0ebee136961` |",
    "| `artifacts/4.1/SK-Player-4.1.0-dev-r7-release-unsigned.apk` | `17c388589adf121f1244c6b27b7beac22555303267c32fc1005755bd37f6f23c` |",
)
src = src.replace(
    "`artifacts/4.1/SHA256SUMS.txt`, `qa/screenshots-4.1/` (38 PNGs + manifest + unverified + N/A).",
    "`artifacts/4.1/SHA256SUMS.txt` (verified with `sha256sum -c`), `qa/screenshots-4.1/` "
    "(**43** PNGs + manifest + unverified + N/A).",
)
src = src.replace(
    "3. **40+ screenshots**: 38 verified with a green build (41 best single run). The remaining states\n"
    "   are listed in `unverified.txt` and cannot be reached without a device whose settings sheet fits\n"
    "   a 320 dp window and whose fixtures carry embedded subtitle/audio tracks.",
    "3. **40+ screenshots: reached.** Session 32 produced **43 verified** images with a green build\n"
    "   (`47403807284`), after `tools/make_track_fixture.py` gave the harness a file with two audio\n"
    "   tracks and an embedded SubRip track. The 10 states still in `unverified.txt` need a device\n"
    "   whose settings sheet fits 320 dp, or Media3 exposing a text track for that fixture - it did\n"
    "   not on this run, and the subtitle states are recorded rather than padded.",
)
src = src.replace(
    "| Runtime evidence (L12) | **38 verified**",
    "| Runtime evidence (L12) | **43 verified**",
)

marker = "## Deliverables"
addition = """## Session 32 - independent audit of the production sources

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

"""
if marker in src and "Session 32 - independent audit" not in src:
    src = src.replace(marker, addition + marker, 1)

open(FINAL, "w").write(src)

README = "qa/screenshots-4.1/README.md"
rd = open(README).read()
if "43" not in rd.split("\n")[0]:
    rd = rd.replace(
        "# Screenshot evidence — SK Player 4.1",
        "# Screenshot evidence — SK Player 4.1 (43 verified images)",
        1,
    )
    rd = rd.rstrip() + """

## Counts on the delivered run

Run `47403807284` on `026af90`: **43** verified PNGs in `manifest.txt` (47 rows, one per attempted
capture), 0 missing, 0 unlisted, 10 unverified with their reasons in `unverified.txt`, 1
not-applicable in `not-applicable.txt`. The audio-track capture came from the multi-track fixture
built by `tools/make_track_fixture.py`.
"""
    open(README, "w").write(rd)
print("ok")
