package com.skplayer.app

import androidx.media3.common.PlaybackException
import com.skplayer.app.playback.CodecCapability
import com.skplayer.app.playback.DecoderDecision
import com.skplayer.app.playback.DecoderPolicy
import com.skplayer.app.playback.DecoderRequest
import com.skplayer.app.playback.DecoderStateKind
import com.skplayer.app.playback.DecoderStatusClassifier
import com.skplayer.app.playback.FailureKind
import com.skplayer.app.playback.PlaybackFailure
import com.skplayer.app.playback.PlaybackFailureClassifier
import com.skplayer.app.playback.PlaybackRetry
import com.skplayer.app.playback.PlaybackTransition
import com.skplayer.app.playback.RetryCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 4.0 playback-engine layer, exercised through the production objects that
 * `PlayerScreen` and `Media3Backend` actually call: the failure classifier, the
 * decoder policy, the retry coordinator and the transition snapshot.
 *
 * The Media3 error codes are compile-time constants, so no Android runtime is
 * needed.
 */
class PlaybackEngineTest {

    // ---- E06: structured failures ----------------------------------------

    @Test
    fun transientNetworkProblemsAreRetriedOnce() {
        listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        ).forEach { code ->
            val failure = PlaybackFailureClassifier.classify(code)
            assertEquals(FailureKind.NETWORK, failure.kind)
            assertTrue(failure.retryable)
            assertFalse("a network drop is not a decoder problem", failure.decoderMayHelp)
        }
    }

    @Test
    fun permanentFailuresAreNeverRetried() {
        // E06: these all used to be retryable or misclassified.
        val permanent = mapOf(
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND to FailureKind.SOURCE_UNAVAILABLE,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION to FailureKind.PERMISSION,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED to FailureKind.CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED to FailureKind.CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED to FailureKind.MALFORMED,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE to FailureKind.MALFORMED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED to FailureKind.AUDIO_OUTPUT,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED to FailureKind.AUDIO_OUTPUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS to FailureKind.SERVER,
        )
        permanent.forEach { (code, expected) ->
            val failure = PlaybackFailureClassifier.classify(code)
            assertEquals("code $code", expected, failure.kind)
            assertFalse("code $code must not be retried", failure.retryable)
        }
    }

    @Test
    fun permissionIsNotClassifiedAsAServerProblem() {
        val failure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        )
        assertEquals(FailureKind.PERMISSION, failure.kind)
        assertTrue(failure.message(isNetwork = true).contains("Access", ignoreCase = true))
    }

    @Test
    fun anUnsupportedContainerIsNotReportedAsADamagedFile() {
        val unsupported = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        )
        val malformed = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        )
        assertNotEquals(unsupported.kind, malformed.kind)
        assertFalse("no decoder choice fixes a container", unsupported.decoderMayHelp)
        assertFalse("nor a damaged file", malformed.decoderMayHelp)
    }

    @Test
    fun audioOutputFailuresAreTheirOwnClassAndDoNotBlameTheVideoDecoder() {
        val failure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
        )
        assertEquals(FailureKind.AUDIO_OUTPUT, failure.kind)
        assertFalse(failure.decoderMayHelp)
        assertFalse(failure.retryable)
        assertTrue(failure.message(isNetwork = false).contains("audio", ignoreCase = true))
    }

    @Test
    fun decoderInitFailureIsTheOnlyDecoderCaseWorthOneRetry() {
        val initFailed = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        assertTrue(initFailed.retryable)
        assertTrue(initFailed.decoderMayHelp)

        val unsupported = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        )
        assertFalse("a missing codec will not appear on a retry", unsupported.retryable)
    }

    @Test
    fun everyKindHasAPredefinedSentenceThatLeaksNothing() {
        FailureKind.entries.forEach { kind ->
            val text = PlaybackFailure(
                kind = kind,
                code = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                retryable = false,
                decoderMayHelp = false,
            ).message(isNetwork = true)
            assertTrue("empty message for $kind", text.isNotBlank())
            assertFalse(text.contains("ERROR_CODE"))
            assertFalse("must not leak a URL for $kind", text.contains("http"))
            assertFalse(text.contains("/"))
            assertFalse(text.contains("Exception"))
        }
    }

    // ---- E04/E05: capability prediction vs. actual decoder ---------------

    private fun hardware(
        name: String = "c2.qti.hevc.decoder",
        mime: String = "video/hevc",
        maxWidth: Int = 3_840,
        maxHeight: Int = 2_160,
        tenBit: Boolean = false,
    ) = CodecCapability(
        codecName = name,
        mimeType = mime,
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
        mimeType = mime,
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
    fun perMimeCapabilitiesAreNotConfused() {
        // E04: an H.264-only hardware decoder must not be offered for HEVC.
        val avcOnly = hardware(name = "c2.qti.avc.decoder", mime = "video/avc")
        assertTrue(
            DecoderPolicy.decide(
                DecoderRequest("video/hevc", width = 1_920, height = 1_080),
                listOf(avcOnly),
            ).isBlocked,
        )
        assertTrue(
            DecoderPolicy.decide(
                DecoderRequest("video/avc", width = 1_920, height = 1_080),
                listOf(avcOnly),
            ) is DecoderDecision.Hardware,
        )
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
    fun selectionOrderIsHardwareFirstAndSoftwareFirstOnRequest() {
        val request = DecoderRequest("video/hevc", 1_920, 1_080)
        val capabilities = listOf(software(), hardware())
        assertEquals(
            listOf("c2.qti.hevc.decoder", "c2.android.hevc.decoder"),
            DecoderPolicy.selectionOrder(request, capabilities),
        )
        assertEquals(
            listOf("c2.android.hevc.decoder", "c2.qti.hevc.decoder"),
            DecoderPolicy.selectionOrder(request, capabilities, softwareFirst = true),
        )
    }

    @Test
    fun theActiveDecoderIsReportedOnlyWhenTheEngineSaysSo() {
        // E05: unknown until a decoder is actually initialised.
        assertEquals(DecoderStateKind.UNKNOWN, DecoderStatusClassifier.unknown().kind)
        assertEquals("Not reported yet", DecoderStatusClassifier.unknown().label())

        val active = DecoderStatusClassifier.active(
            codecName = "c2.qti.hevc.decoder",
            mimeType = "video/hevc",
            capabilities = listOf(hardware()),
        )
        assertEquals(DecoderStateKind.ACTIVE, active.kind)
        assertEquals(true, active.isHardware)
        assertTrue(active.label().startsWith("Active · Hardware"))

        // A platform software codec is classified from its name when the table is cold.
        val swActive = DecoderStatusClassifier.active(
            codecName = "c2.android.hevc.decoder",
            mimeType = "video/hevc",
            capabilities = emptyList(),
        )
        assertEquals(false, swActive.isHardware)
        assertTrue(swActive.label().startsWith("Active · Software"))

        // An unknown vendor codec is not called hardware on a hunch.
        val vendor = DecoderStatusClassifier.active("vendor.mystery.decoder", "video/hevc")
        assertNull(vendor.isHardware)
        assertFalse(vendor.label().contains("Hardware"))
    }

    @Test
    fun aPredictionIsNeverLabelledAsTheActiveDecoder() {
        val predicted = DecoderStatusClassifier.available(
            DecoderDecision.Hardware("c2.qti.hevc.decoder"),
            "video/hevc",
        )
        assertEquals(DecoderStateKind.AVAILABLE, predicted?.kind)
        assertTrue(predicted!!.label().startsWith("Available ·"))
        assertFalse(predicted.label().contains("Active"))
    }

    // ---- E01: what a retry really does -----------------------------------

    @Test
    fun aRetryIsAnOrdinaryMedia3ReprepareAndIsNeverCalledSoftwareFallback() {
        val retryable = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        assertEquals(
            PlaybackRetry.Action.Retry,
            PlaybackRetry.next(retryable, attemptsSoFar = 0),
        )
        assertEquals(
            PlaybackRetry.Action.GiveUp,
            PlaybackRetry.next(retryable, attemptsSoFar = PlaybackRetry.MAX_AUTOMATIC_ATTEMPTS),
        )
        // E01: the production policy can only ever answer "retry the same item" or
        // "give up". There is no action that would claim a codec was applied.
        val permanent = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        )
        val answers = listOf(
            PlaybackRetry.next(retryable, attemptsSoFar = 0),
            PlaybackRetry.next(retryable, attemptsSoFar = PlaybackRetry.MAX_AUTOMATIC_ATTEMPTS),
            PlaybackRetry.next(permanent, attemptsSoFar = 0),
        )
        answers.forEach { action ->
            assertTrue(
                "unexpected retry action: $action",
                action === PlaybackRetry.Action.Retry || action === PlaybackRetry.Action.GiveUp,
            )
        }
    }

    @Test
    fun theSoftwareFallbackIsOnlyADescriptionOfWhatExists() {
        val request = DecoderRequest("video/hevc", 1_920, 1_080)
        val capabilities = listOf(hardware(), software())
        assertTrue(
            DecoderPolicy.fallbackAfter(
                DecoderDecision.Hardware("c2.qti.hevc.decoder"),
                request,
                capabilities,
            ) is DecoderDecision.Software,
        )
        assertNull(
            DecoderPolicy.fallbackAfter(
                DecoderDecision.Software("c2.android.hevc.decoder"),
                request,
                capabilities,
            ),
        )
        // Never describes a decoder the device does not have.
        assertNull(
            DecoderPolicy.softwareFallback(
                DecoderRequest("video/av01"),
                capabilities,
            ),
        )
    }

    // ---- E02: state preserved across a re-prepare ------------------------

    @Test
    fun aRetryRestoresTheRealPlaybackStateNotDefaults() {
        val snapshot = PlaybackTransition.capture(
            positionMs = 90_000L,
            playing = false,
            speed = 1.5f,
            audioTrackId = "audio:2",
            textTrackId = "text:1",
            subtitleUri = "content://media/external/subtitles/1",
        )
        assertEquals(90_000L, snapshot.startPosition(durationMs = 600_000L))
        assertFalse("a paused video must resume paused", snapshot.playing)
        assertEquals(1.5f, snapshot.speed, 0f)
        assertEquals("audio:2", snapshot.audioTrackId)
        assertEquals("text:1", snapshot.textTrackId)
        assertEquals("content://media/external/subtitles/1", snapshot.subtitleUri)
    }

    @Test
    fun aSnapshotNearTheEndRestartsInsteadOfInstantlyEnding() {
        val snapshot = PlaybackTransition.capture(598_500L, playing = true, speed = 1f)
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
    }

    @Test
    fun theRetryBudgetIsPerVideoAndNeverLeaksAcrossPlaylistNavigation() {
        val coordinator = RetryCoordinator()
        val decoderFailure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        coordinator.onMediaStart("episode-1")
        assertEquals(PlaybackRetry.Action.Retry, coordinator.onFailure("episode-1", decoderFailure))
        assertEquals(1, coordinator.attemptsFor())
        assertEquals(PlaybackRetry.Action.GiveUp, coordinator.onFailure("episode-1", decoderFailure))

        // The queue moves on: a new budget, and a stale failure is ignored.
        coordinator.onMediaStart("episode-2")
        assertEquals(0, coordinator.attemptsFor())
        assertEquals(
            "a late failure from episode 1 must not re-prepare episode 2",
            PlaybackRetry.Action.GiveUp,
            coordinator.onFailure("episode-1", decoderFailure),
        )
        assertEquals(PlaybackRetry.Action.Retry, coordinator.onFailure("episode-2", decoderFailure))
    }

    @Test
    fun reachingReadyRefundsTheRetryBudgetOnlyAfterRealProgress() {
        val coordinator = RetryCoordinator()
        val networkFailure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )
        coordinator.onMediaStart("v")
        assertEquals(
            PlaybackRetry.Action.Retry,
            coordinator.onFailure("v", networkFailure, positionMs = 10_000L),
        )
        // READY at the same position is the signature of a READY/error flap: it must
        // not refund the budget, or the retry would loop forever (audit item 4).
        coordinator.onPlaybackReady(10_000L)
        assertEquals(
            PlaybackRetry.Action.GiveUp,
            coordinator.onFailure("v", networkFailure, positionMs = 10_000L),
        )

        // Real progress past the failure point does refund it.
        val recovered = RetryCoordinator()
        recovered.onMediaStart("v")
        recovered.onFailure("v", networkFailure, positionMs = 10_000L)
        recovered.onPlaybackReady(20_000L)
        assertEquals(
            PlaybackRetry.Action.Retry,
            recovered.onFailure("v", networkFailure, positionMs = 20_000L),
        )
    }

    @Test
    fun theRetryStormCeilingHoldsWhateverTheFlapping() {
        val coordinator = RetryCoordinator()
        val networkFailure = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )
        coordinator.onMediaStart("v")
        var retries = 0
        var position = 0L
        repeat(20) {
            // Each cycle "recovers" slightly further so the budget would refund.
            position += RetryCoordinator.PROGRESS_MS + 1_000L
            coordinator.onPlaybackReady(position)
            if (coordinator.onFailure("v", networkFailure, position) == PlaybackRetry.Action.Retry) {
                retries++
            }
        }
        assertEquals(RetryCoordinator.MAX_TOTAL_ATTEMPTS, retries)
        assertEquals(0, coordinator.attemptsFor())
    }

    @Test
    fun aRetryNearTheEndDoesNotRestartAPlayablePosition() {
        // A video that fails 1 s before the end restarts from 0 (that position would
        // fire ENDED immediately), but a live stream keeps its position.
        val nearEnd = PlaybackTransition.capture(599_000L, playing = true, speed = 1f)
        assertEquals(0L, nearEnd.startPosition(durationMs = 600_000L))
        assertEquals(599_000L, nearEnd.startPosition(durationMs = 600_000L, isLive = true))
        // Unknown duration (live HLS) must never be reset either.
        assertEquals(599_000L, nearEnd.startPosition(durationMs = 0L))
    }

    @Test
    fun aSnapshotKeepsSubtitlesOffSeparateFromAutoSelection() {
        val off = PlaybackTransition.capture(
            1_000L,
            playing = true,
            speed = 1f,
            textTrackId = null,
            subtitlesDisabled = true,
        )
        assertTrue("an explicit OFF must survive a re-prepare", off.subtitlesDisabled)
        assertNull(off.textTrackId)

        val auto = PlaybackTransition.capture(1_000L, playing = true, speed = 1f)
        assertFalse("no decision yet is not the same as OFF", auto.subtitlesDisabled)
    }

    @Test
    fun aPermanentFailureGivesUpImmediatelyWithoutBurningARetry() {
        val coordinator = RetryCoordinator()
        val permission = PlaybackFailureClassifier.classify(
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        )
        coordinator.onMediaStart("v")
        assertEquals(PlaybackRetry.Action.GiveUp, coordinator.onFailure("v", permission))
        assertEquals(0, coordinator.attemptsFor())
    }
}
