"""Updates the delivered evidence numbers to the 46-image run (47415591496 on 612e387).

The subtitle question from the previous paragraph is now answered by evidence, not by argument: the
control was off screen on the 320 dp deck, `tapVisibleDesc` scrolls to it, and the sheet it opens
lists the fixture's embedded SubRip track. That is a product finding as much as a harness one -
embedded subtitles are detected and switchable - so the report says it.
"""

import re

FINAL = "SK_PLAYER_4.1_FINAL_REPORT.md"
WORK = "WORK_PROGRESS.md"
README = "qa/screenshots-4.1/README.md"

# ---------- the 4.1 final report
src = open(FINAL).read()
src = src.replace(
    "**Session 32 update: 43 verified images** from green run `47403807284` on `026af90` - the 40-image\n"
    "target, reached by giving the harness a fixture that actually has tracks\n"
    "(`tools/make_track_fixture.py`: two AAC audio tracks and an embedded SubRip track). 47 manifest\n"
    "rows, 0 missing, 0 unlisted, 10 unverified with reasons, 1 not-applicable. Earlier rounds stopped\n"
    "at 38 with a green build; nothing here is padded, duplicates are refused, and every state that\n"
    "could not be proven is named in `unverified.txt` rather than counted as a pass.",
    "**Session 32 update: 46 verified images** from green run `47415591496` on `612e387` - the 40-image\n"
    "target, reached by giving the harness a fixture that actually has tracks\n"
    "(`tools/make_track_fixture.py`: two AAC audio tracks and an embedded SubRip track) and by\n"
    "scrolling the deck rail before tapping its fourth and fifth controls. 48 manifest rows,\n"
    "0 missing, 0 unlisted, 8 unverified with reasons, 1 not-applicable. Earlier rounds stopped at 38\n"
    "with a green build; nothing here is padded, duplicates are refused, and every state that could\n"
    "not be proven is named in `unverified.txt` rather than counted as a pass.\n\n"
    "The subtitle finding is worth stating on its own: the deck's Subtitles control was never\n"
    "missing - it sits outside a 320 dp window - and once tapped it lists the embedded SubRip track\n"
    "from the fixture, so embedded subtitle detection and switching do work on this build. What\n"
    "could not be proven is the caption pixels themselves: `player-subtitles-on` needs the cue text\n"
    "to appear in the accessibility tree, and it does not, so that state stays unverified.",
)
src = src.replace(
    "| 14 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (run `47403807284`) |\n"
    "| 15 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (same run) |",
    "| 14 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (run `47403807284`) |\n"
    "| 15 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (same run) |\n"
    "| 16 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (same run) |\n"
    "| 17 | `612e387` | **CLEAN** | 12 PASS + L13 PASS (run `47415591496`, 46 verified images) |\n"
    "| 18 | `612e387` | **CLEAN** | 12 PASS + L13 PASS (same run) |",
)
src = src.replace(
    "3. **40+ screenshots: reached.** Session 32 produced **43 verified** images with a green build",
    "3. **40+ screenshots: reached.** Session 32 produced **46 verified** images with a green build",
)
src = src.replace(
    "(`47403807284`), after `tools/make_track_fixture.py` gave the harness a file with two audio\n"
    "   tracks and an embedded SubRip track. The 10 states still in `unverified.txt` need a device\n"
    "   whose settings sheet fits 320 dp, or Media3 exposing a text track for that fixture - it did\n"
    "   not on this run, and the subtitle states are recorded rather than padded.",
    "(`47415591496`), after `tools/make_track_fixture.py` gave the harness a file with two audio\n"
    "   tracks and an embedded SubRip track, and the rail is scrolled before its off-screen controls\n"
    "   are tapped. The 8 states still in `unverified.txt` need a device whose settings sheet fits\n"
    "   320 dp, or players that expose the caption text itself.",
)
src = src.replace("`qa/screenshots-4.1/` (**43** PNGs", "`qa/screenshots-4.1/` (**46** PNGs")
open(FINAL, "w").write(src)

# ---------- work progress
w = open(WORK).read()
w = w.replace(
    "| CI `android-verify` | run **`47403807284`** on `026af90` -> **success** |",
    "| CI `android-verify` | run **`47403807284`** on `026af90` -> **success**; run **`47415591496`** on `612e387` -> **success** |",
)
w = w.replace(
    "| L12 runtime evidence | **43 verified** manifest-backed screenshots, 47 manifest rows, 0 missing, 0 unlisted, 10 unverified, 1 N/A |",
    "| L12 runtime evidence | **46 verified** manifest-backed screenshots, 48 manifest rows, 0 missing, 0 unlisted, 8 unverified, 1 N/A |",
)
w = w.replace(
    "| 13-layer audit | rounds **14** and **15 CLEAN**, both on `026af90` -> two consecutive clean rounds |",
    "| 13-layer audit | rounds **14**, **15**, **16 CLEAN** on `026af90`; **17**, **18 CLEAN** on `612e387` -> two consecutive clean rounds, twice |",
)
w = w.replace(
    "| Runtime evidence (L12) | **43 verified** manifest-backed images, 0 missing, 0 unlisted, 10 unverified, 1 N/A |",
    "| Runtime evidence (L12) | **46 verified** manifest-backed images, 0 missing, 0 unlisted, 8 unverified, 1 N/A |",
)
w = w.replace(
    "- **40+ screenshots: reached in session 32** — 43 verified with a green build "
    "(`47403807284`); earlier rounds reached 38.",
    "- **40+ screenshots: reached in session 32** — 46 verified with a green build "
    "(`47415591496`); earlier rounds reached 38.",
)
w = w.replace(
    "- **`player-subtitle-tracks` / `player-subtitles-on`**: the multi-track fixture exposes both audio\n"
    "  tracks, but Media3 reported no text track for it on this run, so the subtitle sheet never opened.\n"
    "  Recorded as unverified with that reason rather than padded.",
    "- **`player-subtitles-on`** only: the subtitle *sheet* is verified now (the control was simply off "
    "screen at 320 dp - `tapVisibleDesc` scrolls the rail to it) and it lists the fixture's embedded\n"
    "  SubRip track, so embedded subtitle detection works. The caption pixels themselves cannot be\n"
    "  proven here because the cue text never appears in the accessibility tree.",
)
open(WORK, "w").write(w)

# ---------- screenshot README
r = open(README).read()
r = r.replace(
    "# Screenshot evidence — SK Player 4.1 (43 verified images)",
    "# Screenshot evidence — SK Player 4.1 (46 verified images)",
)
r = re.sub(
    r"Run `47403807284` on `026af90`: \*\*43\*\* verified PNGs.*?built by `tools/make_track_fixture.py`\.",
    "Run `47415591496` on `612e387`: **46** verified PNGs, 48 manifest rows (one per attempted\n"
    "capture), 0 missing, 0 unlisted, 8 unverified with their reasons in `unverified.txt`, 1\n"
    "not-applicable in `not-applicable.txt`. The audio-track and subtitle-track captures came from\n"
    "the multi-track fixture built by `tools/make_track_fixture.py`; the deck rail is scrolled before\n"
    "its off-screen controls are tapped.",
    r,
    flags=re.S,
)
open(README, "w").write(r)
print("ok")
