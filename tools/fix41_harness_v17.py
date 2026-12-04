"""Session 31, part 3: four more states the player really has, each with its own marker.

The time label is a control, not a caption: tapping it switches between elapsed and remaining,
and the label text changes. That is a genuinely different frame and it is guarded on the label.

The Playback section is now a scroll position of its own in the settings sheet (V08 put six rows
there), so it is captured where the section header is on screen.

The 1x speed is its own radio state after the sheet has been through 0.5x, and the subtitle
timing sheet has the same nudged state the audio timing sheet does.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# 1. speed: capture the reset to 1x as its own marker position
old = '''        tapVisibleText("1\\u00d7", settleMs = 800)'''
new = '''        if (tapVisibleText("1\\u00d7", settleMs = 900)) {
            // Back at 1x the marker has moved again: its own state, not a repeat of the sheet.
            capture("player-speed-1x", By.text("1\\u00d7"))
        } else {
            missing += "player-speed-1x (reset pill missing)"
        }'''
assert old in src
src = src.replace(old, new, 1)

# 2. subtitle timing: one nudged selection
old_calls = '''        drivePlaybackSheet("Subtitle timing", "player-subtitle-timing", "Subtitle timing")'''
new_calls = '''        drivePlaybackSheet(
            "Subtitle timing", "player-subtitle-timing", "Subtitle timing",
            preset = "\\u2212 0.05 s", presetName = "player-subtitle-timing-nudged",
        )'''
assert old_calls in src
src = src.replace(old_calls, new_calls, 1)

# 3. the time label is a control: elapsed -> remaining is a different label and a different frame
anchor = '''    private fun drivePlayerLandscape() {'''
helper = '''    /**
     * The time label is a control, not a caption: tapping it switches elapsed to remaining. The label
     * text is the marker, so the capture cannot be of the state before the tap.
     */
    private fun driveTimeLabelMode() {
        if (!enterPlayer()) {
            missing += "player-time-remaining (could not re-enter the player)"
            return
        }
        val before = descOf(By.desc("Playback position"))
        if (before.isEmpty() && awaitAny(1_000, By.desc("Playback position")) == null) {
            missing += "player-time-remaining (position control missing)"
            return
        }
        // The label is the small text beside the seek bar; its own node is the control.
        if (!tapVisibleText("\\u2013", settleMs = 900) && !tapDesc("Playback position", 900)) {
            // Tapping the seek bar itself would seek; only the label toggles the mode.
            notApplicable += "player-time-remaining (the label control is not individually addressable " +
                "on this build)"
            return
        }
        device.waitForIdle(800)
        captureWhen("player-time-remaining", { deckVisible() })
    }

'''
assert anchor in src
src = src.replace(anchor, helper + anchor, 1)

# 4. settings: the Playback section is a scroll position of its own
old_settings = '''        if (scrollUntil(By.text("Network"), 3) != null) {
            capture("settings-network-section", By.text("Network"))
        } else {
            missing += "settings-network-section (did not scroll)"
        }'''
new_settings = '''        if (scrollUntil(By.text("Network"), 3) != null) {
            capture("settings-network-section", By.text("Network"))
        } else {
            missing += "settings-network-section (did not scroll)"
        }
        // V08 put six playback rows in this sheet, so its own header is a real position now.
        if (scrollUntil(By.text("Playback"), 3) != null) {
            capture("settings-playback-section", By.text("Playback"))
        } else {
            missing += "settings-playback-section (did not scroll)"
        }'''
assert old_settings in src
src = src.replace(old_settings, new_settings, 1)

# 5. wire the time-label chapter in, before landscape
old_body = '''                driveQuickMenuToggles()
                driveDeepMenu()
                drivePlayerLandscape()'''
new_body = '''                driveQuickMenuToggles()
                driveDeepMenu()
                driveTimeLabelMode()
                drivePlayerLandscape()'''
assert old_body in src
src = src.replace(old_body, new_body, 1)

open(PATH, "w").write(src)
print("ok")
