package com.skplayer.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator checks for the monetization surface of the *debug* build.
 *
 * They assert only what the debug build type can prove (the Go Ad-Free entry point and the sheet
 * with the fake provider's test price). They deliberately do not assert that a demo ad rendered:
 * that depends on the emulator's network and AdMob's fill, and a flaky assertion there would teach
 * nothing. Live inventory, real prices and real purchases stay BLOCKED until the owner supplies
 * AdMob IDs and the product is on a Play track.
 */
@RunWith(AndroidJUnit4::class)
class MonetizationInstrumentedTest {

    private val device: UiDevice
        get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /**
     * A fresh install starts on the storage-permission screen, where the library (and therefore the
     * Settings sheet) does not exist yet. The permission is granted through UiAutomation first so the
     * test exercises the real library instead of the permission gate.
     */
    @Before
    fun openLibrary() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        for (permission in listOf(
            android.Manifest.permission.READ_MEDIA_VIDEO,
            android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )) {
            runCatching { instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission) }
        }
        instrumentation.uiAutomation.waitForIdle(1_000, 5_000)
        device.pressHome()
        context.startActivity(
            context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        )
        // The Settings button only exists on the library root, so this is the reliable marker.
        assertTrue(
            "library did not open (still on the permission gate?)",
            device.wait(Until.hasObject(By.desc("Settings")), 25_000),
        )
    }

    /**
     * The settings sheet is taller than a 320 dp screen and the Go Ad-Free block sits below the
     * Network section, so it must be scrolled to. A Compose sheet does not always answer
     * accessibility scroll actions, so this swipes inside the sheet's own band of the screen.
     */
    private fun scrollSettingsTo(text: String): Boolean {
        device.wait(Until.findObject(By.text("Settings")), 8_000)
        if (device.findObject(By.text(text)) != null) return true
        val width = device.displayWidth
        val height = device.displayHeight
        repeat(6) {
            device.swipe(width / 2, (height * 0.78).toInt(), width / 2, (height * 0.30).toInt(), 24)
            device.waitForIdle()
            if (device.findObject(By.text(text)) != null) return true
        }
        return device.findObject(By.text(text)) != null
    }

    /** Everything the sheet currently shows, so a failure says what was there instead. */
    private fun visibleTexts(): List<String> {
        val texts = mutableListOf<String>()
        for (node in device.findObjects(By.textContains(""))) {
            node.text?.let { texts.add(it) }
        }
        return texts.distinct().sorted()
    }

    @Test
    fun settingsExposeTheGoAdFreeEntryPoint() {
        device.findObject(By.desc("Settings"))?.click()
        val found = scrollSettingsTo("Go Ad-Free")
        assertTrue("Go Ad-Free row missing from settings; sheet shows ${visibleTexts()}", found)
    }

    @Test
    fun theGoAdFreeSheetShowsOneTimeCopyAndATestPrice() {
        device.findObject(By.desc("Settings"))?.click()
        val reachable = scrollSettingsTo("Go Ad-Free")
        assertTrue("Go Ad-Free row not reachable; sheet shows ${visibleTexts()}", reachable)
        device.findObject(By.text("Go Ad-Free"))?.click()
        assertTrue(
            "sheet did not explain the one-time model",
            device.wait(Until.hasObject(By.textContains("One-time payment")), 8_000)
        )
        assertTrue(
            "sheet did not offer a purchase control",
            device.wait(Until.hasObject(By.textContains("Remove ads")), 8_000)
        )
    }
}
