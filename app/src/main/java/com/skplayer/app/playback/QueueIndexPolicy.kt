package com.skplayer.app.playback

/**
 * Who owns the queue's current index (audit 4.1, session 32).
 *
 * The engine is the only writer of the *value*: [androidx.media3.common.Player.currentMediaItemIndex]
 * after a skip. The persisted model follows it. Before this policy existed, `next()` and
 * `previous()` in [PlaybackQueueManager] did two things in a row:
 *
 * 1. `player.seekToNextMediaItem()` — Media3 dispatches `onMediaItemTransition` on the app thread
 *    inside that call, and the manager's own listener copied the new index into the model and
 *    persisted it;
 * 2. `PlaylistQueuePolicy.next(state)` — which advanced the model *again*.
 *
 * Pressing Next once therefore left the durable record pointing one item past what was playing, so
 * a restart, a process death or the service reopening the queue restored the wrong track. The
 * increment is gone; the model is read back from the engine after the move, which is idempotent
 * and correct whether Media3 dispatches the transition synchronously or a frame later.
 */
object QueueIndexPolicy {

    /**
     * The model after the engine moved. [engineIndex] is authoritative; an index the queue does not
     * own (a stale engine timeline, a live stream with no items) leaves the model untouched.
     */
    fun afterMove(state: QueueState, engineIndex: Int): QueueState =
        if (engineIndex in state.items.indices && engineIndex != state.index) {
            state.copy(index = engineIndex)
        } else {
            state
        }

    /**
     * Whether a skip can move at all. `REPEAT_MODE_ONE` deliberately keeps the same item, and a
     * single-item queue has nowhere to go, so the caller must not claim a move it did not make.
     */
    fun canMove(repeat: Int, index: Int, size: Int, hasNextItem: Boolean, hasPreviousItem: Boolean, forward: Boolean): Boolean {
        if (size <= 0 || index !in 0 until size) return false
        if (forward) {
            return hasNextItem || (repeat == PlaylistQueuePolicy.REPEAT_ALL && size > 1)
        }
        return hasPreviousItem || (repeat == PlaylistQueuePolicy.REPEAT_ALL && size > 1)
    }

    /**
     * The queue index that owns playback after item [removedAt] is deleted.
     *
     * Removing the *current* item hands playback to the item that took its place, and the end of
     * the list falls back to the new last item. `-1` means the queue is empty and nothing plays.
     */
    fun indexAfterRemoval(index: Int, removedAt: Int, newSize: Int): Int {
        if (newSize <= 0) return -1
        return when {
            removedAt < index -> (index - 1).coerceIn(0, newSize - 1)
            removedAt == index -> index.coerceIn(0, newSize - 1)
            else -> index.coerceIn(0, newSize - 1)
        }
    }
}
