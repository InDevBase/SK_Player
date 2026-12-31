package com.skplayer.app.ui.player4

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic regression tests for all 6 Deep Audit findings (P1-01..P2-05):
 * - P1-01: Exhaustive usable-width non-overlap & centering proofs across all 128 visibility
 *   combinations, Bottom/Center positions, compact/tablet widths, cutouts, and 1.0x..2.0x fonts.
 * - P1-02: Deterministic audio-effect failure injection (attach throw, runtime throw, partial
 *   platform clamping, zero-gain rejection, session change reset, async control loss).
 * - P1-03: Fail-closed audio output route safety (unknown/empty/error/external/BT/USB/HDMI/comm).
 * - P2-04: Single authoritative background AudioEnhance pipeline (attachEqualizer=false).
 * - P2-05: Non-destructive, idempotent legacy `landscape_seek_buttons` -> `custom_show_seek_buttons`.
 */
class DeepAuditRemediationTest {

    // ---- P1-01: Exhaustive Responsive Usable-Width Layout Proofs ----

    @Test
    fun bottomControlsNeverOverlapAcrossAll128VisibilityCombinationsWidthsAndFontScales() {
        val widths = listOf(300f, 320f, 360f, 412f, 520f, 544f, 560f, 600f, 640f, 720f, 840f, 1024f)
        val fontScales = listOf(1.0f, 1.35f, 1.75f, 2.0f)
        val positions = PlaybackControlsPosition.entries

        for (mask in 0 until 128) {
            val base = PlayerCustomization(
                showRotate = (mask and 1) != 0,
                showFit = (mask and 2) != 0,
                showPip = (mask and 4) != 0,
                showSpeed = (mask and 8) != 0,
                showPrevNext = (mask and 16) != 0,
                showSeekButtons = (mask and 32) != 0,
                showStatusIndicators = (mask and 64) != 0,
            )
            for (pos in positions) {
                val custom = base.copy(controlsPosition = pos)
                for (w in widths) {
                    for (fs in fontScales) {
                        val plan = PlayerChromeLayoutPolicy.solveBottomControls(
                            usableWidthDp = w,
                            customization = custom,
                            pipSupported = true,
                            fontScale = fs,
                        )
                        // Touch target floor invariant: never shrink buttons below 48 dp.
                        assertTrue("Speed minWidth >= 48 dp", plan.speedButtonMinWidthDp >= 48f)
                        assertTrue("Play hero >= 52 dp", plan.playSizeDp >= 52f)

                        if (plan.singleRow) {
                            if (pos == PlaybackControlsPosition.BOTTOM) {
                                // Mathematical dead-center non-overlap invariant:
                                val transportLeft = (w - plan.transportWidthDp) / 2f
                                val transportRight = (w + plan.transportWidthDp) / 2f
                                val leftClusterRight = plan.leftClusterWidthDp
                                val rightClusterLeft = w - plan.rightClusterWidthDp
                                assertTrue(
                                    "Left overlaps centered transport at w=$w fs=$fs mask=$mask: " +
                                        "leftEnd=$leftClusterRight transportStart=$transportLeft",
                                    leftClusterRight + PlayerChromeLayoutPolicy.MIN_CLUSTER_SEPARATION_DP <= transportLeft + 0.01f,
                                )
                                assertTrue(
                                    "Centered transport overlaps Right at w=$w fs=$fs mask=$mask: " +
                                        "transportEnd=$transportRight rightStart=$rightClusterLeft",
                                    transportRight + PlayerChromeLayoutPolicy.MIN_CLUSTER_SEPARATION_DP <= rightClusterLeft + 0.01f,
                                )
                            } else {
                                assertTrue(
                                    "Center-pos Left overlaps Right at w=$w fs=$fs mask=$mask",
                                    plan.leftClusterWidthDp + plan.rightClusterWidthDp +
                                        PlayerChromeLayoutPolicy.MIN_CLUSTER_SEPARATION_DP <= w + 0.01f,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun compactLandscapeWithCutoutSwitchesToTwoRowWhenAllControlsVisibleAndSingleRowWhenTrimmed() {
        // 640 dp landscape phone with 44 dp cutout + 52 dp outer/inner padding = 544 dp usable width
        // With ALL 10 controls explicitly enabled (including optional Rotate), 544 dp MUST switch to two-row!
        val allVisible = PlayerCustomization.DEFAULT.copy(showRotate = true)
        val fullPlan = PlayerChromeLayoutPolicy.solveBottomControls(
            usableWidthDp = 544f,
            customization = allVisible,
            pipSupported = true,
            fontScale = 1.0f,
        )
        assertFalse(
            "544 dp usable width with all 10 controls MUST use two-row layout to avoid Next/Rotate overlap",
            fullPlan.singleRow,
        )

        // Default layout (Lock+Speed | Transport | Fit+PiP, optional Rotate off) fits single-row dead-center even at 544 dp!
        val defaultPlan = PlayerChromeLayoutPolicy.solveBottomControls(
            usableWidthDp = 544f,
            customization = PlayerCustomization.DEFAULT,
            pipSupported = true,
            fontScale = 1.0f,
        )
        assertTrue("544 dp usable width with default layout fits dead-center single row cleanly", defaultPlan.singleRow)

        // When user has Rotate ON but hides PiP, right cluster drops from 144 -> 96 dp so single-row centered layout fits cleanly!
        val noPipPlan = PlayerChromeLayoutPolicy.solveBottomControls(
            usableWidthDp = 544f,
            customization = allVisible.copy(showPip = false),
            pipSupported = true,
            fontScale = 1.0f,
        )
        assertTrue("544 dp usable width without PiP fits dead-center single row cleanly", noPipPlan.singleRow)

        // Wide landscape / tablet (760 dp usable) fits all controls on one spacious centered row
        val widePlan = PlayerChromeLayoutPolicy.solveBottomControls(
            usableWidthDp = 760f,
            customization = allVisible,
            pipSupported = true,
            fontScale = 1.0f,
        )
        assertTrue("760 dp usable width fits full spacious single row", widePlan.singleRow)
        assertEquals(PlayerChromeLayoutPolicy.PLAY_SIZE_STANDARD_DP, widePlan.playSizeDp, 0.01f)

        // Top bar switches to 2 rows when usable width is squeezed by cutout or large font scale
        assertFalse(PlayerChromeLayoutPolicy.useSingleRowTopBar(usableWidthDp = 360f, showStatusIndicators = true, fontScale = 1f))
        assertTrue(PlayerChromeLayoutPolicy.useSingleRowTopBar(usableWidthDp = 620f, showStatusIndicators = true, fontScale = 1f))
        assertFalse(PlayerChromeLayoutPolicy.useSingleRowTopBar(usableWidthDp = 460f, showStatusIndicators = true, fontScale = 1.5f))
    }

    // ---- P1-02: Deterministic Audio-Effect Failure Injection & Truthful Boost State ----

    private class FakeBoostAdapter(
        private val clampMaxMb: Int = 600,
        private val failOnApply: Boolean = false,
        private val returnZeroOnApply: Boolean = false,
    ) : BoostEffectAdapter {
        var currentMb: Int = 0
        var released: Boolean = false
        private var controlLostListener: (() -> Unit)? = null

        override fun applyGainMb(gainMb: Int): Int {
            if (failOnApply && gainMb > 0) throw IllegalStateException("Injected LoudnessEnhancer failure")
            if (returnZeroOnApply) {
                currentMb = 0
                return 0
            }
            currentMb = gainMb.coerceIn(0, clampMaxMb)
            return currentMb
        }

        override fun readGainMb(): Int = if (released) 0 else currentMb

        override fun setOnControlLost(listener: (() -> Unit)?) {
            controlLostListener = listener
        }

        fun simulateControlLost() {
            controlLostListener?.invoke()
        }

        override fun release() {
            released = true
            currentMb = 0
        }
    }

    @Test
    fun audioEnhanceAttachFailureNeverReportsBoostedGainOr200Percent() {
        val fx = AudioEnhance(
            attachEqualizer = false,
            boostFactory = { throw UnsupportedOperationException("Effect unsupported on ROM") },
        )
        fx.attach(42)
        assertFalse(fx.boostAvailable)
        assertNotNull(fx.boostError)
        assertEquals(0f, fx.applyBoostDb(6f), 0.001f)
        assertEquals(0f, fx.boostDb, 0.001f)
        assertEquals(
            100,
            VolumeBoostPolicy.toUiPercent(
                systemFraction = 1.0f,
                boostDb = fx.boostDb,
                boostAllowed = fx.boostAvailable,
            ),
        )
    }

    @Test
    fun audioEnhanceRuntimeApplyFailureResetsGainReleasesEffectAndReports100Percent() {
        val fake = FakeBoostAdapter(failOnApply = true)
        val fx = AudioEnhance(attachEqualizer = false, boostFactory = { fake })
        fx.attach(101)
        assertTrue(fx.boostAvailable)

        val confirmed = fx.applyBoostDb(6f)
        assertEquals(0f, confirmed, 0.001f)
        assertEquals(0f, fx.boostDb, 0.001f)
        assertFalse("boostAvailable must flip false after runtime failure", fx.boostAvailable)
        assertTrue("failed adapter must be released cleanly", fake.released)
        assertNotNull(fx.boostError)
        assertEquals(
            100,
            VolumeBoostPolicy.toUiPercent(1.0f, fx.boostDb, boostAllowed = fx.boostAvailable),
        )
    }

    @Test
    fun audioEnhancePartialPlatformClampingReportsTruthfulPercentageNever200() {
        // Platform clamps requested +6 dB (600 mB) down to +3 dB (300 mB)
        val fake = FakeBoostAdapter(clampMaxMb = 300)
        val fx = AudioEnhance(attachEqualizer = false, boostFactory = { fake })
        fx.attach(202)

        val confirmed = fx.applyBoostDb(6f)
        assertEquals(3.0f, confirmed, 0.001f)
        assertEquals(3.0f, fx.boostDb, 0.001f)
        // Must truthfully report 150%, NEVER 200%!
        assertEquals(150, VolumeBoostPolicy.toUiPercent(1.0f, fx.boostDb, boostAllowed = true))
    }

    @Test
    fun audioEnhanceZeroGainSilentRejectionReports100Percent() {
        val fake = FakeBoostAdapter(returnZeroOnApply = true)
        val fx = AudioEnhance(attachEqualizer = false, boostFactory = { fake })
        fx.attach(303)

        val confirmed = fx.applyBoostDb(6f)
        assertEquals(0f, confirmed, 0.001f)
        assertEquals(0f, fx.boostDb, 0.001f)
        assertNotNull(fx.boostError)
        assertEquals(100, VolumeBoostPolicy.toUiPercent(1.0f, fx.boostDb, boostAllowed = true))
    }

    @Test
    fun audioEnhanceSessionChangeResetsGainAndControlLossDisablesBoostImmediately() {
        val adapters = mutableListOf<FakeBoostAdapter>()
        var stateNotifications = 0
        val fx = AudioEnhance(
            attachEqualizer = false,
            boostFactory = { FakeBoostAdapter().also { adapters += it } },
        )
        fx.onStateChanged = { stateNotifications++ }

        fx.attach(10)
        assertEquals(4.5f, fx.applyBoostDb(4.5f), 0.001f)
        assertEquals(175, VolumeBoostPolicy.toUiPercent(1.0f, fx.boostDb, boostAllowed = true))

        // Session switch -> old adapter released, new session starts cleanly at 0 dB!
        fx.attach(20)
        assertTrue(adapters[0].released)
        assertEquals(0f, fx.boostDb, 0.001f)
        assertEquals(4.5f, fx.applyBoostDb(4.5f), 0.001f)

        // Another app takes control -> immediately drops to 0 dB & notifies observer
        val beforeNotify = stateNotifications
        adapters[1].simulateControlLost()
        assertFalse(fx.boostAvailable)
        assertEquals(0f, fx.boostDb, 0.001f)
        assertTrue(adapters[1].released)
        assertTrue(stateNotifications > beforeNotify)
        assertEquals("another app took over audio effects", fx.boostError)
    }

    // ---- P1-03: Fail-Closed Audio Output Route Safety ----

    @Test
    fun audioRouteSafetyFailsClosedOnNullEmptyUnknownAndEveryExternalDevice() {
        // Unknown / empty / null routes MUST fail closed (boostPermitted == false)
        assertEquals(AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE, VolumeBoostPolicy.evaluateDeviceTypes(null))
        assertEquals(AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE, VolumeBoostPolicy.evaluateDeviceTypes(emptyList()))
        assertEquals(AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE, VolumeBoostPolicy.evaluateDeviceTypes(listOf(9999)))
        assertFalse(AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE.boostPermitted)
        assertEquals(
            100,
            VolumeBoostPolicy.maxPercent(true, AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE, true),
        )

        // Speaker ONLY -> SAFE_BUILTIN_SPEAKER
        assertEquals(
            AudioRouteSafety.SAFE_BUILTIN_SPEAKER,
            VolumeBoostPolicy.evaluateDeviceTypes(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)),
        )
        assertEquals(
            200,
            VolumeBoostPolicy.maxPercent(true, AudioRouteSafety.SAFE_BUILTIN_SPEAKER, true),
        )

        // Speaker + ANY external/ear-worn/USB/Bluetooth/HDMI/line device -> UNSAFE_EXTERNAL_DEVICE
        val unsafeTypes = listOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_DOCK,
        )
        unsafeTypes.forEach { devType ->
            assertEquals(
                "Device type $devType must block amplification even alongside built-in speaker",
                AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE,
                VolumeBoostPolicy.evaluateDeviceTypes(
                    listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, devType),
                ),
            )
        }

        // API 33+ active routed media device checks fail closed on empty, submix, earpiece, or BT
        assertEquals(
            AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE,
            VolumeBoostPolicy.evaluateDeviceTypes(
                outputDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                routedMediaDeviceTypes = emptyList(),
            ),
        )
        assertEquals(
            AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE,
            VolumeBoostPolicy.evaluateDeviceTypes(
                outputDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                routedMediaDeviceTypes = listOf(AudioDeviceInfo.TYPE_REMOTE_SUBMIX),
            ),
        )
        assertEquals(
            AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE,
            VolumeBoostPolicy.evaluateDeviceTypes(
                outputDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                routedMediaDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE),
            ),
        )
        assertEquals(
            AudioRouteSafety.SAFE_BUILTIN_SPEAKER,
            VolumeBoostPolicy.evaluateDeviceTypes(
                outputDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_REMOTE_SUBMIX),
                routedMediaDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
            ),
        )

        // Communication device override to Bluetooth/headset ALWAYS blocks boost,
        // and earpiece blocks boost during active call/VoIP mode without false-blocking idle speaker
        assertEquals(
            AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE,
            VolumeBoostPolicy.evaluateDeviceTypes(
                outputDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                communicationDeviceType = AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            ),
        )
        assertEquals(
            AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE,
            VolumeBoostPolicy.evaluateDeviceTypes(
                outputDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                communicationDeviceType = AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                audioMode = android.media.AudioManager.MODE_IN_COMMUNICATION,
            ),
        )
        assertEquals(
            AudioRouteSafety.SAFE_BUILTIN_SPEAKER,
            VolumeBoostPolicy.evaluateDeviceTypes(
                outputDeviceTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                communicationDeviceType = AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                audioMode = android.media.AudioManager.MODE_NORMAL,
            ),
        )
    }

    // ---- P2-04: Background Audio Single Pipeline ----

    @Test
    fun backgroundAudioEnhanceNeverCreatesCompetingEqualizer() {
        val fx = AudioEnhance(
            attachEqualizer = false,
            boostFactory = { FakeBoostAdapter() },
        )
        fx.attach(77)
        assertTrue("Volume boost works in process-owned background mode", fx.boostAvailable)
        assertFalse("Background AudioEnhance does not create a competing Equalizer", fx.eqAvailable)
        assertEquals("managed by the background engine", fx.eqError)
    }

    // ---- P2-05: Non-Destructive Idempotent Legacy Seek Buttons Migration ----

    @Test
    fun legacyLandscapeSeekButtonsMigrationPreservesExplicitValuesAndDefaultsFreshInstallsTrue() {
        // Fresh install (neither key exists) -> true
        assertTrue(
            LegacySettingsMigration.resolveInitialShowSeekButtons(
                hasExplicitCustomKey = false,
                customValue = false,
                hasExplicitLegacyKey = false,
                legacyValue = false,
            ),
        )
        // Existing user who explicitly saved landscape_seek_buttons = false -> preserved as false!
        assertFalse(
            LegacySettingsMigration.resolveInitialShowSeekButtons(
                hasExplicitCustomKey = false,
                customValue = true,
                hasExplicitLegacyKey = true,
                legacyValue = false,
            ),
        )
        // Existing user who explicitly saved landscape_seek_buttons = true -> preserved as true!
        assertTrue(
            LegacySettingsMigration.resolveInitialShowSeekButtons(
                hasExplicitCustomKey = false,
                customValue = false,
                hasExplicitLegacyKey = true,
                legacyValue = true,
            ),
        )
        // Explicit new custom_show_seek_buttons always takes priority over legacy key
        assertTrue(
            LegacySettingsMigration.resolveInitialShowSeekButtons(
                hasExplicitCustomKey = true,
                customValue = true,
                hasExplicitLegacyKey = true,
                legacyValue = false,
            ),
        )
        assertFalse(
            LegacySettingsMigration.resolveInitialShowSeekButtons(
                hasExplicitCustomKey = true,
                customValue = false,
                hasExplicitLegacyKey = true,
                legacyValue = true,
            ),
        )
    }
}
