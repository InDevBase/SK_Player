package com.skplayer.app.security

import com.skplayer.app.StreamLinks
import com.skplayer.app.data.StreamLibrary
import com.skplayer.app.data.UriSafety
import com.skplayer.app.monetization.CachedEntitlement
import com.skplayer.app.monetization.Entitlement
import com.skplayer.app.monetization.EntitlementCodec
import com.skplayer.app.monetization.EntitlementPolicy
import com.skplayer.app.monetization.EntitlementSeal
import com.skplayer.app.monetization.MonetizationConfig
import com.skplayer.app.monetization.PurchaseRecord
import com.skplayer.app.monetization.PurchaseState
import com.skplayer.app.monetization.validPlaySignature
import com.skplayer.app.playback.VideoKeyframeAwareMatroskaExtractor
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Production Release Candidate 4.2.0 security regression suite (`SEC-01`..`SEC-05`):
 * - Real RSA SHA1withRSA Play purchase signature verification + fail-closed null/tampered checks
 * - Cross-account PENDING purchase isolation vs same-token stale PENDING retention (`SEC-05`)
 * - Hardware-sealed offline cache tamper rejection
 * - Insecure HTTP & inline-credential link detection and StreamLibrary sanitization (`SEC-01`)
 * - Hostile/malformed external intent rejection
 * - Bounded Matroska CuePoint parser caps against OOM DoS (`SEC-03`)
 */
class FinalSecurityAuditTest {

    private val sku = MonetizationConfig.PRODUCT_ID

    @Test
    fun playSignatureFailsClosedWhenKeyIsNullOrTampered() {
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val pair = kpg.generateKeyPair()
        val json = """{"orderId":"GPA.1234-5678","packageName":"com.skplayer.app","productId":"$sku","purchaseState":0}"""
        val sigBytes = Signature.getInstance("SHA1withRSA").run {
            initSign(pair.private)
            update(json.toByteArray(Charsets.UTF_8))
            sign()
        }
        val sigB64 = Base64.getEncoder().encodeToString(sigBytes)

        assertTrue("Valid RSA signature over exact JSON must verify", validPlaySignature(pair.public, json, sigB64))
        assertFalse("Missing PLAY_PUBLIC_KEY must fail closed", validPlaySignature(null, json, sigB64))
        assertFalse("Tampered purchase JSON must be rejected", validPlaySignature(pair.public, json.replace("0}", "1}"), sigB64))
        assertFalse("Blank signature must be rejected", validPlaySignature(pair.public, json, ""))
        assertFalse("Malformed base64 signature must be rejected", validPlaySignature(pair.public, json, "!!!not-base64!!!"))
    }

    @Test
    fun crossAccountPendingPurchaseNeverInheritsPreviousAccountCachedActive() {
        // Account A previously verified purchase token-A
        val cachedAccountA = CachedEntitlement(
            entitlement = Entitlement.ACTIVE,
            productId = sku,
            tokenHash = EntitlementCodec.tokenHash("token-account-a"),
            verifiedAtMs = 1_700_000_000_000L,
        )
        // Account B initiates a brand-new PENDING purchase with token-B
        val pendingAccountB = PurchaseRecord(
            productId = sku,
            token = "token-account-b",
            state = PurchaseState.PENDING,
            acknowledged = false,
            signatureValid = true,
        )
        val outcome = EntitlementPolicy.evaluate(
            productId = sku,
            purchases = listOf(pendingAccountB),
            cached = cachedAccountA,
            playReachable = true,
            cacheVerified = true,
        )
        assertEquals(
            "Different account PENDING purchase must NOT inherit Account A cached ACTIVE (SEC-05)",
            Entitlement.PENDING,
            outcome.entitlement,
        )
        assertFalse(outcome.isAdFree)
    }

    @Test
    fun sealedEntitlementCacheRejectsEditedPayloadOrWrongMac() {
        val fakeSeal = object : EntitlementSeal {
            override fun seal(payload: String): String = "mac:${payload.hashCode()}"
            override fun verify(payload: String, mac: String): Boolean = mac == seal(payload)
        }
        val entry = CachedEntitlement(Entitlement.ACTIVE, sku, EntitlementCodec.tokenHash("tok-1"), 12345L)
        val payload = EntitlementCodec.encode(entry)
        val stored = EntitlementCodec.store(payload, fakeSeal.seal(payload))
        assertEquals(entry, EntitlementCodec.load(stored, fakeSeal))

        // Hand-editing stored payload or MAC must fail closed -> null
        val tampered = stored.replace("tok-1", "tok-2").replace(sku, "other_sku")
        assertNull(EntitlementCodec.load(tampered, fakeSeal))
        assertNull(EntitlementCodec.load("$payload\nforged_mac", fakeSeal))
        assertNull(EntitlementCodec.load(payload, fakeSeal))
    }

    @Test
    fun cleartextHttpAndInlineCredentialLinksAreDetectedAndSanitized() {
        val credsUrl = "http://alice:SuperSecret99@cdn.example.com/movies/clip.mp4?token=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abc&X-Amz-Signature=deadbeef"
        assertTrue(StreamLinks.isInsecure(credsUrl))
        assertTrue(UriSafety.hasCredentials(credsUrl))

        val parsed = StreamLibrary.parse(credsUrl).getOrThrow()
        assertFalse("Title must never leak password", parsed.title.contains("SuperSecret99"))
        assertFalse("Title must never leak query token", parsed.title.contains("deadbeef"))
        assertFalse("Host must never leak credentials", parsed.host.contains("alice"))

        val safeDiag = UriSafety.sanitizeUrl(credsUrl)
        assertFalse(safeDiag.contains("alice"))
        assertFalse(safeDiag.contains("SuperSecret99"))
        assertFalse(safeDiag.contains("deadbeef"))
        assertFalse(safeDiag.contains("eyJhbG"))

        val safeNotif = UriSafety.safeLabel("Video Authorization: Bearer topsecret1234567890", "SK Player")
        assertFalse(safeNotif.contains("topsecret1234567890"))
    }

    @Test
    fun externalIntentValidatorRejectsHostileSchemes() {
        assertFalse(StreamLinks.acceptsExternal("javascript", "video/mp4", "javascript:alert(1)"))
        assertFalse(StreamLinks.acceptsExternal("data", "video/mp4", "data:text/html,<script>alert(1)</script>"))
        assertFalse(StreamLinks.acceptsExternal("ftp", "video/mp4", "ftp://example.com/video.mp4"))
        assertFalse(StreamLinks.acceptsExternal("magnet", null, "magnet:?xt=urn:btih:123456"))
        assertFalse(StreamLinks.acceptsExternal("http", "text/html", "http://example.com/phishing.html"))
        assertTrue(StreamLinks.acceptsExternal("https", "video/mp4", "https://cdn.example.com/video.mp4"))
        assertTrue(StreamLinks.acceptsExternal("rtsp", null, "rtsp://cam.example.com:554/stream1"))
    }

    @Test
    fun matroskaCueParserDefinesBoundedDefensiveCapsAgainstHostileFiles() {
        assertTrue(VideoKeyframeAwareMatroskaExtractor.MAX_BUFFERED_CUES in 10_000..250_000)
        assertTrue(VideoKeyframeAwareMatroskaExtractor.MAX_POSITIONS_PER_CUE in 8..128)
        assertTrue(VideoKeyframeAwareMatroskaExtractor.MAX_VIDEO_TRACKS in 4..64)
    }
}
