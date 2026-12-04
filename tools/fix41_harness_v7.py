"""Inside the player, no system back at all: Close control or video tap only."""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

old = '''    private fun resetToPlayerDeck(): Boolean {
        closeAnySheet()
        repeat(3) {
            if (deckVisible()) return true
            if (inPlayer()) {
                // The chrome is up but the deck marker is not: a sheet or menu owns the taps.
                runCatching { device.pressBack() }
            } else {
                // Nothing from the player is on screen, so the chrome is hidden. Only a tap on the
                // video brings it back; a back here would leave the player - the defect that ended
                // two runs on the launcher.
                runCatching { device.click(device.displayWidth / 2, (device.displayHeight * 0.32f).toInt()) }
            }
            device.waitForIdle(600)
        }
        return deckVisible()
    }'''

new = '''    private fun resetToPlayerDeck(): Boolean {
        if (closePlayerSheet() && deckVisible()) return true
        repeat(3) {
            if (deckVisible()) return true
            // A hidden chrome is shown by tapping the video. That is the only way back to the deck:
            // there is deliberately no system back in the player chapter, because the back that was
            // meant to close a sheet left the player when the sheet had already closed itself, and
            // every later step was then driven against the library while the harness believed
            // otherwise (run 47281250234, tree: a lone Play or pause in the Now Playing bar).
            runCatching { device.click(device.displayWidth / 2, (device.displayHeight * 0.32f).toInt()) }
            device.waitForIdle(700)
        }
        if (deckVisible()) return true
        // The player was left at an earlier step: reopen the video the library owns.
        return reopenPlayerFromLibrary()
    }

    /** Reopens the long fixture from the library - the recovery when the player is gone. */
    private fun reopenPlayerFromLibrary(): Boolean {
        if (!atLibraryRoot()) backToLibraryRoot("reopen-player")
        if (!tapText("Movies", 1_200)) return false
        val video = await(By.textContains("fixture-long"), 5_000)
            ?: await(By.textContains("fixture-"), 5_000)
            ?: return false
        tap(video, 2_500)
        if (!showChrome(4)) return false
        tapDesc("Play or pause", 1_000)
        return deckVisible()
    }'''

assert old in src
src = src.replace(old, new, 1)

old2 = '''    /**
     * Closes a sheet that is still covering the deck. A node with no visible bounds is covered, not
     * missing, and the sheet's own Close control is the only exit that cannot leave the player.
     */
    private fun closeAnySheet(): Boolean {
        var closed = false
        repeat(3) {
            if (awaitAny(500, *sheetTitles) == null) return closed
            if (!tapDesc("Close", 700)) {
                runCatching { device.pressBack() }
                device.waitForIdle(500)
            }
            closed = true
        }
        return closed
    }'''

new2 = '''    /**
     * Closes a sheet that is still covering the deck - through its own Close control, never a back.
     * A node with no visible bounds is covered, not missing, so the sheet is the thing to close.
     */
    private fun closePlayerSheet(): Boolean {
        repeat(3) {
            if (awaitAny(500, *sheetTitles) == null) return true
            if (!tapDesc("Close", 800)) return false
        }
        return awaitAny(500, *sheetTitles) == null
    }'''

assert old2 in src
src = src.replace(old2, new2, 1)

head, tail = src.split("// ------------------------------------------------------------------ player chapter", 1)
tail = tail.replace("dismissPopup()", "closePlayerSheet()")
src = head + "// ------------------------------------------------------------------ player chapter" + tail

open(PATH, "w").write(src)
print("ok")
