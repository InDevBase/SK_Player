package com.skplayer.app.ui.player4

import android.content.ComponentCallbacks2
import android.media.AudioDeviceInfo
import com.skplayer.app.ui.ThumbnailCache
import com.skplayer.app.ui.ThumbnailTrimAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for SK Player 4.2 Final UI/UX & Playback Polish:
 * - PlayerCustomization layout & visibility invariants (never hides Lock or Play/Pause).
 * - DecoderMode 3-mode mapping & legacy prefer_sw synchronization.
 * - VolumeBoostPolicy 0–200% scale, bounded gain (+6 dB cap), headphone/Bluetooth safety, default OFF.
 * - Dynamic ThumbnailCache memory budget bounds.
 */
class FinalPolishPolicyTest {

    @Test
    fun playerCustomizationDefaultShowsApprovedLayoutAndNeverTrapsUser() {
        val def = PlayerCustomization.DEFAULT
        assertEquals(PlaybackControlsPosition.BOTTOM, def.controlsPosition)
        assertFalse("Rotate defaults off for balanced Lock+Speed / Fit+PiP landscape symmetry", def.showRotate)
        assertTrue(def.showFit)
        assertTrue(def.showPip)
        assertTrue(def.showSpeed)
        assertTrue(def.showPrevNext)
        assertTrue(def.showSeekButtons)
        assertTrue(def.showStatusIndicators)

        assertEquals(listOf(ChromeActionId.LOCK, ChromeActionId.SPEED), def.bottomLeftActions())
        assertEquals(
            listOf(ChromeActionId.FIT_FILL, ChromeActionId.PIP),
            def.bottomRightActions(pipSupported = true),
        )
        assertEquals(
            listOf(ChromeActionId.FIT_FILL),
            def.bottomRightActions(pipSupported = false),
        )
        // Enabling optional Rotate cleanly prepends it to bottom-right cluster
        val withRotate = def.copy(showRotate = true)
        assertEquals(
            listOf(ChromeActionId.ROTATE, ChromeActionId.FIT_FILL, ChromeActionId.PIP),
            withRotate.bottomRightActions(pipSupported = true),
        )
        assertEquals(
            listOf(
                ChromeActionId.PREV,
                ChromeActionId.REWIND,
                ChromeActionId.PLAY_PAUSE,
                ChromeActionId.FORWARD,
                ChromeActionId.NEXT,
            ),
            def.transportActions(),
        )

        // Even when EVERY optional control is hidden, Lock and Play/Pause remain reachable
        val minimal = PlayerCustomization(
            controlsPosition = PlaybackControlsPosition.CENTER,
            showRotate = false,
            showFit = false,
            showPip = false,
            showSpeed = false,
            showPrevNext = false,
            showSeekButtons = false,
            showStatusIndicators = false,
        )
        assertEquals(listOf(ChromeActionId.LOCK), minimal.bottomLeftActions())
        assertTrue(minimal.bottomRightActions(pipSupported = true).isEmpty())
        assertEquals(listOf(ChromeActionId.PLAY_PAUSE), minimal.transportActions())
        assertEquals("pos=center,rot=0,fit=0,pip=0,spd=0,pn=0,sk=0,st=0", minimal.summaryCode())
    }

    @Test
    fun playbackControlsPositionParsesSafely() {
        assertEquals(PlaybackControlsPosition.BOTTOM, PlaybackControlsPosition.fromId(null))
        assertEquals(PlaybackControlsPosition.BOTTOM, PlaybackControlsPosition.fromId("bottom"))
        assertEquals(PlaybackControlsPosition.CENTER, PlaybackControlsPosition.fromId("CENTER"))
        assertEquals(PlaybackControlsPosition.BOTTOM, PlaybackControlsPosition.fromId("invalid"))
    }

    @Test
    fun decoderModeMapsThreeModesAndLegacyPreferSoftwareFallback() {
        assertEquals(DecoderMode.AUTO, DecoderMode.fromId(null, fallbackPreferSoftware = false))
        assertEquals(DecoderMode.SOFTWARE, DecoderMode.fromId(null, fallbackPreferSoftware = true))
        assertEquals(DecoderMode.AUTO, DecoderMode.fromId("auto", fallbackPreferSoftware = true))
        assertEquals(DecoderMode.HARDWARE, DecoderMode.fromId("hardware", fallbackPreferSoftware = true))
        assertEquals(DecoderMode.SOFTWARE, DecoderMode.fromId("software", fallbackPreferSoftware = false))

        assertFalse(DecoderMode.AUTO.preferSoftware)
        assertFalse(DecoderMode.HARDWARE.preferSoftware)
        assertTrue(DecoderMode.SOFTWARE.preferSoftware)
    }

    @Test
    fun volumeBoostDefaultsOffCapsSafelyAndBlocksHeadphonesAndBluetooth() {
        assertFalse("Volume Boost must default OFF", VolumeBoostPolicy.DEFAULT_ENABLED)

        // Max percent gating: ONLY 200% when enabled + speaker + effect available
        assertEquals(100, VolumeBoostPolicy.maxPercent(false, externalHearingDevice = false, boostEffectAvailable = true))
        assertEquals(100, VolumeBoostPolicy.maxPercent(true, externalHearingDevice = true, boostEffectAvailable = true))
        assertEquals(100, VolumeBoostPolicy.maxPercent(true, externalHearingDevice = false, boostEffectAvailable = false))
        assertEquals(200, VolumeBoostPolicy.maxPercent(true, externalHearingDevice = false, boostEffectAvailable = true))

        // 0..100% maps to 0 dB software gain & exact system fraction
        assertEquals(0f, VolumeBoostPolicy.percentToBoostDb(0), 0.001f)
        assertEquals(0f, VolumeBoostPolicy.percentToBoostDb(50), 0.001f)
        assertEquals(0f, VolumeBoostPolicy.percentToBoostDb(100), 0.001f)
        assertEquals(0.5f, VolumeBoostPolicy.percentToSystemFraction(50), 0.001f)
        assertEquals(1.0f, VolumeBoostPolicy.percentToSystemFraction(100), 0.001f)
        assertEquals(1.0f, VolumeBoostPolicy.percentToSystemFraction(175), 0.001f)

        // 101..200% maps linearly onto bounded 0..+6 dB SuperBoost range
        assertEquals(3.0f, VolumeBoostPolicy.percentToBoostDb(150), 0.01f)
        assertEquals(SuperBoost.MAX_DB, VolumeBoostPolicy.percentToBoostDb(200), 0.01f)
        assertEquals(SuperBoost.MAX_DB, VolumeBoostPolicy.percentToBoostDb(350), 0.01f)

        // Round-trip reconstruction to UI percent
        assertEquals(70, VolumeBoostPolicy.toUiPercent(0.70f, boostDb = 0f, boostAllowed = true))
        assertEquals(150, VolumeBoostPolicy.toUiPercent(1.0f, boostDb = 3.0f, boostAllowed = true))
        assertEquals(200, VolumeBoostPolicy.toUiPercent(1.0f, boostDb = 6.0f, boostAllowed = true))
        assertEquals(100, VolumeBoostPolicy.toUiPercent(1.0f, boostDb = 6.0f, boostAllowed = false))
        assertEquals(80, VolumeBoostPolicy.toUiPercent(0.80f, boostDb = 3.0f, boostAllowed = true))

        // External hearing device classification blocks wired headphones, BT A2DP/SCO, USB headsets, hearing aids
        assertTrue(VolumeBoostPolicy.isExternalHearingDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertTrue(VolumeBoostPolicy.isExternalHearingDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertTrue(VolumeBoostPolicy.isExternalHearingDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertTrue(VolumeBoostPolicy.isExternalHearingDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertTrue(VolumeBoostPolicy.isExternalHearingDeviceType(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertTrue(VolumeBoostPolicy.isExternalHearingDeviceType(AudioDeviceInfo.TYPE_HEARING_AID))
        assertFalse(VolumeBoostPolicy.isExternalHearingDeviceType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
    }

    @Test
    fun thumbnailCacheBudgetScalesSafelyWithinMemoryBounds() {
        val mib = 1024 * 1024
        // Low-RAM device (48 MiB heap) -> clamped to 8 MiB floor
        assertEquals(8 * mib, ThumbnailCache.computeBudgetBytes(48L * mib))
        // Mid-range device (160 MiB heap) -> 16 MiB (10%)
        assertEquals(16 * mib, ThumbnailCache.computeBudgetBytes(160L * mib))
        // High-RAM device (512 MiB heap) -> clamped to 24 MiB ceiling
        assertEquals(24 * mib, ThumbnailCache.computeBudgetBytes(512L * mib))
    }

    @Test
    @Suppress("DEPRECATION")
    fun thumbnailTrimActionHandlesNonMonotonicAndroidTrimLevelsAccurately() {
        // UI hidden (20) & background (40) & running moderate (5) -> trim to 50% (not full evict)
        assertEquals(ThumbnailTrimAction.TRIM_HALF, ThumbnailCache.trimActionForLevel(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertEquals(ThumbnailTrimAction.TRIM_HALF, ThumbnailCache.trimActionForLevel(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertEquals(ThumbnailTrimAction.TRIM_HALF, ThumbnailCache.trimActionForLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))

        // Low/critical/moderate/complete memory pressure -> evict all
        assertEquals(ThumbnailTrimAction.EVICT_ALL, ThumbnailCache.trimActionForLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertEquals(ThumbnailTrimAction.EVICT_ALL, ThumbnailCache.trimActionForLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertEquals(ThumbnailTrimAction.EVICT_ALL, ThumbnailCache.trimActionForLevel(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
        assertEquals(ThumbnailTrimAction.EVICT_ALL, ThumbnailCache.trimActionForLevel(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
    }
}
