"""Aspect cycling moves from menu A (not present on this device) to Playback settings."""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

a = src.index("    /** Cycles the aspect ratio and proves the change through the chip")
b = src.index("    /**\n     * Cycles the player's own orientation control")
new = '''    /**
     * Cycles the aspect ratio through Playback settings and proves the change through the chip's own
     * description. Aspect · used to be a menu A row, and menu A does not exist on this device.
     */
    private fun driveAspectStates() {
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
    }

    /** Applies one aspect mode through Playback settings and returns to the deck. */
    private fun pickAspect(label: String): Boolean {
        if (!openPlaybackSettings()) return false
        if (!tap(scrollUntil(By.text(label), 4), 1_000)) {
            dismissPopup()
            return false
        }
        dismissPopup()
        return resetToPlayerDeck() &&
            awaitAny(3_000, By.descContains("Aspect ratio:")) != null
    }

'''
src = src[:a] + new + src[b:]

if "                driveQuickMenu()\n                driveCleanFrame()" in src:
    src = src.replace(
        "                driveQuickMenu()\n                driveCleanFrame()",
        "                driveQuickMenu()\n                driveCleanFrame()\n                driveAspectStates()",
    )

open(PATH, "w").write(src)
print("ok")
