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
import java.io.File
import java.io.FileOutputStream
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
 * test did not verify. A missing element is written to `missing.txt` and fails the test - never
 * silently skipped, never replaced by a stale file, never marked PASS.
 *
 * The sequence lives in small `drive*` functions, each of which leaves the app in a known state
 * before the next one starts. When a precondition fails it records the missing evidence, so a
 * failure is always attributed to a step instead of vanishing into a bare `return`.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotCaptureTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val device get() = UiDevice.getInstance(instrumentation)
    private val context get() = instrumentation.targetContext

    private val shots = StringBuilder()
    private val missing = mutableListOf<String>()
    private var step = 0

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
     * screen. Every later tap then failed and nine captures were reported missing - which read like
     * nine product defects and was one ambiguous check.
     */
    private fun atLibraryRoot(): Boolean =
        awaitAny(4_000, By.desc("Settings")) != null &&
            awaitAny(2_000, By.desc("Sort videos")) != null

    /** Leaves folders, sheets, dialogs and the player until the library root is really shown. */
    private fun backToLibraryRoot(tag: String, maxSteps: Int = 6): Boolean {
        repeat(maxSteps) {
            if (atLibraryRoot()) return true
            when {
                awaitAny(1_200, By.desc("Back to folders")) != null ->
                    tapDesc("Back to folders", 900)
                awaitAny(1_200, By.desc("Back")) != null -> tapDesc("Back", 900)
                awaitAny(1_200, By.text("Close")) != null -> tapText("Close", 900)
                else -> {
                    runCatching { device.pressBack() }
                    device.waitForIdle(800)
                }
            }
        }
        if (!atLibraryRoot()) {
            missing += "$tag (could not return to the library root)"
            return false
        }
        return true
    }

    /** Which package owns the focused window; the only honest foreground proof. */
    private fun foregroundPackage(): String = device.currentPackageName ?: "<unknown>"

    private fun assertForeground(tag: String) {
        val pkg = foregroundPackage()
        assertTrue("[$tag] app is not in the foreground: $pkg", pkg.contains("com.skplayer.app"))
    }

    private fun orientationIsLandscape(): Boolean = device.displayWidth > device.displayHeight

    /**
     * Freezes the display in one orientation. The library and the player each own their rotation
     * through `requestedOrientation`; a frozen device rotation is what a device-settings change
     * looks like to the window, so this is the honest way to test the transition.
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
    private fun scrollUntil(selector: BySelector, maxSwipes: Int = 5): UiObject2? {
        await(selector, 1_200)?.let { return it }
        repeat(maxSwipes) {
            runCatching {
                device.swipe(
                    device.displayWidth / 2,
                    (device.displayHeight * 0.75f).toInt(),
                    device.displayWidth / 2,
                    (device.displayHeight * 0.30f).toInt(),
                    24,
                )
            }
            device.waitForIdle(400)
            await(selector, 800)?.let { return it }
        }
        return null
    }

    private fun scrollUntilAny(vararg selectors: BySelector, maxSwipes: Int = 5): UiObject2? {
        awaitAny(1_200, *selectors)?.let { return it }
        repeat(maxSwipes) {
            runCatching {
                device.swipe(
                    device.displayWidth / 2,
                    (device.displayHeight * 0.75f).toInt(),
                    device.displayWidth / 2,
                    (device.displayHeight * 0.30f).toInt(),
                    24,
                )
            }
            device.waitForIdle(400)
            awaitAny(800, *selectors)?.let { return it }
        }
        return null
    }

    /**
     * Shows the player chrome. The deck auto-hides, so a single tap is a race: the tap that was
     * meant to *open* a menu could just re-show the chrome. This verifies the deck is up and
     * retries instead.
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

    private fun dismissPopup() {
        runCatching { device.pressBack() }
        device.waitForIdle(600)
    }

    /**
     * A codec or pipeline failure is a real state, not something to hide: it is captured as
     * evidence, recorded as a missing step, and dismissed so the rest of the run can continue.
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
     * Captures only when the expected element is present. [guard] is the evidence that the screen
     * is the one the file name claims. On failure the view hierarchy is kept, so the next round can
     * be diagnosed from the artefact instead of guessed at.
     */
    private fun capture(name: String, guard: BySelector, before: () -> Unit = {}) {
        if (await(guard) == null) {
            recordFailure(name, "expected element not found")
            return
        }
        if (!softCheck(name) { assertForeground(name) }) {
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
        step += 1
        val fileName = "%02d-%s.png".format(step, name)
        runCatching {
            FileOutputStream(File(dir(), fileName)).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        publish(bitmap, fileName)
        runCatching { device.dumpWindowHierarchy(File(dir(), "%02d-%s.xml".format(step, name))) }
        shots.appendLine("$fileName\t${bitmap.width}x${bitmap.height}\t$name")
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

    // ------------------------------------------------------------------ the flow

    private fun driveDownloadFolder() {
        // V09: the owner's defect is specific to Download, so that folder is opened first and on
        // its own - a successful Movies navigation does not prove it.
        if (!tapText("Download", 1_200)) {
            missing += "Download-folder-row"
            return
        }
        if (await(By.textContains("fixture-download"), 6_000) == null) {
            missing += "Download-folder-content"
            backToLibraryRoot("after-Download")
            return
        }
        capture("folder-Download", By.textContains("fixture-download"))
        // Coming back must land on the library root, not stay inside the folder (V06).
        if (backToLibraryRoot("library-after-Download")) {
            capture("library-after-Download", By.desc("Settings"))
        }
    }

    /** Opens the long fixture: the 2-3 s clips ended before the menus could open. */
    private fun drivePlayer(): Boolean {
        val folder = awaitAny(3_000, By.textContains("Movies"), By.textContains("Camera"))
        if (folder == null) {
            missing += "folder-list (Movies/Download/Camera not visible)"
            return false
        }
        val folderName = folder.text ?: "folder"
        tap(folder, 1_000)
        val video = await(By.textContains("fixture-long"), 6_000)
            ?: await(By.textContains("fixture-"), 6_000)
        capture("folder-$folderName", By.textContains("fixture-"))
        if (video == null) {
            missing += "folder-content (no fixture row inside $folderName)"
            backToLibraryRoot("after-$folderName")
            return false
        }
        tap(video, 2_500)
        // The transport control is the proof that decoding actually started. The description is
        // "Play or pause", not "Play".
        if (!showChrome(4)) {
            if (settlePlaybackError("player-deck")) return false
            missing += "player-deck (player never opened)"
            backToLibraryRoot("after-$folderName")
            return false
        }
        settlePlaybackError("player-playing")
        capture("player-playing", By.desc("Play or pause"))
        // Pause: a deterministic timeline means the menus cannot disappear mid-chapter.
        tapDesc("Play or pause", 1_200)
        capture("player-paused", By.desc("Play or pause"))
        return true
    }

    private fun driveTransportChrome() {
        showChrome()
        capture("player-controls", By.desc("Play or pause"))
        capture("player-transport", By.desc("Forward 10 seconds"))
        capture("player-lock-button", By.desc("Lock controls"))
    }

    /**
     * The quick menu (More options) has ten rows; on a 320dp-high landscape window it is taller
     * than the window, so only the first rows are on screen. The guard is the first row, which is
     * always visible; specific rows are scrolled to.
     */
    private fun openQuickMenu(): Boolean {
        if (!showChrome()) return false
        if (!tapDesc("More options", 900) && !tapDesc("More options", 900)) return false
        return awaitAny(5_000,
            By.textContains("Lock screen"),
            By.textContains("Unlock screen"),
            By.textContains("Picture-in-picture"),
        ) != null
    }

    private fun driveQuickMenu() {
        if (!openQuickMenu()) {
            if (settlePlaybackError("player-quick-menu")) return
            missing += "player-quick-menu (menu did not open)"
            dismissPopup()
            return
        }
        capture("player-quick-menu", By.textContains("Picture-in-picture"))
        drivePlaybackSettingsFromQuickMenu()
        driveScreenshotFromQuickMenu()
        driveFullscreenFromQuickMenu()
        dismissPopup()
    }

    private fun drivePlaybackSettingsFromQuickMenu() {
        if (!openQuickMenu()) {
            missing += "player-settings-item"
            return
        }
        if (!tap(scrollUntilAny(By.textContains("Playback settings")), 900)) {
            missing += "player-settings-item"
            dismissPopup()
            return
        }
        if (await(By.textContains("Playback speed"), 5_000) == null) {
            missing += "player-settings (sheet did not open)"
            dismissPopup()
            return
        }
        capture("player-settings", By.textContains("Playback speed"))
        // 1.5x is not the default, so its presence proves the pill is real and not a label.
        if (tap(scrollUntil(By.text("1.5\u00d7"), 3), 900)) {
            capture("player-speed-15x", By.text("1.5\u00d7"))
            tap(scrollUntil(By.text("1\u00d7"), 3), 800)
        } else {
            missing += "player-speed-pill"
        }
        tapDesc("Close settings", 900)
    }

    private fun driveScreenshotFromQuickMenu() {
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

    private fun driveFullscreenFromQuickMenu() {
        if (!openQuickMenu()) return
        if (tap(scrollUntilAny(By.text("Fullscreen")), 1_500)) {
            if (openQuickMenu() &&
                awaitAny(3_000, By.text("Exit fullscreen")) != null
            ) {
                capture("player-fullscreen", By.text("Exit fullscreen"))
                tapText("Exit fullscreen", 1_200)
            } else {
                missing += "player-fullscreen (no Exit fullscreen after toggling)"
            }
        } else {
            missing += "player-fullscreen-item"
        }
        dismissPopup()
    }

    /** The deep menu (More playback controls): queue, styles, sync, equalizer, A-B repeat. */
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
        // When adjacent clips exist, the deep menu is the only place that exposes them.
        if (awaitAny(1_000, By.textContains("Next video")) != null) {
            capture("player-next-video", By.textContains("Next video"))
        }
        if (awaitAny(1_000, By.textContains("A-B repeat")) != null) {
            capture("player-ab-repeat", By.textContains("A-B repeat"))
        }
        dismissPopup()

        driveSheet("Equalizer", "player-equalizer")
        driveSheet("Subtitle style", "player-subtitle-style")
        driveSheet("Audio timing", "player-audio-timing")
        driveSheet("Subtitle timing", "player-subtitle-timing")
        driveSheet("Queue", "player-queue")
    }

    /** Opens the deep menu, taps one row, captures the sheet it opens, then closes it. */
    private fun driveSheet(row: String, name: String) {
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
        // Sheets close with their own control when they have one.
        if (!tapText("Close", 900)) {
            dismissPopup()
        }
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
        // The legal row lives in the About section at the bottom of a tall sheet.
        if (tap(scrollUntil(By.textContains("Privacy, terms"), 6), 900)) {
            if (await(By.textContains("Version 4.1.0"), 4_000) != null) {
                capture("legal-dialog", By.textContains("Version 4.1.0"))
                tapText("Close", 900)
            } else {
                missing += "legal-dialog (did not open)"
            }
        } else {
            missing += "legal-dialog-trigger"
        }
        dismissPopup()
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
            runCatching {
                field.text = "no-such-video-zzz"
            }
            if (await(By.textContains("No matches"), 5_000) != null) {
                capture("search-no-matches", By.textContains("No matches"))
            } else {
                missing += "search-no-matches"
            }
        }
        if (!tapDesc("Close search", 900)) dismissPopup()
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

    private fun writeEvidence() {
        File(dir(), "manifest.txt").writeText(shots.toString())
        File(dir(), "missing.txt").writeText(missing.joinToString("\n"))
        publishText("manifest.txt", shots.toString())
        publishText("missing.txt", missing.joinToString("\n"))
    }

    @Test(timeout = 300_000)
    fun captureVerifiedScreens() {
        ActivityScenario.launch(MainActivity::class.java).use {
            if (!backToLibraryRoot("library-ready", maxSteps = 3)) {
                // The library must be reachable: the settings control exists only once the app is
                // past the permission screen.
                writeEvidence()
                assertTrue("app never reached the library: $missing", false)
            }
            capture("library-home", By.desc("Settings"))
            driveDownloadFolder()
            backToLibraryRoot("before-player")
            val inPlayer = drivePlayer()
            if (inPlayer) {
                driveTransportChrome()
                driveQuickMenu()
                driveDeepMenu()
                driveLockedState()
                drivePlayerLandscape()
                // Its own Back control, not a system back that could finish the activity.
                tapDesc("Back", 1_400)
            }
            backToLibraryRoot("after-player")
            capture("library-after-folder", By.desc("Settings"))

            driveSettingsAndLegal()
            backToLibraryRoot("after-settings")
            driveNetworkStream()
            backToLibraryRoot("after-network")
            driveSorting()
            backToLibraryRoot("after-sort")
            driveSearch()
            if (backToLibraryRoot("library-after-search")) {
                capture("library-after-search", By.desc("Settings"))
            }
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

    private fun publish(bitmap: Bitmap, fileName: String) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SKPlayerQA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }
}
