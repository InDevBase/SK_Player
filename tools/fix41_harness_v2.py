import io

p = 'app/src/androidTest/java/com/skplayer/app/ScreenshotCaptureTest.kt'
s = io.open(p, encoding='utf-8').read()

# ---- 1. helpers: foreground package + orientation + library identity ----
s = s.replace('''    /** Blocks until [selector] is on screen; returns null when it never appears. */''',
'''    /**
     * V06/V07/V08: a capture is only meaningful if the app is really in front, on the orientation
     * the file name claims, and on the screen the name claims. These helpers turn those three
     * assumptions into assertions instead of hopes.
     */
    private fun foregroundPackage(): String {
        val out = instrumentation.uiAutomation.executeShellCommand(
            "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' | head -2",
        ).use { stream ->
            java.io.FileInputStream(stream.fileDescriptor).bufferedReader().readText()
        }
        return out
    }

    private fun assertForeground(tag: String) {
        val focus = foregroundPackage()
        assertTrue("[$tag] app is not in the foreground: $focus", focus.contains("com.skplayer.app"))
    }

    private fun orientationIsLandscape(): Boolean = device.displayWidth > device.displayHeight

    private fun assertOrientation(tag: String, landscape: Boolean) {
        assertEquals(
            "[$tag] unexpected orientation (w=${device.displayWidth}, h=${device.displayHeight})",
            landscape,
            orientationIsLandscape(),
        )
    }

    /** Inside a folder the toolbar shows the folder name; at the library root it shows the brand. */
    private fun atLibraryRoot(): Boolean =
        device.findObject(androidx.test.uiautomator.By.textContains("SK Player")) != null

    private fun assertLibraryRoot(tag: String) {
        assertTrue("[$tag] not back at the library root", atLibraryRoot())
    }

    /** Blocks until [selector] is on screen; returns null when it never appears. */''')

# ---- 2. require the app to be foreground before any capture ----
s = s.replace('''        device.waitForIdle(600)
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: run {''',
'''        assertForeground(name)
        device.waitForIdle(600)
        val bitmap: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: run {''')

# ---- 3. V09: navigate to Download explicitly, prove the row, prove we came back ----
old = '''            val folder = listOf("Movies", "Download", "Camera")
                .firstNotNullOfOrNull { name -> await(By.textContains(name), 3_000) }'''
new = '''            // V09: the owner's defect is specific to Download, so that folder is opened first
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
                assertLibraryRoot("after-Download")
                capture("library-after-Download", By.desc("Settings"))
            } else {
                missing += "Download-folder-row"
            }

            val folder = listOf("Movies", "Camera")
                .firstNotNullOfOrNull { name -> await(By.textContains(name), 3_000) }'''
assert old in s
s = s.replace(old, new, 1)

# ---- 4. orientation assertions (V07/V08) ----
s = s.replace('''                device.setOrientationLeft()
                Thread.sleep(2_000)
                capture("library-landscape", By.desc("Settings"))''',
'''                device.setOrientationLeft()
                Thread.sleep(2_500)
                assertOrientation("landscape", landscape = true)
                capture("library-landscape", By.desc("Settings"))''')
s = s.replace('''            capture("library-restored", By.desc("Settings"))''',
'''            assertOrientation("restored", landscape = false)
            assertLibraryRoot("restored")
            capture("library-restored", By.desc("Settings"))''')

# ---- 5. imports used above ----
s = s.replace('import org.junit.Assert.assertTrue',
              'import org.junit.Assert.assertEquals\nimport org.junit.Assert.assertTrue', 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("harness: foreground, orientation and library-root assertions plus an explicit Download run")
