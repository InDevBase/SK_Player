package com.skplayer.app.playback

import java.net.URLDecoder
import java.net.URLEncoder

/** One queued video. [title] is a display name, never a raw URI. */
data class QueueItem(
    val uri: String,
    val title: String,
    val subtitleUri: String? = null,
    val subtitleMime: String? = null,
)

/**
 * Persistent playlist queue (P3 queue milestone).
 *
 * Pure and unit tested, so reorder/shuffle/repeat/next-previous behave identically in
 * the player, the library and the service — they all drive the same
 * [PlaybackQueueManager], which applies this state to the one engine.
 *
 * Rules that are easy to get wrong and therefore tested:
 * - Removing an item **before** the current index shifts the index down, removing the
 *   current item selects the item that took its place (or the previous one at the end).
 * - Repeat-one still advances the *index* for the queue listing but the player loops
 *   the item; [next] therefore reports whether playback should restart.
 * - Shuffle does not reorder the list; it only marks the state, and the player's own
 *   shuffle mode (Media3) performs the ordering, so "reorder" and "shuffle" never fight.
 */
data class QueueState(
    val items: List<QueueItem> = emptyList(),
    val index: Int = 0,
    val shuffle: Boolean = false,
    /**
     * The engine's own repeat mode, unchanged: `Player.REPEAT_MODE_OFF` (0),
     * `REPEAT_MODE_ONE` (1), `REPEAT_MODE_ALL` (2). Using Media3's numbering here
     * removes the translation layer that previously made "repeat all" behave like
     * "repeat one" (audit finding).
     */
    val repeat: Int = 0,
) {
    val current: QueueItem? get() = items.getOrNull(index)
    val size: Int get() = items.size
    val hasNext: Boolean
        get() = items.isNotEmpty() &&
            (repeat == PlaylistQueuePolicy.REPEAT_ALL ||
                repeat == PlaylistQueuePolicy.REPEAT_ONE ||
                index < items.lastIndex)
    val hasPrevious: Boolean
        get() = items.isNotEmpty() &&
            (repeat == PlaylistQueuePolicy.REPEAT_ALL ||
                repeat == PlaylistQueuePolicy.REPEAT_ONE ||
                index > 0)
}

object PlaylistQueuePolicy {

    fun add(state: QueueState, item: QueueItem, playNext: Boolean = false): QueueState {
        if (state.items.any { it.uri == item.uri }) return state
        val insertAt = if (playNext && state.items.isNotEmpty()) {
            (state.index + 1).coerceAtMost(state.items.size)
        } else {
            state.items.size
        }
        val items = state.items.toMutableList().apply { add(insertAt, item) }
        val index = if (playNext && insertAt <= state.index) state.index + 1 else state.index
        return state.copy(items = items, index = index.coerceIn(0, items.lastIndex))
    }

    fun remove(state: QueueState, at: Int): QueueState {
        if (at !in state.items.indices) return state
        val items = state.items.toMutableList().apply { removeAt(at) }
        if (items.isEmpty()) return state.copy(items = emptyList(), index = 0)
        val index = when {
            at < state.index -> state.index - 1
            at == state.index -> state.index.coerceAtMost(items.lastIndex)
            else -> state.index
        }
        return state.copy(items = items, index = index.coerceIn(0, items.lastIndex))
    }

    fun move(state: QueueState, from: Int, to: Int): QueueState {
        if (from !in state.items.indices || to !in state.items.indices || from == to) return state
        val items = state.items.toMutableList()
        val moved = items.removeAt(from)
        items.add(to, moved)
        // Keep pointing at the same track, wherever it landed.
        val index = when {
            state.index == from -> to
            from < state.index && to >= state.index -> state.index - 1
            from > state.index && to <= state.index -> state.index + 1
            else -> state.index
        }
        return state.copy(items = items, index = index.coerceIn(0, items.lastIndex))
    }

    /** Media3 repeat constants, mirrored here so the policy stays Android-free. */
    const val REPEAT_OFF = 0
    const val REPEAT_ONE = 1
    const val REPEAT_ALL = 2

    fun next(state: QueueState): QueueState = when {
        state.items.isEmpty() -> state
        state.repeat == REPEAT_ONE -> state
        state.index < state.items.lastIndex -> state.copy(index = state.index + 1)
        state.repeat == REPEAT_ALL -> state.copy(index = 0)
        else -> state
    }

    fun previous(state: QueueState): QueueState = when {
        state.items.isEmpty() -> state
        state.repeat == REPEAT_ONE -> state
        state.index > 0 -> state.copy(index = state.index - 1)
        state.repeat == REPEAT_ALL -> state.copy(index = state.items.lastIndex)
        else -> state
    }

    fun select(state: QueueState, index: Int): QueueState =
        if (index in state.items.indices) state.copy(index = index) else state

    fun setShuffle(state: QueueState, shuffle: Boolean): QueueState = state.copy(shuffle = shuffle)

    fun setRepeat(state: QueueState, repeat: Int): QueueState =
        state.copy(repeat = repeat.coerceIn(REPEAT_OFF, REPEAT_ALL))

    /** Replaces the queue wholesale (e.g. opening a folder). */
    fun setAll(
        items: List<QueueItem>,
        index: Int,
        shuffle: Boolean = false,
        repeat: Int = 0,
    ): QueueState {
        // Deduplicate before clamping: clamping against the original size would leave
        // an index past the end of the deduplicated list.
        val unique = items.distinctBy { it.uri }
        val safeIndex = if (unique.isEmpty()) 0 else index.coerceIn(0, unique.lastIndex)
        return QueueState(unique, safeIndex, shuffle, repeat)
    }

    // ---- persistence -----------------------------------------------------

    private const val FIELD = "\u001F"
    private const val ITEM = "\u001E"
    private const val VERSION = "q1"

    fun encode(state: QueueState): String {
        val items = state.items.joinToString(ITEM) { item ->
            listOf(
                item.uri,
                item.title,
                item.subtitleUri ?: "",
                item.subtitleMime ?: "",
            ).joinToString(FIELD) { URLEncoder.encode(it, "UTF-8") }
        }
        return listOf(VERSION, state.index.toString(), state.shuffle.toString(), state.repeat.toString(), items)
            .joinToString(FIELD)
    }

    /** Malformed or foreign data decodes to an empty queue instead of throwing. */
    fun decode(raw: String?): QueueState {
        if (raw.isNullOrBlank()) return QueueState()
        return runCatching {
            val head = raw.split(FIELD, limit = 5)
            if (head.size < 5 || head[0] != VERSION) return QueueState()
            val index = head[1].toIntOrNull() ?: return QueueState()
            val shuffle = head[2].toBooleanStrictOrNull() ?: false
            val repeat = (head[3].toIntOrNull() ?: 0).coerceIn(0, 2)
            val items = if (head[4].isBlank()) {
                emptyList()
            } else {
                head[4].split(ITEM).mapNotNull { encoded ->
                    val parts = encoded.split(FIELD)
                    if (parts.size < 3) return@mapNotNull null
                    val uri = URLDecoder.decode(parts[0], "UTF-8")
                    if (uri.isBlank()) return@mapNotNull null
                    QueueItem(
                        uri = uri,
                        title = URLDecoder.decode(parts[1], "UTF-8"),
                        subtitleUri = URLDecoder.decode(parts[2], "UTF-8").takeIf { it.isNotBlank() },
                        subtitleMime = parts.getOrNull(3)
                            ?.let { URLDecoder.decode(it, "UTF-8") }
                            ?.takeIf { it.isNotBlank() },
                    )
                }
            }
            setAll(items, index, shuffle, repeat)
        }.getOrDefault(QueueState())
    }
}
