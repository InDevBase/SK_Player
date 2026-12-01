package com.skplayer.app.data

import java.util.Base64

/**
 * One video identity in a playback session. Deliberately small: the URI is the
 * only thing the player needs to reopen the file, the id keeps history keys
 * stable and the name is shown until the real title is resolved.
 */
data class SessionItem(
    val id: Long,
    val name: String,
    val uri: String,
) {
    companion object {
        /** Pure string extraction so this file has no Android dependency. */
        fun from(video: VideoItem): SessionItem =
            SessionItem(video.id, video.name, video.uri.toString())
    }
}

/**
 * The complete playback session that must survive process termination:
 * current video, queue, queue index, position, playing state, speed and the
 * player settings that change what the user sees (aspect mode, subtitle).
 *
 * Serialisation is line based with Base64 fields, so names may contain any
 * character (separators, quotes, newlines, emoji) without breaking the parse.
 * [decode] is total: malformed, truncated or hostile input yields `null` or a
 * clamped session, never an exception.
 */
data class PlaybackSession(
    val items: List<SessionItem>,
    val index: Int,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val subtitleUri: String? = null,
    val aspectMode: String? = null,
) {
    val current: SessionItem? get() = items.getOrNull(index)

    /**
     * Issue #1: a queue larger than [MAX_ITEMS] used to be encoded in full and
     * then rejected by [decode], so the entire session was lost. Encoding now
     * keeps a bounded window that always contains the current item and reports
     * the index relative to that window.
     */
    private fun windowedQueue(): Pair<List<SessionItem>, Int> {
        if (items.isEmpty()) return emptyList<SessionItem>() to 0
        if (items.size <= MAX_ITEMS) return items to index.coerceIn(0, items.lastIndex)
        val centre = index.coerceIn(0, items.lastIndex)
        val start = (centre - MAX_ITEMS / 2).coerceIn(0, items.size - MAX_ITEMS)
        return items.subList(start, start + MAX_ITEMS).toList() to (centre - start)
    }

    fun encode(): String = buildString {
        val (queue, keptIndex) = windowedQueue()
        append(MAGIC).append('\n')
        append(keptIndex).append('\n')
        append(positionMs.coerceAtLeast(0L)).append('\n')
        append(if (playing) '1' else '0').append('\n')
        append(normaliseSpeed(speed)).append('\n')
        append(encoded(aspectMode)).append('\n')
        append(encoded(subtitleUri)).append('\n')
        append(queue.size).append('\n')
        queue.forEach { item ->
            append(item.id).append('\t')
                .append(encoded(item.name)).append('\t')
                .append(encoded(item.uri)).append('\n')
        }
    }

    companion object {
        const val MAGIC = "SKPS2"
        const val MAX_ITEMS = 500

        /**
         * Upper bound accepted from a *stored* payload. A record written by an
         * older build may declare more than [MAX_ITEMS]; that must clamp, not
         * reject the session. The ceiling only stops a hostile record from
         * claiming an absurd queue length.
         */
        const val MAX_DECLARED_ITEMS = 100_000
        private const val EMPTY = "-"
        private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        private val decoder: Base64.Decoder = Base64.getUrlDecoder()

        fun normaliseSpeed(value: Float): Float = when {
            !value.isFinite() -> 1f
            value < 0.25f -> 0.25f
            value > 2f -> 2f
            else -> value
        }

        private fun encoded(value: String?): String =
            if (value.isNullOrBlank()) EMPTY
            else encoder.encodeToString(value.toByteArray(Charsets.UTF_8))

        private fun decoded(value: String): String? {
            if (value == EMPTY || value.isBlank()) return null
            return runCatching { String(decoder.decode(value), Charsets.UTF_8) }.getOrNull()
        }

        fun decode(raw: String?): PlaybackSession? {
            if (raw.isNullOrBlank()) return null
            val lines = raw.split('\n')
            if (lines.size < 9 || lines[0] != MAGIC) return null

            val index = lines[1].toIntOrNull() ?: return null
            val position = lines[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val playing = lines[3].trim() != "0"
            val speed = normaliseSpeed(lines[4].toFloatOrNull() ?: 1f)
            val aspect = decoded(lines[5])
            val subtitle = decoded(lines[6])
            val declared = lines[7].toIntOrNull() ?: return null
            if (declared <= 0 || declared > MAX_DECLARED_ITEMS) return null

            val items = lines.drop(8)
                .filter { it.isNotBlank() }
                .take(MAX_ITEMS)
                .mapNotNull(::decodeItem)
            if (items.isEmpty()) return null

            return PlaybackSession(
                items = items,
                index = index.coerceIn(0, items.lastIndex),
                positionMs = position,
                playing = playing,
                speed = speed,
                subtitleUri = subtitle,
                aspectMode = aspect,
            )
        }

        private fun decodeItem(line: String): SessionItem? {
            val parts = line.split('\t')
            if (parts.size < 3) return null
            val id = parts[0].toLongOrNull() ?: return null
            val name = decoded(parts[1])?.takeIf { it.isNotBlank() } ?: "Video"
            val uri = decoded(parts[2])?.takeIf { it.isNotBlank() } ?: return null
            // A hostile or corrupted record must not produce a "URI" that the
            // player would then try to open.
            if (!uriSchemePattern.matches(uri)) return null
            return SessionItem(id, name, uri)
        }

        private val uriSchemePattern = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:[^\\s]*$")
    }
}

/**
 * Compact snapshot of the *volatile* part of a session, written to the saved
 * instance state.
 *
 * The queue itself lives in the durable [SessionStore] record, so the Bundle
 * payload stays a few hundred bytes even for a 500-item queue. Putting the whole
 * encoded session into the Bundle risked `TransactionTooLargeException` on a
 * large library, and the Bundle is the wrong place for a long-lived record.
 *
 * Decoding is total: a hostile, truncated or older payload yields `null`.
 */
data class SessionSummary(
    val index: Int,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val aspectMode: String? = null,
    val subtitleUri: String? = null,
) {
    fun encode(): String = buildString {
        append(MAGIC).append('|')
        append(index).append('|')
        append(positionMs.coerceAtLeast(0L)).append('|')
        append(if (playing) '1' else '0').append('|')
        append(PlaybackSession.normaliseSpeed(speed)).append('|')
        append(encoded(aspectMode)).append('|')
        append(encoded(subtitleUri))
    }

    companion object {
        /** Versioned separately from [PlaybackSession.MAGIC]. */
        const val MAGIC = "SKS1"
        private const val EMPTY = "-"
        private const val FIELDS = 7
        private val encoder: java.util.Base64.Encoder =
            java.util.Base64.getUrlEncoder().withoutPadding()
        private val decoder: java.util.Base64.Decoder = java.util.Base64.getUrlDecoder()

        fun from(session: PlaybackSession): SessionSummary = SessionSummary(
            index = session.index,
            positionMs = session.positionMs,
            playing = session.playing,
            speed = session.speed,
            aspectMode = session.aspectMode,
            subtitleUri = session.subtitleUri,
        )

        private fun encoded(value: String?): String =
            if (value.isNullOrBlank()) EMPTY
            else encoder.encodeToString(value.toByteArray(Charsets.UTF_8))

        private fun decoded(value: String): String? {
            if (value == EMPTY || value.isBlank()) return null
            return runCatching { String(decoder.decode(value), Charsets.UTF_8) }.getOrNull()
        }

        fun decode(raw: String?): SessionSummary? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split('|')
            if (parts.size != FIELDS || parts[0] != MAGIC) return null
            val index = parts[1].toIntOrNull() ?: return null
            val position = parts[2].toLongOrNull()?.coerceAtLeast(0L) ?: return null
            val playing = when (parts[3].trim().lowercase()) {
                "1", "true", "yes" -> true
                "0", "false", "no" -> false
                else -> return null
            }
            val speed = PlaybackSession.normaliseSpeed(parts[4].toFloatOrNull() ?: return null)
            // A non-empty field that is not valid Base64 makes the whole
            // payload untrustworthy: reject it instead of silently dropping it.
            val aspect = if (parts[5].isBlank() || parts[5] == EMPTY) null
            else decoded(parts[5]) ?: return null
            val subtitle = if (parts[6].isBlank() || parts[6] == EMPTY) null
            else decoded(parts[6]) ?: return null
            return SessionSummary(
                index = index.coerceAtLeast(0),
                positionMs = position,
                playing = playing,
                speed = speed,
                aspectMode = aspect?.takeIf { it.isNotBlank() },
                subtitleUri = subtitle?.takeIf { it.isNotBlank() },
            )
        }

        /**
         * Combines the fresher Bundle snapshot with the durable queue record.
         * The summary wins on position/playing/speed/settings (it is written
         * after the last checkpoint), the durable record supplies the queue.
         * The index is clamped to whatever queue survives.
         */
        fun merge(summary: SessionSummary?, durable: PlaybackSession?): PlaybackSession? {
            if (durable == null || durable.items.isEmpty()) return null
            if (summary == null) return durable
            return durable.copy(
                index = summary.index.coerceIn(0, durable.items.lastIndex),
                positionMs = summary.positionMs,
                playing = summary.playing,
                speed = PlaybackSession.normaliseSpeed(summary.speed),
                aspectMode = summary.aspectMode ?: durable.aspectMode,
                subtitleUri = summary.subtitleUri ?: durable.subtitleUri,
            )
        }
    }
}

enum class ItemAvailability { AVAILABLE, MISSING, PERMISSION_DENIED, STORAGE_UNAVAILABLE }

enum class RestoreStatus {
    /** The session is usable; position/speed/playing state are restored. */
    RESTORED,

    /** The current video vanished, but another queue item is playable. */
    CURRENT_UNAVAILABLE,

    /** Nothing in the session can be opened. */
    NOTHING_AVAILABLE,
}

/**
 * Result of validating a stored session against the media that still exists.
 * [reason] explains a failure without ever containing a URI.
 */
data class RestorePlan(
    val session: PlaybackSession?,
    val status: RestoreStatus,
    val droppedCount: Int = 0,
    val reason: ItemAvailability? = null,
) {
    /** User-facing text, never built from a URI. */
    fun message(): String? = when {
        status == RestoreStatus.NOTHING_AVAILABLE -> when (reason) {
            ItemAvailability.PERMISSION_DENIED ->
                "Storage access is required to restore your last video"
            ItemAvailability.STORAGE_UNAVAILABLE ->
                "Your last video could not be read because storage is unavailable"
            else -> "Your last video is no longer available"
        }
        status == RestoreStatus.CURRENT_UNAVAILABLE ->
            "Your last video is no longer available, resuming the next one"
        droppedCount > 0 -> "Some videos in the queue are no longer available"
        else -> null
    }
}

/**
 * Pure restore policy: given what the device reports for each URI, decide what
 * can be reopened and which item becomes current. No Android APIs, so every
 * branch is unit tested.
 */
object SessionRestore {

    /**
     * Audit issue #3: a probe that found nothing may only delete the stored
     * record when that record is still exactly the payload that was probed. A
     * session written while the probe was running belongs to the video the user
     * has just opened and must survive.
     */
    fun mayClearStored(probed: PlaybackSession?, current: PlaybackSession?): Boolean {
        if (probed == null || current == null) return false
        // Exact value equality: two sessions that differ in any field — even one
        // outside the serialised queue window — are different records.
        return probed == current
    }

    fun plan(
        session: PlaybackSession?,
        probe: (String) -> ItemAvailability,
    ): RestorePlan {
        if (session == null || session.items.isEmpty()) {
            return RestorePlan(null, RestoreStatus.NOTHING_AVAILABLE)
        }
        val availability = session.items.map { item ->
            val result = runCatching { probe(item.uri) }.getOrDefault(ItemAvailability.MISSING)
            item to result
        }
        val kept = availability.filter { it.second == ItemAvailability.AVAILABLE }.map { it.first }
        val currentResult = availability.getOrNull(session.index)?.second
            ?: availability.first().second
        val dropped = session.items.size - kept.size

        if (kept.isEmpty()) {
            return RestorePlan(
                session = null,
                status = RestoreStatus.NOTHING_AVAILABLE,
                droppedCount = dropped,
                reason = currentResult,
            )
        }

        val currentKept = session.current != null && kept.contains(session.current)
        if (currentKept) {
            val newIndex = kept.indexOfFirst { it.uri == session.current!!.uri }
            return RestorePlan(
                session = session.copy(items = kept, index = newIndex),
                status = RestoreStatus.RESTORED,
                droppedCount = dropped,
                reason = currentResult,
            )
        }

        // The current video is gone: open the nearest surviving queue item,
        // paused at the start, instead of dropping the user into the library.
        val survivorsAfter = kept.map { candidate ->
            session.items.indexOf(candidate)
        }
        val targetPosition = survivorsAfter.indexOfFirst { it >= session.index }
        val target = if (targetPosition >= 0) targetPosition else kept.lastIndex
        return RestorePlan(
            session = session.copy(
                items = kept,
                index = target,
                positionMs = 0L,
                playing = false,
            ),
            status = RestoreStatus.CURRENT_UNAVAILABLE,
            droppedCount = dropped,
            reason = currentResult,
        )
    }
}


