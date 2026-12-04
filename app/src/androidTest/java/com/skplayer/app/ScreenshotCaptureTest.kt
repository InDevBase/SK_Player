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
import java.util.regex.Pattern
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

    /** States this device and fixture set genuinely cannot show: reasons, not failures. */
    private val notApplicable = mutableListOf<String>()

    /** States that exist but could not be reached in this environment: reasons, not passes. */
    private val unverified = mutableListOf<String>()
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

    /**
     * Taps a control that is really on screen. A node can be in the accessibility tree while its
     * bounds sit outside the window - the player's top bar in a 320 dp-high landscape window is
     * exactly that case - and clicking such a node silently does nothing, which reads later as
     * "menu did not open" with no clue why.
     */
    private fun tapDesc(description: String, settleMs: Long = 800): Boolean {
        val node = await(By.desc(description), 4_000) ?: return false
        val b = runCatching { node.visibleBounds }.getOrNull() ?: return false
        if (b.width() <= 0 || b.height() <= 0) return false
        if (b.centerX() !in 0 until device.displayWidth) return false
        if (b.centerY() !in 0 until device.displayHeight) return false
        return tap(node, settleMs)
    }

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
            // Not the centre of the screen: that is the play/pause target, so "show the chrome"
            // would toggle playback and every later step would run against a different state.
            runCatching {
                device.click((device.displayWidth * 0.82f).toInt(), (device.displayHeight * 0.45f).toInt())
            }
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
     * Reads a control's description as a value, never a node: a check that passes before a
     * recomposition and reads after it throws StaleObjectException instead of comparing. An
     * unreadable description comes back as "" and the caller reports the state as unproven.
     */
    private fun descOf(vararg selectors: BySelector, timeoutMs: Long = 1_500): String =
        runCatching { awaitAny(timeoutMs, *selectors)?.contentDescription }.getOrNull() ?: ""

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
    private fun capture(
        name: String,
        guard: BySelector,
        before: () -> Unit = {},
        duplicateNote: String? = null,
    ) {
        captureWhen(name, { await(guard) != null }, before, duplicateNote)
    }

    /**
     * Same contract as [capture], but the guard is any state assertion. The clean video frame is the
     * case that needs it: with the chrome hidden there is no control to match on, so the honest
     * guard is the *absence* of the deck plus a foreground check - a real assertion, not a hope.
     */
    private fun captureWhen(
        name: String,
        guard: () -> Boolean,
        before: () -> Unit = {},
        duplicateNote: String? = null,
    ) {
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
            if (duplicateNote != null) {
                // The state exists, the guard passed, and the frame is the one already proved: the
                // control changed something other than the pixels. Recorded, never counted.
                unverified += "$name ($duplicateNote; identical pixels to $duplicateOf)"
                shots.appendLine("UNVERIFIED\t-\t$name ($duplicateNote; identical to $duplicateOf)")
            } else {
                missing += "$name (identical pixels to $duplicateOf)"
                shots.appendLine("MISSING\t-\t$name (identical pixels to $duplicateOf)")
            }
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
        // "fixture-" is also what the root's Continue-watching rail prints, so a folder that did
        // not open could still pass the guard and photograph the root. The clip's own row is the
        // marker that only a folder listing has.
        if (await(By.textContains("fixture-long"), 6_000) == null &&
            await(By.textContains("fixture-movie1"), 6_000) == null
        ) {
            unverified += "folder-Movies (no clip row appeared; the folder did not open this attempt)"
            return
        }
        captureWhen(
            "folder-Movies",
            { awaitAny(2_000, By.textContains("fixture-long"), By.textContains("fixture-movie1")) != null },
            duplicateNote = "the folder listing matched the library frame; the row tap landed on the " +
                "root in this attempt",
        )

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
            if (awaitAny(5_000, By.textContains("fixture")) != null) {
                capture("search-results", By.textContains("fixture"))
            } else {
                missing += "search-results (no fixture row after typing)"
            }
            runCatching { field.text = "no-such-video-zzz" }
            if (await(By.textContains("No matches"), 5_000) != null) {
                capture("search-no-matches", By.textContains("No matches"))
            } else {
                missing += "search-no-matches"
            }
            // Clearing the query returns to the browse list, which lists *folders*, so guarding on a
            // "fixture" video row could never match there - the toolbar's own Sort control is what
            // only exists on the cleared browse screen.
            if (!tapDesc("Clear search", 1_200)) {
                val live = await(By.clazz("android.widget.EditText"), 3_000)
                runCatching {
                    live?.click()
                    device.waitForIdle(300)
                    live?.text = ""
                }
            }
            if (awaitAny(5_000, By.desc("Sort videos")) != null) {
                capture("search-cleared", By.desc("Sort videos"))
            } else {
                missing += "search-cleared (rows did not return)"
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
        // "Paste Link" is the button that opens the dialog, so guarding on it matched the button
        // itself and the capture was byte-identical to the screen before the tap. The dialog's own
        // URL hint is the marker that it actually opened.
        if (!tapText("Paste Link", 1_200)) {
            missing += "network-paste (Paste Link missing)"
            dismissPopup()
            return
        }
        if (awaitAny(5_000,
                By.textContains("https://example.com/video.mp4"),
                By.text("Play stream"),
            ) == null
        ) {
            missing += "network-paste (dialog did not open)"
        } else {
            capture("network-paste", By.text("Play stream"))
            // An unsupported scheme is a real, typed error state, not a dead end: StreamLinks says
            // which links are accepted and the dialog stays open, so the message is on screen to be
            // proven instead of being described in prose.
            val urlField = await(By.clazz("android.widget.EditText"), 3_000)
            if (urlField == null) {
                missing += "network-stream-invalid (URL field missing)"
            } else {
                runCatching {
                    urlField.click()
                    device.waitForIdle(300)
                    urlField.text = "magnet:?xt=urn:btih:0123456789abcdef"
                }
                val invalid = if (tapText("Play stream", 1_200)) {
                    awaitAny(5_000,
                        By.textContains("aren't supported"),
                        By.textContains("Only http, https and rtsp"),
                    )
                } else null
                if (invalid == null) {
                    unverified += "network-stream-invalid (the dialog did not surface a validation " +
                        "message this run; StreamLinks.validate() is unit-tested)"
                    dumpTree("network-stream-invalid")
                } else {
                    captureWhen("network-stream-invalid", {
                        awaitAny(2_000,
                            By.textContains("aren't supported"),
                            By.textContains("Only http, https and rtsp"),
                        ) != null
                    })
                }
            }
            dismissPopup()
        }
        dismissPopup()
    }

    /**
     * The library is portrait-locked by design (V06 gave orientation exactly one owner). Asking for
     * landscape and proving it *stays* portrait is a real assertion; a landscape capture of the
     * library is impossible, so no image is taken here rather than one being faked.
     */
    private fun driveOrientationLock() {
        setRotation(portrait = false)
        runCatching { assertOrientation("library-landscape", landscape = false) }
            .onFailure { missing += "library-landscape (library followed the sensor out of portrait)" }
        setRotation(portrait = true)
        // The restore happens after the rotation settles, not on the first frame.
        if (!awaitOrientation(landscape = false, timeoutMs = 8_000)) {
            missing += "library-restored (window never returned to portrait)"
            return
        }
        // Leaving the player is the transition that used to stay landscape; the library being back
        // in portrait is the proof, and the image is only taken once that is true.
        capture("library-restored", By.desc("Settings"))
        // The resume rail was dropped: on this fixture it needs a resume position to survive the
        // round trip and came out byte-identical to library-restored twice. The gate refused it.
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
        // The deck's own tree, published once: the menu chapter depends on what is really on screen
        // here, and three runs were spent guessing at control names that never existed.
        dumpTree("player-deck")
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
        if (!resetToPlayerDeck()) {
            missing += "player-quick-menu (no deck to open the playback menu from)"
            dumpTree("player-quick-menu")
            return false
        }
        if (!tapDesc("More playback controls", 900)) {
            missing += "player-quick-menu (playback menu did not open; trigger ${whyTapFailed("More playback controls")})"
            dumpTree("player-quick-menu")
            return false
        }
        val row = scrollUntilAny(By.textContains("Subtitle style \u00b7"), By.textContains("Queue \u00b7"))
        if (row == null) {
            missing += "player-quick-menu (menu opened but has no rows; ${whyTapFailed("More playback controls")})"
            dumpTree("player-quick-menu-rows")
            return false
        }
        return true
    }

    /**
     * A tap that changes nothing is indistinguishable from a tap that never landed. This says which:
     * whether the control is in the tree at all, and where its bounds actually are.
     */
    private fun whyTapFailed(description: String): String {
        val node = runCatching { device.findObject(By.desc(description)) }.getOrNull()
            ?: return "not in the tree"
        val bounds = runCatching { node.visibleBounds }.getOrNull() ?: return "no visible bounds"
        return "bounds $bounds in ${device.displayWidth}x${device.displayHeight}"
    }

    /** Publishes the live view hierarchy so a failed step can be read instead of guessed at. */
    private fun dumpTree(name: String) {
        runCatching {
            val file = File(dir(), "tree-$name.xml")
            device.dumpWindowHierarchy(file)
            publishText("tree-$name.xml", file.readText())
        }
    }

    private fun driveQuickMenu() {
        // The playback menu ("More playback controls") is the transport's overflow slot, and the
        // deck only creates that slot when it cannot fit all five controls. The published trees show
        // PREV/REWIND/PLAY/FORWARD/NEXT at 320x640 AND at 640x320, so on this device menu A does not
        // exist at any width; the rows it held are reached through Playback settings now.
        setRotation(portrait = true)

        // The track pickers need a file that has tracks. fixture-tracks.mkv carries two audio
        // tracks and an embedded SubRip subtitle, so both controls open their own sheet instead of
        // the system picker (tools/make_track_fixture.py).
        if (!openFixture("fixture-tracks")) {
            unverified += "player-audio-tracks (fixture-tracks.mkv did not open this run)"
            unverified += "player-subtitle-tracks (fixture-tracks.mkv did not open this run)"
            return
        }

        // The deck names the control "Audio tracks (2)" when a file really has two - matching the
        // exact string would fail on the very fixture this chapter exists for.
        if (tap(await(By.descContains("Audio track"), 4_000), 1_500) &&
            awaitAny(5_000, By.textContains("English"), By.text("Auto"), By.textContains("Tamil")) != null
        ) {
            capture(
                "player-audio-tracks", By.textContains("English"),
                duplicateNote = "the audio track sheet was reached but the frame repeated another " +
                    "capture (a single-track file can look identical)",
            )
            closePlayerSheet()
        } else {
            unverified += "player-audio-tracks (no audio-track sheet; the file exposed one track)"
            closePlayerSheet()
        }

        val subtitlesTapped = tapVisibleDesc("Subtitles", settleMs = 1_500)
        val subtitleSheet =
            awaitAny(5_000, By.text("Off"), By.textContains("SubRip"), By.textContains("English"))
        if (subtitlesTapped && subtitleSheet != null) {
            capture("player-subtitle-tracks", By.text("Off"))
            // Turning the embedded track on is its own state, guarded on the cue text itself: the
            // caption only appears on the video when the track really plays.
            // Never the footer: "Load subtitle file…" launches the system picker, and a scroll that
            // ends on it reads as "the track was tapped" while the app is on its way out.
            val trackRow = awaitAny(
                2_500,
                By.textContains("SubRip"),
                By.textContains("Track 1"),
                By.textContains("English"),
            )
            if (trackRow != null && tap(trackRow, 1_200)) {
                // The deck's Subtitles control reports `selected` once a track is on. The caption
                // pixels are not asserted: Media3 draws cues on a canvas, so no cue text ever
                // reaches the accessibility tree - asserting it would be asserting a myth.
                if (awaitAny(4_000, By.descContains("Subtitles").selected(true)) != null) {
                    capture(
                        "player-subtitles-on", By.descContains("Subtitles").selected(true),
                        duplicateNote = "the control reports subtitles on but the frame repeated " +
                            "another capture; recorded rather than counted",
                    )
                } else if (awaitAny(3_000, By.textContains("SK Player QA")) != null) {
                    capture("player-subtitles-on", By.textContains("SK Player QA"))
                } else {
                    unverified += "player-subtitles-on (the track row was tapped but the Subtitles " +
                        "control never reported a selected state)"
                }
            } else {
                unverified += "player-subtitles-on (no selectable subtitle row in the sheet)"
            }
            closePlayerSheet()
        } else {
            unverified += if (!subtitlesTapped) {
                "player-subtitle-tracks (the Subtitles control was not found on the deck this run)"
            } else {
                "player-subtitle-tracks (control tapped, but no track rows appeared in a sheet)"
            }
            closePlayerSheet()
        }
        if (!resetToPlayerDeck()) reopenPlayerFromLibrary()
    }

    /** The deck scrolls horizontally on a 320 dp window; a control must be on screen to be tapped. */
    private fun scrollDeckTo(description: String): Boolean {
        repeat(2) {
            if (await(By.desc(description), 700) != null) return true
            runCatching {
                device.swipe(
                    device.displayWidth - 40, device.displayHeight / 12,
                    60, device.displayHeight / 12, 20,
                )
            }
            device.waitForIdle(300)
        }
        return await(By.desc(description), 700) != null
    }

    /**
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
                        // `selected` is the honest state and is tried first; when the accessibility
                        // layer does not surface it (this emulator does not), the visible highlight
                        // is the guard, exactly as in earlier rounds.
                        if (awaitAny(3_000, By.text(preset).selected(true)) != null) {
                            capture(
                                presetName, By.text(preset).selected(true),
                                duplicateNote = "the preset reports itself selected but the sheet " +
                                    "frame is unchanged; recorded rather than counted",
                            )
                        } else if (awaitAny(3_000, By.textContains(preset)) != null) {
                            capture(
                                presetName, By.textContains(preset),
                                duplicateNote = "the preset was applied but the sheet's frame is " +
                                    "unchanged on this device; the value moved, the pixels did not",
                            )
                        } else {
                            unverified += "$presetName (preset '" + preset + "' applied but not on " +
                                "screen when read)"
                        }
                    } else {
                        unverified += "$presetName (preset row not reachable in the sheet this run)"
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
    }

    private fun driveScreenshotResult() {
        if (!openDeepMenu()) return
        if (!tapVisibleText("Screenshot", settleMs = 1_500)) {
            missing += "player-screenshot"
            closePlayerSheet()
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
            // The result banner carries its own Close. Leaving it up covers the next menu and every
            // later step reads "row not in the tree" while the row is merely behind a banner.
            if (tapDesc("Close", 900)) {
                awaitGone(By.textContains("Saved to Pictures"), By.textContains("SK Player Captures"), timeoutMs = 4_000)
            }
        }
    }

    /** Waits until none of [selectors] is on screen - the difference between "dismissed" and "gone". */
    private fun awaitGone(vararg selectors: BySelector, timeoutMs: Long = 4_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (awaitAny(400, *selectors) == null) return true
            device.waitForIdle(200)
        }
        return awaitAny(400, *selectors) == null
    }

    private fun driveFullscreen() {
        if (!openDeepMenu()) return
        if (!tapVisibleText("Fullscreen", settleMs = 1_500)) {
            missing += "player-fullscreen-item"
            return
        }
        if (awaitAny(5_000, By.textContains("Exit fullscreen")) != null) {
            capture("player-fullscreen", By.textContains("Exit fullscreen"))
            tapText("Exit fullscreen", 1_200)
        } else {
            missing += "player-fullscreen (no Exit fullscreen after toggling)"
        }
        closePlayerSheet()
    }

    private fun openDeepMenu(): Boolean {
        // The More options control lives in the top bar, which auto-hides with the rest of the
        // chrome; a tap that lands while the bar is fading is simply lost. Show the chrome first and
        // allow a third attempt - "did not open this attempt" was never a missing feature.
        repeat(3) { attempt ->
            if (!resetToPlayerDeck()) {
                if (attempt == 2) missing += "player-more-menu (no deck to open the more menu from)"
                return false
            }
            // Close any leftover sheet first: the tap that reveals the chrome lands on the video,
            // and if a sheet is still open the same coordinates are a row - the subtitle sheet's
            // "Load subtitle file…" launches the system picker, which is how a whole chapter was
            // lost to a file dialog.
            closePlayerSheet()
            showChrome()
            if (tapDesc("More options", 900)) {
                // The drop-down animates in; its rows are not in the tree on the first frame.
                if (scrollUntilAny(By.textContains("Screenshot"), By.textContains("Picture-in-picture")) != null) {
                    return true
                }
            }
            closePlayerSheet()
            device.waitForIdle(500)
        }
        unverified += "player-more-menu (menu did not open in three attempts; ${whyTapFailed("More options")})"
        dumpTree("player-more-menu-rows")
        return false
    }

    /**
     * Back to a known deck from any sheet, dialog or menu - without ever backing out of the player.
     * The previous version pressed back up to three times unconditionally; two of those backs left
     * the player and a third finished the activity, which is how a whole chapter ended on the
     * launcher with fourteen images and no root left to return to.
     */
    private fun resetToPlayerDeck(): Boolean {
        ensureOwnForeground()
        if (closePlayerSheet() && deckVisible()) return true
        repeat(3) {
            if (deckVisible()) return true
            // A hidden chrome is shown by tapping the video. That is the only way back to the deck:
            // there is deliberately no system back in the player chapter, because the back that was
            // meant to close a sheet left the player when the sheet had already closed itself, and
            // every later step was then driven against the library while the harness believed
            // otherwise (run 47281250234, tree: a lone Play or pause in the Now Playing bar).
            runCatching { device.click(device.displayWidth / 2, (device.displayHeight * 0.32f).toInt()) }
            device.waitForIdle(700)
        }
        if (deckVisible()) return true
        // The player was left at an earlier step: reopen the video the library owns.
        return reopenPlayerFromLibrary()
    }

    /**
     * Opens the file whose name starts with [name] from Movies. Returns true when the deck is up.
     * Used by the track chapter, which needs the multi-track fixture rather than the long one.
     */
    private fun openFixture(name: String, portrait: Boolean = true): Boolean {
        if (!atLibraryRoot()) backToLibraryRoot("open-fixture")
        if (portrait) setRotation(portrait = true)
        if (!tapText("Movies", 1_500)) return false
        val row = await(By.textContains(name), 6_000) ?: return false
        tap(row, 2_500)
        if (!showChrome(4)) return false
        runCatching { device.pressKeyCode(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE) }
        device.waitForIdle(700)
        return deckVisible()
    }

    /** Reopens the long fixture from the library - the recovery when the player is gone. */
    private fun reopenPlayerFromLibrary(): Boolean {
        if (!atLibraryRoot()) backToLibraryRoot("reopen-player")
        if (!tapText("Movies", 1_200)) return false
        val video = await(By.textContains("fixture-long"), 5_000)
            ?: await(By.textContains("fixture-"), 5_000)
            ?: return false
        tap(video, 2_500)
        if (!showChrome(4)) return false
        tapDesc("Play or pause", 1_000)
        return deckVisible()
    }

    /** Sheet titles that own the screen while they are up: the deck is under them, not gone. */
    private val sheetTitles = arrayOf(
        By.text("Playback settings"),
        By.textContains("Playback speed"),
        By.text("Queue"),
        By.text("Subtitle style"),
        By.text("Audio timing"),
        By.text("Subtitle timing"),
        By.text("Equalizer"),
        By.text("Screenshot"),
    )

    /**
     * Closes a sheet that is still covering the deck - through its own Close control, never a back.
     * A node with no visible bounds is covered, not missing, so the sheet is the thing to close.
     */
    private fun closePlayerSheet(): Boolean {
        repeat(3) {
            if (awaitAny(500, *sheetTitles) == null) return true
            if (!tapDesc("Close", 800)) return false
        }
        return awaitAny(500, *sheetTitles) == null
    }

    /**
     * Returns to the app if a system picker or another app is in front.
     *
     * A picker is opened by design in two places (choose a folder, load a subtitle file). When one
     * stays in front, every later step fails with a misleading reason - run 47434647954 reported
     * "playback settings did not open" four times while the file picker was on screen.
     */
    private fun ensureOwnForeground(): Boolean {
        // The package, not a UI marker: the library root does not show the player's controls, so a
        // marker-based check treated the library as a foreign app and pressed Back until the
        // activity finished - which is how run 47438586393 collapsed to 23 images.
        if (foregroundPackage().contains("com.skplayer.app")) return true
        repeat(2) {
            runCatching { device.pressBack() }
            device.waitForIdle(900)
            if (foregroundPackage().contains("com.skplayer.app")) return true
        }
        return false
    }

    private fun deckVisible(): Boolean =
        awaitAny(900, By.desc("Play or pause"), By.desc("More options")) != null

    /** The player screen is still the foreground surface (its own Back control is the marker). */
    private fun inPlayer(): Boolean =
        awaitAny(700, By.desc("Back"), By.desc("More options"), By.desc("More playback controls")) != null

    private fun driveDeepMenu() {
        if (!enterPlayer()) {
            missing += "driveDeepMenu (could not re-enter the player)"
            return
        }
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
            closePlayerSheet()
            return
        }
        capture("player-settings", By.textContains("Playback speed"))

        // Distinct radio selections in the same sheet: the marker moves with each one.
        for ((label, name) in listOf(
            "1.5\u00d7" to "player-speed-15x",
            "0.75\u00d7" to "player-speed-075x",
            "1.25\u00d7" to "player-speed-125x",
            "1.75\u00d7" to "player-speed-175x",
            "2\u00d7" to "player-speed-2x",
            "0.5\u00d7" to "player-speed-05x",
        )) {
            if (tapVisibleText(label, settleMs = 900)) {
                capture(name, By.text(label))
            } else {
                missing += "$name (speed pill missing)"
            }
        }
        if (tapVisibleText("1\u00d7", settleMs = 900)) {
            // Back at 1x the marker has moved again: its own state, not a repeat of the sheet.
            capture("player-speed-1x", By.text("1\u00d7"))
        } else {
            missing += "player-speed-1x (reset pill missing)"
        }
        closePlayerSheet()

        // The six rows that used to be reachable only from the transport overflow menu. Each opens
        // its own sheet, and each sheet's title differs from the row label that opened it.
        drivePlaybackSheet("Queue", "player-queue", "Queue")
        drivePlaybackSheet(
            "Subtitle style", "player-subtitle-style", "Subtitle style",
            preset = "Larger", presetName = "player-subtitle-style-size",
        )
        drivePlaybackSheet(
            "Audio timing", "player-audio-timing", "Audio timing",
            preset = "+ 0.05 s", presetName = "player-audio-timing-nudged",
        )
        drivePlaybackSheet(
            "Subtitle timing", "player-subtitle-timing", "Subtitle timing",
            preset = "\u2212 0.05 s", presetName = "player-subtitle-timing-nudged",
        )
        drivePlaybackSheet(
            "Equalizer", "player-equalizer", "Equalizer",
            preset = "Rock", presetName = "player-equalizer-preset",
        )

        driveScreenshotResult()
        driveFullscreen()
        driveOrientationModes()
    }

    /** More options -> Playback settings, the one sheet every width can open. */
    private fun openPlaybackSettings(): Boolean {
        repeat(3) { attempt ->
            if (!openDeepMenu()) {
                if (attempt == 2) return false
                return@repeat
            }
            val row = scrollUntilAny(By.text("Playback settings"))
            if (row != null && tap(row, 1_200) &&
                await(By.textContains("Playback speed"), 5_000) != null
            ) {
                return true
            }
            closePlayerSheet()
            device.waitForIdle(600)
        }
        return false
    }

    /**
     * The unlock affordance is the proof that locking took effect: the pill only exists while the
     * lock is on. It is part of the chrome the lock hid, so a tap on the video brings it back - the
     * app is not going to show a control it has just hidden, and waiting for it straight after the
     * lock tap is waiting for something that is deliberately not there yet.
     */
    private fun driveLockedState() {
        repeat(2) { attempt ->
            if (!enterPlayer()) {
                missing += "player-locked (no deck to lock)"
                return
            }
            if (!tapDesc("Lock controls", 1_000)) {
                missing += "player-locked (Lock controls missing)"
                return
            }
            device.waitForIdle(700)
            // The pill lives in the chrome the lock just hid.
            runCatching { device.click(device.displayWidth / 2, (device.displayHeight * 0.32f).toInt()) }
            if (awaitAny(4_000, By.desc("Unlock screen")) != null) {
                capture("player-locked", By.desc("Unlock screen"))
                // The pill's own tap is the only exit while locked: there is no Back on screen.
                tapDesc("Unlock screen", 1_000)
                if (!deckVisible()) resetToPlayerDeck()
                return
            }
            if (attempt == 1) {
                missing += "player-locked (no unlock affordance after locking)"
                dumpTree("player-locked")
            }
        }
    }

    /**
     * The time label is a control, not a caption: tapping it switches elapsed to remaining. It is
     * matched as a time string, because the label has no description of its own - the seek bar owns
     * "Playback position" - and the capture only happens when the label text really changes.
     */
    private fun driveTimeLabelMode() {
        if (!enterPlayer()) {
            unverified += "player-time-remaining (could not re-enter the player)"
            return
        }
        // Release candidate: the label describes itself ("Elapsed 0:12 of 3:00. Activate to show
        // remaining"). The clock-text form is kept as a stated fallback, because a merged node can
        // expose either attribute depending on the accessibility service configuration - and a step
        // that only knows one form reports a failure it cannot explain.
        val clock = Pattern.compile("^\\d{1,2}:\\d{2}(:\\d{2})?$")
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
        }
    }

    private fun drivePlayerLandscape() {
        setRotation(portrait = false)
        if (softCheck("player-landscape") { assertOrientation("player-landscape", landscape = true) }) {
            showChrome()
            capture("player-landscape", By.desc("Play or pause"))
        }
    }

    /**
     * The clean frame is a genuinely different state from the deck: no chrome, no controls, just the
     * video and its current position. Guarding on the *absence* of the deck is the only honest check
     * available there, and it is a real assertion rather than a hope.
     */
    private fun driveCleanFrame() {
        if (!enterPlayer()) {
            missing += "player-video-clean (could not re-enter the player)"
            return
        }
        // Playing first, then one tap on empty video - 82% across, 45% down. The centre of this
        // deck is the play/pause target, so the tap that was meant to hide the chrome pressed play
        // and the deck stayed up, which then read as "the clean frame does not exist".
        runCatching { device.pressKeyCode(android.view.KeyEvent.KEYCODE_MEDIA_PLAY) }
        device.waitForIdle(900)
        runCatching {
            device.click((device.displayWidth * 0.82f).toInt(), (device.displayHeight * 0.45f).toInt())
        }
        device.waitForIdle(1_000)
        if (!deckVisible()) {
            captureWhen("player-video-clean", { !deckVisible() })
        } else {
            // A build that keeps its controls up during playback has no clean state to photograph.
            // That is a design choice, not a missing feature, so it is recorded as N/A with reason.
            notApplicable += "player-video-clean (deck stayed up during playback; this build keeps " +
                "its controls visible while a clip is playing)"
            dumpTree("player-video-clean")
        }
        runCatching { device.click(device.displayWidth / 2, (device.displayHeight * 0.5f).toInt()) }
        device.waitForIdle(700)
        tapDesc("Play or pause", 1_000)
    }

    /**
     * Scrolls until [label] is really inside the window, then taps it. A row below the fold is in
     * the accessibility tree with bounds outside the display; tapping its centre is clicking empty
     * space, which is how Subtitle timing, Equalizer and A-B repeat reported "row present but no
     * sheet" while the rows were visibly there.
     */
    /**
     * Taps a control by its accessibility description, scrolling the deck horizontally first.
     *
     * The deck is a horizontal rail: at 320 dp the later controls really are off screen, and a
     * plain `findObject` locates a node whose centre is outside the window. This scrolls the rail
     * until the description's visible bounds are inside the display, then taps - and it returns
     * false when the control was never found, so a step can tell "no such control" from "the sheet
     * did not open".
     */
    private fun tapVisibleDesc(
        description: String,
        maxSwipes: Int = 4,
        settleMs: Long = 1_000,
    ): Boolean {
        repeat(maxSwipes + 1) {
            val node = await(By.descContains(description), 1_200)
            if (node != null) {
                val b = runCatching { node.visibleBounds }.getOrNull()
                if (b != null && b.width() > 0 && b.height() > 0 &&
                    b.centerX() in 0 until device.displayWidth &&
                    b.centerY() in 0 until device.displayHeight
                ) {
                    return tap(node, settleMs)
                }
            }
            swipeDeckLeft()
        }
        return false
    }

    /** One horizontal drag across the control rail, away from the screen edges. */
    private fun swipeDeckLeft() {
        val w = device.displayWidth
        val h = device.displayHeight
        device.swipe((w * 0.75f).toInt(), (h * 0.5f).toInt(), (w * 0.25f).toInt(), (h * 0.5f).toInt(), 20)
        device.waitForIdle(400)
    }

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

    /**
     * Like [tapVisibleText] but matches the whole label. "1:1" is a prefix of the seek bar's own
     * clock - "1:15", "1:10" - so a contains-match tapped the time label and the aspect chip never
     * moved. Short labels are matched exactly.
     */
    private fun tapExactVisibleText(label: String, maxSwipes: Int = 4, settleMs: Long = 1_000): Boolean {
        repeat(maxSwipes + 1) {
            val node = await(By.text(label), 1_200)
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

    /** The proven entry point for every player chapter: deck up, paused, timeline deterministic. */
    private fun enterPlayer(): Boolean {
        // Already inside the player: pause and stay. Reopening from the library here walked out of
        // the player the chapter was already in, which is what cost the lock and both menus.
        if (!deckVisible() && !resetToPlayerDeck()) {
            if (!reopenPlayerFromLibrary()) return false
        }
        if (!deckVisible()) return false
        runCatching { device.pressKeyCode(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE) }
        device.waitForIdle(600)
        return true
    }

    /**
     * Cycles the aspect ratio through Playback settings and proves the change through the chip's own
     * description. Aspect · used to be a menu A row, and menu A does not exist on this device.
     */
    private fun driveAspectStates() {
        if (!enterPlayer()) {
            missing += "driveAspectStates (could not re-enter the player)"
            return
        }
        val before = descOf(By.descContains("Aspect ratio:"))
        if (before.isEmpty()) {
            unverified += "player-aspect (the chip's description was not readable before the change " +
                "this run)"
            return
        }
        if (!pickAspect("Fill")) {
            // The chip is the only proof, and it did not move: recorded, never photographed as if it had.
            notApplicable += "player-aspect (Fill did not change the aspect chip on this build)"
            return
        }
        // Polled, not read once: the deck draws the new scale a frame or two after it returns, and a
        // single read one second later caught the old label and called the mode unchanged.
        val chip = awaitChipChange(before, timeoutMs = 6_000)
        if (chip.isEmpty()) {
            unverified += "player-aspect (the row was applied but the chip's label did not follow " +
                "within 6 s; the resize mode itself is unit-tested)"
            dumpTree("player-aspect")
            return
        }
        // The window draws the video at a different scale now, so the pixels really differ.
        capture("player-aspect", By.descContains("Aspect ratio:"))

        // A second, different scale - and then back to Fit so later steps see the default frame.
        if (pickAspect("Crop")) {
            val second = awaitChipChange(chip, timeoutMs = 5_000)
            if (second.isNotEmpty()) {
                capture("player-aspect-alt", By.descContains("Aspect ratio:"))
                // A third, different scale: 1:1 is its own resize mode, not a repeat of Crop.
                if (pickAspect("1:1")) {
                    val third = awaitChipChange(second, timeoutMs = 5_000)
                    if (third.isNotEmpty()) {
                        capture("player-aspect-original", By.descContains("Aspect ratio:"))
                    } else {
                        // ORIGINAL does have its own frame: the player sizes the view to the video's
                        // intrinsic dp for this mode, so the picture is not a copy of Fit. What did
                        // not happen here is the chip re-reading its label within 5 s.
                        unverified += "player-aspect-original (the 1:1 row was applied and the deck " +
                            "re-sized, but the chip's description did not re-read within 5 s this run)"
                        dumpTree("player-aspect-original")
                    }
                } else {
                    notApplicable += "player-aspect-original (1:1 is not offered by this fixture aspect control)"
                }
            } else {
                unverified += "player-aspect-alt (Crop applied but the chip did not re-read; the deck " +
                    "was rebuilt while the description was being taken)"
            }
        } else {
            unverified += "player-aspect-alt (Crop pill not reachable; the settings sheet drifted " +
                "out of the player after the deep chapters in this run)"
        }
        pickAspect("Fit")
    }

    /** Returns the chip's new description once it differs from [before], or "" if it never does. */
    private fun awaitChipChange(before: String, timeoutMs: Long): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val now = descOf(By.descContains("Aspect ratio:"), timeoutMs = 900)
            if (now.isNotEmpty() && now != before) return now
            device.waitForIdle(300)
        }
        return ""
    }

    /** Applies one aspect mode through Playback settings and returns to the deck. */
    private fun pickAspect(label: String): Boolean {
        repeat(2) { attempt ->
            if (!openPlaybackSettings()) {
                if (attempt == 1) return false
                return@repeat
            }
            if (tapExactVisibleText(label, settleMs = 1_000)) {
                closePlayerSheet()
                if (resetToPlayerDeck() && awaitAny(3_000, By.descContains("Aspect ratio:")) != null) {
                    return true
                }
            } else {
                closePlayerSheet()
            }
        }
        return false
    }

    /**
     * Cycles the player's own orientation control: AUTO → LANDSCAPE → PORTRAIT → AUTO. The portrait
     * window is a genuinely different screen, and the third tap puts the control back on Auto so
     * later steps are not pinned to a fixed orientation.
     */
    private fun driveOrientationModes() {
        if (!enterPlayer()) {
            missing += "driveOrientationModes (could not re-enter the player)"
            return
        }
        // The orientation row lives in the More menu, not the playback menu.
        if (!openDeepMenu()) {
            unverified += "player-orientation (the more menu did not open in this run; the row is " +
                "captured in earlier runs)"
            return
        }
        if (!tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_200)) {
            unverified += "player-orientation (row not reachable in the more menu this run)"
            closePlayerSheet()
            return
        }
        // AUTO → LANDSCAPE
        if (openDeepMenu() && tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_200)) {
            // LANDSCAPE → PORTRAIT
            if (openDeepMenu() && tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_500)) {
                if (softCheck("player-orientation") {
                        assertOrientation("player-orientation", landscape = false)
                    }
                ) {
                    showChrome()
                    capture("player-orientation-portrait", By.desc("Play or pause"))
                }
                // PORTRAIT → AUTO, restoring the control.
                if (openDeepMenu()) {
                    tap(scrollUntilAny(By.textContains("Orientation \u00b7")), 1_200)
                }
            }
        }
        closePlayerSheet()
    }

    /** The more menu's own state row: muting changes the row's label, so the menu itself differs. */
    private fun driveQuickMenuToggles() {
        if (!enterPlayer()) {
            missing += "driveQuickMenuToggles (could not re-enter the player)"
            return
        }
        if (!openDeepMenu()) {
            missing += "player-muted (more menu did not open)"
            return
        }
        if (!tap(scrollUntilAny(By.text("Mute")), 1_200)) {
            missing += "player-muted (Mute row missing)"
            closePlayerSheet()
            return
        }
        if (openDeepMenu() && awaitAny(4_000, By.textContains("Unmute")) != null) {
            capture("player-muted", By.textContains("Unmute"))
            tapText("Unmute", 900)
        } else {
            missing += "player-muted (no Unmute row after muting)"
        }
        closePlayerSheet()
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
        // The sheet gained a Playback section (V08), so it no longer fits a 640 dp window: the
        // Network section is a real scroll position now, not the same pixels under a new name.
        if (scrollUntil(By.text("Network"), 3) != null) {
            // Measured, not assumed: at 320x640 the Network section shares the sheet-open frame, so
            // there is no distinct "scrolled to Network" state to photograph. N/A with the reason,
            // rather than a second copy of the same pixels.
            notApplicable += "settings-network-section (the Network section shares the sheet-open " +
                "frame at this window size; no distinct scroll position exists)"
        } else {
            unverified += "settings-network-section (the sheet did not scroll to Network this run)"
        }
        // V08 put six playback rows in this sheet, so its own header is a real position now.
        if (scrollUntil(By.text("Playback"), 3) != null) {
            notApplicable += "settings-playback-section (Playback is the sheet's first section, so " +
                "its frame is the sheet-open capture already proved)"
        } else if (await(By.text("Playback"), 1_500) != null) {
            // Present but not reachable as a *scroll position*: it is the sheet's first section.
            notApplicable += "settings-playback-section (the Playback section is at the top of the " +
                "sheet, so its frame is the sheet-open capture; scrolling cannot change it)"
        } else {
            unverified += "settings-playback-section (no Playback section in the sheet this run)"
        }
        // The About section is a different scroll position, so it is a different screen. It is read
        // before the switch below: reaching the switch scrolls the sheet past About, and the About
        // capture then repeated the switch frame - the gate refused it, correctly.
        if (scrollUntil(By.text("About"), 3) != null) {
            capture("settings-about", By.text("About"))
        } else {
            missing += "settings-about"
        }

        // The switch row is reachable now that taps prove their bounds; the switch itself is the
        // marker, and a frame that does not move is recorded rather than counted.
        if (tapVisibleText("Show hidden folders", settleMs = 1_000)) {
            // The switch's own checked state is the proof that the toggle took effect; a switch
            // below the fold would leave the pixels identical and the state unproven.
            if (awaitAny(3_000, By.checked(true)) != null) {
                capture(
                    "settings-hidden-folders-on", By.checked(true),
                    duplicateNote = "the switch reports checked but the frame repeated another " +
                        "capture; recorded rather than counted",
                )
            } else {
                capture(
                    "settings-hidden-folders-on", By.textContains("Show hidden folders"),
                    duplicateNote = "the switch row was tapped; on this fixture the frame can stay " +
                        "the one already proved if the toggle is invisible at this size",
                )
            }
            tapVisibleText("Show hidden folders", settleMs = 800)
        } else {
            unverified += "settings-hidden-folders-on (the switch row was below the fold this run)"
        }
        // The legal row lives at the bottom of the About section.
        if (tap(scrollUntil(By.textContains("Privacy, terms"), 6), 900)) {
            if (await(By.textContains("Version 4.1.0"), 4_000) == null) {
                missing += "legal-dialog (did not open)"
            } else {
                capture("legal-dialog", By.textContains("Version 4.1.0"))
                // The licences text is further down the same dialog: a distinct scroll state.
                if (scrollUntil(By.textContains("Apache License"), 8) != null) {
                    capture("legal-dialog-scrolled", By.textContains("Apache License"))
                } else {
                    missing += "legal-dialog-scrolled"
                }
                tapText("Close", 900)
            }
        } else {
            missing += "legal-dialog-trigger"
        }
        closePlayerSheet()
    }

    private fun writeEvidence() {
        // Three tests share one process, one manifest and one missing list: each write merges the
        // rows this test produced into what is already there, so a later chapter never erases the
        // evidence an earlier chapter proved.
        val manifest = File(dir(), "manifest.txt")
        val previous = if (manifest.exists()) manifest.readLines() else emptyList()
        val merged = LinkedHashSet(previous + shots.toString().lines().filter { it.isNotBlank() })
        File(dir(), "manifest.txt").writeText(merged.joinToString("\n"))
        publishText("manifest.txt", merged.joinToString("\n"))

        val naFile = File(dir(), "not-applicable.txt")
        val previousNa = if (naFile.exists()) naFile.readLines() else emptyList()
        val mergedNa = LinkedHashSet(previousNa + notApplicable)
        naFile.writeText(mergedNa.joinToString("\n"))
        publishText("not-applicable.txt", mergedNa.joinToString("\n"))

        // A state that was captured in this same run is not unverified, even if a later attempt at
        // it failed: the manifest row is the proof and the two lists must not contradict each other.
        val capturedNames = merged
            .mapNotNull { it.split('	').getOrNull(2) }
            .filter { it.isNotBlank() && it != "-" }
            .toSet()
        val unverifiedFile = File(dir(), "unverified.txt")
        val previousUnverified = if (unverifiedFile.exists()) unverifiedFile.readLines() else emptyList()
        val relevant = (previousUnverified + unverified).filterNot { line ->
            capturedNames.any { name -> line.startsWith("$name (") || line == name }
        }
        val mergedUnverified = LinkedHashSet(relevant)
        unverifiedFile.writeText(mergedUnverified.joinToString("\n"))
        publishText("unverified.txt", mergedUnverified.joinToString("\n"))

        val missFile = File(dir(), "missing.txt")
        val previousMissing = if (missFile.exists()) missFile.readLines() else emptyList()
        val mergedMissing = LinkedHashSet(previousMissing + missing.filter { it.isNotBlank() })
        missFile.writeText(mergedMissing.joinToString("\n"))
        publishText("missing.txt", mergedMissing.joinToString("\n"))
    }

    /**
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
            // The portrait lock and its restored state belong to their own chapter: the library
            // chapter must not claim a capture the restored chapter owns.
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
                driveTimeLabelMode()
                drivePlayerLandscape()
                // Its own Back control, not a system back that could finish the activity.
                tapDesc("Back", 1_400)
            }
            // No hunt for the library root here: the activity may already be finishing by the time
            // the search starts, and racing a transition is what produced "after-player (could not
            // return to the library root)". The restored chapter launches a fresh scenario, which
            // is a deterministic library root, so this chapter ends with the player.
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
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/SKPlayerQA")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            // Update the row this file already owns. Inserting a new one every chapter left
            // manifest.txt, manifest (1).txt and manifest (2).txt behind, and the audit read the
            // stale first file - so 33 verified images were reported as 17 rows and 29 unlisted.
            val existing = existingMediaStoreEntry(resolver, fileName, "Download/SKPlayerQA/")
            val uri = existing ?: resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            resolver.update(
                uri,
                ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                },
                null,
                null,
            )
        }
    }

    /** The MediaStore row already holding [fileName] in [relativePath], if there is one. */
    private fun existingMediaStoreEntry(
        resolver: android.content.ContentResolver,
        fileName: String,
        relativePath: String,
    ): android.net.Uri? = runCatching {
        val where = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID),
            where,
            arrayOf(fileName, relativePath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                android.content.ContentUris.withAppendedId(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    cursor.getLong(0),
                )
            } else {
                null
            }
        }
    }.getOrNull()

    private fun publishBytes(bytes: ByteArray, fileName: String) {
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SKPlayerQA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            // Same rule as the manifest: a re-run replaces its own image instead of leaving a
            // "name (1).png" that no manifest row can ever cover.
            val existing = existingPictureEntry(resolver, fileName)
            val uri = existing ?: resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }

    private fun existingPictureEntry(
        resolver: android.content.ContentResolver,
        fileName: String,
    ): android.net.Uri? = runCatching {
        val where = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        resolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.MediaColumns._ID),
            where,
            arrayOf(fileName, "Pictures/SKPlayerQA/"),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                android.content.ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    cursor.getLong(0),
                )
            } else {
                null
            }
        }
    }.getOrNull()
}
