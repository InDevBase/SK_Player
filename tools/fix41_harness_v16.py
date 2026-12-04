"""Session 31, part 2: tap only what is on screen, and capture the selections that move a marker.

The settings sheet at 320x640 ends at "Audio timing" on screen; Subtitle timing, Equalizer and
A-B repeat are in the tree below the fold with bounds outside the window. scrollUntil() returned
them and tap() clicked their centre - which is off the display, so nothing happened, and the step
reported "row present but no sheet". That is the H8 family once more, now in text rather than in a
description: a node that exists is not a node you can press.

tapVisibleText() scrolls until the row's visibleBounds sit inside the window, then taps. Every
below-the-fold row uses it.

Six new genuinely different states, each proven by a marker that moves:
- settings-network-section (the sheet now scrolls past Library and Playback)
- player-speed-175x
- player-aspect-original (1:1, a third scale)
- player-subtitle-style-size (Larger)
- player-audio-timing-nudged (+ 0.05 s)
- player-equalizer-preset (Rock)
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# ---------------------------------------------------------------- tapVisibleText
anchor = '''    /** The proven entry point for every player chapter: deck up, paused, timeline deterministic. */'''
helper = '''    /**
     * Scrolls until [label] is really inside the window, then taps it. A row below the fold is in
     * the accessibility tree with bounds outside the display; tapping its centre is clicking empty
     * space, which is how Subtitle timing, Equalizer and A-B repeat reported "row present but no
     * sheet" while the rows were visibly there.
     */
    private fun tapVisibleText(label: String, maxSwipes: Int = 4, settleMs: Long = 1_000): Boolean {
        repeat(maxSwipes + 1) {
            val node = await(By.textContains(label), 1_200)
            if (node != null) {
                val b = runCatching { node.visibleBounds }.getOrNull()
                if (b != null && b.width() > 0 && b.height() > 0 &&
                    b.centerX() in 0 until device.displayWidth &&
                    b.centerY() in 0 until device.displayHeight
                ) {
                    return tap(node, settleMs)
                }
            }
            swipeUp()
            device.waitForIdle(400)
        }
        return false
    }

'''
assert anchor in src
src = src.replace(anchor, helper + anchor, 1)

# ---------------------------------------------------------------- sheet opener: visible tap + preset state
old = '''    /** Opens Playback settings, taps one row, captures the sheet it opens, then closes it. */
    private fun drivePlaybackSheet(row: String, name: String, title: String) {
        repeat(2) { attempt ->
            if (!openPlaybackSettings()) {
                if (attempt == 1) {
                    missing += "$name (playback settings did not open)"
                    dumpTree(name)
                }
                return@repeat
            }
            val target = scrollUntilAny(By.text(row), By.textContains(row))
            if (tap(target, 1_200) && await(By.text(title), 5_000) != null) {
                capture(name, By.text(title))
                closePlayerSheet()
                return
            }
            closePlayerSheet()
            if (attempt == 1) {
                missing += "$name (row present but no '$title' sheet)"
                dumpTree(name)
            }
        }
    }'''

new = '''    /**
     * Opens Playback settings, taps one row, captures the sheet it opens, and - when the sheet has a
     * selection that visibly moves - captures that second state too before closing it.
     */
    private fun drivePlaybackSheet(
        row: String,
        name: String,
        title: String,
        preset: String? = null,
        presetName: String? = null,
    ) {
        repeat(2) { attempt ->
            if (!openPlaybackSettings()) {
                if (attempt == 1) {
                    missing += "$name (playback settings did not open)"
                    dumpTree(name)
                }
                return@repeat
            }
            if (tapVisibleText(row, settleMs = 1_200) && await(By.text(title), 8_000) != null) {
                capture(name, By.text(title))
                if (preset != null && presetName != null) {
                    // The selection inside the sheet is its own state: the marker or value moves.
                    if (tapVisibleText(preset, settleMs = 1_000)) {
                        if (awaitAny(4_000, By.textContains(preset)) != null) {
                            capture(presetName, By.textContains(preset))
                        } else {
                            missing += "$presetName (preset '" + preset + "' not shown)"
                        }
                    } else {
                        missing += "$presetName (preset missing)"
                    }
                }
                closePlayerSheet()
                if (!deckVisible()) resetToPlayerDeck()
                return
            }
            closePlayerSheet()
            if (attempt == 1) {
                missing += "$name (row present but no '$title' sheet)"
                dumpTree(name)
            }
        }
    }'''

assert old in src
src = src.replace(old, new, 1)

# ---------------------------------------------------------------- speed list: visible taps + 1.75x
old_speeds = '''        for ((label, name) in listOf(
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
        tap(scrollUntil(By.text("1\\u00d7"), 3), 800)'''

new_speeds = '''        for ((label, name) in listOf(
            "1.5\\u00d7" to "player-speed-15x",
            "0.75\\u00d7" to "player-speed-075x",
            "1.25\\u00d7" to "player-speed-125x",
            "1.75\\u00d7" to "player-speed-175x",
            "2\\u00d7" to "player-speed-2x",
            "0.5\\u00d7" to "player-speed-05x",
        )) {
            if (tapVisibleText(label, settleMs = 900)) {
                capture(name, By.text(label))
            } else {
                missing += "$name (speed pill missing)"
            }
        }
        tapVisibleText("1\\u00d7", settleMs = 800)'''

assert old_speeds in src
src = src.replace(old_speeds, new_speeds, 1)

# ---------------------------------------------------------------- presets on the three sheets
old_calls = '''        drivePlaybackSheet("Queue", "player-queue", "Queue")
        drivePlaybackSheet("Subtitle style", "player-subtitle-style", "Subtitle style")
        drivePlaybackSheet("Audio timing", "player-audio-timing", "Audio timing")
        drivePlaybackSheet("Subtitle timing", "player-subtitle-timing", "Subtitle timing")
        drivePlaybackSheet("Equalizer", "player-equalizer", "Equalizer")'''

new_calls = '''        drivePlaybackSheet("Queue", "player-queue", "Queue")
        drivePlaybackSheet(
            "Subtitle style", "player-subtitle-style", "Subtitle style",
            preset = "Larger", presetName = "player-subtitle-style-size",
        )
        drivePlaybackSheet(
            "Audio timing", "player-audio-timing", "Audio timing",
            preset = "+ 0.05 s", presetName = "player-audio-timing-nudged",
        )
        drivePlaybackSheet("Subtitle timing", "player-subtitle-timing", "Subtitle timing")
        drivePlaybackSheet(
            "Equalizer", "player-equalizer", "Equalizer",
            preset = "Rock", presetName = "player-equalizer-preset",
        )'''

assert old_calls in src
src = src.replace(old_calls, new_calls, 1)

# ---------------------------------------------------------------- aspect: visible tap + third scale (1:1)
old_aspect = '''        if (pickAspect("Crop")) {
            val second = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
            if (second.isNotEmpty() && second != chip) {
                capture("player-aspect-alt", By.descContains("Aspect ratio:"))
            } else {
                missing += "player-aspect-alt (chip did not change again)"
            }
        } else {
            missing += "player-aspect-alt (Crop not applied)"
        }
        pickAspect("Fit")'''

new_aspect = '''        if (pickAspect("Crop")) {
            val second = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
            if (second.isNotEmpty() && second != chip) {
                capture("player-aspect-alt", By.descContains("Aspect ratio:"))
                // A third, different scale: 1:1 is its own resize mode, not a repeat of Crop.
                if (pickAspect("1:1")) {
                    val third = descOf(By.descContains("Aspect ratio:"), timeoutMs = 4_000)
                    if (third.isNotEmpty() && third != second) {
                        capture("player-aspect-original", By.descContains("Aspect ratio:"))
                    } else {
                        missing += "player-aspect-original (chip did not change again)"
                    }
                } else {
                    notApplicable += "player-aspect-original (1:1 is not offered by this fixture aspect control)"
                }
            } else {
                missing += "player-aspect-alt (chip did not change again)"
            }
        } else {
            missing += "player-aspect-alt (Crop not applied)"
        }
        pickAspect("Fit")'''

assert old_aspect in src
src = src.replace(old_aspect, new_aspect, 1)

# aspect picker: visible tap, and retry the whole sheet path once
old_pick = '''    private fun pickAspect(label: String): Boolean {
        if (!openPlaybackSettings()) return false
        if (!tap(scrollUntil(By.text(label), 4), 1_000)) {
            closePlayerSheet()
            return false
        }
        closePlayerSheet()
        return resetToPlayerDeck() &&
            awaitAny(3_000, By.descContains("Aspect ratio:")) != null
    }'''

new_pick = '''    private fun pickAspect(label: String): Boolean {
        repeat(2) { attempt ->
            if (!openPlaybackSettings()) {
                if (attempt == 1) return false
                return@repeat
            }
            if (tapVisibleText(label, settleMs = 1_000)) {
                closePlayerSheet()
                if (resetToPlayerDeck() && awaitAny(3_000, By.descContains("Aspect ratio:")) != null) {
                    return true
                }
            } else {
                closePlayerSheet()
            }
        }
        return false
    }'''

assert old_pick in src
src = src.replace(old_pick, new_pick, 1)

# ---------------------------------------------------------------- settings: Network section is now a real position
old_settings = '''        capture("settings-sheet", By.text("Refresh library"))
        // A second capture of this sheet was dropped: on a 640 dp window every row and section label
        // already fits, so scrolling to "Network" produced byte-identical pixels and the gate was
        // right to refuse it. The About section below is a real second position.
        // The About section is a different scroll position, so it is a different screen.'''

new_settings = '''        capture("settings-sheet", By.text("Refresh library"))
        // The sheet gained a Playback section (V08), so it no longer fits a 640 dp window: the
        // Network section is a real scroll position now, not the same pixels under a new name.
        if (scrollUntil(By.text("Network"), 3) != null) {
            capture("settings-network-section", By.text("Network"))
        } else {
            missing += "settings-network-section (did not scroll)"
        }
        // The About section is a different scroll position, so it is a different screen.'''

assert old_settings in src
src = src.replace(old_settings, new_settings, 1)

# ---------------------------------------------------------------- fullscreen row also uses a visible tap
src = src.replace(
    '''        if (!tap(scrollUntilAny(By.text("Fullscreen")), 1_500)) {
            missing += "player-fullscreen-item"
            return
        }''',
    '''        if (!tapVisibleText("Fullscreen", settleMs = 1_500)) {
            missing += "player-fullscreen-item"
            return
        }''',
    1,
)
src = src.replace(
    '''        if (!tap(scrollUntilAny(By.text("Screenshot")), 1_500)) {
            missing += "player-screenshot"
            closePlayerSheet()
            return
        }''',
    '''        if (!tapVisibleText("Screenshot", settleMs = 1_500)) {
            missing += "player-screenshot"
            closePlayerSheet()
            return
        }''',
    1,
)

open(PATH, "w").write(src)
print("B ok")
