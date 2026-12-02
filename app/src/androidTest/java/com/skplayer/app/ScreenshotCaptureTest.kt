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

    /** Blocks until [selector] is on screen; returns null when it never appears. */
    private fun await(selector: androidx.test.uiautomator.BySelector, timeoutMs: Long = 6_000): UiObject2? =
        device.wait(Until.findObject(selector), timeoutMs)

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
            val folder = listOf("Movies", "Download", "Camera")
                .firstNotNullOfOrNull { name -> await(By.textContains(name), 3_000) }
            if (folder != null) {
                val folderName = folder.text ?: "folder"
                folder.click()
                device.waitForIdle(1_000)
                // Inside a folder the settings control is still present, but the header shows a
                // back affordance; assert a video row instead, which only exists with content.
                val video = await(By.textContains("fixture-"), 5_000)
                capture("folder-$folderName", By.textContains("fixture-"))
                if (video != null) {
                    video.click()
                    device.waitForIdle(2_500)
                    // Player screen: the transport control is the proof.
                    val playing = await(By.desc("Play"), 8_000) ?: await(By.desc("Pause"), 8_000)
                    capture("player-playing", By.desc("Pause"))
                    if (playing != null) {
                        // Gesture overlay: a single tap toggles the chrome.
                        device.click(device.displayWidth / 2, device.displayHeight / 2)
                        Thread.sleep(800)
                        capture("player-controls", By.desc("Pause"))
                        device.pressBack()
                        Thread.sleep(1_200)
                    }
                } else {
                    missing += "folder-content (no fixture row inside $folderName)"
                }
                // Back to the library.
                runCatching { device.pressBack() }
                Thread.sleep(800)
            } else {
                missing += "folder-list (Movies/Download/Camera not visible)"
            }
            capture("library-after-folder", By.desc("Settings"))

            // Settings sheet
            await(By.desc("Settings"))?.click()
            device.waitForIdle(800)
            capture("settings-sheet", By.textContains("Sort videos"))
            // Compact sorting selector (redesigned in P2)
            await(By.textContains("Sort videos"))?.click()
            Thread.sleep(900)
            capture("sort-selector", By.text("Newest first"))
            runCatching { device.pressBack() }
            Thread.sleep(600)
            // Legal
            runCatching {
                device.findObject(By.text("Privacy, terms & licences"))?.click()
                Thread.sleep(900)
                capture("legal-dialog", By.textContains("Summary"))
                device.findObject(By.text("Close"))?.click()
            }
            Thread.sleep(500)
            runCatching { device.pressBack() }
            Thread.sleep(600)

            // Search
            runCatching {
                device.findObject(By.desc("Search"))?.click()
                Thread.sleep(800)
                capture("search-mode", By.desc("Search"))
                device.pressBack()
            }

            // Landscape
            runCatching {
                device.setOrientationLeft()
                Thread.sleep(2_000)
                capture("library-landscape", By.desc("Settings"))
            }
            runCatching {
                device.setOrientationNatural()
                Thread.sleep(1_500)
            }
            capture("library-restored", By.desc("Settings"))
        }

        File(dir(), "manifest.txt").writeText(shots.toString())
        File(dir(), "missing.txt").writeText(missing.joinToString("\n"))
        assertTrue(
            "missing or invalid captures: $missing",
            missing.isEmpty(),
        )
    }
}
