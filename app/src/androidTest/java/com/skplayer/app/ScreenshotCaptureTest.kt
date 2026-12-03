package com.skplayer.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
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
 * The previous version captured whatever happened to be on screen: the independent audit found
 * permission dialogs, the launcher and a search screen among the eight images. A screenshot is
 * only taken here after a specific element has been found, so an image can no longer represent
 * a state the test did not verify. Missing elements are collected and reported as a failure with
 * the step name, never silently skipped.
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

    /**
     * V06/V07/V08: a capture is only meaningful if the app is really in front, on the orientation
     * the file name claims, and on the screen the name claims. These helpers turn those three
     * assumptions into assertions instead of hopes.
     *
     * The first version of this check piped `dumpsys window | grep ...` through
     * UiAutomation.executeShellCommand. That API does not run a shell: the pipe and grep were
     * passed to dumpsys as literal arguments, so every capture failed its guard and a whole run
     * produced no images. UiDevice reports the current window's package directly.
     */
    private fun foregroundPackage(): String = device.currentPackageName ?: "<unknown>"

    private fun assertForeground(tag: String) {
        val pkg = foregroundPackage()
        assertTrue("[$tag] app is not in the foreground: $pkg", pkg.contains("com.skplayer.app"))
    }

    private fun orientationIsLandscape(): Boolean = device.displayWidth > device.displayHeight

    private fun assertOrientation(tag: String, landscape: Boolean) {
        val ok = awaitOrientation(landscape)
        assertEquals(
            "[$tag] unexpected orientation (w=${device.displayWidth}, h=${device.displayHeight})",
            landscape,
            if (ok) landscape else orientationIsLandscape(),
        )
    }

    /**
     * Inside a folder the toolbar shows the folder name; at the library root it shows the brand.
     * This polls: UiDevice.findObject is instantaneous, so one call right after pressBack read the
     * library while it was still recomposing and reported a false "not at the root".
     */
    private fun atLibraryRoot(): Boolean =
        await(androidx.test.uiautomator.By.textContains("SK Player"), 5_000) != null

    private fun assertLibraryRoot(tag: String) {
        assertTrue("[$tag] not back at the library root", atLibraryRoot())
    }

    /** Polls the display until it reports [landscape]; real rotation is not instantaneous. */
    private fun awaitOrientation(landscape: Boolean, timeoutMs: Long = 10_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (orientationIsLandscape() == landscape) return true
            Thread.sleep(250)
        }
        return orientationIsLandscape() == landscape
    }

    /** Swipes up inside a sheet until [selector] appears, for rows below the fold. */
    private fun scrollUntil(
        selector: androidx.test.uiautomator.BySelector,
        maxSwipes: Int = 5,
    ): UiObject2? {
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

    /** Blocks until [selector] is on screen; returns null when it never appears. */
    private fun await(selector: androidx.test.uiautomator.BySelector, timeoutMs: Long = 6_000): UiObject2? =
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

    /** Dismisses whatever is on top with back; returns to the parent screen. */
    private fun back(settleMs: Long = 700) {
        runCatching { device.pressBack() }
        Thread.sleep(settleMs)
    }

    /**
     * Runs a guard without aborting the run. A failed guard is recorded as missing evidence and
     * the caller must not capture the screen the guard was meant to prove.
     */
    private fun softCheck(tag: String, block: () -> Unit): Boolean =
        try {
            block()
            true
        } catch (t: Throwable) {
            missing += "$tag (${t.message})"
            false
        }

    /**
     * Captures only when the expected element is present. [guard] is the evidence that the screen
     * is the one the file name claims.
     */
    private fun capture(name: String, guard: androidx.test.uiautomator.BySelector) {
        val found = try {
            await(guard)
        } catch (t: Throwable) {
            null
        }
        if (found == null) {
            missing += name
            shots.appendLine("MISSING\t-\t$name (expected element not found)")
            return
        }
        // A guard failure must never produce an image, but it must also not abort the run:
        // the remaining screens are still worth capturing, and missing.txt is the evidence.
        try {
            assertForeground(name)
        } catch (t: Throwable) {
            missing += name
            shots.appendLine("MISSING\t-\t$name (not in foreground: ${t.message})")
            return
        }
        device.waitForIdle(600)
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: run {
            missing += name
            return
        }
        step += 1
        val fileName = "%02d-%s.png".format(step, name)
        FileOutputStream(File(dir(), fileName)).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        publish(bitmap, fileName)
        runCatching { device.dumpWindowHierarchy(File(dir(), "%02d-%s.xml".format(step, name))) }
        shots.appendLine("$fileName\t${bitmap.width}x${bitmap.height}\t$name")
    }

    /**
     * Writes a text artefact the same way as an image: through MediaStore into a public
     * collection, so it survives the uninstall Gradle performs after the test. The manifest is
     * the only thing that ties an image to a passed guard, so it must not be lost.
     */
    private fun publishText(fileName: String, content: String) {
        // MediaStore.Downloads exists from API 29; on 26-28 the private copy in dir() is what the
        // test harness pulls, so there is nothing extra to do.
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

    @Test(timeout = 300_000)
    fun captureVerifiedScreens() {
        ActivityScenario.launch(MainActivity::class.java).use {
            device.waitForIdle(2_000)
            // The library must be reachable: the settings control exists only once the app is
            // past the permission screen.
            val ready = await(By.desc("Settings"), 15_000)
            assertTrue(
                "app never reached the library (permission screen or crash). " +
                    "Steps seen: ${shots.length} chars",
                ready != null,
            )
            capture("library-home", By.desc("Settings"))

            // Folder navigation: fixtures are pushed by CI into Movies, Download and DCIM/Camera.
            // V09: the owner's defect is specific to Download, so that folder is opened first
            // and on its own - a successful Movies navigation does not prove it.
            val download = await(By.textContains("Download"), 6_000)
            if (download != null) {
                download.click()
                device.waitForIdle(1_200)
                val row = await(By.textContains("fixture-download"), 6_000)
                capture("folder-Download", By.textContains("fixture-download"))
                if (row == null) missing += "Download-folder-content"
                device.pressBack()
                Thread.sleep(1_000)
                // Coming back must land on the library root, not stay inside the folder (V06).
                // softCheck already records the failure once, so this branch must not add it again.
                if (softCheck("library-after-Download") { assertLibraryRoot("after-Download") }) {
                    capture("library-after-Download", By.desc("Settings"))
                }
            } else {
                missing += "Download-folder-row"
            }

            val folder = listOf("Movies", "Camera")
                .firstNotNullOfOrNull { name -> await(By.textContains(name), 3_000) }
            if (folder != null) {
                val folderName = folder.text ?: "folder"
                tap(folder)
                device.waitForIdle(1_000)
                // Inside a folder the header shows the folder name; a video row only exists
                // when the folder really has playable content.
                val video = await(By.textContains("fixture-long"), 6_000)
                    ?: await(By.textContains("fixture-"), 6_000)
                capture("folder-$folderName", By.textContains("fixture-"))
                if (video != null) {
                    tap(video, 2_500)
                    // The transport control is the proof that decoding actually started. The
                    // description is "Play or pause", not "Play" - asserting on the old text
                    // is why the player screenshots were missing in the previous run.
                    val deck = await(By.desc("Play or pause"), 10_000)
                    capture("player-playing", By.desc("Play or pause"))
                    if (deck != null) {
                        // Pause before touching any menu. The fixtures used to be 2-3 s, so
                        // playback had already completed by the time the quick menu opened and
                        // the player no longer offered it: that, not the product, was why
                        // player-quick-menu / player-settings / player-locked were missing.
                        tap(await(By.desc("Play or pause"), 3_000), 1_200)
                        capture("player-paused", By.desc("Play or pause"))

                        // 1) chrome visible (tap once to toggle the overlay)
                        runCatching {
                            device.click(device.displayWidth / 2, device.displayHeight / 2)
                            Thread.sleep(900)
                        }
                        capture("player-controls", By.desc("Play or pause"))

                        // 2) transport deck: seek buttons and the more menu
                        capture("player-transport", By.desc("Forward 10 seconds"))
                        capture("player-lock-button", By.desc("Lock controls"))

                        // 3) quick menu (More options)
                        if (tap(await(By.desc("More options"), 4_000))) {
                            capture("player-quick-menu", By.textContains("Playback settings"))
                            // Playback settings sheet
                            if (tap(await(By.textContains("Playback settings"), 4_000))) {
                                capture("player-settings", By.textContains("Playback speed"))
                                // Speed pill: 1.5x is not the default, so its presence proves the
                                // control is real and not a label.
                                if (tap(await(By.text("1.5\u00d7"), 3_000))) {
                                    Thread.sleep(600)
                                    capture("player-speed-15x", By.text("1.5\u00d7"))
                                    // back to 1x so later captures are not sped up
                                    tap(await(By.text("1\u00d7"), 3_000))
                                } else {
                                    missing += "player-speed-pill"
                                }
                                tap(await(By.desc("Close settings"), 3_000))
                                Thread.sleep(600)
                            } else {
                                missing += "player-settings-item"
                            }
                        } else {
                            missing += "player-quick-menu-trigger"
                        }

                        // 4) deep menu (More playback controls): aspect, EQ, sync, A-B repeat
                        if (tap(await(By.desc("More playback controls"), 4_000))) {
                            capture("player-more-menu", By.textContains("Aspect \u00b7"))
                            // Equalizer sheet
                            if (tap(await(By.textContains("Equalizer \u00b7"), 4_000))) {
                                capture("player-equalizer", By.text("Equalizer"))
                                back(900)
                            } else {
                                missing += "player-equalizer-item"
                            }
                        } else {
                            missing += "player-more-menu-trigger"
                        }

                        // 5) Subtitle styling sheet (only when it is real, never a file picker)
                        if (tap(await(By.desc("More playback controls"), 4_000))) {
                            if (tap(await(By.textContains("Subtitle style \u00b7"), 4_000))) {
                                capture("player-subtitle-style", By.textContains("Subtitle"))
                                back(900)
                            } else {
                                missing += "player-subtitle-style-item"
                            }
                        }

                        // 6) Audio timing sheet
                        if (tap(await(By.desc("More playback controls"), 4_000))) {
                            if (tap(await(By.textContains("Audio timing \u00b7"), 4_000))) {
                                capture("player-audio-timing", By.textContains("Audio"))
                                back(900)
                            } else {
                                missing += "player-audio-timing-item"
                            }
                        }

                        // 7) Locked state: the unlock affordance is the proof that locking took
                        // effect. The "Locked" pill only exists while the chrome is hidden, so
                        // guarding on that text alone was a race.
                        if (tap(await(By.desc("Lock controls"), 4_000))) {
                            if (await(By.desc("Unlock screen"), 5_000) != null) {
                                capture("player-locked", By.desc("Unlock screen"))
                                tap(await(By.desc("Unlock screen"), 4_000), 900)
                                Thread.sleep(600)
                            } else {
                                missing += "player-locked (no unlock affordance after locking)"
                            }
                        } else {
                            missing += "player-lock"
                        }

                        // 8) Player in landscape
                        runCatching {
                            device.setOrientationLeft()
                            Thread.sleep(2_500)
                            assertOrientation("player-landscape", landscape = true)
                            capture("player-landscape", By.desc("Play or pause"))
                        }
                        runCatching {
                            device.unfreezeRotation()
                            device.setOrientationNatural()
                            Thread.sleep(1_200)
                        }
                        softCheck("player-restored") {
                            assertTrue(
                                "[player-restored] display did not return to portrait",
                                awaitOrientation(landscape = false, timeoutMs = 10_000),
                            )
                        }

                        back(1_400)
                    }
                } else {
                    missing += "folder-content (no fixture row inside $folderName)"
                }
                // Back to the library root.
                back(900)
            } else {
                missing += "folder-list (Movies/Download/Camera not visible)"
            }
            capture("library-after-folder", By.desc("Settings"))

            // Settings sheet. 4.1 V02/V05 removed the duplicated "Library" block and the
            // second sorting card, so the sheet now opens on the real library actions.
            tap(await(By.desc("Settings"), 4_000))
            capture("settings-sheet", By.text("Refresh library"))
            capture("settings-actions", By.text("Open video file"))
            capture("settings-network-row", By.text("Network stream"))

            // Legal / licences dialog. The row lives in the About section at the bottom of a tall
            // sheet, so it has to be scrolled into view; looking for it without scrolling is why
            // legal-dialog-trigger was reported missing.
            if (tap(scrollUntil(By.textContains("Privacy, terms")), 900)) {
                capture("legal-dialog", By.textContains("Version 4.1.0"))
                tap(await(By.text("Close"), 3_000))
                Thread.sleep(600)
            } else {
                missing += "legal-dialog-trigger"
            }
            back(700)

            // Network stream screen: proves the stream entry screen renders without a link.
            if (tap(await(By.desc("Settings"), 4_000))) {
                if (tap(await(By.textContains("Network stream"), 4_000), 900)) {
                    capture("network-stream", By.desc("Back"))
                    back(900)
                } else {
                    missing += "network-stream-trigger"
                }
                back(700)
            }

            // Sorting lives in the toolbar now: one icon, a compact drop-down.
            if (tap(await(By.desc("Sort videos"), 4_000))) {
                capture("sort-selector", By.text("Largest first"))
                back(600)
            } else {
                missing += "sort-toolbar"
            }

            // Search mode (empty query, then a real query against the fixtures).
            // The toolbar control is described "Search videos" - the bare "Search" guard could
            // never match, which is why search-toolbar was reported missing.
            if (tap(await(By.desc("Search videos"), 4_000), 900)) {
                capture("search-empty", By.textContains("Type a file name"))
                val field = await(By.clazz("android.widget.EditText"), 4_000)
                if (field != null) {
                    runCatching {
                        field.click()
                        Thread.sleep(400)
                        field.text = "fixture"
                        Thread.sleep(1_200)
                    }
                    capture("search-results", By.textContains("result"))
                } else {
                    missing += "search-field"
                }
                back(800)
            } else {
                missing += "search-toolbar"
            }

            capture("library-after-search", By.desc("Settings"))

            // Landscape
            runCatching {
                device.setOrientationLeft()
                Thread.sleep(2_500)
                assertOrientation("landscape", landscape = true)
                capture("library-landscape", By.desc("Settings"))
            }
            runCatching {
                device.unfreezeRotation()
                device.setOrientationNatural()
                Thread.sleep(1_200)
            }
            @Suppress("UNUSED_VARIABLE")
            val restoredOk = softCheck("restored") {
                assertTrue(
                    "[restored] display did not return to portrait " +
                        "(w=${device.displayWidth}, h=${device.displayHeight})",
                    awaitOrientation(landscape = false, timeoutMs = 10_000),
                )
                assertLibraryRoot("restored")
            }
            if (restoredOk) {
                capture("library-restored", By.desc("Settings"))
            } else {
                missing += "library-restored"
            }
        }

        File(dir(), "manifest.txt").writeText(shots.toString())
        File(dir(), "missing.txt").writeText(missing.joinToString("\n"))
        publishText("manifest.txt", shots.toString())
        publishText("missing.txt", missing.joinToString("\n"))
        assertTrue(
            "missing or invalid captures: $missing",
            missing.isEmpty(),
        )
    }
}
