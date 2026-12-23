package com.skplayer.app.playback

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamBoostRescuePolicyTest {

    private fun inputs(
        enabled: Boolean = true,
        premium: Boolean = false,
        proExtended: Boolean = true,
        proDisk: Boolean = true,
        kind: StreamKind = StreamKind.VOD,
        health: StreamHealth = StreamHealth.HEALTHY,
        metered: Boolean = false,
        saver: Boolean = false,
        ramLow: Boolean = false,
        storageLow: Boolean = false,
    ) = StreamBoostInputs(
        enabled, premium, proExtended, proDisk, kind, health, metered, saver, ramLow, storageLow,
    )

    @Test
    fun standardStreamingKeepsStockMedia3BufferAndNeverCaches() {
        val plan = StreamBoostPolicy.decide(inputs(enabled = false, premium = true))
        assertEquals(StreamBoostMode.STANDARD, plan.mode)
        assertEquals(StreamBoostPolicy.STANDARD_WINDOW, plan.buffer)
        assertEquals(50_000, plan.buffer.minBufferMs)
        assertEquals(50_000, plan.buffer.maxBufferMs)
        assertFalse(plan.cacheAllowed)
        assertFalse(plan.reconnect)
        assertEquals(1, plan.maxReconnectAttempts)
    }

    @Test
    fun localPlaybackIsNeverBoostedOrCached() {
        val plan = StreamBoostPolicy.decide(inputs(enabled = true, premium = true, kind = StreamKind.LOCAL))
        assertEquals(StreamBoostMode.STANDARD, plan.mode)
        assertFalse(plan.cacheAllowed)
        assertFalse(plan.reconnect)
    }

    @Test
    fun boostAdaptsForwardBufferToHealthAndLiveSeparatelyFromVod() {
        val healthy = StreamBoostPolicy.decide(inputs(health = StreamHealth.HEALTHY)).buffer
        val degraded = StreamBoostPolicy.decide(inputs(health = StreamHealth.DEGRADED)).buffer
        val weak = StreamBoostPolicy.decide(inputs(health = StreamHealth.WEAK)).buffer
        assertTrue(healthy.maxBufferMs < degraded.maxBufferMs)
        assertTrue(degraded.maxBufferMs < weak.maxBufferMs)
        val liveWeak = StreamBoostPolicy.decide(inputs(kind = StreamKind.LIVE, health = StreamHealth.WEAK)).buffer
        assertTrue(liveWeak.maxBufferMs < weak.maxBufferMs)
        assertTrue(liveWeak.minBufferMs <= liveWeak.maxBufferMs)
    }

    @Test
    fun resourceGuardsCapBufferAndDisableProCache() {
        val full = StreamBoostPolicy.decide(inputs(premium = true, health = StreamHealth.WEAK))
        assertEquals(StreamBoostMode.PRO, full.mode)
        assertTrue(full.cacheAllowed)
        val metered = StreamBoostPolicy.decide(inputs(premium = true, metered = true))
        assertFalse(metered.cacheAllowed)
        assertTrue(metered.buffer.maxBufferMs <= 35_000)
        val saver = StreamBoostPolicy.decide(inputs(premium = true, saver = true))
        assertFalse(saver.cacheAllowed)
        val lowRam = StreamBoostPolicy.decide(inputs(premium = true, ramLow = true))
        assertFalse(lowRam.cacheAllowed)
        assertTrue(lowRam.buffer.maxBufferMs <= 40_000)
        val lowStorage = StreamBoostPolicy.decide(inputs(premium = true, storageLow = true))
        assertFalse(lowStorage.cacheAllowed)
        // Cache is VOD-only; live keeps adaptive buffering but never disk-caches.
        assertFalse(StreamBoostPolicy.decide(inputs(premium = true, kind = StreamKind.LIVE)).cacheAllowed)
    }

    @Test
    fun proRequiresPremiumAndActuallyExtendsWindowWhenEnabled() {
        val free = StreamBoostPolicy.decide(inputs(premium = false, health = StreamHealth.WEAK))
        assertEquals(StreamBoostMode.BOOST, free.mode)
        val pro = StreamBoostPolicy.decide(inputs(premium = true, health = StreamHealth.WEAK))
        assertEquals(StreamBoostMode.PRO, pro.mode)
        assertTrue(pro.buffer.maxBufferMs > free.buffer.maxBufferMs)
        val proWithoutExtended = StreamBoostPolicy.decide(inputs(premium = true, proExtended = false, proDisk = false))
        assertEquals(StreamBoostMode.BOOST, proWithoutExtended.mode)
        assertTrue(pro.maxReconnectAttempts > free.maxReconnectAttempts)
        assertEquals(StreamBoostPolicy.CACHE_MAX_BYTES, 64L * 1024 * 1024)
    }

    @Test
    fun healthClassificationAndReconnectBackoffAreBounded() {
        assertEquals(StreamHealth.WEAK, StreamBoostPolicy.healthFor(400_000, false, false))
        assertEquals(StreamHealth.DEGRADED, StreamBoostPolicy.healthFor(1_000_000, false, false))
        assertEquals(StreamHealth.HEALTHY, StreamBoostPolicy.healthFor(4_000_000, false, false))
        assertEquals(StreamHealth.HEALTHY, StreamBoostPolicy.healthFor(0, false, false))
        assertEquals(StreamHealth.WEAK, StreamBoostPolicy.healthFor(4_000_000, true, false))
        assertEquals(StreamHealth.WEAK, StreamBoostPolicy.healthFor(4_000_000, false, true))
        val delays = (0..5).map { StreamBoostPolicy.reconnectDelayMs(it, 100) }
        assertTrue(delays.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(delays.all { it in 500L..6350L })
        assertEquals(500L, StreamBoostPolicy.reconnectDelayMs(0, 0))
        assertEquals(6000L, StreamBoostPolicy.reconnectDelayMs(9, 0))
    }

    private fun failure(kind: FailureKind, code: Int, retryable: Boolean, decoderMayHelp: Boolean = false) =
        PlaybackFailure(kind, code, retryable, decoderMayHelp)

    private fun rescueInputs(
        failure: PlaybackFailure,
        wasPlaying: Boolean = true,
        network: Boolean = true,
        boost: Boolean = true,
        premium: Boolean = false,
        total: Int = 0,
        networkAttempts: Int = 0,
        softwareAttempts: Int = 0,
        audioAttempts: Int = 0,
        subtitleAttempts: Int = 0,
        forced: Boolean = false,
        subtitle: Boolean = false,
    ) = RescueInputs(
        failure, wasPlaying, network, boost, premium, total, networkAttempts,
        softwareAttempts, audioAttempts, subtitleAttempts, forced, subtitle,
    )

    @Test
    fun networkReconnectIsBoundedAndBoostGetsMoreAttemptsThanStandard() {
        val net = failure(FailureKind.NETWORK, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, true)
        val alert = PlaybackRescuePolicy.decide(
            rescueInputs(net, boost = true, networkAttempts = 0, total = 0)
        )
        assertEquals(RescueAction.RECONNECT, alert.action)
        assertEquals(500L, alert.delayMs)
        assertNotNull(alert.notice)
        // StreamBoost allows attempts 0..3, the 5th decision gives up (4 attempts used).
        val maxed = PlaybackRescuePolicy.decide(
            rescueInputs(net, boost = true, networkAttempts = 4, total = 4)
        )
        assertEquals(RescueAction.GIVE_UP, maxed.action)
        assertTrue(maxed.finalMessage.orEmpty().contains("Couldn't reconnect after 4"))
        // Standard gets a single rescue attempt.
        val standardFirst = PlaybackRescuePolicy.decide(
            rescueInputs(net, boost = false, networkAttempts = 0)
        )
        assertEquals(RescueAction.RECONNECT, standardFirst.action)
        val standardSecond = PlaybackRescuePolicy.decide(
            rescueInputs(net, boost = false, networkAttempts = 1)
        )
        assertEquals(RescueAction.GIVE_UP, standardSecond.action)
        // Pro has a larger (still bounded) budget.
        val pro = PlaybackRescuePolicy.decide(
            rescueInputs(net, boost = true, premium = true, networkAttempts = 4)
        )
        assertEquals(RescueAction.RECONNECT, pro.action)
        // Paused/stopped playback never reconnects in the background.
        val paused = PlaybackRescuePolicy.decide(rescueInputs(net, wasPlaying = false))
        assertEquals(RescueAction.GIVE_UP, paused.action)
        // Hard total cap.
        val cap = PlaybackRescuePolicy.decide(
            rescueInputs(net, boost = true, premium = true, networkAttempts = 0, total = 6)
        )
        assertEquals(RescueAction.GIVE_UP, cap.action)
    }

    @Test
    fun permanentFailuresAreNotRetried() {
        val server = failure(FailureKind.SERVER, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, false)
        val permission = failure(FailureKind.PERMISSION, PlaybackException.ERROR_CODE_IO_NO_PERMISSION, false)
        val badUrl = failure(FailureKind.SOURCE_UNAVAILABLE, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, false)
        assertEquals(RescueAction.GIVE_UP, PlaybackRescuePolicy.decide(rescueInputs(server, network = true)).action)
        assertEquals(RescueAction.GIVE_UP, PlaybackRescuePolicy.decide(rescueInputs(permission, network = false)).action)
        assertEquals(RescueAction.GIVE_UP, PlaybackRescuePolicy.decide(rescueInputs(badUrl, network = false)).action)
    }

    @Test
    fun decoderFailureRetriesOnceWithSoftwareThenGivesUp() {
        val decoder = failure(
            FailureKind.DECODER_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            retryable = false,
            decoderMayHelp = true,
        )
        val first = PlaybackRescuePolicy.decide(rescueInputs(decoder, network = false))
        assertEquals(RescueAction.RETRY_SOFTWARE, first.action)
        val second = PlaybackRescuePolicy.decide(
            rescueInputs(decoder, network = false, softwareAttempts = 1)
        )
        assertEquals(RescueAction.GIVE_UP, second.action)
        val already = PlaybackRescuePolicy.decide(
            rescueInputs(decoder, network = false, forced = true, softwareAttempts = 1)
        )
        assertEquals(RescueAction.GIVE_UP, already.action)
        assertTrue(second.finalMessage.orEmpty().contains("software decoder"))
    }

    @Test
    fun audioRecoversByRetryThenMutedFallbackThenGivesUp() {
        val audio = failure(FailureKind.AUDIO_OUTPUT, PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, false)
        val retry = PlaybackRescuePolicy.decide(rescueInputs(audio, network = false, audioAttempts = 0))
        assertEquals(RescueAction.RETRY_AUDIO, retry.action)
        val muted = PlaybackRescuePolicy.decide(rescueInputs(audio, network = false, audioAttempts = 1))
        assertEquals(RescueAction.RETRY_MUTED_AUDIO, muted.action)
        val giveUp = PlaybackRescuePolicy.decide(rescueInputs(audio, network = false, audioAttempts = 2))
        assertEquals(RescueAction.GIVE_UP, giveUp.action)
        assertFalse(giveUp.finalMessage.isNullOrBlank())
    }

    @Test
    fun malformedSubtitleStreamRetriesWithoutSubtitleOnce() {
        val bad = failure(FailureKind.MALFORMED, PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED, false)
        val noSub = PlaybackRescuePolicy.decide(rescueInputs(bad, network = true, subtitle = false))
        assertEquals(RescueAction.GIVE_UP, noSub.action)
        val withSub = PlaybackRescuePolicy.decide(rescueInputs(bad, network = true, subtitle = true))
        assertEquals(RescueAction.RETRY_WITHOUT_SUBTITLES, withSub.action)
        val again = PlaybackRescuePolicy.decide(
            rescueInputs(bad, network = true, subtitle = true, subtitleAttempts = 1)
        )
        assertEquals(RescueAction.GIVE_UP, again.action)
    }
}
