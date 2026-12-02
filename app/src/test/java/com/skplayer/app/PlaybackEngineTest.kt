package com.skplayer.app

import androidx.media3.common.PlaybackException
import com.skplayer.app.playback.CodecCapability
import com.skplayer.app.playback.DecoderDecision
import com.skplayer.app.playback.DecoderPolicy
import com.skplayer.app.playback.DecoderRequest
import com.skplayer.app.playback.FailureKind
import com.skplayer.app.playback.PlaybackFailureClassifier
import com.skplayer.app.playback.PlaybackRetry
import com.skplayer.app.playback.PlaybackTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 4.0 playback-engine layer: structured failures, decoder selection and the
 * fallback/transition policy. Everything here calls the production objects.
 *
 * The Media3 error codes are compile-time constants, so no Android runtime is
 * needed for the classifier.
 */
class PlaybackEngineTest {

    // ---- structured failures ---------------------------------------------

    @Test
    fun networkFailuresAreRetryableButNotDecoderFallbacks() {
        listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        ).forEach { code ->
            val failure = PlaybackFailureClassifier.classify(code)
            assertEquals(FailureKind.NETWORK, failure.kind)
            assertTrue(failure.retryable)
            assertFalse(failure.fallbackCandidate)
        }
    }

    @Test
    fun decoderInitFailureIsAFallbackCandidate() {
        val failure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        assertEquals(FailureKind.DECODER_FAILED, failure.kind)
        assertTrue(failure.fallbackCandidate)
        assertFalse(failure.retryable)
    }

    @Test
    fun unsupportedFormatIsClassifiedAsUnsupportedNotFailed() {
        listOf(
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        ).forEach { code ->
            val failure = PlaybackFailureClassifier.classify(code)
            assertEquals(FailureKind.DECODER_UNSUPPORTED, failure.kind)
            assertTrue(failure.fallbackCandidate)
        }
    }

    @Test
    fun serverAndSourceFailuresAreSeparated() {
        assertEquals(
            FailureKind.SERVER,
            PlaybackFailureClassifier.classify(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS).kind,
        )
        val missing = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        )
        assertEquals(FailureKind.SOURCE_UNAVAILABLE, missing.kind)
        assertFalse("a missing file cannot be retried", missing.retryable)
        assertEquals(
            FailureKind.MALFORMED,
            PlaybackFailureClassifier.classify(
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            ).kind,
        )
    }

    @Test
    fun unknownCodesStayOtherAndAreNotRetried() {
        val failure = PlaybackFailureClassifier.classify(-12345)
        assertEquals(FailureKind.OTHER, failure.kind)
        assertFalse(failure.retryable)
        assertFalse(failure.fallbackCandidate)
        assertEquals(-12345, failure.code)
    }

    @Test
    fun userMessagesAreSpecificAndNeverLeakInternals() {
        val network = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )
        assertTrue(network.message(isNetwork = true).contains("network", ignoreCase = true))
        assertEquals(
            "This device has no decoder for this video format.",
            PlaybackFailureClassifier.classify(
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            ).message(isNetwork = false),
        )
        // Every kind produces a sentence with no code, URI or stack trace.
        FailureKind.entries.forEach { kind ->
            val text = PlaybackFailureClassifier.classify(
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            ).copy(kind = kind).message(isNetwork = true)
            assertTrue("empty message for $kind", text.isNotBlank())
            assertFalse("leaked a code for $kind", text.contains("ERROR_CODE"))
            assertFalse("leaked a URI for $kind", text.contains("http"))
        }
    }

    // ---- decoder selection -----------------------------------------------

    private fun hardware(
        name: String = "c2.qti.hevc.decoder",
        mime: String = "video/hevc",
        maxWidth: Int = 3_840,
        maxHeight: Int = 2_160,
        tenBit: Boolean = false,
    ) = CodecCapability(
        codecName = name,
        mimeTypes = setOf(mime),
        isHardwareAccelerated = true,
        isSoftwareOnly = false,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        supportsTenBit = tenBit,
    )

    private fun software(
        name: String = "c2.android.hevc.decoder",
        mime: String = "video/hevc",
        tenBit: Boolean = true,
    ) = CodecCapability(
        codecName = name,
        mimeTypes = setOf(mime),
        isHardwareAccelerated = false,
        isSoftwareOnly = true,
        maxWidth = 1_920,
        maxHeight = 1_080,
        supportsTenBit = tenBit,
    )

    @Test
    fun hardwareIsPreferredWhenItFitsTheStream() {
        val decision = DecoderPolicy.decide(
            DecoderRequest("video/hevc", width = 1_920, height = 1_080),
            listOf(software(), hardware()),
        )
        assertTrue(decision is DecoderDecision.Hardware)
        assertEquals("c2.qti.hevc.decoder", decision.codecName)
    }

    @Test
    fun tenBitContentSkipsAnEightBitHardwareDecoder() {
        val decision = DecoderPolicy.decide(
            DecoderRequest("video/hevc", width = 1_920, height = 1_080, tenBit = true),
            listOf(hardware(tenBit = false), software(tenBit = true)),
        )
        assertTrue(decision is DecoderDecision.Software)
    }

    @Test
    fun tenBitContentBlocksWhenNothingSupportsIt() {
        val decision = DecoderPolicy.decide(
            DecoderRequest("video/hevc", width = 3_840, height = 2_160, tenBit = true),
            listOf(hardware(tenBit = false), software(tenBit = false)),
        )
        assertTrue(decision.isBlocked)
    }

    @Test
    fun aStreamBeyondTheHardwareMaximumFallsBackToSoftware() {
        val decision = DecoderPolicy.decide(
            DecoderRequest("video/hevc", width = 1_920, height = 1_080),
            listOf(hardware(maxWidth = 1_280, maxHeight = 720), software()),
        )
        assertTrue(decision is DecoderDecision.Software)
    }

    @Test
    fun unknownOrMissingCodecIsBlockedInsteadOfFailingAtRuntime() {
        assertTrue(DecoderPolicy.decide(DecoderRequest(null), listOf(hardware())).isBlocked)
        assertTrue(DecoderPolicy.decide(DecoderRequest("video/av01"), listOf(hardware())).isBlocked)
        assertTrue(DecoderPolicy.decide(DecoderRequest("video/hevc"), emptyList()).isBlocked)
    }

    @Test
    fun fallbackOnlyEverGoesHardwareToSoftware() {
        val request = DecoderRequest("video/hevc", 1_920, 1_080)
        val capabilities = listOf(hardware(), software())

        val fallback = DecoderPolicy.fallbackAfter(
            DecoderDecision.Hardware("c2.qti.hevc.decoder"),
            request,
            capabilities,
        )
        assertTrue(fallback is DecoderDecision.Software)

        assertNull(
            "software has nowhere left to go",
            DecoderPolicy.fallbackAfter(DecoderDecision.Software("c2.android.hevc.decoder"), request, capabilities),
        )
        assertNull(
            "a blocked decision cannot fall back",
            DecoderPolicy.fallbackAfter(DecoderDecision.Blocked, request, capabilities),
        )
        assertNull(
            "no software decoder exists",
            DecoderPolicy.fallbackAfter(
                DecoderDecision.Hardware("c2.qti.hevc.decoder"),
                request,
                listOf(hardware()),
            ),
        )
    }

    @Test
    fun theDecoderLabelNamesARealCodecAndNeverInvventsAMode() {
        assertEquals(
            "Hardware · c2.qti.hevc.decoder",
            DecoderPolicy.describe(DecoderDecision.Hardware("c2.qti.hevc.decoder")),
        )
        assertEquals(
            "Software · c2.android.hevc.decoder",
            DecoderPolicy.describe(DecoderDecision.Software("c2.android.hevc.decoder")),
        )
        assertEquals("No decoder for this format", DecoderPolicy.describe(DecoderDecision.Blocked))
        listOf(
            DecoderDecision.Hardware("x"),
            DecoderDecision.Software("y"),
            DecoderDecision.Blocked,
        ).forEach { decision ->
            val text = DecoderPolicy.describe(decision)
            assertFalse(text.contains("HW+"))
            assertFalse(text.contains("mode"))
        }
    }

    // ---- retry / fallback policy -----------------------------------------

    @Test
    fun aDecoderFailureRetriesOnceInSoftware() {
        val failure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        val action = PlaybackRetry.next(
            failure,
            attemptsSoFar = 0,
            fallback = DecoderDecision.Software("c2.android.hevc.decoder"),
        )
        assertTrue(action is PlaybackRetry.Action.RetryWithSoftware)
    }

    @Test
    fun noFallbackOrRepeatedFailureGivesUpInsteadOfLooping() {
        val failure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        // Nothing to fall back to.
        assertEquals(
            PlaybackRetry.Action.GiveUp,
            PlaybackRetry.next(failure, attemptsSoFar = 0, fallback = null),
        )
        // Already retried once.
        assertEquals(
            PlaybackRetry.Action.GiveUp,
            PlaybackRetry.next(
                failure,
                attemptsSoFar = PlaybackRetry.MAX_AUTOMATIC_ATTEMPTS,
                fallback = DecoderDecision.Software("c2.android.hevc.decoder"),
            ),
        )
    }

    @Test
    fun aNetworkDropRetriesWithoutTouchingTheDecoder() {
        val failure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )
        assertEquals(
            PlaybackRetry.Action.Retry,
            PlaybackRetry.next(failure, attemptsSoFar = 0, fallback = null),
        )
        assertEquals(
            PlaybackRetry.Action.GiveUp,
            PlaybackRetry.next(
                failure,
                attemptsSoFar = PlaybackRetry.MAX_AUTOMATIC_ATTEMPTS,
                fallback = null,
            ),
        )
    }

    // ---- state preservation across a transition --------------------------

    @Test
    fun aTransitionResumesWhereTheFailureHappened() {
        val snapshot = PlaybackTransition.capture(
            positionMs = 90_000L,
            playing = true,
            speed = 1.5f,
            subtitleUri = "content://media/external/subtitles/1",
        )
        assertEquals(90_000L, snapshot.startPosition(durationMs = 600_000L))
        assertTrue(snapshot.playing)
        assertEquals(1.5f, snapshot.speed, 0f)
        assertEquals("content://media/external/subtitles/1", snapshot.subtitleUri)
    }

    @Test
    fun aSnapshotNearTheEndRestartsInsteadOfInstantlyEnding() {
        val snapshot = PlaybackTransition.capture(
            positionMs = 598_500L,
            playing = true,
            speed = 1f,
        )
        assertEquals(0L, snapshot.startPosition(durationMs = 600_000L))
        // Unknown duration (live) keeps the position as-is.
        val live = PlaybackTransition.capture(5_000L, playing = true, speed = 1f)
        assertEquals(5_000L, live.startPosition(durationMs = 0L))
    }

    @Test
    fun snapshotsNormaliseHostileValues() {
        assertEquals(0L, PlaybackTransition.capture(-5_000L, true, 1f).positionMs)
        assertEquals(1f, PlaybackTransition.capture(0L, true, Float.NaN).speed, 0f)
        assertEquals(2f, PlaybackTransition.capture(0L, true, 9f).speed, 0f)
        assertEquals(0.25f, PlaybackTransition.capture(0L, true, 0f).speed, 0f)
        assertNotNull(PlaybackTransition.capture(0L, false, 1f))
    }
}
