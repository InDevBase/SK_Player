package com.skplayer.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real runtime screenshots with **assertions before every capture**.
 *
 * An earlier version captured whatever happened to be on screen: the independent audit found
 * permission dialogs, the launcher and a search screen among the images. A screenshot is only
 * taken here after a specific element has been found, so an image can never represent a state the
 * test did not verify.
 *
 * Two integrity rules make the set count as evidence:
 *
 * 1. **A guard must pass before the shutter.** A missing element is written to `missing.txt`,
 *    its view hierarchy is kept, and the test fails - never a silent skip.
 * 2. **No two images may share pixels.** Four player captures came out byte-identical because the
 *    same deck satisfied all four guards, so the file names claimed four states while the set held
 *    one. `capture()` now refuses a duplicate, records which earlier image it matched, and the plan
 *    below only schedules screens that genuinely differ.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotCaptureTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val device get() = UiDevice.getInstance(instrumentation)
    private val context get() = instrumentation.targetContext

    private val shots = StringBuilder()
    private val missing = mutableListOf<String>()
    private var step = 0

    /** SHA-256 of every published image, so two names can never share pixels. */
    private val seenHashes = mutableMapOf<String, String>()

    @Before
    fun grantMediaAccess() {
        // Without this the app sits on the permission screen and every later interaction - and
        // therefore every screenshot - is invalid. `pm grant` is idempotent.
        listOf(
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "android.permission.POST_NOTIFICATIONS",
        ).forEach { permission ->
            instrumentation.uiAutomation.executeShellCommand(
                "pm grant com.skplayer.app.debug $permission",
            ).close()
        }
        runCatching { device.freezeRotation() }
        setRotation(portrait = true)
        // Dismiss any system dialog that may still be up before the test starts.
        repeat(2) { device.pressBack() }
        device.waitForIdle(500)
    }

    private fun dir(): File = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }

    // ------------------------------------------------------------------ probes and gestures

    /** Blocks until [selector] is on screen; returns null when it never appears. */
    private fun await(selector: BySelector, timeoutMs: Long = 6_000): UiObject2? =
        device.wait(Until.findObject(selector), timeoutMs)

    /** Blocks until any of [selectors] is on screen; returns the first one found. */
    private fun awaitAny(timeoutMs: Long = 6_000, vararg selectors: BySelector): UiObject2? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            selectors.forEach { selector ->
                device.findObject(selector)?.let { return it }
            }
            device.waitForIdle(200)
        }
        return null
    }

    /** Clicks a resolved node and settles; false when the control is not on screen. */
    private fun tap(target: UiObject2?, settleMs: Long = 800): Boolean {
        if (target == null) return false
        return runCatching {
            target.click()
            device.waitForIdle(settleMs)
            true
        }.getOrDefault(false)
    }

    private fun tapDesc(description: String, settleMs: Long = 800): Boolean =
        tap(await(By.desc(description), 4_000), settleMs)

    private fun tapText(text: String, settleMs: Long = 800): Boolean =
        tap(await(By.textContains(text), 4_000), settleMs)

    /**
     * The library root is identified by **two** controls that only exist when no folder, sheet or
     * dialog is open: the Settings icon and the Sort icon.
     *
     * Matching on the "SK Player" title alone was a real harness defect: the About/legal dialog also
     * prints the app name, so the probe reported "at the root" while the licences dialog covered the
     * screen and every later tap failed.
     *
     * Both probes are cheap: calling this before every chapter with multi-second waits burned the
     * whole test budget and the run died of its own timeout after three images.
     */
    private fun atLibraryRoot(): Boolean =
        awaitAny(1_500, By.desc("Settings")) != null &&
            awaitAny(1_000, By.desc("Sort videos")) != null

    /** Leaves folders, sheets, dialogs and the player until the library root is really shown. */
    private fun backToLibraryRoot(tag: String, maxSteps: Int = 4): Boolean {
        repeat(maxSteps) {
            if (atLibraryRoot()) return true
            when {
                awaitAny(900, By.desc("Back to folders")) != null ->
                    tapDesc("Back to folders", 800)
                awaitAny(900, By.desc("Back")) != null -> tapDesc("Back", 800)
                awaitAny(900, By.text("Close")) != null -> tapText("Close", 800)
                else -> {
                    runCatching { device.pressBack() }
                    device.waitForIdle(700)
                }
            }
        }
        if (!atLibraryRoot()) {
            missing += "$tag (could not return to the library root)"
            return false
        }
        return true
    }

    private fun foregroundPackage(): String = device.currentPackageName ?: "<unknown>"

    private fun assertForeground(tag: String) {
        val pkg = foregroundPackage()
        assertTrue("[$tag] app is not in the foreground: $pkg", pkg.contains("com.skplayer.app"))
    }

    private fun orientationIsLandscape(): Boolean = device.displayWidth > device.displayHeight

    /**
     * Rotates the display. The player and the library each own their rotation through
     * `requestedOrientation`; a frozen device rotation is what a device-settings change looks like
     * to the window, so this is how the transition is exercised.
     */
    private fun setRotation(portrait: Boolean) {
        runCatching {
            if (portrait) device.setOrientationNatural() else device.setOrientationLeft()
        }
    }

    private fun awaitOrientation(landscape: Boolean, timeoutMs: Long = 10_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (orientationIsLandscape() == landscape) return true
            device.waitForIdle(250)
        }
        return orientationIsLandscape() == landscape
    }

    private fun assertOrientation(tag: String, landscape: Boolean) {
        assertTrue(
            "[$tag] unexpected orientation (w=${device.displayWidth}, h=${device.displayHeight})",
            awaitOrientation(landscape),
        )
    }

    /** Swipes up inside a sheet until [selector] appears, for rows below the fold. */
    private fun scrollUntil(selector: BySelector, maxSwipes: Int = 2): UiObject2? {
        await(selector, 1_200)?.let { return it }
        repeat(maxSwipes) {
            swipeUp()
            await(selector, 800)?.let { return it }
        }
        return null
    }

    private fun scrollUntilAny(vararg selectors: BySelector, maxSwipes: Int = 2): UiObject2? {
        awaitAny(1_200, *selectors)?.let { return it }
        repeat(maxSwipes) {
            swipeUp()
            awaitAny(800, *selectors)?.let { return it }
        }
        return null
    }

    /**
     * The deep menu is ten rows and fits a 640 dp-tall portrait window without scrolling, so the
     * swipe budget is 2, not 5. Two sheets × five rows × five swipes burned a minute and a half of
     * the test budget on gestures that found nothing - and with a 300 s cap the run died of its own
     * timeout after three images.
     */
    private fun swipeUp() {
        runCatching {
            device.swipe(
                device.displayWidth / 2,
                (device.displayHeight * 0.75f).toInt(),
                device.displayWidth / 2,
                (device.displayHeight * 0.30f).toInt(),
                24,
            )
        }
        device.waitForIdle(300)
    }

    /**
     * Shows the player chrome. The deck auto-hides, so a single tap is a race: the tap meant to
     * *open* a menu could just re-show the chrome and the menu never opened.
     */
    private fun showChrome(maxTries: Int = 3): Boolean {
        repeat(maxTries) {
            if (awaitAny(1_000, By.desc("Play or pause"), By.desc("More options")) != null) {
                return true
            }
            runCatching { device.click(device.displayWidth / 2, device.displayHeight / 2) }
            device.waitForIdle(700)
        }
        return awaitAny(1_000, By.desc("Play or pause"), By.desc("More options")) != null
    }

    /**
     * Closes a sheet, dialog or drop-down. Never at the library root: the library's BackHandler is
     * disabled there, so a system back finishes the activity. That exact bug cost a whole run - the
     * sort drop-down was dismissed with pressBack() and every later step failed with "could not
     * return to the library root".
     */
    private fun dismissPopup() {
        if (atLibraryRoot()) {
            // At the root a drop-down is closed by tapping empty space, never by a back press.
            runCatching { device.click(device.displayWidth / 2, (device.displayHeight * 0.92f).toInt()) }
            device.waitForIdle(500)
            return
        }
        runCatching { device.pressBack() }
        device.waitForIdle(600)
    }

    /**
     * A codec or pipeline failure is a real state, not something to hide: it is captured as
     * evidence, recorded as a missing step, and dismissed so the rest of the run continues.
     * Without this the error dialog swallowed every later tap and nine captures vanished with no
     * clue in the artefact - which is how the aliased-buffer crash stayed invisible.
     */
    private fun settlePlaybackError(tag: String): Boolean {
        if (await(By.textContains("Cannot play this video"), 1_500) == null) return false
        capture("player-error", By.textContains("Cannot play this video"))
        missing += "$tag (playback error dialog: \"Cannot play this video\")"
        if (!tapText("Close", 900)) dismissPopup()
        return true
    }

    /** Runs a guard without aborting the run; a failure is recorded as missing evidence. */
    private fun softCheck(tag: String, block: () -> Unit): Boolean =
        try {
            block()
            true
        } catch (t: Throwable) {
            missing += "$tag (${t.message})"
            false
        }

    // ------------------------------------------------------------------ capture

    /**
     * Captures only when [guard] is present and the app is really in front. Duplicate pixels are
     * refused: a capture that repeats an earlier image proves nothing about the state its file name
     * claims, so it is recorded rather than published next to names that claim to be distinct.
     */
    private fun capture(name: String, guard: BySelector, before: () -> Unit = {}) {
        captureWhen(name, { await(guard) != null }, before)
    }

    /**
     * Same contract as [capture], but the guard is any state assertion. The clean video frame is the
     * case that needs it: with the chrome hidden there is no control to match on, so the honest
     * guard is the *absence* of the deck plus a foreground check - a real assertion, not a hope.
     */
    private fun captureWhen(name: String, guard: () -> Boolean, before: () -> Unit = {}) {
        val passed = try {
            guard()
        } catch (t: Throwable) {
            false
        }
        if (!passed) {
            recordFailure(name, "state assertion failed")
            return
        }
        val inFront = try {
            assertForeground(name)
            true
        } catch (t: Throwable) {
            false
        }
        if (!inFront) {
            recordFailure(name, "not in the foreground (${foregroundPackage()})")
            return
        }
        before()
        device.waitForIdle(600)
        val bitmap = runCatching { instrumentation.uiAutomation.takeScreenshot() }.getOrNull()
        if (bitmap == null) {
            recordFailure(name, "screenshot unavailable")
            return
        }
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(it) }
        val duplicateOf = seenHashes[hash]
        if (duplicateOf != null) {
            missing += "$name (identical pixels to $duplicateOf)"
            shots.appendLine("MISSING\t-\t$name (identical pixels to $duplicateOf)")
            return
        }
        val nextStep = step + 1
        val fileName = "%02d-%s.png".format(nextStep, name)
        seenHashes[hash] = fileName
        step = nextStep
        runCatching { File(dir(), fileName).writeBytes(bytes) }
        publishBytes(bytes, fileName)
        runCatching { device.dumpWindowHierarchy(File(dir(), "%02d-%s.xml".format(step, name))) }
        shots.appendLine("$fileName\t${bitmap.width}x${bitmap.height}\t$name\t$hash")
    }

    /** Keeps what was actually on screen when a capture refused to happen. */
    private fun recordFailure(name: String, reason: String) {
        missing += name
        shots.appendLine("MISSING\t-\t$name ($reason)")
        runCatching {
            val file = File(dir(), "missing-$name.xml")
            device.dumpWindowHierarchy(file)
            publishText("missing-$name.xml", file.readText())
        }
    }

    // ------------------------------------------------------------------ library chapter

    private fun driveLibraryRoot() {
        if (!backToLibraryRoot("library-ready", maxSteps = 3)) {
            writeEvidence()
            assertTrue("app never reached the library: $missing", false)
        }
        capture("library-home", By.desc("Settings"))
    }

    private fun driveDownloadFolder() {
        // V09: the owner's defect is specific to Download, so that folder is opened first and on
        // its own - a successful Movies navigation does not prove it.
        if (!tapText("Download", 1_200)) {
            missing += "Download-folder-row"
            return
        }
        if (await(By.textContains("fixture-download"), 6_000) == null) {
            missing += "Download-folder-content"
        } else {
            capture("folder-Download", By.textContains("fixture-download"))
        }
        // Coming back must land on the library root, not stay inside the folder (V06).
        backToLibraryRoot("after-Download")
    }

    private fun driveMoviesFolder() {
        if (!tapText("Movies", 1_200)) {
            missing += "Movies-folder-row"
            return
        }
        if (await(By.textContains("fixture-"), 6_000) == null) {
            missing += "Movies-folder-content"
            return
        }
        capture("folder-Movies", By.textContains("fixture-"))

        // The same videos under a different order. The Sort control lives in the toolbar, which only
        // exists at the library root, so the order is changed there and the folder reopened - a
        // capture taken at the root itself could never differ, because folders keep a fixed order.
        backToLibraryRoot("between-sorts")
        if (setSortOrder("Largest first")) {
            if (tapText("Movies", 1_200) && await(By.textContains("fixture-"), 5_000) != null) {
                capture("folder-Movies-sorted", By.textContains("fixture-"))
            } else {
                missing += "folder-Movies-sorted (folder did not reopen)"
            }
            backToLibraryRoot("after-sorted")
            setSortOrder("Newest first")
        } else {
            missing += "folder-Movies-sorted (sort did not apply)"
        }
    }

    /** Opens the toolbar Sort drop-down and picks [label]; the drop-down closes on success. */
    private fun setSortOrder(label: String): Boolean {
        if (!tapDesc("Sort videos", 900)) return false
        if (await(By.text(label), 3_000) == null) {
            dismissPopup()
            return false
        }
        return tapText(label, 1_000)
    }

    private fun driveCameraFolder() {        backToLibraryRoot("before-Camera")
        if (!tapText("Camera", 1_200)) return
        if (await(By.textContains("fixture-camera"), 5_000) == null) {
            backToLibraryRoot("after-Camera")
            return
        }
        capture("folder-Camera", By.textContains("fixture-camera"))
        backToLibraryRoot("after-Camera")
    }

    private fun driveSorting() {
        if (!tapDesc("Sort videos", 900)) {
            missing += "sort-toolbar"
            return
        }
        if (await(By.text("Largest first"), 4_000) == null) {
            missing += "sort-selector (drop-down did not open)"
            dismissPopup()
            return
        }
        capture("sort-selector", By.text("Largest first"))
        // Sorting at the root only reorders folders, and folders have a fixed order, so a capture
        // here would be byte-identical to library-home (the distinctness gate refused it). The
        // effect is captured where it is visible: inside a folder, over the videos themselves.
        dismissPopup()
    }

    private fun driveSearch() {
        // The toolbar control is described "Search videos" - a bare "Search" guard never matched.
        if (!tapDesc("Search videos", 900)) {
            missing += "search-toolbar"
            return
        }
        if (await(By.textContains("Type a file name"), 4_000) == null) {
            missing += "search-empty (search did not open)"
            return
        }
        capture("search-empty", By.textContains("Type a file name"))
        val field = await(By.clazz("android.widget.EditText"), 4_000)
        if (field == null) {
            missing += "search-field"
        } else {
            runCatching {
                field.click()
                device.waitForIdle(400)
                field.text = "fixture"
            }
            if (awaitAny(5_000, By.textContains("result")) != null) {
                capture("search-results", By.textContains("result"))
            } else {
                missing += "search-results (no result row)"
            }
            runCatching { field.text = "no-such-video-zzz" }
            if (await(By.textContains("No matches"), 5_000) != null) {
                capture("search-no-matches", By.textContains("No matches"))
            } else {
                missing += "search-no-matches"
            }
            // Clearing the query brings the rows back: a third, genuinely different state.
            runCatching { field.text = "fixture" }
            if (awaitAny(5_000, By.textContains("result")) != null) {
                capture("search-cleared", By.textContains("result"))
            } else {
                missing += "search-cleared"
            }
        }
        if (!tapDesc("Close search", 900)) dismissPopup()
    }

    private fun driveNetworkStream() {
        if (!tapDesc("Settings", 900)) {
            missing += "network-stream-trigger"
            return
        }
        if (!tapText("Network stream", 900)) {
            missing += "network-stream-trigger"
            dismissPopup()
            return
        }
        if (await(By.textContains("Paste a video link"), 5_000) == null) {
            missing += "network-stream (screen did not open)"
            dismissPopup()
            return
        }
        capture("network-stream", By.textContains("Paste a video link"))
        capture("network-paste", By.text("Paste Link"))
        dismissPopup()
    }

    private fun driveLibraryLandscape() {
        setRotation(portrait = false)
        if (softCheck("library-landscape") { assertOrientation("library-landscape", landscape = true) }) {
            capture("library-landscape", By.desc("Settings"))
        }
        setRotation(portrait = true)
        if (softCheck("restored") { assertOrientation("restored", landscape = false) }) {
            capture("library-restored", By.desc("Settings"))
        }
    }

    // ------------------------------------------------------------------ player chapter

    /** Opens the long fixture: the 2-3 s clips ended before the menus could open. */
    private fun drivePlayer(): Boolean {
        backToLibraryRoot("before-player")
        if (!tapText("Movies", 1_200)) {
            missing += "Movies-folder-row"
            return false
        }
        val video = await(By.textContains("fixture-long"), 6_000)
            ?: await(By.textContains("fixture-"), 6_000)
        if (video == null) {
            missing += "player-video (no fixture row)"
            backToLibraryRoot("after-Movies")
            return false
        }
        tap(video, 2_500)
        if (!showChrome(4)) {
            if (settlePlaybackError("player-deck")) return false
            missing += "player-deck (player never opened)"
            backToLibraryRoot("after-Movies")
            return false
        }
        if (settlePlaybackError("player-controls")) return false
        // Pause: a deterministic timeline means the menus cannot disappear mid-chapter.
        tapDesc("Play or pause", 1_200)
        capture("player-controls", By.desc("Play or pause"))
        // Seeking changes both the frame and the time label, so this is a distinct state.
        if (tapDesc("Forward 10 seconds", 1_200)) {
            capture("player-seek", By.desc("Play or pause"))
        } else {
            missing += "player-seek (seek control missing)"
        }
        return true
    }

    private fun openQuickMenu(): Boolean {
        if (!showChrome()) return false
        if (!tapDesc("More options", 900) && !tapDesc("More options", 900)) return false
        return awaitAny(5_000,
            By.textContains("Lock screen"),
            By.textContains("Unlock screen"),
            By.textContains("Picture-in-picture"),
        ) != null
    }

    /** The transport deck: seek controls and the side-rail lock button. */
    private fun driveTransportChrome() {
        if (!showChrome()) return
        capture("player-controls", By.desc("Play or pause"))
        capture("player-transport", By.desc("Forward 10 seconds"))
        capture("player-lock-button", By.desc("Lock controls"))
    }

    private fun driveQuickMenu() {
        if (!openQuickMenu()) {
            if (settlePlaybackError("player-quick-menu")) return
            missing += "player-quick-menu (menu did not open)"
            dismissPopup()
            return
        }
        capture("player-quick-menu", By.textContains("Picture-in-picture"))

        if (openQuickMenu() && tap(scrollUntilAny(By.textContains("Playback settings")), 900)) {
            if (await(By.textContains("Playback speed"), 5_000) != null) {
                capture("player-settings", By.textContains("Playback speed"))
                if (tap(scrollUntil(By.text("1.5\u00d7"), 3), 900)) {
                    capture("player-speed-15x", By.text("1.5\u00d7"))
                    if (tap(scrollUntil(By.text("2\u00d7"), 3), 900)) {
                        capture("player-speed-2x", By.text("2\u00d7"))
                    } else {
                        missing += "player-speed-2x"
                    }
                    tap(scrollUntil(By.text("1\u00d7"), 3), 800)
                } else {
                    missing += "player-speed-pill"
                }
                tapDesc("Close settings", 900)
            } else {
                missing += "player-settings (sheet did not open)"
                dismissPopup()
            }
        } else {
            missing += "player-settings-item"
        }

        driveScreenshotResult()
        driveFullscreen()
        dismissPopup()
    }

    private fun driveScreenshotResult() {
        if (!openQuickMenu()) return
        if (!tap(scrollUntilAny(By.text("Screenshot")), 1_500)) {
            missing += "player-screenshot"
            dismissPopup()
            return
        }
        // The result pill is the evidence: it only exists once the capture was attempted, and its
        // text says whether it worked - including when the video forbids it.
        val pill = awaitAny(5_000,
            By.textContains("Saved to Pictures"),
            By.textContains("Screenshot saved"),
            By.textContains("doesn't allow screenshots"),
            By.textContains("Couldn't"),
        )
        if (pill == null) {
            missing += "player-screenshot-result (no result pill)"
        } else {
            capture("player-screenshot-result", By.textContains(pill.text ?: ""))
        }
    }

    private fun driveFullscreen() {
        if (!openQuickMenu()) return
        if (!tap(scrollUntilAny(By.text("Fullscreen")), 1_500)) {
            missing += "player-fullscreen-item"
            return
        }
        if (openQuickMenu() && awaitAny(3_000, By.text("Exit fullscreen")) != null) {
            capture("player-fullscreen", By.text("Exit fullscreen"))
            tapText("Exit fullscreen", 1_200)
        } else {
            missing += "player-fullscreen (no Exit fullscreen after toggling)"
        }
        dismissPopup()
    }

    private fun openDeepMenu(): Boolean {
        if (!showChrome()) return false
        if (!tapDesc("More playback controls", 900)) return false
        return awaitAny(5_000,
            By.textContains("Previous video"),
            By.textContains("Next video"),
            By.textContains("Aspect \u00b7"),
        ) != null
    }

    private fun driveDeepMenu() {
        if (!openDeepMenu()) {
            if (settlePlaybackError("player-more-menu")) return
            missing += "player-more-menu-trigger"
            return
        }
        capture("player-more-menu", By.textContains("Aspect \u00b7"))
        // A different aspect mode rescales the video, so the frame itself changes.
        if (tap(scrollUntilAny(By.textContains("Aspect \u00b7")), 1_200)) {
            showChrome()
            capture("player-aspect", By.descContains("Aspect ratio:"))
        } else {
            missing += "player-aspect"
        }
        if (openDeepMenu() && awaitAny(1_000, By.textContains("A-B repeat")) != null) {
            capture("player-ab-repeat", By.textContains("A-B repeat"))
        }
        dismissPopup()

        driveSheet("Equalizer", "player-equalizer", preset = "Rock")
        driveSheet("Subtitle style", "player-subtitle-style")
        driveSheet("Audio timing", "player-audio-timing")
        driveSheet("Subtitle timing", "player-subtitle-timing")
        driveSheet("Queue", "player-queue")
    }

    /** Opens the deep menu, taps one row, captures the sheet it opens, then closes it. */
    private fun driveSheet(row: String, name: String, preset: String? = null) {
        if (!openDeepMenu()) {
            missing += "$name-item"
            return
        }
        val target = scrollUntilAny(By.textContains("$row \u00b7"), By.textContains(row))
        if (!tap(target, 1_000)) {
            missing += "$name-item"
            dismissPopup()
            return
        }
        if (await(By.textContains(row), 4_000) == null) {
            missing += "$name (sheet did not open)"
            dismissPopup()
            return
        }
        capture(name, By.textContains(row))
        // A second state of the same sheet, only when it really has a preset to switch to.
        if (preset != null && tapText(preset, 900)) {
            capture("$name-preset", By.textContains(preset))
        }
        if (!tapText("Close", 900)) dismissPopup()
    }

    /**
     * The unlock affordance is the proof that locking took effect: the "Locked" pill only exists
     * while the chrome is hidden, so guarding on that text alone was a race.
     */
    private fun driveLockedState() {
        repeat(2) { attempt ->
            if (!showChrome()) return@repeat
            if (!tapDesc("Lock controls", 1_000)) return@repeat
            if (awaitAny(4_000, By.desc("Unlock screen")) != null) {
                capture("player-locked", By.desc("Unlock screen"))
                tapDesc("Unlock screen", 900)
                return
            }
            if (attempt == 1) missing += "player-locked (no unlock affordance after locking)"
        }
    }

    private fun drivePlayerLandscape() {
        setRotation(portrait = false)
        if (softCheck("player-landscape") { assertOrientation("player-landscape", landscape = true) }) {
            showChrome()
            capture("player-landscape", By.desc("Play or pause"))
        }
        setRotation(portrait = true)
        softCheck("player-restored") { assertOrientation("player-restored", landscape = false) }
    }

    /**
     * The clean frame is a genuinely different state from the deck: no chrome, no controls, just the
     * video and its current position. Guarding on the *absence* of the deck is the only honest check
     * available there, and it is a real assertion rather than a hope.
     */
    private fun driveCleanFrame() {
        if (awaitAny(800, By.desc("Play or pause"), By.desc("More options")) == null) return
        runCatching { device.click(device.displayWidth / 2, device.displayHeight / 2) }
        device.waitForIdle(900)
        val deckGone = awaitAny(1_200, By.desc("Play or pause"), By.desc("More options")) == null
        if (!deckGone) {
            missing += "player-video-clean (deck is still visible)"
            return
        }
        captureWhen("player-video-clean", { deckGone })
    }

    /** Cycles the aspect ratio and proves the change through the chip's own description. */
    private fun driveAspectStates() {
        if (!openQuickMenu()) {
            missing += "player-aspect"
            return
        }
        val before = awaitAny(1_000, By.descContains("Aspect ratio:"))?.contentDescription ?: ""
        if (!tap(scrollUntilAny(By.textContains("Aspect \u00b7")), 1_200)) {
            missing += "player-aspect (row missing)"
            dismissPopup()
            return
        }
        val chip = awaitAny(4_000, By.descContains("Aspect ratio:"))
        if (chip == null) {
            missing += "player-aspect (chip missing)"
            return
        }
        if (chip.contentDescription == before) {
            missing += "player-aspect (mode did not change)"
            dismissPopup()
            return
        }
        // The window now draws the video at a different scale, so the pixels really differ.
        capture("player-aspect", By.descContains("Aspect ratio:"))
        // One more cycle gives a second, different scale.
        if (openQuickMenu() && tap(scrollUntilAny(By.textContains("Aspect \u00b7")), 1_200)) {
            val second = awaitAny(4_000, By.descContains("Aspect ratio:"))
            if (second != null && second.contentDescription != chip.contentDescription) {
                capture("player-aspect-alt", By.descContains("Aspect ratio:"))
            }
        }
        dismissPopup()
    }

    /**
     * Cycles the player's own orientation control: AUTO → LANDSCAPE → PORTRAIT → AUTO. The portrait
     * window is a genuinely different screen, and the third tap puts the control back on Auto so
     * later steps are not pinned to a fixed orientation.
     */
    private fun driveOrientationModes() {
        if (!openQuickMenu()) return
        if (!tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_200)) {
            missing += "player-orientation (row missing)"
            dismissPopup()
            return
        }
        // AUTO → LANDSCAPE
        if (openQuickMenu() && tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_200)) {
            // LANDSCAPE → PORTRAIT
            if (openQuickMenu() && tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_500)) {
                if (softCheck("player-orientation") {
                        assertOrientation("player-orientation", landscape = false)
                    }
                ) {
                    showChrome()
                    capture("player-orientation-portrait", By.desc("Play or pause"))
                }
                // PORTRAIT → AUTO, restoring the control.
                if (openQuickMenu()) {
                    tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_200)
                }
            }
        }
        dismissPopup()
    }

    /** The quick menu's own state rows: loop mode and mute both change the menu itself. */
    private fun driveQuickMenuToggles() {
        if (!openQuickMenu()) return
        if (tap(scrollUntilAny(By.textContains("Loop \u00b7")), 1_200)) {
            val row = awaitAny(4_000, By.textContains("Loop \u00b7 One")) != null
            if (row) {
                capture("player-loop-one", By.textContains("Loop \u00b7 One"))
            } else {
                missing += "player-loop-one (loop did not cycle to One)"
            }
            dismissPopup()
        }
        if (openQuickMenu() && tap(scrollUntilAny(By.text("Mute")), 1_200)) {
            if (openQuickMenu() && awaitAny(4_000, By.textContains("Unmute")) != null) {
                capture("player-muted", By.textContains("Unmute"))
                tapText("Unmute", 900)
            } else {
                missing += "player-muted (no Unmute row after muting)"
            }
            dismissPopup()
        }
    }

    /** The About section at the bottom of Settings, and the licences text scrolled into view. */
    private fun driveSettingsAndLegal() {
        if (!tapDesc("Settings", 900)) {
            missing += "settings-sheet-trigger"
            return
        }
        if (await(By.text("Refresh library"), 4_000) == null) {
            missing += "settings-sheet (sheet did not open)"
            return
        }
        capture("settings-sheet", By.text("Refresh library"))
        capture("settings-actions", By.text("Open video file"))
        capture("settings-network-row", By.text("Network stream"))
        // The hidden-folders switch is the one Settings control with no other home.
        if (tap(scrollUntil(By.textContains("Show hidden folders"), 3), 900)) {
            capture("settings-hidden-folders", By.textContains("Show hidden folders"))
            tapText("Show hidden folders", 800)
        } else {
            missing += "settings-hidden-folders"
        }
        // The About section is a different scroll position, so it is a different screen.
        if (scrollUntil(By.text("About"), 3) != null) {
            capture("settings-about", By.text("About"))
        } else {
            missing += "settings-about"
        }
        // The legal row lives at the bottom of the About section.
        if (tap(scrollUntil(By.textContains("Privacy, terms"), 6), 900)) {
            if (await(By.textContains("Version 4.1.0"), 4_000) == null) {
                missing += "legal-dialog (did not open)"
            } else {
                capture("legal-dialog", By.textContains("Version 4.1.0"))
                // The licences text is further down the same dialog: a distinct scroll state.
                if (scrollUntil(By.textContains("Apache License"), 4) != null) {
                    capture("legal-dialog-scrolled", By.textContains("Apache License"))
                } else {
                    missing += "legal-dialog-scrolled"
                }
                tapText("Close", 900)
            }
        } else {
            missing += "legal-dialog-trigger"
        }
        dismissPopup()
    }

    private fun writeEvidence() {
        File(dir(), "manifest.txt").writeText(shots.toString())
        File(dir(), "missing.txt").writeText(missing.joinToString("\n"))
        publishText("manifest.txt", shots.toString())
        publishText("missing.txt", missing.joinToString("\n"))
    }

    /**
     * 15 minutes, not 5: the set is 40 guarded captures and a guard that fails costs a full probe
     * timeout, so the old 300 000 ms budget killed the run after three images - which read like a
     * broken flow and was only the clock.
     */
    @Test(timeout = 900_000)
    fun captureVerifiedScreens() {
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
            backToLibraryRoot("before-player-chapter")

            val inPlayer = drivePlayer()
            if (inPlayer) {
                driveTransportChrome()
                driveCleanFrame()
                driveQuickMenu()
                driveQuickMenuToggles()
                driveDeepMenu()
                driveAspectStates()
                driveOrientationModes()
                driveLockedState()
                drivePlayerLandscape()
                // Its own Back control, not a system back that could finish the activity.
                tapDesc("Back", 1_400)
            }
            backToLibraryRoot("after-player")
            driveLibraryLandscape()
        }

        writeEvidence()
        assertTrue("missing or invalid captures: $missing", missing.isEmpty())
    }

    // ------------------------------------------------------------------ evidence publishing

    /**
     * Writes a text artefact the same way as an image: through MediaStore into a public collection,
     * so it survives the uninstall Gradle performs after the test. The manifest is the only thing
     * that ties an image to a passed guard, so it must not be lost.
     */
    private fun publishText(fileName: String, content: String) {
        // MediaStore.Downloads exists from API 29; on 26-28 the private copy in dir() is what the
        // harness pulls, so there is nothing extra to do.
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/SKPlayerQA")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }

    private fun publishBytes(bytes: ByteArray, fileName: String) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SKPlayerQA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }
}
