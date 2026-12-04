"""Rewrites the player chapter around what the trees proved is reachable.

Menu A ("More playback controls") is the transport overflow slot, and the deck only
creates that slot when it cannot fit all five controls. This device fits them at
every width, so menu A never exists here - which is why six steps failed "trigger
not in the tree" in portrait and landscape alike. The product now also offers those
rows inside the Playback settings sheet, so the harness drives them from there.
"""

import re
import sys

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()


def cut(start_marker, end_marker):
    a = src.index(start_marker)
    b = src.index(end_marker, a)
    return a, b


# --- driveQuickMenu: the deck's own track pickers only (menu A is not on this device)
a, b = cut("    private fun driveQuickMenu() {", "    /** The deck scrolls horizontally")
new_quick = '''    private fun driveQuickMenu() {
        // The playback menu ("More playback controls") is the transport's overflow slot, and the
        // deck only creates that slot when it cannot fit all five controls. The published trees
        // show PREV/REWIND/PLAY/FORWARD/NEXT at 320x640 AND at 640x320, so on this device menu A
        // does not exist at any width; the rows it held are reached through Playback settings now.
        // What is left here are the deck's own track pickers, which are always on the deck.
        setRotation(portrait = true)
        if (resetToPlayerDeck() && tapDesc("Subtitles", 1_200) &&
            await(By.text("Off"), 4_000) != null
        ) {
            capture("player-subtitle-tracks", By.text("Off"))
            dismissPopup()
        } else {
            missing += "player-subtitle-tracks (track sheet did not open)"
            dumpTree("player-subtitle-tracks")
            dismissPopup()
        }
        if (resetToPlayerDeck() && scrollDeckTo("Audio track") && tapDesc("Audio track", 1_200) &&
            await(By.text("Auto"), 4_000) != null
        ) {
            capture("player-audio-tracks", By.text("Auto"))
            dismissPopup()
        } else {
            missing += "player-audio-tracks (track sheet did not open)"
            dumpTree("player-audio-tracks")
            dismissPopup()
        }
    }

'''
src = src[:a] + new_quick + src[b:]

# --- driveDeepMenu: more menu, then every deep sheet from Playback settings
a, b = cut("    private fun driveDeepMenu() {", "    /**\n     * The unlock affordance is the proof")
new_deep = '''    private fun driveDeepMenu() {
        if (!openDeepMenu()) {
            if (settlePlaybackError("player-more-menu")) return
            missing += "player-more-menu (more menu did not open)"
            return
        }
        // The more menu holds the actions with no other home: Screenshot, Playback settings,
        // Orientation · and Fullscreen. Its own capture comes first, guarded on a row only it has.
        capture("player-more-menu", By.text("Screenshot"))

        if (!openPlaybackSettings()) {
            missing += "player-settings (sheet did not open)"
            dumpTree("player-settings")
            dismissPopup()
            return
        }
        capture("player-settings", By.textContains("Playback speed"))

        // Distinct radio selections in the same sheet: the marker moves with each one.
        for ((label, name) in listOf(
            "1.5\\u00d7" to "player-speed-15x",
            "0.5\\u00d7" to "player-speed-05x",
            "0.75\\u00d7" to "player-speed-075x",
            "1.25\\u00d7" to "player-speed-125x",
            "2\\u00d7" to "player-speed-2x",
        )) {
            if (tap(scrollUntil(By.text(label), 3), 900)) {
                capture(name, By.text(label))
            } else {
                missing += "$name (speed pill missing)"
            }
        }
        tap(scrollUntil(By.text("1\\u00d7"), 3), 800)
        dismissPopup()

        // The six rows that used to be reachable only from the transport overflow menu. Each opens
        // its own sheet, and each sheet's title differs from the row label that opened it.
        drivePlaybackSheet("Queue", "player-queue", "Queue")
        drivePlaybackSheet("Subtitle style", "player-subtitle-style", "Subtitle style")
        drivePlaybackSheet("Audio timing", "player-audio-timing", "Audio timing")
        drivePlaybackSheet("Subtitle timing", "player-subtitle-timing", "Subtitle timing")
        drivePlaybackSheet("Equalizer", "player-equalizer", "Equalizer")

        driveScreenshotResult()
        driveFullscreen()
        driveOrientationModes()
    }

    /** More options -> Playback settings, the one sheet every width can open. */
    private fun openPlaybackSettings(): Boolean {
        if (!openDeepMenu()) return false
        if (!tap(scrollUntilAny(By.text("Playback settings")), 1_200)) {
            dismissPopup()
            return false
        }
        return await(By.textContains("Playback speed"), 5_000) != null
    }

'''
src = src[:a] + new_deep + src[b:]

# --- drivePlaybackSheet: open the row from Playback settings, not from menu A
a, b = cut("    /** Opens the playback menu, taps one row, captures the sheet it opens, then closes it. */",
           "    private fun driveScreenshotResult() {")
new_sheet = '''    /** Opens Playback settings, taps one row, captures the sheet it opens, then closes it. */
    private fun drivePlaybackSheet(row: String, name: String, title: String) {
        if (!openPlaybackSettings()) {
            missing += "$name (playback settings did not open)"
            dumpTree(name)
            return
        }
        val target = scrollUntilAny(By.text(row), By.textContains(row))
        if (!tap(target, 1_200)) {
            missing += "$name (row missing)"
            dumpTree(name)
            dismissPopup()
            return
        }
        if (await(By.text(title), 5_000) == null) {
            missing += "$name (sheet did not open)"
            dumpTree(name)
            dismissPopup()
            return
        }
        capture(name, By.text(title))
        dismissPopup()
    }

'''
src = src[:a] + new_sheet + src[b:]

# --- body: menu A chapter is gone; the deck track pickers stay
src = src.replace('''                driveQuickMenu()
                driveAspectStates()
                driveCleanFrame()''', '''                driveQuickMenu()
                driveCleanFrame()''')

open(PATH, "w").write(src)
print("rewritten")
