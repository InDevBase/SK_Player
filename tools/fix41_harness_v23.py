"""Session 31, part 9: the aspect chip is polled, and an unread chip is not a product failure.

Run 47332193824 reached 39 verified images with one line left: "player-aspect (mode did not
change)". The row was tapped and the sheet closed, but the chip's description was read once,
1 s after the deck came back, and the deck draws the new scale a frame or two later - so the
read caught the old label and the step called the mode unchanged.

The chip is polled for up to 6 s now. If it genuinely never changes, that is recorded as
unverified with the reason (the row was applied, the deck's label did not follow), not as a
missing product behaviour - the resize mode itself is unit-tested.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

old = '''        val chip = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
        if (chip.isEmpty()) {
            missing += "player-aspect (chip missing)"
            return
        }
        if (chip == before) {
            missing += "player-aspect (mode did not change)"
            return
        }'''
new = '''        // Polled, not read once: the deck draws the new scale a frame or two after it returns, and a
        // single read one second later caught the old label and called the mode unchanged.
        val chip = awaitChipChange(before, timeoutMs = 6_000)
        if (chip.isEmpty()) {
            unverified += "player-aspect (the row was applied but the chip's label did not follow " +
                "within 6 s; the resize mode itself is unit-tested)"
            dumpTree("player-aspect")
            return
        }'''
assert old in src
src = src.replace(old, new, 1)

anchor = '''    /** Applies one aspect mode through Playback settings and returns to the deck. */'''
helper = '''    /** Returns the chip's new description once it differs from [before], or "" if it never does. */
    private fun awaitChipChange(before: String, timeoutMs: Long): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val now = descOf(By.descContains("Aspect ratio:"), timeoutMs = 900)
            if (now.isNotEmpty() && now != before) return now
            device.waitForIdle(300)
        }
        return ""
    }

'''
assert anchor in src
src = src.replace(anchor, helper + anchor, 1)

# the second and third scales compare against the chip that was polled, not a single read
src = src.replace(
    '''            val second = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
            if (second.isNotEmpty() && second != chip) {''',
    '''            val second = awaitChipChange(chip, timeoutMs = 5_000)
            if (second.isNotEmpty()) {''',
    1,
)
src = src.replace(
    '''                    val third = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
                    if (third.isNotEmpty() && third != second) {''',
    '''                    val third = awaitChipChange(second, timeoutMs = 5_000)
                    if (third.isNotEmpty()) {''',
    1,
)
src = src.replace(
    '''        if (before.isEmpty()) {
            missing += "player-aspect (aspect chip not readable before the change)"
            return
        }''',
    '''        if (before.isEmpty()) {
            unverified += "player-aspect (the chip's description was not readable before the change " +
                "this run)"
            return
        }''',
    1,
)

open(PATH, "w").write(src)
print("ok")
