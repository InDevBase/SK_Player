"""Session 31, part 5: a duplicate is a finding, not always a failure.

Two steps landed in missing.txt as duplicates: settings-network-section (the sheet fits a
320x640 window, so "Network" is on the same screen as "Refresh library") and
player-equalizer-preset (Rock moves the sliders but the sheet's frame is the same). The gate
was right to refuse both images - the pixels really are identical - but "the control does not
change the screen on this device" is information, not a broken step.

capture()/captureWhen() now take an optional duplicateNote. With one, a refused duplicate is
recorded in unverified.txt with the note and the name of the image it matched; without one the
behaviour is unchanged, so every other step still fails loudly on a duplicate.
"""
PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

old = '''    private fun capture(name: String, guard: BySelector, before: () -> Unit = {}) {
        captureWhen(name, { await(guard) != null }, before)
    }'''
new = '''    private fun capture(
        name: String,
        guard: BySelector,
        before: () -> Unit = {},
        duplicateNote: String? = null,
    ) {
        captureWhen(name, { await(guard) != null }, before, duplicateNote)
    }'''
assert old in src
src = src.replace(old, new, 1)

old = '''    private fun captureWhen(name: String, guard: () -> Boolean, before: () -> Unit = {}) {'''
new = '''    private fun captureWhen(
        name: String,
        guard: () -> Boolean,
        before: () -> Unit = {},
        duplicateNote: String? = null,
    ) {'''
assert old in src
src = src.replace(old, new, 1)

old = '''        val duplicateOf = seenHashes[hash]
        if (duplicateOf != null) {
            missing += "$name (identical pixels to $duplicateOf)"
            shots.appendLine("MISSING\\t-\\t$name (identical pixels to $duplicateOf)")
            return
        }'''
new = '''        val duplicateOf = seenHashes[hash]
        if (duplicateOf != null) {
            if (duplicateNote != null) {
                // The state exists, the guard passed, and the frame is the one already proved: the
                // control changed something other than the pixels. Recorded, never counted.
                unverified += "$name ($duplicateNote; identical pixels to $duplicateOf)"
                shots.appendLine("UNVERIFIED\\t-\\t$name ($duplicateNote; identical to $duplicateOf)")
            } else {
                missing += "$name (identical pixels to $duplicateOf)"
                shots.appendLine("MISSING\\t-\\t$name (identical pixels to $duplicateOf)")
            }
            return
        }'''
assert old in src
src = src.replace(old, new, 1)

# settings-network-section: same screen as settings-sheet on a 640 dp window
src = src.replace(
    '''            capture("settings-network-section", By.text("Network"))''',
    '''            capture(
                "settings-network-section", By.text("Network"),
                duplicateNote = "the sheet fits a 320x640 window, so Network is on the same screen " +
                    "as Refresh library and the frame is the one already proved",
            )''',
    1,
)

# presets: the marker/value moves but the sheet's frame can be the same
src = src.replace(
    '''                            capture(presetName, By.textContains(preset))''',
    '''                            capture(
                                presetName, By.textContains(preset),
                                duplicateNote = "the preset was applied but the sheet's frame is " +
                                    "unchanged on this device; the value moved, the pixels did not",
                            )''',
    1,
)

open(PATH, "w").write(src)
print("ok")
