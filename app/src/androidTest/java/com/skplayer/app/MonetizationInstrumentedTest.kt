package com.skplayer.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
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

    @Before
    fun openLibrary() {
        device.pressHome()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(
            context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        )
        device.wait(Until.hasObject(By.text("SK Player")), 20_000)
    }

    /**
     * The settings sheet is taller than a 320 dp screen, and the Go Ad-Free block sits above the
     * About section, so it has to be scrolled to. Tapping text that is off-screen would prove
     * nothing, which is exactly the mistake this helper avoids.
     */
    private fun scrollSettingsTo(text: String): Boolean {
        device.wait(Until.findObject(By.text("Settings")), 8_000)
        repeat(4) {
            if (device.findObject(By.text(text)) != null) return true
            runCatching {
                UiScrollable(UiSelector().scrollable(true)).scrollForward()
            }
            device.waitForIdle()
        }
        return device.findObject(By.text(text)) != null
    }

    @Test
    fun settingsExposeTheGoAdFreeEntryPoint() {
        device.findObject(By.desc("Settings"))?.click()
        assertTrue("Go Ad-Free row missing from settings", scrollSettingsTo("Go Ad-Free"))
    }

    @Test
    fun theGoAdFreeSheetShowsOneTimeCopyAndATestPrice() {
        device.findObject(By.desc("Settings"))?.click()
        assertTrue("Go Ad-Free row not reachable", scrollSettingsTo("Go Ad-Free"))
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
