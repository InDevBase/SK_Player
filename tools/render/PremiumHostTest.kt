package com.skplayer.app.monetization

import android.os.Looper
import com.skplayer.app.playback.PremiumEntitlement
import com.skplayer.app.ui.player4.PremiumTools
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Real application initialization in a host environment without Google Play or a purchase. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = PlayerApplication::class)
class PremiumHostTest {
    @Test fun missingPlayDoesNotUnlockOrBlockFreePlaybackSettings() {
        val app = RuntimeEnvironment.getApplication()
        val main = shadowOf(Looper.getMainLooper())
        val deadline = System.nanoTime() + 15_000_000_000L
        while (Premium.message.startsWith("Checking") && System.nanoTime() < deadline) {
            main.idle()
            Thread.sleep(20)
        }
        assertTrue(Premium.message, Premium.message.contains("unavailable"))
        Premium.refresh()
        main.idle()
        assertFalse(Premium.available)
        assertFalse(PremiumEntitlement.isActive(app))
        assertFalse(LauncherIcon.select(app, true))
        val tools = PremiumTools(app)
        tools.hold = 1.25f
        tools.drag = 30
        tools.saveBands(1, listOf(100.toShort()))
        assertEquals(2f, tools.hold, 0f)
        assertEquals(60, tools.drag)
        assertNull(tools.bands(1, 1, -100, 100))
    }
}
