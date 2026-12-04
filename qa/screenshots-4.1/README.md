# Screenshot evidence — SK Player 4.1 (46 verified images)

This directory only holds screenshots that a **real emulator run** produced and that the test
itself listed in `manifest.txt` after its guard passed.

## Provenance rule

A file may exist here only when all three are true:

1. It was pulled from the device by `tools/emulator_qa.sh` in the same run that uploaded the
   artefact (the script empties this directory first, so a stale file cannot survive).
2. Its name appears in `manifest.txt`, which the instrumentation test writes **after** the
   guard for that step passed.
3. Its step does not appear in `missing.txt`.

`tools/audit_13_layers.py` L12 fails the audit when a PNG here has no manifest line.

## Why the earlier seven images were removed

Run `47030833548` reproduced the seven PNGs from commit `59b9343` and logged `png-count: 7`,
but the emulator had captured **nothing**: `adb pull /sdcard/Pictures/SKPlayerQA` failed
(`No such file or directory`) and the script then counted the files that were already committed
in the repository. Two defects came out of that:

- `tools/emulator_qa.sh` now deletes the local output directory before pulling and prints
  `NOTHING PULLED` when the device has no screenshots.
- the test's foreground guard piped `dumpsys window | grep` through
  `UiAutomation.executeShellCommand`, which does not run a shell, so every guard failed. It now
  uses `UiDevice.currentPackageName`.

Because those seven images could not be tied to a manifest, they were deleted rather than
kept as unverifiable evidence.

## What a run must produce

`manifest.txt` (one row per verified capture: file, size, step), `missing.txt` (every step whose
guard failed), plus the view hierarchies and `qa/logcat-4.1.txt`.

## Counts on the delivered run

Run `47415591496` on `612e387`: **46** verified PNGs, 48 manifest rows (one per attempted
capture), 0 missing, 0 unlisted, 8 unverified with their reasons in `unverified.txt`, 1
not-applicable in `not-applicable.txt`. The audio-track and subtitle-track captures came from
the multi-track fixture built by `tools/make_track_fixture.py`; the deck rail is scrolled before
its off-screen controls are tapped.
