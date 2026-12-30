package com.skplayer.app.ui.player4

import com.skplayer.app.data.UriSafety
import com.skplayer.app.playback.PremiumEntitlement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Independent audit remediation regression tests:
 * 1. Live Premium entitlement reactivity & mid-playback fallback policy.
 * 2. Premium preview isolation (intent authorization, process-death, background, onNewIntent, PiP).
 * 3. Non-destructive 3.5.2 -> 4.2.0 legacy settings migration (orientation & subtitle typography).
 * 4. Security URI / display label sanitization for VideoInfoDialog and external MediaEntry.
 */
class AuditRemediationTest {

    // ---- 1. Live Premium Entitlement Reactivity ----

    @Test
    fun entitlementRevisionIncrementsOnSourceInstallAndNotify() {
        val rev0 = PremiumEntitlement.revisionFlow.value
        PremiumEntitlement.installSource { false }
        val rev1 = PremiumEntitlement.revisionFlow.value
        assertTrue("installSource must bump revisionFlow", rev1 > rev0)

        PremiumEntitlement.notifyChanged()
        val rev2 = PremiumEntitlement.revisionFlow.value
        assertTrue("notifyChanged must bump revisionFlow", rev2 > rev1)
    }

    @Test
    fun livePaletteTransitionHandlesInitGrantAndRevocationCleanly() {
        try {
            // Delayed initialization: starts free -> Professional Power (Free & Default)
            val init = Player4Palette.applyStyle("cinematic_minimal", premiumActive = false)
            assertEquals(PlayerStyle.POWER_PLAYER, init.style)
            assertFalse(init.isPreview)

            // Live purchase / restore / cache-load completes -> upgrades to saved Cinematic Minimal
            val granted = Player4Palette.applyStyle("cinematic_minimal", premiumActive = true)
            assertEquals(PlayerStyle.CINEMATIC_MINIMAL, granted.style)
            assertFalse(granted.isPreview)

            // Rapid switch to Premium Modern while entitled
            val modern = Player4Palette.applyStyle("premium_modern", premiumActive = true)
            assertEquals(PlayerStyle.PREMIUM_MODERN, modern.style)
            assertFalse(modern.isPreview)

            // Live refund / revocation mid-playback -> immediate fallback to Professional Power
            val revoked = Player4Palette.applyStyle("premium_modern", premiumActive = false)
            assertEquals(PlayerStyle.POWER_PLAYER, revoked.style)
            assertFalse(revoked.isPreview)
            assertEquals(PlayerStyle.POWER_PLAYER, Player4Palette.activeStyle)
            assertFalse(Player4Palette.isPreviewStyle)
        } finally {
            Player4Palette.applyStyle("power_player", premiumActive = false)
        }
    }

    // ---- 2. Premium Preview Isolation Policy ----

    @Test
    fun previewAuthorizationRejectsRealMediaAndProcessDeathRecreation() {
        // Forged previewStyle on real user video (demo=false) MUST be rejected
        assertNull(
            PreviewSessionPolicy.authorizePreviewStyleId(
                requestedPreviewStyleId = "power_player",
                previewSessionFlag = true,
                demoMediaFlag = false,
                restoredFromSavedState = false,
            ),
        )

        // Missing explicit previewSession flag on demo clip MUST be rejected
        assertNull(
            PreviewSessionPolicy.authorizePreviewStyleId(
                requestedPreviewStyleId = "premium_modern",
                previewSessionFlag = false,
                demoMediaFlag = true,
                restoredFromSavedState = false,
            ),
        )

        // Process-death activity recreation MUST NOT resurrect a free preview
        assertNull(
            PreviewSessionPolicy.authorizePreviewStyleId(
                requestedPreviewStyleId = "power_player",
                previewSessionFlag = true,
                demoMediaFlag = true,
                restoredFromSavedState = true,
            ),
        )

        // Blank/null preview style returns null
        assertNull(
            PreviewSessionPolicy.authorizePreviewStyleId(
                requestedPreviewStyleId = "   ",
                previewSessionFlag = true,
                demoMediaFlag = true,
                restoredFromSavedState = false,
            ),
        )

        // Explicit demo preview session from Settings -> Appearance is authorized
        assertEquals(
            PlayerStyle.PREMIUM_MODERN.id,
            PreviewSessionPolicy.authorizePreviewStyleId(
                requestedPreviewStyleId = "premium_modern",
                previewSessionFlag = true,
                demoMediaFlag = true,
                restoredFromSavedState = false,
            ),
        )
        assertEquals(
            PlayerStyle.CINEMATIC_MINIMAL.id,
            PreviewSessionPolicy.authorizePreviewStyleId(
                requestedPreviewStyleId = "cinematic_minimal",
                previewSessionFlag = true,
                demoMediaFlag = true,
                restoredFromSavedState = false,
            ),
        )
    }

    @Test
    fun previewBackgroundAndIntentTransitionRulesIsolateFreeSessions() {
        // Leaving to background closes preview; config changes (rotation) keep it alive
        assertTrue(PreviewSessionPolicy.shouldClosePreviewOnStop(isPreviewSession = true, isChangingConfigurations = false))
        assertFalse(PreviewSessionPolicy.shouldClosePreviewOnStop(isPreviewSession = true, isChangingConfigurations = true))
        assertFalse(PreviewSessionPolicy.shouldClosePreviewOnStop(isPreviewSession = false, isChangingConfigurations = false))

        // Crossing preview <-> real playback via onNewIntent forces clean recreation
        assertTrue(PreviewSessionPolicy.shouldRecreateOnIntentTransition(wasPreviewSession = true, nextIsPreviewSession = false))
        assertTrue(PreviewSessionPolicy.shouldRecreateOnIntentTransition(wasPreviewSession = false, nextIsPreviewSession = true))
        assertFalse(PreviewSessionPolicy.shouldRecreateOnIntentTransition(wasPreviewSession = false, nextIsPreviewSession = false))
        assertFalse(PreviewSessionPolicy.shouldRecreateOnIntentTransition(wasPreviewSession = true, nextIsPreviewSession = true))

        // PiP is disabled during demo preview sessions even when playing and unlocked
        assertTrue(PipPolicy.shouldEnter(inPlayer = true, isPlaying = true, locked = false, isPreviewSession = false))
        assertFalse(PipPolicy.shouldEnter(inPlayer = true, isPlaying = true, locked = false, isPreviewSession = true))
    }

    // ---- 3. 3.5.2 -> 4.2.0 Legacy Settings Migration ----

    @Test
    fun legacyOrientationAndSubtitleStyleMapNonDestructively() {
        assertEquals(0, LegacySettingsMigration.mapOrientationMode("AUTO"))
        assertEquals(1, LegacySettingsMigration.mapOrientationMode("PORTRAIT"))
        assertEquals(2, LegacySettingsMigration.mapOrientationMode("LANDSCAPE"))
        assertNull(LegacySettingsMigration.mapOrientationMode("INVALID"))
        assertNull(LegacySettingsMigration.mapOrientationMode(null))

        assertEquals(1.0f, LegacySettingsMigration.mapSubtitleSizeScale(18f), 0.001f)
        assertEquals(1.5f, LegacySettingsMigration.mapSubtitleSizeScale(27f), 0.001f)
        assertEquals(0.6f, LegacySettingsMigration.mapSubtitleSizeScale(8f), 0.001f)
        assertEquals(2.0f, LegacySettingsMigration.mapSubtitleSizeScale(40f), 0.001f)

        assertEquals(0, LegacySettingsMigration.mapSubtitleColorIndex(0xFFFFFFFF.toInt()))
        assertEquals(1, LegacySettingsMigration.mapSubtitleColorIndex(0xFFFFE082.toInt())) // 3.5.2 warm yellow
        assertEquals(2, LegacySettingsMigration.mapSubtitleColorIndex(0xFF9EE7FF.toInt())) // 3.5.2 ice blue

        assertFalse(LegacySettingsMigration.mapSubtitleRaised(0.16f))
        assertTrue(LegacySettingsMigration.mapSubtitleRaised(0.28f))
    }

    // ---- 4. Security URI & Label Sanitization ----

    @Test
    fun videoInfoSourceAndExternalLabelsStripCredentialsAndTokens() {
        val rawStream = "https://alice:s3cr3t@cdn.example.com/live/master.m3u8?token=eyJhbGciOiJIUzI1NiJ9.payload.sig&exp=99999"
        val safeUrl = UriSafety.sanitizeUrl(rawStream)
        assertFalse("Credentials must be stripped", safeUrl.contains("alice") || safeUrl.contains("s3cr3t"))
        assertFalse("Query token must be stripped", safeUrl.contains("token=") || safeUrl.contains("eyJ"))
        assertTrue("Host and path remain diagnostic", safeUrl.startsWith("https://cdn.example.com/live/master.m3u8"))

        val hostileTitle = "Movie.mp4?api_key=TOPSECRET9999"
        val safeTitle = UriSafety.safeLabel(hostileTitle, "Video")
        assertFalse("Secret parameter must be redacted from title", safeTitle.contains("TOPSECRET9999"))
    }
}
