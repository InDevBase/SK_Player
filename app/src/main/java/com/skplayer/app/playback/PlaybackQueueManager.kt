package com.skplayer.app.playback

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.core.content.edit

/**
 * Applies the persistent queue to the single engine (P3 queue milestone).
 *
 * Shared by the player, the library and the service: they all reach it through
 * `PlaybackEngineHolder.queue`, so there is exactly one queue for one player. The
 * player's own modes are used for the parts Media3 already implements
 * (`shuffleModeEnabled`, `repeatMode`, `seekToNext/Previous`), and Media3's queue
 * (`setMediaItems`, `moveMediaItem`) is what actually holds the items — no parallel
 * item list is played.
 *
 * Persistence is debounced: the queue is written on every structural change, and one
 * last time on release, so a process death keeps the order the user left.
 */
@UnstableApi
class PlaybackQueueManager(
    context: Context,
    private val player: Player,
    /** False for isolated demo/preview sessions so they never read or overwrite the real queue. */
    private val persistQueue: Boolean = true,
) {

    private val store = QueueStore(context.applicationContext)

    var state: QueueState = if (persistQueue) store.load() else QueueState()
        private set

    init {
        // Mirror the engine's own mode changes so the persisted queue never lies.
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (state.shuffle != shuffleModeEnabled) {
                    state = state.copy(shuffle = shuffleModeEnabled)
                    persist()
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                if (state.repeat != repeatMode) {
                    state = state.copy(repeat = repeatMode)
                    persist()
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                if (index in state.items.indices && index != state.index) {
                    state = state.copy(index = index)
                    persist()
                }
            }
        })
    }

    /** Restores the persisted queue into the engine without starting playback. */
    fun restoreIntoPlayer() {
        if (state.items.isEmpty() || player.mediaItemCount > 0) return
        player.setMediaItems(
            state.items.map { MediaItems.of(it.uri, it.subtitleUri, it.title, it.subtitleMime) },
            state.index.coerceIn(0, state.items.lastIndex),
            0L,
        )
        player.playWhenReady = false
        player.shuffleModeEnabled = state.shuffle
        player.repeatMode = state.repeat
    }

    /** Replaces the queue, e.g. when a folder is opened. */
    fun setAll(items: List<QueueItem>, index: Int, startPositionMs: Long = 0L) {
        state = PlaylistQueuePolicy.setAll(items, index, state.shuffle, state.repeat)
        if (state.items.isEmpty()) {
            player.clearMediaItems()
        } else {
            player.setMediaItems(
                state.items.map { MediaItems.of(it.uri, it.subtitleUri, it.title, it.subtitleMime) },
                state.index,
                startPositionMs.coerceAtLeast(0L),
            )
        }
        player.shuffleModeEnabled = state.shuffle
        player.repeatMode = state.repeat
        persist()
    }

    /**
     * Plays queue item [index], keeping the engine timeline equal to the queue.
     *
     * Audit: the player used to load a single item directly, which left a one-item
     * engine timeline behind a multi-item queue — next/previous then acted on the
     * wrong list. Every load now goes through here when the item is queued.
     */
    fun playAt(index: Int, startPositionMs: Long = 0L) {
        if (index !in state.items.indices) return
        state = PlaylistQueuePolicy.select(state, index)
        if (player.mediaItemCount == state.items.size) {
            player.seekTo(index, startPositionMs.coerceAtLeast(0L))
        } else {
            player.setMediaItems(
                state.items.map { MediaItems.of(it.uri, it.subtitleUri, it.title, it.subtitleMime) },
                index,
                startPositionMs.coerceAtLeast(0L),
            )
            player.prepare()
        }
        player.shuffleModeEnabled = state.shuffle
        player.repeatMode = state.repeat
        persist()
    }

    /** Index of [uri] in the queue, or -1. */
    fun indexOf(uri: String): Int = state.items.indexOfFirst { it.uri == uri }

    fun add(item: QueueItem, playNext: Boolean = false) {
        val before = state
        state = PlaylistQueuePolicy.add(state, item, playNext)
        if (state === before || state.items.size == before.items.size) return
        val at = if (playNext) (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount) else player.mediaItemCount
        runCatching { player.addMediaItem(at, MediaItems.of(item.uri, item.subtitleUri, item.title, item.subtitleMime)) }
        persist()
    }

    fun removeAt(index: Int) {
        if (index !in state.items.indices) return
        val wasCurrent = index == state.index
        val wasPlaying = runCatching { player.isPlaying }.getOrDefault(false)
        state = PlaylistQueuePolicy.remove(state, index)
        runCatching { player.removeMediaItem(index) }
        // Removing the item that is playing must not leave a stopped player behind while the queue
        // says the next item is current. Media3 removes the item without starting its replacement,
        // so playback is handed over explicitly when it was running.
        if (wasCurrent && state.items.isNotEmpty()) {
            runCatching {
                player.seekTo(state.index, 0L)
                if (wasPlaying) player.play()
            }
        }
        persist()
    }

    /** Reorder: applies to both the model and the engine so playback order follows. */
    fun move(from: Int, to: Int) {
        if (from == to) return
        state = PlaylistQueuePolicy.move(state, from, to)
        runCatching { player.moveMediaItem(from, to) }
        persist()
    }

    fun setShuffle(enabled: Boolean) {
        state = PlaylistQueuePolicy.setShuffle(state, enabled)
        player.shuffleModeEnabled = enabled
        persist()
    }

    fun setRepeat(mode: Int) {
        state = PlaylistQueuePolicy.setRepeat(state, mode)
        player.repeatMode = state.repeat
        persist()
    }

    /**
     * Next/previous honour the queue policy and the engine's own order.
     *
     * The engine is the single writer of the current index (see [QueueIndexPolicy]): the model is
     * read back from it after the move. The previous version also ran `PlaylistQueuePolicy.next`,
     * which advanced the durable index a second time on top of the transition the engine had just
     * reported - one tap of Next left the saved queue pointing at the item after the one playing.
     */
    fun next() = skip(forward = true)

    fun previous() = skip(forward = false)

    private fun skip(forward: Boolean) {
        val index = player.currentMediaItemIndex
        val size = state.items.size
        val canMove = QueueIndexPolicy.canMove(
            repeat = state.repeat,
            index = index,
            size = size,
            hasNextItem = player.hasNextMediaItem(),
            hasPreviousItem = player.hasPreviousMediaItem(),
            forward = forward,
        )
        if (!canMove) return
        val moved = runCatching {
            when {
                forward && player.hasNextMediaItem() -> player.seekToNextMediaItem()
                !forward && player.hasPreviousMediaItem() -> player.seekToPreviousMediaItem()
                else -> player.seekTo(if (forward) 0 else player.mediaItemCount - 1, 0L)
            }
            true
        }.getOrDefault(false)
        if (!moved) return
        // Idempotent: if Media3 already reported the transition, this is a no-op; if it has not
        // dispatched yet, this is what keeps the model equal to what is playing.
        val after = QueueIndexPolicy.afterMove(state, player.currentMediaItemIndex)
        if (after != state) {
            state = after
            persist()
        }
    }

    fun saveNow() = persist()

    private fun persist() {
        if (!persistQueue) return
        store.save(state)
    }
}

/** Persists the queue text. One key, no media identifiers in the key itself. */
class QueueStore(private val context: Context) {

    fun load(): QueueState = PlaylistQueuePolicy.decode(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null),
    )

    fun save(state: QueueState) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY, PlaylistQueuePolicy.encode(state))
        }
    }

    private companion object {
        const val PREFS = "sk_player_queue"
        const val KEY = "queue"
    }
}
