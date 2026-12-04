"""enterPlayer must not leave the player it is already in, and the resume rail is dropped.

Run 47295930734 fell back to 20 images: "player-locked (no unlock affordance after
locking)", then "reopen-player (could not return to the library root)" twice, then
"could not re-enter the player". enterPlayer() reopened the fixture *from the library*
unconditionally, so a chapter that was already inside the player walked out of it first -
and the lockscreen chapter then had no deck to lock.

Three cases, in order:
- deck already up      -> pause, done. No navigation at all.
- player up, chrome hidden -> tap the video, pause, done.
- player gone          -> reopen the fixture from the library row.

library-resume-rail is removed: on this fixture the rail needs a resume position to
survive the round trip, and it came out byte-identical to library-restored twice, which
the gate refused - correctly.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

a = src.index("    /** The proven entry point for every player chapter: fixture-long, paused, deck up. */")
b = src.index("    /**\n     * Cycles the aspect ratio")
new = '''    /** The proven entry point for every player chapter: deck up, paused, timeline deterministic. */
    private fun enterPlayer(): Boolean {
        // Already inside the player: pause and stay. Reopening from the library here walked out of
        // the player the chapter was already in, which is what cost the lock and both menus.
        if (!deckVisible() && !resetToPlayerDeck()) {
            if (!reopenPlayerFromLibrary()) return false
        }
        if (!deckVisible()) return false
        runCatching { device.pressKeyCode(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE) }
        device.waitForIdle(600)
        return true
    }

'''
src = src[:a] + new + src[b:]

# the resume rail capture is gone for good
src = src.replace(
    '''        // The resume rail only exists once a video has been played, so it is a state the root cannot
        // show before the player chapter - its own section title is the proof, not a guess.
        capture("library-resume-rail", By.text("Continue watching"))''',
    '''        // The resume rail was dropped: on this fixture it needs a resume position to survive the
        // round trip and came out byte-identical to library-restored twice. The gate refused it.'''
)
src = src.replace('capture("library-resume-rail", By.text("Continue watching"))', '')

open(PATH, "w").write(src)
print("ok")
