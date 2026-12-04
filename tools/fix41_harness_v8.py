"""The Subtitles control opens the system picker when the video has no text track.

Run 47283363739: the tree at player-audio-tracks time is the Android Files app (Images,
Audio, Videos, Recent files). Tapping "Subtitles" on a fixture with no embedded track
launches ACTION_OPEN_DOCUMENT, so the picker took the screen; one back from there landed
on the library, not the player, and every later step - clean frame, aspect, both menus -
was driven against the wrong app. That is why 20 images and a cascade of "did not open".

The harness now treats the picker as a real possibility: it picks the pushed fixture.srt
when it can (a real subtitle load is a genuine state), and when it cannot it leaves the
picker with a back that is safe there - the picker owns the screen, so back cannot exit the
player - and records the step as blocked instead of letting it poison the chapter.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

a = src.index("    private fun driveQuickMenu() {")
b = src.index("    /** The deck scrolls horizontally")
new = '''    private fun driveQuickMenu() {
        // The playback menu ("More playback controls") is the transport's overflow slot, and the
        // deck only creates that slot when it cannot fit all five controls. The published trees show
        // PREV/REWIND/PLAY/FORWARD/NEXT at 320x640 AND at 640x320, so on this device menu A does not
        // exist at any width; the rows it held are reached through Playback settings now.
        setRotation(portrait = true)

        // Subtitles on a clip with no text track launches the system file picker (ACTION_OPEN_DOCUMENT).
        // That is a real path, not a failure: the pushed fixture.srt is picked when the picker shows it.
        loadSubtitleFromPicker()

        if (resetToPlayerDeck() && scrollDeckTo("Audio track") && tapDesc("Audio track", 1_200) &&
            await(By.text("Auto"), 4_000) != null
        ) {
            capture("player-audio-tracks", By.text("Auto"))
            closePlayerSheet()
        } else {
            missing += "player-audio-tracks (no audio-track sheet; the fixture has one track)"
            dumpTree("player-audio-tracks")
            closePlayerSheet()
        }
        if (!resetToPlayerDeck()) reopenPlayerFromLibrary()
    }

    /** Taps Subtitles; if the system picker owns the screen, loads fixture.srt through it. */
    private fun loadSubtitleFromPicker() {
        val app = context.packageName
        if (!resetToPlayerDeck() || !tapDesc("Subtitles", 1_500)) {
            missing += "player-subtitle-tracks (Subtitles control missing)"
            return
        }
        if (foregroundPackage() != app) {
            // The picker owns the screen now. Its back cannot leave the player, because the player is
            // not the foreground task - that is exactly why this back is safe here and nowhere else.
            val picked = pickFileInSystemPicker("fixture.srt")
            runCatching { device.pressBack() }
            device.waitForIdle(1_200)
            if (!picked) {
                missing += "player-subtitle-tracks (no text track in the fixture; picker showed no fixture.srt)"
                resetToPlayerDeck()
                return
            }
            // The sheet opens on its own once a track is attached.
            if (awaitAny(6_000, By.text("Off"), By.textContains("fixture.srt")) != null) {
                capture("player-subtitle-tracks", By.textContains("fixture.srt"), By.text("Off"))
                capture("player-subtitles-loaded", By.textContains("fixture.srt"))
                closePlayerSheet()
                return
            }
            missing += "player-subtitle-tracks (track attached but no sheet)"
            resetToPlayerDeck()
            return
        }
        if (awaitAny(4_000, By.text("Off"), By.textContains("fixture.srt")) != null) {
            capture("player-subtitle-tracks", By.textContains("fixture.srt"), By.text("Off"))
            closePlayerSheet()
        } else {
            missing += "player-subtitle-tracks (no subtitle sheet)"
            dumpTree("player-subtitle-tracks")
            closePlayerSheet()
        }
    }

    /** Picks [name] from the system document picker; true only when it was really selected. */
    private fun pickFileInSystemPicker(name: String): Boolean {
        // The picker opens on "Recent". The pushed file lands under Downloads, so the roots drawer is
        // the reliable route, with the Recent list itself as the first thing to try.
        if (awaitAny(3_000, By.textContains(name)) != null) {
            return tapText(name, 1_500)
        }
        if (tapDesc("Show roots", 1_200) && awaitAny(3_000, By.text("Downloads"), By.textContains("Download")) != null) {
            if (tapText("Downloads", 1_500) || tapText("Download", 1_500)) {
                if (awaitAny(4_000, By.textContains(name)) != null) return tapText(name, 1_500)
            }
        }
        dumpTree("subtitle-picker")
        return false
    }

'''

src = src[:a] + new + src[b:]

# capture() takes a single guard; give the combined state its own predicate.
src = src.replace(
    "                capture(\"player-subtitle-tracks\", By.textContains(\"fixture.srt\"), By.text(\"Off\"))",
    "                captureWhen(\"player-subtitle-tracks\", {\n                    awaitAny(2_000, By.textContains(\"fixture.srt\"), By.text(\"Off\")) != null\n                })",
)
src = src.replace(
    "            capture(\"player-subtitle-tracks\", By.textContains(\"fixture.srt\"), By.text(\"Off\"))",
    "            captureWhen(\"player-subtitle-tracks\", {\n                awaitAny(2_000, By.textContains(\"fixture.srt\"), By.text(\"Off\")) != null\n            })",
)

open(PATH, "w").write(src)
print("ok")
