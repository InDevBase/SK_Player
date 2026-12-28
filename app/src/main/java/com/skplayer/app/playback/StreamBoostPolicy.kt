package com.skplayer.app.playback

/** Stream class drives separate VOD and live buffering/reconnect strategies. */
enum class StreamKind { VOD, LIVE, LOCAL }

enum class StreamHealth { HEALTHY, DEGRADED, WEAK }

enum class StreamBoostMode { STANDARD, BOOST, PRO }

enum class CacheLimitStatus {
    APPLIED,
    PARTIAL_EVICTION,
    DEFERRED_ACTIVE,
    FAILED,
}

data class CacheLimitResult(
    val status: CacheLimitStatus,
    val limitMiB: Int,
    val freedBytes: Long = 0L,
    val remainingBytes: Long = 0L,
)

data class BufferWindow(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackBufferMs: Int,
    val afterRebufferMs: Int,
)

data class StreamBoostInputs(
    val enabled: Boolean,
    val premiumActive: Boolean,
    val proExtendedEnabled: Boolean,
    val proDiskCacheEnabled: Boolean,
    val kind: StreamKind,
    val health: StreamHealth,
    val metered: Boolean,
    val batterySaver: Boolean,
    val ramLow: Boolean,
    val storageLow: Boolean,
)

data class StreamBoostPlan(
    val mode: StreamBoostMode,
    val buffer: BufferWindow,
    val cacheAllowed: Boolean,
    val reconnect: Boolean,
    val maxReconnectAttempts: Int,
)

/**
 * Pure StreamBoost decisions. Standard mode always resolves to stock Media3 buffer values and
 * never enables cache or custom reconnect, so free streaming is never degraded.
 */
object StreamBoostPolicy {

    /** Media3 DefaultLoadControl documented defaults (used when StreamBoost is off). */
    val STANDARD_WINDOW = BufferWindow(
        minBufferMs = 50_000,
        maxBufferMs = 50_000,
        playbackBufferMs = 2_500,
        afterRebufferMs = 5_000,
    )

    /** Lowest selectable Pro cache limit (matches StreamBoostPrefs.cacheMiB options: 16/32/64 MiB). */
    const val CACHE_MIN_BYTES: Long = 16L * 1024L * 1024L

    /** Pro cache ceiling (benchmark-tunable in one place). */
    const val CACHE_MAX_BYTES: Long = 64L * 1024L * 1024L

    /** Free-space reserve required before disk cache is allowed. */
    const val CACHE_FREE_RESERVE_BYTES: Long = 512L * 1024L * 1024L

    const val BOOST_MAX_RECONNECT = 4
    const val PRO_MAX_RECONNECT = 6
    const val STANDARD_MAX_RECONNECT = 1

    fun decide(inputs: StreamBoostInputs): StreamBoostPlan {
        if (!inputs.enabled || inputs.kind == StreamKind.LOCAL) {
            return StreamBoostPlan(
                mode = StreamBoostMode.STANDARD,
                buffer = STANDARD_WINDOW,
                cacheAllowed = false,
                reconnect = false,
                maxReconnectAttempts = STANDARD_MAX_RECONNECT,
            )
        }
        val pro = inputs.premiumActive && (inputs.proExtendedEnabled || inputs.proDiskCacheEnabled)
        val mode = if (pro) StreamBoostMode.PRO else StreamBoostMode.BOOST
        val extended = inputs.premiumActive && inputs.proExtendedEnabled
        val window = adaptiveWindow(
            kind = inputs.kind,
            health = inputs.health,
            extended = extended,
            constrained = inputs.metered || inputs.batterySaver,
            ramLow = inputs.ramLow,
        )
        val cacheAllowed = inputs.premiumActive && inputs.proDiskCacheEnabled &&
            inputs.kind == StreamKind.VOD &&
            !inputs.metered && !inputs.batterySaver && !inputs.ramLow && !inputs.storageLow
        val attempts = if (mode == StreamBoostMode.PRO) PRO_MAX_RECONNECT else BOOST_MAX_RECONNECT
        return StreamBoostPlan(
            mode = mode,
            buffer = window,
            cacheAllowed = cacheAllowed,
            reconnect = true,
            maxReconnectAttempts = attempts,
        )
    }

    /**
     * SimpleCache metadata files that must not be deleted by manual eviction while leaving
     * cached span files (`.exo` inside bucket subdirectories `0/`..`9/`) eligible for eviction.
     */
    fun isCacheMetadataFile(fileName: String): Boolean =
        fileName == "uid" || fileName.endsWith(".exi") || fileName.endsWith(".db") ||
            fileName.endsWith(".db-journal") || fileName.endsWith(".db-wal") || fileName.endsWith(".db-shm")

    /**
     * Pure eviction order for the bounded Pro disk cache: oldest non-metadata files first until
     * the directory fits [limitBytes]. Used by the runtime and unit-tested on the JVM.
     */
    fun evictionOrder(files: List<java.io.File>, totalBytes: Long, limitBytes: Long): List<java.io.File> {
        if (totalBytes <= limitBytes) return emptyList()
        var remaining = totalBytes
        val oldestFirst = files
            .filterNot { isCacheMetadataFile(it.name) }
            .sortedWith(compareBy({ it.lastModified() }, { it.absolutePath }))
        val out = ArrayList<java.io.File>()
        for (file in oldestFirst) {
            if (remaining <= limitBytes) break
            out += file
            remaining -= file.length()
        }
        return out
    }

    /**
     * Evicts oldest non-metadata span files under [root] until total size fits within [limitBytes],
     * distinguishing clean success, partial eviction (e.g. locked/undeletable spans leaving size
     * above [limitBytes]), and hard I/O failures.
     */
    fun evictDirectoryToLimit(
        root: java.io.File,
        limitBytes: Long,
        limitMiB: Int,
        deleteFile: (java.io.File) -> Boolean = { it.delete() },
    ): CacheLimitResult {
        if (!root.exists()) {
            return CacheLimitResult(CacheLimitStatus.APPLIED, limitMiB, freedBytes = 0L, remainingBytes = 0L)
        }
        if (!root.isDirectory) {
            return CacheLimitResult(CacheLimitStatus.FAILED, limitMiB)
        }
        val allFiles = runCatching {
            root.walkTopDown().filter { it.isFile }.toList()
        }.getOrElse {
            return CacheLimitResult(CacheLimitStatus.FAILED, limitMiB)
        }
        val total = allFiles.sumOf { it.length() }
        if (total <= limitBytes) {
            return CacheLimitResult(CacheLimitStatus.APPLIED, limitMiB, freedBytes = 0L, remainingBytes = total)
        }
        val evictable = allFiles.filterNot { isCacheMetadataFile(it.name) }
        val doomed = evictionOrder(evictable, total, limitBytes)
        var freed = 0L
        var failedDeletes = 0
        for (file in doomed) {
            val length = file.length()
            if (runCatching { deleteFile(file) }.getOrDefault(false)) {
                freed += length
            } else {
                failedDeletes++
            }
        }
        val remaining = (total - freed).coerceAtLeast(0L)
        val status = when {
            remaining <= limitBytes -> CacheLimitStatus.APPLIED
            freed > 0L -> CacheLimitStatus.PARTIAL_EVICTION
            failedDeletes > 0 || doomed.isEmpty() -> CacheLimitStatus.PARTIAL_EVICTION
            else -> CacheLimitStatus.FAILED
        }
        return CacheLimitResult(status, limitMiB, freedBytes = freed, remainingBytes = remaining)
    }

    /** Formats a user-facing status line distinguishing success, partial eviction, deferral, and failure. */
    fun formatCacheLimitFeedback(result: CacheLimitResult): String = when (result.status) {
        CacheLimitStatus.APPLIED -> if (result.freedBytes > 0L) {
            "Cache limit set to ${result.limitMiB} MiB · evicted ${"%.1f".format(result.freedBytes / 1048576.0)} MiB."
        } else {
            "Cache limit set to ${result.limitMiB} MiB."
        }
        CacheLimitStatus.PARTIAL_EVICTION -> if (result.freedBytes > 0L) {
            "Cache limit set to ${result.limitMiB} MiB · partially evicted ${"%.1f".format(result.freedBytes / 1048576.0)} MiB (${"%.1f".format(result.remainingBytes / 1048576.0)} MiB still in use)."
        } else {
            "Cache limit saved (${result.limitMiB} MiB), but ${"%.1f".format(result.remainingBytes / 1048576.0)} MiB could not be evicted yet."
        }
        CacheLimitStatus.DEFERRED_ACTIVE ->
            "Cache limit saved (${result.limitMiB} MiB). Eviction will run once active streaming stops."
        CacheLimitStatus.FAILED ->
            "Unable to apply ${result.limitMiB} MiB cache limit. Stop streaming and try again."
    }

    private fun adaptiveWindow(
        kind: StreamKind,
        health: StreamHealth,
        extended: Boolean,
        constrained: Boolean,
        ramLow: Boolean,
    ): BufferWindow {
        val base = when (kind) {
            StreamKind.LIVE -> when {
                extended -> when (health) {
                    StreamHealth.HEALTHY -> BufferWindow(10_000, 30_000, 1_500, 2_500)
                    StreamHealth.DEGRADED -> BufferWindow(15_000, 50_000, 2_000, 4_000)
                    StreamHealth.WEAK -> BufferWindow(20_000, 70_000, 2_500, 5_000)
                }
                else -> when (health) {
                    StreamHealth.HEALTHY -> BufferWindow(8_000, 20_000, 1_500, 2_500)
                    StreamHealth.DEGRADED -> BufferWindow(12_000, 35_000, 2_000, 4_000)
                    StreamHealth.WEAK -> BufferWindow(16_000, 50_000, 2_500, 5_000)
                }
            }
            else -> when {
                extended -> when (health) {
                    StreamHealth.HEALTHY -> BufferWindow(30_000, 90_000, 1_500, 3_000)
                    StreamHealth.DEGRADED -> BufferWindow(45_000, 135_000, 2_000, 4_000)
                    StreamHealth.WEAK -> BufferWindow(60_000, 180_000, 2_500, 5_000)
                }
                else -> when (health) {
                    StreamHealth.HEALTHY -> BufferWindow(20_000, 50_000, 1_500, 3_000)
                    StreamHealth.DEGRADED -> BufferWindow(30_000, 75_000, 2_000, 4_000)
                    StreamHealth.WEAK -> BufferWindow(40_000, 100_000, 2_500, 5_000)
                }
            }
        }
        var capped = base
        if (constrained) {
            val cap = if (kind == StreamKind.LIVE) 20_000 else 35_000
            capped = capped.copy(
                minBufferMs = capped.minBufferMs.coerceAtMost(cap / 2),
                maxBufferMs = capped.maxBufferMs.coerceAtMost(cap),
            )
        }
        if (ramLow) {
            capped = capped.copy(
                minBufferMs = capped.minBufferMs.coerceAtMost(20_000),
                maxBufferMs = capped.maxBufferMs.coerceAtMost(40_000),
            )
        }
        if (capped.minBufferMs > capped.maxBufferMs) {
            capped = capped.copy(minBufferMs = capped.maxBufferMs)
        }
        return capped
    }

    /** Classifies connection health from Media3's measured bandwidth + recent rebuffering. */
    fun healthFor(bandwidthBps: Long, rebufferRecent: Boolean, rebuffering: Boolean): StreamHealth {
        if (rebuffering || rebufferRecent) return StreamHealth.WEAK
        if (bandwidthBps <= 0L) return StreamHealth.HEALTHY // not measured yet
        return when {
            bandwidthBps < 700_000L -> StreamHealth.WEAK
            bandwidthBps < 1_800_000L -> StreamHealth.DEGRADED
            else -> StreamHealth.HEALTHY
        }
    }

    /** Bounded exponential backoff with a small deterministic caller-supplied jitter. */
    fun reconnectDelayMs(attempt: Int, jitterMs: Int = 0): Long {
        val base = when (attempt.coerceAtLeast(0)) {
            0 -> 500L
            1 -> 1_500L
            2 -> 3_500L
            else -> 6_000L
        }
        return base + jitterMs.coerceIn(0, 350)
    }
}

/**
 * Playback Rescue decisions: one bounded action per failure, preserving playback position.
 * It never retries permanent failures (404, permission, unsupported container) and never loops.
 */
enum class RescueAction {
    RECONNECT,
    RETRY_SOFTWARE,
    RETRY_AUDIO,
    RETRY_MUTED_AUDIO,
    RETRY_WITHOUT_SUBTITLES,
    GIVE_UP,
}

data class RescueInputs(
    val failure: PlaybackFailure,
    val wasPlaying: Boolean,
    val isNetworkStream: Boolean,
    val streamBoostEnabled: Boolean,
    val premiumActive: Boolean,
    val totalAttempts: Int,
    val networkAttempts: Int,
    val softwareAttempts: Int,
    val audioAttempts: Int,
    val subtitleAttempts: Int,
    val alreadyForcedSoftware: Boolean,
    val hasSubtitleConfig: Boolean,
    /** G28-06: the reconnect budget of the active StreamBoost plan (0 = derive from mode). */
    val maxReconnectAttempts: Int = 0,
)

data class RescueDecision(
    val action: RescueAction,
    val delayMs: Long = 0L,
    val notice: String? = null,
    val finalMessage: String? = null,
)

object PlaybackRescuePolicy {
    const val MAX_TOTAL_ATTEMPTS = 6
    const val PROGRESS_RESET_MS = 3_000L

    fun decide(input: RescueInputs): RescueDecision {
        if (!input.wasPlaying) return giveUp(input)
        if (input.totalAttempts >= MAX_TOTAL_ATTEMPTS) return giveUp(input)
        val f = input.failure
        return when {
            f.retryable && (f.kind == FailureKind.NETWORK || f.kind == FailureKind.OTHER) &&
                input.isNetworkStream -> {
                val maxNet = if (input.maxReconnectAttempts > 0) {
                    input.maxReconnectAttempts
                } else {
                    when {
                        !input.streamBoostEnabled -> StreamBoostPolicy.STANDARD_MAX_RECONNECT
                        input.premiumActive -> StreamBoostPolicy.PRO_MAX_RECONNECT
                        else -> StreamBoostPolicy.BOOST_MAX_RECONNECT
                    }
                }
                if (input.networkAttempts < maxNet) {
                    RescueDecision(
                        action = RescueAction.RECONNECT,
                        delayMs = StreamBoostPolicy.reconnectDelayMs(input.networkAttempts),
                        notice = "Connection lost — reconnecting…",
                    )
                } else {
                    giveUp(input)
                }
            }
            f.kind == FailureKind.DECODER_FAILED || f.kind == FailureKind.DECODER_UNSUPPORTED -> {
                if (f.decoderMayHelp && input.softwareAttempts < 1 && !input.alreadyForcedSoftware) {
                    RescueDecision(
                        action = RescueAction.RETRY_SOFTWARE,
                        notice = "Switching to the software decoder…",
                    )
                } else {
                    giveUp(input)
                }
            }
            f.kind == FailureKind.AUDIO_OUTPUT -> when {
                input.audioAttempts == 0 -> RescueDecision(
                    action = RescueAction.RETRY_AUDIO,
                    notice = "Retrying audio output…",
                )
                input.audioAttempts == 1 -> RescueDecision(
                    action = RescueAction.RETRY_MUTED_AUDIO,
                    notice = "Audio output unavailable — continuing muted",
                )
                else -> giveUp(input)
            }
            (f.kind == FailureKind.MALFORMED || f.kind == FailureKind.CONTAINER_UNSUPPORTED) &&
                input.hasSubtitleConfig && input.subtitleAttempts < 1 -> RescueDecision(
                action = RescueAction.RETRY_WITHOUT_SUBTITLES,
                notice = "Subtitle could not be loaded — continuing without it",
            )
            else -> giveUp(input)
        }
    }

    private fun giveUp(input: RescueInputs): RescueDecision {
        val f = input.failure
        val message = when {
            (f.kind == FailureKind.NETWORK || f.kind == FailureKind.OTHER) &&
                input.isNetworkStream && input.networkAttempts > 0 ->
                "Couldn't reconnect after ${input.networkAttempts} attempt${if (input.networkAttempts == 1) "" else "s"}. " +
                    "Check your connection and press play to retry."
            f.kind == FailureKind.DECODER_FAILED && input.softwareAttempts > 0 ->
                "This device could not decode this video, even with the software decoder."
            f.kind == FailureKind.DECODER_UNSUPPORTED ->
                "This device has no decoder for this video format."
            f.kind == FailureKind.AUDIO_OUTPUT ->
                "This device could not play the audio track. Check the audio output and try again."
            else -> f.message(input.isNetworkStream)
        }
        return RescueDecision(RescueAction.GIVE_UP, finalMessage = message)
    }

    fun noticeForAction(action: RescueAction): String? = when (action) {
        RescueAction.RECONNECT -> "Reconnecting…"
        RescueAction.RETRY_SOFTWARE -> "Switching to the software decoder…"
        RescueAction.RETRY_AUDIO -> "Retrying audio output…"
        RescueAction.RETRY_MUTED_AUDIO -> "Audio offline — continuing muted"
        RescueAction.RETRY_WITHOUT_SUBTITLES -> "Subtitle unavailable — continuing without it"
        RescueAction.GIVE_UP -> null
    }
}
