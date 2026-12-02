package com.skplayer.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.File
import java.io.FileOutputStream
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real runtime screenshot capture on an emulator (mission P4).
 *
 * Every image written here comes from `UiAutomation.takeScreenshot()` against the running
 * application; nothing is drawn or mocked. The files land in the app's external files
 * directory so CI can `adb pull` them, and each step name is written to `manifest.txt` so the
 * report can state exactly which screen each image shows.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotCaptureTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val device get() = UiDevice.getInstance(instrumentation)
    private val context get() = instrumentation.targetContext

    private fun shotDir(): File =
        File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }

    private fun capture(step: Int, name: String, manifest: StringBuilder) {
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val fileName = "%02d-%s.png".format(step, name)
        // Kept in the app's own directory for a local look ...
        FileOutputStream(File(shotDir(), fileName)).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        // ... and published to the public Pictures collection, because Gradle uninstalls the app
        // right after the run and `adb pull`/`run-as` then have nothing to read.
        publishToPictures(bitmap, fileName)
        manifest.appendLine("$fileName\t${bitmap.width}x${bitmap.height}\t$name")
    }

    /** Writes the PNG through MediaStore so the host can pull it after the test process ends. */
    private fun publishToPictures(bitmap: Bitmap, fileName: String) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SKPlayerQA")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return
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

    /** Raw view hierarchy per screen: objective evidence for the visual audit. */
    private fun dumpHierarchy(name: String) {
        runCatching { device.dumpWindowHierarchy(File(shotDir(), "$name.xml")) }
    }

    @Test(timeout = 300_000)
    fun captureTheRealApplicationScreens() {
        val manifest = StringBuilder()
        ActivityScenario.launch(MainActivity::class.java).use {
            device.waitForIdle(2_000)
            Thread.sleep(2_500) // let the library scan settle
            capture(1, "library-home", manifest)
            dumpHierarchy("01-library-home")

            // Settings sheet
            runCatching {
                device.findObject(By.desc("Settings"))?.click()
                device.wait(Until.hasObject(By.text("Sort videos")), 4_000)
                Thread.sleep(800)
                capture(2, "settings-sheet", manifest)
                dumpHierarchy("02-settings")

                // Compact sorting selector (P2 redesign)
                runCatching {
                    device.findObject(By.text("Sort videos"))?.click()
                    Thread.sleep(1_200)
                    capture(3, "sort-selector", manifest)
                    device.pressBack()
                    Thread.sleep(600)
                }

                // Legal / About dialog (offline legal content)
                runCatching {
                    device.findObject(By.text("Privacy, terms & licences"))?.click()
                    Thread.sleep(1_200)
                    capture(4, "legal-dialog", manifest)
                    device.findObject(By.text("Close"))?.click()
                    Thread.sleep(600)
                }
                device.pressBack()
                Thread.sleep(600)
            }

            // Library home again after the sheet closed (folder rows, if fixtures exist)
            capture(5, "library-after-settings", manifest)

            // Search mode
            runCatching {
                device.findObject(By.desc("Search"))?.click()
                Thread.sleep(1_000)
                capture(6, "search-mode", manifest)
                device.pressBack()
            }

            // Rotated view - the library must survive a configuration change. Wrapped tightly:
            // a stuck rotation must not eat the whole test budget.
            runCatching {
                device.setOrientationLeft()
                Thread.sleep(2_000)
                capture(7, "library-landscape", manifest)
            }
            runCatching {
                device.setOrientationNatural()
                Thread.sleep(1_500)
            }

            capture(8, "library-restored", manifest)
        }
        File(shotDir(), "manifest.txt").writeText(manifest.toString())
    }
}
