"""Brings the verification/evidence/audit tables in the 4.1 report up to the session-32 run.

The tables are history: earlier rows are kept exactly as they were measured, and the session-32
row is added underneath with the run id and commit that produced it.
"""

PATH = "SK_PLAYER_4.1_FINAL_REPORT.md"
src = open(PATH).read()

old_tail = """**40+ was not reached: 41 was the best single run, 38 is the set delivered with a green build.**
The difference is not padding: duplicates are refused, and anything that could not be proven is
named in `unverified.txt` rather than counted as a pass."""

new_tail = """**Session 32 update: 43 verified images** from green run `47403807284` on `026af90` - the 40-image
target, reached by giving the harness a fixture that actually has tracks
(`tools/make_track_fixture.py`: two AAC audio tracks and an embedded SubRip track). 47 manifest
rows, 0 missing, 0 unlisted, 10 unverified with reasons, 1 not-applicable. Earlier rounds stopped
at 38 with a green build; nothing here is padded, duplicates are refused, and every state that
could not be proven is named in `unverified.txt` rather than counted as a pass."""

assert old_tail in src
src = src.replace(old_tail, new_tail, 1)

old_table = """| 13 | `1d13742` | **CLEAN** | 12 PASS + L13 PASS (run `47366579401`, the delivered tree) |"""
new_table = old_table + """
| 14 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (run `47403807284`) |
| 15 | `026af90` | **CLEAN** | 12 PASS + L13 PASS (same run) |"""
assert old_table in src
src = src.replace(old_table, new_table, 1)

src = src.replace(
    "**Two consecutive clean rounds: 2/2** — reached twice, on `b0d3f56` (rounds 9–10) and again on\n"
    "`bbcc24e` (rounds 11–12), with round 13 repeating it on the delivered tree `1d13742`.",
    "**Two consecutive clean rounds: 2/2** — reached three times, on `b0d3f56` (rounds 9–10), on\n"
    "`bbcc24e` (rounds 11–12), and again on `026af90` (rounds 14–15) after the session-32 fixes.",
)

old_verify = """| `testDebugUnitTest` | **319 / 319 PASS** |
| `lintDebug` | **0 errors / 0 warnings** |"""
new_verify = """| `testDebugUnitTest` | **319 / 319 PASS** at the time; **333 / 333** after session 32 |
| `lintDebug` | **0 errors / 0 warnings** (0 issues of any severity after session 32) |"""
assert old_verify in src
src = src.replace(old_verify, new_verify, 1)

open(PATH, "w").write(src)
print("ok")
