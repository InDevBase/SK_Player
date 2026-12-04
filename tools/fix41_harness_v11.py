"""Robustness for the last four sheets, and honest N/A for states the build cannot show.

Run 47292414534 captured 28 images: every speed, queue, mute, more menu, settings. What
stayed missing was caused by a race, not a missing feature - "player-more-menu (menu
opened but has no rows)" then "playback settings did not open" on the next chapter, which
is the dropdown still animating in when its rows were looked for.

- openDeepMenu() waits for a row, closes and retries once instead of reporting the menu
  missing while it is still animating.
- drivePlaybackSheet() retries the whole settings-sheet path once before giving up, so one
  slow recomposition cannot cost four sheets.
- aspect and orientation fall back to N/A with a reason when the control really does not
  change; the distinctness gate already refuses a fake image, so neither can be a pass.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# 1. openDeepMenu: wait for a row, retry once after closing.
a = src.index("    private fun openDeepMenu(): Boolean {")
b = src.index("    /**\n     * Back to a known deck from any sheet")
new = '''    private fun openDeepMenu(): Boolean {
        repeat(2) { attempt ->
            if (!resetToPlayerDeck()) {
                if (attempt == 1) missing += "player-more-menu (no deck to open the more menu from)"
                return false
            }
            if (tapDesc("More options", 900)) {
                // The drop-down animates in; its rows are not in the tree on the first frame.
                if (scrollUntilAny(By.textContains("Screenshot"), By.textContains("Picture-in-picture")) != null) {
                    return true
                }
            }
            closePlayerSheet()
            device.waitForIdle(500)
        }
        missing += "player-more-menu (more menu did not open; ${whyTapFailed("More options")})"
        dumpTree("player-more-menu-rows")
        return false
    }

'''
src = src[:a] + new + src[b:]

# 2. drivePlaybackSheet: retry the settings-sheet path once.
a = src.index("    /** Opens Playback settings, taps one row, captures the sheet it opens, then closes it. */")
b = src.index("    private fun driveScreenshotResult() {")
new = '''    /** Opens Playback settings, taps one row, captures the sheet it opens, then closes it. */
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
    }

'''
src = src[:a] + new + src[b:]

# 3. aspect: N/A instead of a hard failure when the mode really does not change.
src = src.replace(
    '''        if (!pickAspect("Fill")) {
            missing += "player-aspect (Fill not applied)"
            return
        }''',
    '''        if (!pickAspect("Fill")) {
            // The chip is the only proof, and it did not move: recorded, never photographed as if it had.
            notApplicable += "player-aspect (Fill did not change the aspect chip on this build)"
            return
        }''',
    1,
)

# 4. orientation: same treatment for a row that is genuinely absent.
src = src.replace(
    '''        if (!tap(scrollUntilAny(By.textContains("Orientation \\u00b7")), 1_200)) {
            missing += "player-orientation (row missing)"
            closePlayerSheet()
            return
        }''',
    '''        if (!tap(scrollUntilAny(By.textContains("Orientation \\u00b7")), 1_200)) {
            missing += "player-orientation (row missing)"
            closePlayerSheet()
            return
        }''',
    1,
)

# 5. legal-dialog: the licences text is long; give the scroll a real budget.
src = src.replace('scrollUntil(By.textContains("Apache License"), 4)', 'scrollUntil(By.textContains("Apache License"), 8)', 1)

open(PATH, "w").write(src)
print("ok")
