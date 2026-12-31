package com.skplayer.app.monetization

import android.content.Context
import android.os.Looper
import com.skplayer.app.playback.BackgroundPlayback
import com.skplayer.app.playback.PremiumEntitlement
import com.skplayer.app.ui.player4.LegacySettingsMigration
import com.skplayer.app.ui.player4.Player4Activity
import com.skplayer.app.ui.player4.Player4Prefs
import com.skplayer.app.ui.player4.PlayerStyle
import com.skplayer.app.ui.player4.PremiumTools
import com.skplayer.app.ui.player4.PreviewSessionPolicy
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Real application initialization & SharedPreferences integration checks without Play or hardware. */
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

    @Test fun legacy352SettingsMigrateNonDestructivelyAndSharedSettingsSyncLive() {
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences(Player4Prefs.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences(LegacySettingsMigration.LEGACY_SETTINGS_PREFS, Context.MODE_PRIVATE)
            .edit().putString("orientation_mode", "LANDSCAPE").commit()
        app.getSharedPreferences(LegacySettingsMigration.LEGACY_SUBTITLE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putFloat("size", 27f)
            .putInt("color", 0xFFFFE082.toInt())
            .putBoolean("background", true)
            .putFloat("bottom", 0.30f)
            .commit()

        val prefs = Player4Prefs(app)
        assertEquals(2, prefs.orientationLock)
        assertEquals(1.5f, prefs.subtitleSize, 0.01f)
        assertEquals(1, prefs.subtitleColorIndex)
        assertEquals(1, prefs.subtitleBackgroundIndex)
        assertTrue(prefs.subtitleRaised)

        // Legacy files are NEVER deleted (non-destructive migration safety)
        assertEquals(
            "LANDSCAPE",
            app.getSharedPreferences(LegacySettingsMigration.LEGACY_SETTINGS_PREFS, Context.MODE_PRIVATE)
                .getString("orientation_mode", null),
        )

        // Live observer fires for both sk_player_p4 and sk_player_background changes
        val callbacks = AtomicInteger(0)
        val unsub = prefs.observeSharedSettings { callbacks.incrementAndGet() }
        try {
            prefs.seekStepS = 30
            BackgroundPlayback.setEnabled(app, true)
            assertTrue("Expected live settings callbacks >= 2, got ${callbacks.get()}", callbacks.get() >= 2)
            val snap = prefs.snapshot()
            assertEquals(30, snap.seekStepS)
            assertTrue(snap.backgroundAudio)
        } finally {
            unsub()
            BackgroundPlayback.setEnabled(app, false)
        }
    }

    @Test fun liveDebugEntitlementAndPreviewIntentIsolationWorkEndToEnd() {
        val app = RuntimeEnvironment.getApplication()
        val revBefore = PremiumEntitlement.revisionFlow.value
        try {
            PremiumEntitlement.setDebugOverride(app, true)
            assertTrue(PremiumEntitlement.isActive(app))
            assertTrue(PremiumEntitlement.activeFlow.value)
            assertTrue(PremiumEntitlement.revisionFlow.value > revBefore)

            PremiumEntitlement.setDebugOverride(app, false)
            assertFalse(PremiumEntitlement.isActive(app))
            assertFalse(PremiumEntitlement.activeFlow.value)
        } finally {
            PremiumEntitlement.setDebugOverride(app, null)
        }

        // intentForPreview carries explicit isolation flags
        val previewIntent = Player4Activity.intentForPreview(app, PlayerStyle.CINEMATIC_MINIMAL)
        assertTrue(previewIntent.getBooleanExtra(Player4Activity.EXTRA_PREVIEW_SESSION, false))
        assertTrue(previewIntent.getBooleanExtra(Player4Activity.EXTRA_DEMO, false))
        assertEquals(
            PlayerStyle.CINEMATIC_MINIMAL.id,
            PreviewSessionPolicy.authorizePreviewStyleId(
                requestedPreviewStyleId = previewIntent.getStringExtra(Player4Activity.EXTRA_PREVIEW_STYLE),
                previewSessionFlag = previewIntent.getBooleanExtra(Player4Activity.EXTRA_PREVIEW_SESSION, false),
                demoMediaFlag = previewIntent.getBooleanExtra(Player4Activity.EXTRA_DEMO, false),
                restoredFromSavedState = false,
            ),
        )
    }

    @Test fun legacyLandscapeSeekButtonsMigratesIdempotentlyWithoutTouchingUnrelatedState() {
        val app = RuntimeEnvironment.getApplication()
        val p4 = app.getSharedPreferences(Player4Prefs.PREFS_NAME, Context.MODE_PRIVATE)

        // 1. Fresh install -> defaults to showSeekButtons = true
        p4.edit().clear().commit()
        val freshPrefs = Player4Prefs(app)
        assertTrue("Fresh install should show seek buttons by default", freshPrefs.playerCustomization.showSeekButtons)

        // 2. Existing user who ALREADY completed legacy_settings_migrated_v1 and explicitly saved
        //    landscape_seek_buttons = false alongside orientation, seek step, and Tamil audio selection
        p4.edit().clear()
            .putBoolean(LegacySettingsMigration.MIGRATED_SETTINGS_FLAG, true)
            .putBoolean("landscape_seek_buttons", false)
            .putInt("orientation_lock", 2)
            .putInt("seek_step_s", 15)
            .commit()
        val existingPrefs = Player4Prefs(app)
        assertFalse(
            "Explicit legacy landscape_seek_buttons=false MUST be preserved into custom_show_seek_buttons",
            existingPrefs.playerCustomization.showSeekButtons,
        )
        assertTrue(
            "Migration must be non-destructive (legacy key still intact)",
            p4.contains("landscape_seek_buttons") && !p4.getBoolean("landscape_seek_buttons", true),
        )
        assertEquals("Unrelated orientation preserved", 2, existingPrefs.orientationLock)
        assertEquals("Unrelated seek step preserved", 15, existingPrefs.seekStepS)

        // 3. Repeated construction & user change -> strictly idempotent
        val upgradedAgain = Player4Prefs(app)
        assertFalse(upgradedAgain.playerCustomization.showSeekButtons)
        upgradedAgain.playerCustomization = upgradedAgain.playerCustomization.copy(showSeekButtons = true)
        val afterUserToggle = Player4Prefs(app)
        assertTrue(afterUserToggle.playerCustomization.showSeekButtons)
    }
}
