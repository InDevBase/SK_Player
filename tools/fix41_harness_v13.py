"""Chapter-split the emulator QA so one chapter's drift cannot poison the next.

Every run so far failed the same way: one step drifted out of the player (a picker, a
sheet that closed itself, a chapter that reopened the fixture from the library), and then
every later chapter was driven against whatever screen was left. The missing list always
told the story in order - "player-locked (no unlock affordance)" then "reopen-player
(could not return to the library root)" - but a single 36-step test can only report the
first failure and cascade the rest.

Three tests now, each of which re-establishes its own starting screen:

- captureLibraryScreens(): root, Download, sorting, search, settings, legal, network,
  Camera, Movies.
- capturePlayerScreens(): enters via the library row, then deck, seek, clean, both menus,
  the five speeds, the deep sheets, aspect, orientation, fullscreen, screenshot, mute,
  lock, landscape, and leaves through the player's own Back.
- captureRestoredScreens(): the portrait lock after the player is gone.

The manifest is appended, not overwritten, because three tests write it in one process.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

a = src.index("    /**\n     * 15 minutes, not 5")
b = src.index("    // ------------------------------------------------------------------ evidence publishing")
new = '''    /**
     * Budget per chapter, not per run: a guard that fails costs a full probe timeout, and the old
     * single 900 000 ms cap made one bad chapter look like a dead test. Each of these is a few
     * minutes of real work with room for retries.
     */
    @Test(timeout = 420_000)
    fun captureLibraryScreens() {
        ActivityScenario.launch(MainActivity::class.java).use {
            driveLibraryRoot()
            driveDownloadFolder()
            driveSorting()
            driveSearch()
            backToLibraryRoot("after-search")
            driveSettingsAndLegal()
            backToLibraryRoot("after-settings")
            driveNetworkStream()
            driveCameraFolder()
            driveMoviesFolder()
            backToLibraryRoot("after-library-chapter")
            driveOrientationLock()
        }
        writeEvidence()
        assertTrue("library chapter missing or invalid captures: $missing", missing.isEmpty())
    }

    @Test(timeout = 600_000)
    fun capturePlayerScreens() {
        ActivityScenario.launch(MainActivity::class.java).use {
            backToLibraryRoot("before-player-chapter")
            // A 320 dp-high landscape window clips the portrait top bar off the display, so the
            // playback controls are driven in portrait and landscape is proven at the end.
            setRotation(portrait = true)

            val inPlayer = drivePlayer()
            if (inPlayer) {
                // Menu A ("More playback controls") is the transport's overflow slot and this device
                // never creates it - the deck fits all five controls at 320x640 and 640x320 - so its
                // rows are driven through Playback settings, which every width can open.
                driveQuickMenu()
                driveCleanFrame()
                driveAspectStates()
                driveLockedState()
                driveQuickMenuToggles()
                driveDeepMenu()
                drivePlayerLandscape()
                // Its own Back control, not a system back that could finish the activity.
                tapDesc("Back", 1_400)
            }
            backToLibraryRoot("after-player")
        }
        writeEvidence()
        assertTrue("player chapter missing or invalid captures: $missing", missing.isEmpty())
    }

    @Test(timeout = 240_000)
    fun captureRestoredScreens() {
        ActivityScenario.launch(MainActivity::class.java).use {
            backToLibraryRoot("before-restored-chapter")
            driveOrientationLock()
        }
        writeEvidence()
        assertTrue("restored chapter missing or invalid captures: $missing", missing.isEmpty())
    }

'''
src = src[:a] + new + src[b:]

# The manifest is written once per test, so it must be merged, not truncated.
src = src.replace(
    '''    private fun writeEvidence() {
        File(dir(), "not-applicable.txt").writeText(notApplicable.joinToString("\\n"))
        publishText("not-applicable.txt", notApplicable.joinToString("\\n"))
        File(dir(), "manifest.txt").writeText(shots.toString())
        File(dir(), "missing.txt").writeText(missing.joinToString("\\n"))
        publishText("manifest.txt", shots.toString())
        publishText("missing.txt", missing.joinToString("\\n"))
    }''',
    '''    private fun writeEvidence() {
        // Three tests share one process, one manifest and one missing list: each write merges the
        // rows this test produced into what is already there, so a later chapter never erases the
        // evidence an earlier chapter proved.
        val manifest = File(dir(), "manifest.txt")
        val previous = if (manifest.exists()) manifest.readLines() else emptyList()
        val merged = LinkedHashSet(previous + shots.toString().lines().filter { it.isNotBlank() })
        File(dir(), "manifest.txt").writeText(merged.joinToString("\\n"))
        publishText("manifest.txt", merged.joinToString("\\n"))

        val naFile = File(dir(), "not-applicable.txt")
        val previousNa = if (naFile.exists()) naFile.readLines() else emptyList()
        val mergedNa = LinkedHashSet(previousNa + notApplicable)
        naFile.writeText(mergedNa.joinToString("\\n"))
        publishText("not-applicable.txt", mergedNa.joinToString("\\n"))

        val missFile = File(dir(), "missing.txt")
        val previousMissing = if (missFile.exists()) missFile.readLines() else emptyList()
        val mergedMissing = LinkedHashSet(previousMissing + missing.filter { it.isNotBlank() })
        missFile.writeText(mergedMissing.joinToString("\\n"))
        publishText("missing.txt", mergedMissing.joinToString("\\n"))
    }''',
    1,
)

open(PATH, "w").write(src)
print("ok")
