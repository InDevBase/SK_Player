"""Final numbers for OVERNIGHT_8H_FINAL_REPORT.md: 46 images, rounds 14-18, two runs."""

PATH = "OVERNIGHT_8H_FINAL_REPORT.md"
src = open(PATH).read()

src = src.replace(
    "Result: `player-audio-tracks` became a real, guarded capture - the first run in this project to\n"
    "pass the 40-image bar. The subtitle sheet did not open on that run (Media3 reported no text track\n"
    "for the fixture), and that is recorded as **unverified with the reason**, not padded.",
    "Result: `player-audio-tracks` and, after one more fix, `player-subtitle-tracks` became real\n"
    "guarded captures, and the run passed the 40-image bar at **46 verified images**.\n\n"
    "The subtitle step taught something about the product as well as the harness. The first attempt\n"
    "reported \"the file exposed no text track\"; that was the harness's own conclusion about a tap\n"
    "that had missed, because the Subtitles control is the fourth item on a horizontal rail and sits\n"
    "outside a 320 dp window. `tapVisibleDesc` now scrolls the rail until the control's visible\n"
    "bounds are on screen, and the sheet it opens lists the fixture's embedded SubRip track - so\n"
    "**embedded subtitle detection and switching work on this build**. What stays unverified is the\n"
    "caption pixels (`player-subtitles-on`): the cue text never appears in the accessibility tree,\n"
    "and inventing a pass there would be exactly the kind of claim this project refuses.",
)

src = src.replace(
    "| CI `android-verify` | run **`47403807284`** on `026af90` -> **success** |",
    "| CI `android-verify` | run **`47403807284`** on `026af90` -> **success**; run **`47415591496`** on `612e387` -> **success** |",
)
src = src.replace(
    "| L12 runtime evidence | **43 verified** screenshots, 47 manifest rows, 0 missing, 0 unlisted, 10 unverified, 1 N/A |",
    "| L12 runtime evidence | **46 verified** screenshots, 48 manifest rows, 0 missing, 0 unlisted, 8 unverified, 1 N/A |",
)
src = src.replace(
    "| 13-layer audit | rounds **14** and **15 CLEAN**, both on `026af90` -> **two consecutive clean rounds** |",
    "| 13-layer audit | rounds **14/15/16 CLEAN** on `026af90` and **17/18 CLEAN** on `612e387` -> **two consecutive clean rounds, twice over** |",
)
src = src.replace(
    "| `qa/screenshots-4.1/` | 43 PNGs + `manifest.txt` + `unverified.txt` + `not-applicable.txt` |\n"
    "| `verification/audit-round-14.md`, `-15.md` | both CLEAN |",
    "| `qa/screenshots-4.1/` | 46 PNGs + `manifest.txt` + `unverified.txt` + `not-applicable.txt` |\n"
    "| `verification/audit-round-14.md` … `-18.md` | all CLEAN |",
)
src = src.replace(
    "3. **Subtitle states**: `player-subtitle-tracks` / `player-subtitles-on` need Media3 to expose a\n"
    "   text track for the fixture; it did not on this run.",
    "3. **`player-subtitles-on`**: the caption pixels cannot be proven without the cue text in the\n"
    "   accessibility tree. The sheet that lists the track *is* verified.",
)
src = src.replace(
    "**End commit** `026af90` + this documentation commit",
    "**End commit** `612e387` + this documentation commit",
)
open(PATH, "w").write(src)
print("ok")
