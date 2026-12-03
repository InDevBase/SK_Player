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
import org.junit.Assert.assertEquals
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
 * test did not verify. A missing element is written to `missing.txt` and fails the test, never
 * silently skipped and never replaced by a stale file.
 *
 * The sequence lives in small `drive*` functions rather than one long body: the earlier flat
 * version grew eight braces deep, which is how the flow ended up pressing a system back at the
 * library root and finishing the activity. Each function leaves the app in a known state before
 * the next one starts.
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
        // Dismiss any system dialog that may still be up before the test starts.
        repeat(2) { device.pressBack() }
        Thread.sleep(500)
    }

    private fun dir(): File = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }

    // ------------------------------------------------------------------ probes and gestures

    /** Blocks until [selector] is on screen; returns null when it never appears. */
    private fun await(selector: BySelector, timeoutMs: Long = 6_000): UiObject2? =
        device.wait(Until.findObject(selector), timeoutMs)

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
     * Inside a folder the toolbar shows the folder name; at the library root it shows the brand.
     * This polls: UiDevice.findObject is instantaneous, so one call right after a navigation read
     * the library while it was still recomposing and reported a false "not at the root".
     */
    private fun atLibraryRoot(): Boolean = await(By.textContains("SK Player"), 5_000) != null

    private fun assertLibraryRoot(tag: String) {
        assertTrue("[$tag] not back at the library root", atLibraryRoot())
    }

    /** The foreground guard: the app must really be in front for a capture to mean anything. */
    private fun assertForeground(tag: String) {
        val pkg = device.currentPackageName ?: "<unknown>"
        assertTrue("[$tag] app is not in the foreground: $pkg", pkg.contains("com.skplayer.app"))
    }

    private fun orientationIsLandscape(): Boolean = device.displayWidth > device.displayHeight

    /** Polls the display until it reports [landscape]; real rotation is not instantaneous. */
    private fun awaitOrientation(landscape: Boolean, timeoutMs: Long = 10_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (orientationIsLandscape() == landscape) return true
            Thread.sleep(250)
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
            device.waitForIdle(500)
            await(selector, 800)?.let { return it }
        }
        return null
    }

    /** Shows the player chrome by tapping the middle of the video. */
    private fun showChrome() {
        runCatching {
            device.click(device.displayWidth / 2, device.displayHeight / 2)
        }
        device.waitForIdle(900)
    }

    /** Dismisses any drop-down/popup by tapping the top-left corner, which is never a control. */
    private fun dismissPopup() {
        runCatching { device.click(4, 4) }
        device.waitForIdle(600)
    }

    /**
     * Leaves any folder/search/dialog and lands on the library root.
     *
     * A blind `pressBack()` was a real harness bug: the library's BackHandler is disabled at the
     * root, so that back finished the activity and sent the app to the launcher. Everything after
     * the legal dialog then failed its guard, which read like four product defects.
     */
    private fun backToLibraryRoot(tag: String, maxSteps: Int = 5): Boolean {
        repeat(maxSteps) {
            if (atLibraryRoot()) return true
            if (!tap(await(By.desc("Back to folders"), 1_500), 900)) {
                runCatching { device.pressBack() }
                Thread.sleep(800)
            }
        }
        val atRoot = atLibraryRoot()
        if (!atRoot) missing += "$tag (could not return to the library root)"
        return atRoot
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
     * is the one the file name claims; [before] runs only after the guard passed.
     */
    private fun capture(name: String, guard: BySelector, before: () -> Unit = {}) {
        val found = runCatching { await(guard) }.getOrNull()
        if (found == null) {
            missing += name
            shots.appendLine("MISSING\t-\t$name (expected element not found)")
            return
        }
        if (!softCheck(name) { assertForeground(name) }) {
            shots.appendLine("MISSING\t-\t$name (not in the foreground)")
            return
        }
        before()
        device.waitForIdle(600)
        val bitmap = runCatching { instrumentation.uiAutomation.takeScreenshot() }.getOrNull()
        if (bitmap == null) {
            missing += name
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

    // ------------------------------------------------------------------ the flow

    private fun driveDownloadFolder() {
        // V09: the owner's defect is specific to Download, so that folder is opened first and on
        // its own - a successful Movies navigation does not prove it.
        val download = await(By.textContains("Download"), 6_000)
        if (download == null) {
            missing += "Download-folder-row"
            return
        }
        tap(download)
        device.waitForIdle(1_200)
        val content = await(By.textContains("fixture-download"), 6_000)
        capture("folder-Download", By.textContains("fixture-download"))
        if (content == null) missing += "Download-folder-content"
        // Coming back must land on the library root, not stay inside the folder (V06).
        if (backToLibraryRoot("library-after-Download")) {
            capture("library-after-Download", By.desc("Settings"))
        }
    }

    private fun driveFolderAndPlayer() {
        val folder = listOf("Movies", "Camera")
            .firstNotNullOfOrNull { name -> await(By.textContains(name), 3_000) }
        if (folder == null) {
            missing += "folder-list (Movies/Download/Camera not visible)"
            return
        }
        val folderName = folder.text ?: "folder"
        tap(folder)
        device.waitForIdle(1_000)
        // Prefer the 180 s fixture: the 2-3 s clips finish while the menus are opening, so the
        // player no longer offers them and three captures failed for a harness reason.
        val video = await(By.textContains("fixture-long"), 6_000)
            ?: await(By.textContains("fixture-"), 6_000)
        capture("folder-$folderName", By.textContains("fixture-"))
        if (video == null) {
            missing += "folder-content (no fixture row inside $folderName)"
            backToLibraryRoot("after-$folderName")
            return
        }
        tap(video, 2_500)
        // The transport control is the proof that decoding actually started. The description is
        // "Play or pause", not "Play" - asserting on the old text hid every player screenshot.
        if (await(By.desc("Play or pause"), 10_000) == null) {
            missing += "player-deck (player never opened)"
            backToLibraryRoot("after-$folderName")
            return
        }
        capture("player-playing", By.desc("Play or pause"))
        tap(await(By.desc("Play or pause"), 3_000), 1_200)
        capture("player-paused", By.desc("Play or pause"))

        drivePlayerChromeAndMenus()

        // Landscape, then back to portrait, both verified rather than assumed.
        runCatching { device.setOrientationLeft() }
        if (softCheck("player-landscape") { assertOrientation("player-landscape", landscape = true) }) {
            capture("player-landscape", By.desc("Play or pause"))
        }
        runCatching {
            device.unfreezeRotation()
            device.setOrientationNatural()
        }
        softCheck("player-restored") { assertOrientation("player-restored", landscape = false) }
        // Its own Back control, not a system back that could finish the activity.
        tap(await(By.desc("Back"), 2_500), 1_200)
        backToLibraryRoot("after-$folderName")
    }

    private fun drivePlayerChromeAndMenus() {
        showChrome()
        capture("player-controls", By.desc("Play or pause"))
        capture("player-transport", By.desc("Forward 10 seconds"))
        capture("player-lock-button", By.desc("Lock controls"))

        driveQuickMenu()
        driveDeepMenuItems()
        driveLockedState()
    }

    /**
     * The quick menu has ten rows: on a 320dp-high landscape window it is taller than the window
     * and "Playback settings" sits below the fold, so a plain text guard could never match it.
     * The guard is the first row (always visible) and each target is scrolled to.
     */
    private fun driveQuickMenu() {
        showChrome()
        if (!tap(await(By.desc("More options"), 4_000))) {
            missing += "player-quick-menu-trigger"
            return
        }
        if (await(By.textContains("Lock screen"), 4_000) == null) {
            missing += "player-quick-menu (menu did not open)"
            dismissPopup()
            return
        }
        capture("player-quick-menu", By.textContains("Lock screen"))
        if (!tap(scrollUntil(By.textContains("Playback settings"), 4), 900)) {
            missing += "player-settings-item"
            dismissPopup()
            return
        }
        capture("player-settings", By.textContains("Playback speed"))
        // 1.5x is not the default, so its presence proves the pill is real and not a label.
        if (tap(scrollUntil(By.text("1.5\u00d7"), 3), 900)) {
            capture("player-speed-15x", By.text("1.5\u00d7"))
            tap(scrollUntil(By.text("1\u00d7"), 3))
        } else {
            missing += "player-speed-pill"
        }
        tap(await(By.desc("Close settings"), 3_000), 900)
    }

    private fun driveDeepMenuItems() {
        val rows = listOf(
            "Equalizer" to "player-equalizer",
            "Subtitle style" to "player-subtitle-style",
            "Audio timing" to "player-audio-timing",
            "Subtitle timing" to "player-subtitle-timing",
            "Queue" to "player-queue",
        )
        if (!openDeepMenu()) {
            missing += "player-more-menu-trigger"
            return
        }
        capture("player-more-menu", By.textContains("Previous video"))
        // The rows below the fold are reached one at a time; the menu is reopened for each so a
        // failing row cannot poison the rest.
        dismissPopup()
        if (!openDeepMenu()) return
        rows.forEachIndexed { index, (label, name) ->
            if (index > 0 && !openDeepMenu()) return@forEachIndexed
            val row = scrollUntil(By.textContains("$label \u00b7"), 5)
                ?: scrollUntil(By.textContains(label), 3)
            if (row == null) {
                missing += "$name-item"
                dismissPopup()
                return@forEachIndexed
            }
            tap(row, 1_000)
            capture(name, By.textContains(label))
            // Sheets close with their own control; fall back to a back press inside the sheet.
            if (!tap(await(By.desc("Close"), 1_500), 800)) {
                runCatching { device.pressBack() }
                device.waitForIdle(800)
            }
        }
        dismissPopup()
    }

    private fun openDeepMenu(): Boolean {
        showChrome()
        if (!tap(await(By.desc("More playback controls"), 4_000))) return false
        if (await(By.textContains("Previous video"), 4_000) == null &&
            await(By.textContains("Picture-in-picture"), 1_000) == null
        ) {
            return false
        }
        return true
    }

    /**
     * The unlock affordance is the proof that locking took effect: the "Locked" pill only exists
     * while the chrome is hidden, so guarding on that text alone was a race.
     */
    private fun driveLockedState() {
        showChrome()
        if (!tap(await(By.desc("Lock controls"), 4_000), 1_000)) {
            missing += "player-lock"
            return
        }
        if (await(By.desc("Unlock screen"), 5_000) == null) {
            missing += "player-locked (no unlock affordance after locking)"
            return
        }
        capture("player-locked", By.desc("Unlock screen"))
        tap(await(By.desc("Unlock screen"), 4_000), 900)
    }

    private fun driveSettingsAndLegal() {
        if (!tap(await(By.desc("Settings"), 4_000))) {
            missing += "settings-sheet-trigger"
            return
        }
        capture("settings-sheet", By.text("Refresh library"))
        capture("settings-actions", By.text("Open video file"))
        capture("settings-network-row", By.text("Network stream"))
        // The legal row lives in the About section at the bottom of a tall sheet, so it has to be
        // scrolled into view; looking for it without scrolling reported it missing.
        if (tap(scrollUntil(By.textContains("Privacy, terms"), 6), 900)) {
            capture("legal-dialog", By.textContains("Version 4.1.0"))
            tap(await(By.text("Close"), 3_000), 900)
        } else {
            missing += "legal-dialog-trigger"
        }
    }

    private fun driveNetworkStream() {
        if (!tap(await(By.desc("Settings"), 4_000))) return
        if (!tap(await(By.textContains("Network stream"), 4_000), 900)) {
            missing += "network-stream-trigger"
            return
        }
        capture("network-stream", By.desc("Back"))
        // The paste affordance only appears with a copied link; capture it when it is real.
        if (tap(await(By.textContains("Paste"), 1_500), 800)) {
            capture("network-paste-dialog", By.textContains("Paste a video link"))
            dismissPopup()
        }
        tap(await(By.desc("Back"), 3_000), 900)
    }

    private fun driveSorting() {
        if (!tap(await(By.desc("Sort videos"), 4_000))) {
            missing += "sort-toolbar"
            return
        }
        capture("sort-selector", By.text("Largest first"))
        dismissPopup()
    }

    private fun driveSearch() {
        // The toolbar control is described "Search videos" - a bare "Search" guard never matched.
        if (!tap(await(By.desc("Search videos"), 4_000), 900)) {
            missing += "search-toolbar"
            return
        }
        capture("search-empty", By.textContains("Type a file name"))
        val field = await(By.clazz("android.widget.EditText"), 4_000)
        if (field == null) {
            missing += "search-field"
        } else {
            runCatching {
                field.click()
                Thread.sleep(500)
                field.text = "fixture"
                Thread.sleep(1_500)
            }
            capture("search-results", By.textContains("result"))
            runCatching {
                field.text = "no-such-video-zzz"
                Thread.sleep(1_500)
            }
            capture("search-no-matches", By.textContains("No matches"))
        }
        if (!tap(await(By.desc("Close search"), 2_500), 900)) {
            runCatching { device.pressBack() }
            device.waitForIdle(900)
        }
        backToLibraryRoot("library-after-search")
    }

    private fun driveLibraryLandscape() {
        runCatching { device.setOrientationLeft() }
        if (softCheck("library-landscape") { assertOrientation("library-landscape", landscape = true) }) {
            capture("library-landscape", By.desc("Settings"))
        }
        runCatching {
            device.unfreezeRotation()
            device.setOrientationNatural()
        }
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
            device.waitForIdle(2_000)
            // The library must be reachable: the settings control exists only once the app is past
            // the permission screen.
            if (!softCheck("library-ready") { assertLibraryRoot("library-ready") }) {
                writeEvidence()
                assertTrue("app never reached the library: $missing", false)
            }
            capture("library-home", By.desc("Settings"))
            driveDownloadFolder()
            driveFolderAndPlayer()
            backToLibraryRoot("before-settings")
            driveSettingsAndLegal()
            backToLibraryRoot("after-settings")
            driveNetworkStream()
            backToLibraryRoot("after-network")
            driveSorting()
            driveSearch()
            capture("library-after-search", By.desc("Settings"))
            driveLibraryLandscape()
        }

        writeEvidence()
        assertTrue("missing or invalid captures: $missing", missing.isEmpty())
    }

    // ------------------------------------------------------------------ evidence publishing

    /**
     * Writes a text artefact the same way as an image: through MediaStore into a public
     * collection, so it survives the uninstall Gradle performs after the test. The manifest is the
     * only thing that ties an image to a passed guard, so it must not be lost.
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
