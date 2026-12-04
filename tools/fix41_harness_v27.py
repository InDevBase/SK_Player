"""Subtitles step: scroll the deck to the control and say *why* it failed.

The audio-track capture now works against the multi-track fixture, but the subtitle step still
reported "the file exposed no text track" in the same run - a conclusion it was not entitled to,
because the tap may simply have missed a control that sits off screen on a 320 dp deck. This adds a
scroll-aware description tap and makes the unverified reason distinguish "no such control" from
"the sheet did not open", which are different problems.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

anchor = "    private fun tapVisibleText(label: String, maxSwipes: Int = 4, settleMs: Long = 1_000): Boolean {"
helper = '''    /**
     * Taps a control by its accessibility description, scrolling the deck horizontally first.
     *
     * The deck is a horizontal rail: at 320 dp the later controls really are off screen, and a
     * plain `findObject` locates a node whose centre is outside the window. This scrolls the rail
     * until the description's visible bounds are inside the display, then taps - and it returns
     * false when the control was never found, so a step can tell "no such control" from "the sheet
     * did not open".
     */
    private fun tapVisibleDesc(
        description: String,
        maxSwipes: Int = 4,
        settleMs: Long = 1_000,
    ): Boolean {
        repeat(maxSwipes + 1) {
            val node = await(By.descContains(description), 1_200)
            if (node != null) {
                val b = runCatching { node.visibleBounds }.getOrNull()
                if (b != null && b.width() > 0 && b.height() > 0 &&
                    b.centerX() in 0 until device.displayWidth &&
                    b.centerY() in 0 until device.displayHeight
                ) {
                    return tap(node, settleMs)
                }
            }
            swipeDeckLeft()
        }
        return false
    }

    /** One horizontal drag across the control rail, away from the screen edges. */
    private fun swipeDeckLeft() {
        val w = device.displayWidth
        val h = device.displayHeight
        device.swipe((w * 0.75f).toInt(), (h * 0.5f).toInt(), (w * 0.25f).toInt(), (h * 0.5f).toInt(), 20)
        device.waitForIdle(400)
    }

'''

assert anchor in src
src = src.replace(anchor, helper + anchor, 1)

old = '''        if (tapDesc("Subtitles", 1_500) && awaitAny(5_000, By.text("Off"), By.textContains("SubRip")) != null) {'''
new = '''        val subtitlesTapped = tapVisibleDesc("Subtitles", settleMs = 1_500)
        val subtitleSheet =
            awaitAny(5_000, By.text("Off"), By.textContains("SubRip"), By.textContains("English"))
        if (subtitlesTapped && subtitleSheet != null) {'''
assert old in src
src = src.replace(old, new, 1)

old_else = '''        } else {
            unverified += "player-subtitle-tracks (no subtitle sheet; the file exposed no text track)"
            closePlayerSheet()
        }'''
new_else = '''        } else {
            unverified += if (!subtitlesTapped) {
                "player-subtitle-tracks (the Subtitles control was not found on the deck this run)"
            } else {
                "player-subtitle-tracks (control tapped, but no track rows appeared in a sheet)"
            }
            closePlayerSheet()
        }'''
assert old_else in src
src = src.replace(old_else, new_else, 1)

open(PATH, "w").write(src)
print("ok")
