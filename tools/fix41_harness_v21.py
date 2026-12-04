"""Session 31, part 7: "1:1" is also a time string, and About must be read before the switch moves.

Two lines left in missing.txt, both from the harness:

1. player-aspect-original: tapVisibleText("1:1") uses textContains, and "1:1" is a prefix of
   the seek bar's own clock - "1:15", "1:10". The tap landed on the time label, not the aspect
   pill, so the chip did not change. Aspect rows are matched exactly now.

2. settings-about: the hidden-folders switch is below About, so reaching it scrolled the sheet
   to the position settings-about is taken from; the About capture then repeated the switch
   frame. About is read first, before anything moves the sheet.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# 1. exact-text variant for short labels that are also substrings elsewhere ("1:1", "1x")
anchor = '''    /** The proven entry point for every player chapter: deck up, paused, timeline deterministic. */'''
helper = '''    /**
     * Like [tapVisibleText] but matches the whole label. "1:1" is a prefix of the seek bar's own
     * clock - "1:15", "1:10" - so a contains-match tapped the time label and the aspect chip never
     * moved. Short labels are matched exactly.
     */
    private fun tapExactVisibleText(label: String, maxSwipes: Int = 4, settleMs: Long = 1_000): Boolean {
        repeat(maxSwipes + 1) {
            val node = await(By.text(label), 1_200)
            if (node != null) {
                val b = runCatching { node.visibleBounds }.getOrNull()
                if (b != null && b.width() > 0 && b.height() > 0 &&
                    b.centerX() in 0 until device.displayWidth &&
                    b.centerY() in 0 until device.displayHeight
                ) {
                    return tap(node, settleMs)
                }
            }
            swipeUp()
            device.waitForIdle(400)
        }
        return false
    }

'''
assert anchor in src
src = src.replace(anchor, helper + anchor, 1)

# aspect picker uses the exact match
old_pick = '''            if (tapVisibleText(label, settleMs = 1_000)) {'''
new_pick = '''            if (tapExactVisibleText(label, settleMs = 1_000)) {'''
assert old_pick in src
src = src.replace(old_pick, new_pick, 1)

# 2. About before the hidden-folders switch, so neither capture borrows the other's frame
old_block = '''        // The switch row is reachable now that taps prove their bounds; the switch itself is the
        // marker, and a frame that does not move is recorded rather than counted.
        if (tapVisibleText("Show hidden folders", settleMs = 1_000)) {
            capture(
                "settings-hidden-folders-on", By.textContains("Show hidden folders"),
                duplicateNote = "the switch row was tapped; on this fixture the frame can stay the one " +
                    "already proved if the toggle is invisible at this size",
            )
            tapVisibleText("Show hidden folders", settleMs = 800)
        } else {
            unverified += "settings-hidden-folders-on (the switch row was below the fold this run)"
        }

        // The About section is a different scroll position, so it is a different screen.
        if (scrollUntil(By.text("About"), 3) != null) {
            capture("settings-about", By.text("About"))
        } else {
            missing += "settings-about"
        }'''

new_block = '''        // The About section is a different scroll position, so it is a different screen. It is read
        // before the switch below: reaching the switch scrolls the sheet past About, and the About
        // capture then repeated the switch frame - the gate refused it, correctly.
        if (scrollUntil(By.text("About"), 3) != null) {
            capture("settings-about", By.text("About"))
        } else {
            missing += "settings-about"
        }

        // The switch row is reachable now that taps prove their bounds; the switch itself is the
        // marker, and a frame that does not move is recorded rather than counted.
        if (tapVisibleText("Show hidden folders", settleMs = 1_000)) {
            capture(
                "settings-hidden-folders-on", By.textContains("Show hidden folders"),
                duplicateNote = "the switch row was tapped; on this fixture the frame can stay the one " +
                    "already proved if the toggle is invisible at this size",
            )
            tapVisibleText("Show hidden folders", settleMs = 800)
        } else {
            unverified += "settings-hidden-folders-on (the switch row was below the fold this run)"
        }'''

assert old_block in src
src = src.replace(old_block, new_block, 1)

open(PATH, "w").write(src)
print("ok")
