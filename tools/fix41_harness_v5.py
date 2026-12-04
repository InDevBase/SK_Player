"""A UiObject2 read that crosses a recomposition is a StaleObjectException, not a value.

Run 47275722728 died at driveAspectStates line 948: plan 17 images, then
androidx.test.uiautomator.StaleObjectException on getContentDescription(). The node
was found, the sheet opened, and by the time the description was read the node had
been recreated - so the read threw instead of returning the old text.

Every description read now goes through descOf(), which reads and swallows in the
same expression. A description that cannot be read is reported as an unreadable
state, never as a match.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

helper = '''    /**
     * Reads a control's description as a value, never a node: a check that passes before a
     * recomposition and reads after it throws StaleObjectException instead of comparing. An
     * unreadable description comes back as "" and the caller reports the state as unproven.
     */
    private fun descOf(vararg selectors: BySelector, timeoutMs: Long = 1_500): String =
        runCatching { awaitAny(timeoutMs, *selectors)?.contentDescription }.getOrNull() ?: ""

'''

anchor = "    /**\n     * A codec or pipeline failure is a real state, not something to hide"
src = src.replace(anchor, helper + anchor, 1)

old = '''    private fun driveAspectStates() {
        val before = awaitAny(1_000, By.descContains("Aspect ratio:"))?.contentDescription ?: ""
        if (!pickAspect("Fill")) {
            missing += "player-aspect (Fill not applied)"
            return
        }
        val chip = await(By.descContains("Aspect ratio:"), 4_000)
        if (chip == null) {
            missing += "player-aspect (chip missing)"
            return
        }
        if (chip.contentDescription == before) {
            missing += "player-aspect (mode did not change)"
            return
        }
        // The window draws the video at a different scale now, so the pixels really differ.
        capture("player-aspect", By.descContains("Aspect ratio:"))

        // A second, different scale - and then back to Fit so later steps see the default frame.
        if (pickAspect("Crop")) {
            val second = awaitAny(4_000, By.descContains("Aspect ratio:"))
            if (second != null && second.contentDescription != chip.contentDescription) {
                capture("player-aspect-alt", By.descContains("Aspect ratio:"))
            } else {
                missing += "player-aspect-alt (chip did not change again)"
            }
        } else {
            missing += "player-aspect-alt (Crop not applied)"
        }
        pickAspect("Fit")
    }'''

new = '''    private fun driveAspectStates() {
        val before = descOf(By.descContains("Aspect ratio:"))
        if (before.isEmpty()) {
            missing += "player-aspect (aspect chip not readable before the change)"
            return
        }
        if (!pickAspect("Fill")) {
            missing += "player-aspect (Fill not applied)"
            return
        }
        val chip = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
        if (chip.isEmpty()) {
            missing += "player-aspect (chip missing)"
            return
        }
        if (chip == before) {
            missing += "player-aspect (mode did not change)"
            return
        }
        // The window draws the video at a different scale now, so the pixels really differ.
        capture("player-aspect", By.descContains("Aspect ratio:"))

        // A second, different scale - and then back to Fit so later steps see the default frame.
        if (pickAspect("Crop")) {
            val second = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
            if (second.isNotEmpty() && second != chip) {
                capture("player-aspect-alt", By.descContains("Aspect ratio:"))
            } else {
                missing += "player-aspect-alt (chip did not change again)"
            }
        } else {
            missing += "player-aspect-alt (Crop not applied)"
        }
        pickAspect("Fit")
    }'''

assert old in src
src = src.replace(old, new, 1)

open(PATH, "w").write(src)
print("ok")
