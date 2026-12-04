"""Release candidate, second harness pass: undo two regressions and make failures diagnosable.

Run 47431031415 (commit 0223a45) dropped from 46 to 40 verified images and still could not see the
new time-label description. Two causes were found by reading the run's own report:

1. `openDeepMenu` called `showChrome()`, and `showChrome()` clicks the **centre of the screen** when
   the chrome is hidden - which is the play/pause target. The tap that was meant to reveal the top
   bar toggled playback instead, so the aspect chapter and every sheet preset that follows the menu
   work lost their footing.
2. The time-label guard depended only on the new description. If a device exposes the label
   differently (merged text, or a different merge order), the step had nothing to fall back on and
   reported "no control describes itself as Elapsed" without saying what the tree did contain.

Also: a state that an earlier attempt captured could still be listed in `unverified.txt` by a later
attempt, which is exactly the contradiction the three-way vocabulary exists to avoid.
"""

PATH = "app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt"
src = open(PATH).read()

# ---- 1. a chrome restore that never taps the play/pause target
old = '''    private fun showChrome(maxTries: Int = 3): Boolean {
        repeat(maxTries) {
            if (awaitAny(1_000, By.desc("Play or pause"), By.desc("More options")) != null) {
                return true
            }
            runCatching { device.click(device.displayWidth / 2, device.displayHeight / 2) }
            device.waitForIdle(700)
        }
        return awaitAny(1_000, By.desc("Play or pause"), By.desc("More options")) != null
    }'''
new = '''    private fun showChrome(maxTries: Int = 3): Boolean {
        repeat(maxTries) {
            if (awaitAny(1_000, By.desc("Play or pause"), By.desc("More options")) != null) {
                return true
            }
            // Not the centre of the screen: that is the play/pause target, so "show the chrome"
            // would toggle playback and every later step would run against a different state.
            runCatching {
                device.click((device.displayWidth * 0.82f).toInt(), (device.displayHeight * 0.45f).toInt())
            }
            device.waitForIdle(700)
        }
        return awaitAny(1_000, By.desc("Play or pause"), By.desc("More options")) != null
    }'''
assert old in src
src = src.replace(old, new, 1)

# ---- 2. the time label: description first, clock text as a stated fallback
old_time = '''        // Release candidate: the label now describes itself ("Elapsed 0:12 of 3:00. Activate to
        // show remaining"), so the switch is verified by the announced state instead of by scraping
        // a bare clock string that the seek bar's own node obscured.
        val elapsed = await(By.descContains("Elapsed"), 2_000)
        if (elapsed == null) {
            unverified += "player-time-remaining (no control describes itself as Elapsed)"
            return
        }
        if (!tap(elapsed, 900)) {
            unverified += "player-time-remaining (the label node was found but not clickable)"
            return
        }
        if (await(By.descContains("Remaining"), 4_000) == null) {
            unverified += "player-time-remaining (tapping the label did not switch it to Remaining)"
            return
        }
        capture("player-time-remaining", By.descContains("Remaining"))
        // Back to elapsed so later steps read the default label.
        runCatching { tap(await(By.descContains("Remaining"), 1_500), 800) }'''
new_time = '''        // Release candidate: the label describes itself ("Elapsed 0:12 of 3:00. Activate to show
        // remaining"). The clock-text form is kept as a stated fallback, because a merged node can
        // expose either attribute depending on the accessibility service configuration - and a step
        // that only knows one form reports a failure it cannot explain.
        val clock = Pattern.compile("^\\\\d{1,2}:\\\\d{2}(:\\\\d{2})?$")
        val described = await(By.descContains("Elapsed"), 1_500)
        val byText = if (described == null) await(By.text(clock), 1_500) else null
        val label = described ?: byText
        if (label == null) {
            unverified += "player-time-remaining (neither a description containing 'Elapsed' nor a " +
                "clock-shaped label was in the tree)"
            dumpTree("player-time-remaining")
            return
        }
        val usedDescription = described != null
        if (!tap(label, 900)) {
            unverified += "player-time-remaining (the label node was found but not clickable)"
            return
        }
        val switched = if (usedDescription) {
            await(By.descContains("Remaining"), 4_000) != null
        } else {
            val after = runCatching { await(By.text(clock), 2_000)?.text }.getOrNull()
            !after.isNullOrEmpty() && after != runCatching { label.text }.getOrNull()
        }
        if (!switched) {
            unverified += "player-time-remaining (tapping the label did not switch it to remaining" +
                (if (usedDescription) "" else "; matched through the clock text, not a description") + ")"
            dumpTree("player-time-remaining")
            return
        }
        if (usedDescription) {
            capture("player-time-remaining", By.descContains("Remaining"))
            runCatching { tap(await(By.descContains("Remaining"), 1_500), 800) }
        } else {
            capture("player-time-remaining", By.text(clock))
            runCatching { tap(await(By.text(clock), 1_500), 800) }
        }'''
assert old_time in src
src = src.replace(old_time, new_time, 1)

# ---- 3. a captured state is never also listed as unverified
old_write = '''        val unverifiedFile = File(dir(), "unverified.txt")
        val previousUnverified = if (unverifiedFile.exists()) unverifiedFile.readLines() else emptyList()
        val mergedUnverified = LinkedHashSet(previousUnverified + unverified)'''
new_write = '''        // A state that was captured in this same run is not unverified, even if a later attempt at
        // it failed: the manifest row is the proof and the two lists must not contradict each other.
        val capturedNames = merged
            .mapNotNull { it.split('\t').getOrNull(2) }
            .filter { it.isNotBlank() && it != "-" }
            .toSet()
        val unverifiedFile = File(dir(), "unverified.txt")
        val previousUnverified = if (unverifiedFile.exists()) unverifiedFile.readLines() else emptyList()
        val relevant = (previousUnverified + unverified).filterNot { line ->
            capturedNames.any { name -> line.startsWith("$name (") || line == name }
        }
        val mergedUnverified = LinkedHashSet(relevant)'''
assert old_write in src
src = src.replace(old_write, new_write, 1)

open(PATH, "w").write(src)
print("ok")
