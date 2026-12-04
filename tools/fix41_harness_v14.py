"""The locked state: the unlock pill only appears once the video is tapped.

Runs 47292414534 through 47302447041 all report "player-locked (no unlock affordance after
locking)" and then cannot get back to the library root. Two things are tangled there.

The lock hides the chrome by design, and on this build the "Unlock screen" pill is part of
the chrome that a tap brings back - so waiting for it straight after the lock tap is waiting
for a control the app is not showing yet. The step now taps the video once, then waits.

And the exit from the locked state is the pill's own tap, not a back: while locked there is
no Back control on screen, so the old recovery had nothing it was allowed to press and gave
up. That is why one lock step cost the library root for the rest of the run.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

a = src.index("    /**\n     * The unlock affordance is the proof that locking took effect")
b = src.index("    private fun drivePlayerLandscape() {")
new = '''    /**
     * The unlock affordance is the proof that locking took effect: the pill only exists while the
     * lock is on. It is part of the chrome the lock hid, so a tap on the video brings it back - the
     * app is not going to show a control it has just hidden, and waiting for it straight after the
     * lock tap is waiting for something that is deliberately not there yet.
     */
    private fun driveLockedState() {
        repeat(2) { attempt ->
            if (!enterPlayer()) {
                missing += "player-locked (no deck to lock)"
                return
            }
            if (!tapDesc("Lock controls", 1_000)) {
                missing += "player-locked (Lock controls missing)"
                return
            }
            device.waitForIdle(700)
            // The pill lives in the chrome the lock just hid.
            runCatching { device.click(device.displayWidth / 2, (device.displayHeight * 0.32f).toInt()) }
            if (awaitAny(4_000, By.desc("Unlock screen")) != null) {
                capture("player-locked", By.desc("Unlock screen"))
                // The pill's own tap is the only exit while locked: there is no Back on screen.
                tapDesc("Unlock screen", 1_000)
                if (!deckVisible()) resetToPlayerDeck()
                return
            }
            if (attempt == 1) {
                missing += "player-locked (no unlock affordance after locking)"
                dumpTree("player-locked")
            }
        }
    }

'''
src = src[:a] + new + src[b:]
open(PATH, "w").write(src)
print("ok")
