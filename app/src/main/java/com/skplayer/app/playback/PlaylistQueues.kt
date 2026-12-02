package com.skplayer.app.playback

import android.content.Context

/**
 * Helper for writing the persistent queue without owning an engine.
 *
 * The library uses it when a folder is opened, so the order the user sees becomes the
 * queue the player, the library and the service all act on (P3 queue milestone).
 */
object PlaylistQueues {

    /** Replaces the stored queue with [items] and selects [index]. */
    fun replace(context: Context, items: List<QueueItem>, index: Int) {
        val store = QueueStore(context.applicationContext)
        val current = store.load()
        store.save(
            PlaylistQueuePolicy.setAll(
                items = items,
                index = index,
                shuffle = current.shuffle,
                repeat = current.repeat,
            ),
        )
    }

    /** The item the queue points at, or null when the queue is empty. */
    fun current(context: Context): QueueItem? = QueueStore(context.applicationContext).load().current

    fun addNext(context: Context, item: QueueItem) {
        val store = QueueStore(context.applicationContext)
        store.save(PlaylistQueuePolicy.add(store.load(), item, playNext = true))
    }
}
