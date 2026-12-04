"""Session 31, part 6: three more states with real markers, and the time label read as text.

- player-time-remaining: the label beside the seek bar is a control. It is matched as a time
  string ("1:23") and tapped, and the capture only happens when the label text actually
  changes - elapsed to remaining.
- settings-hidden-folders-on: the switch row is now reachable through tapVisibleText(); the
  switch is the marker, and the duplicate gate stays as the honest check on whether the frame
  moved.
- folder-Movies-oldest: sorting by Oldest first reorders the three clips (long is newest, it
  was pushed last), so the folder's first row differs from the default Newest list.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

src = src.replace(
    "import java.security.MessageDigest",
    "import java.security.MessageDigest\nimport java.util.regex.Pattern",
    1,
)

a = src.index("    /**\n     * The time label is a control, not a caption")
b = src.index("    private fun drivePlayerLandscape() {")
new = '''    /**
     * The time label is a control, not a caption: tapping it switches elapsed to remaining. It is
     * matched as a time string, because the label has no description of its own - the seek bar owns
     * "Playback position" - and the capture only happens when the label text really changes.
     */
    private fun driveTimeLabelMode() {
        if (!enterPlayer()) {
            unverified += "player-time-remaining (could not re-enter the player)"
            return
        }
        val timeText = Pattern.compile("^\\\\d{1,2}:\\\\d{2}(:\\\\d{2})?$")
        val before = runCatching { await(By.text(timeText), 1_500)?.text }.getOrNull()
        if (before.isNullOrEmpty()) {
            unverified += "player-time-remaining (the label has no describable node on this deck; " +
                "the seek bar owns the description and the label is text inside it)"
            return
        }
        val tapped = runCatching { tap(await(By.text(timeText), 1_500), 900) }.getOrDefault(false)
        if (!tapped) {
            unverified += "player-time-remaining (the label node was found but not clickable)"
            return
        }
        val after = runCatching { await(By.text(timeText), 2_000)?.text }.getOrNull()
        if (after.isNullOrEmpty() || after == before) {
            unverified += "player-time-remaining (tapping the label did not change its text this run)"
            return
        }
        capture("player-time-remaining", By.text(timeText))
        // Back to elapsed so later steps read the default label.
        runCatching { tap(await(By.text(timeText), 1_500), 800) }
    }

'''
src = src[:a] + new + src[b:]

old = '''        // The About section is a different scroll position, so it is a different screen.'''
new2 = '''        // The switch row is reachable now that taps prove their bounds; the switch itself is the
        // marker, and a frame that does not move is recorded rather than counted.
        if (tapVisibleText("Show hidden folders", settleMs = 1_000)) {
            capture(
                "settings-hidden-folders-on", By.textContains("Show hidden folders"),
                duplicateNote = "the switch row was tapped; on this fixture the frame can stay the one " +
                    "already proved if the toggle is invisible at this size",
            )
            tapVisibleText("Show hidden folders", settleMs = 800)
        } else {
            unverified += "settings-hidden-folders-on (the switch row was below the fold this run)"
        }

        // The About section is a different scroll position, so it is a different screen.'''
assert old in src
src = src.replace(old, new2, 1)

old_movies = '''        capture("folder-Movies", By.textContains("fixture-"))'''
new_movies = '''        capture("folder-Movies", By.textContains("fixture-"))

        // Oldest first reorders the three clips: long was pushed last, so it leads the default
        // Newest list and drops behind movie1 and movie2 here. The folder's own list is where the
        // order is visible - at the root only folders are sorted.
        backToLibraryRoot("before-oldest")
        if (setSortOrder("Oldest first")) {
            if (tapText("Movies", 1_200) && await(By.textContains("fixture-"), 5_000) != null) {
                capture(
                    "folder-Movies-oldest", By.textContains("fixture-"),
                    duplicateNote = "the order was applied but the three clips fit one screen in the " +
                        "same rows; the gate refuses an image that repeats the default list",
                )
            } else {
                unverified += "folder-Movies-oldest (the folder did not reopen)"
            }
            backToLibraryRoot("after-oldest")
            setSortOrder("Newest first")
        } else {
            unverified += "folder-Movies-oldest (the sort drop-down did not offer Oldest first)"
        }'''
assert old_movies in src
src = src.replace(old_movies, new_movies, 1)

open(PATH, "w").write(src)
print("ok")
