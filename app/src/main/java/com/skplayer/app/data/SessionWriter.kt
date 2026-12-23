package com.skplayer.app.data

import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** Destination of a serialised session. Extracted so the ordering policy is testable. */
fun interface SessionSink {
    /** `null` means "remove the record". */
    fun store(encoded: String?)
}

/**
 * Session persistence off the UI thread with latest-write-wins coalescing
 * (audit issue #6).
 *
 * The expensive part of a checkpoint is the serialisation itself: Base64 of
 * every queue name and URI plus the string build. It used to run on the main
 * thread every 5 s while the video played. It now runs on [executor].
 *
 * Every call takes a generation number. A write is performed only when its
 * generation is still the newest, so:
 * - a queued write for an older state never overwrites a fresher record,
 * - a synchronous flush ([scheduleNow], used by `onStop` and
 *   `onSaveInstanceState` where the process may die) always wins,
 * - [clear] cancels any queued write instead of being resurrected by one.
 *
 * The thread that calls this class only hands over an immutable
 * [PlaybackSession]; everything else happens on the writer thread.
 */
class SessionWriter(
    private val sink: SessionSink,
    private val executor: Executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sk-session-writer").apply { isDaemon = true }
    },
) {

    private val generation = AtomicLong()

    /** Guards "check the generation, then store" so a sync flush cannot be overtaken. */
    private val storeLock = Any()

    /** Encode and write on the writer thread. */
    fun schedule(session: PlaybackSession?) {
        val gen = generation.incrementAndGet()
        executor.execute { write(gen, session) }
    }

    /** Encode and write on the calling thread, still respecting the ordering rule. */
    fun scheduleNow(session: PlaybackSession?) {
        val gen = generation.incrementAndGet()
        write(gen, session)
    }

    /**
     * Bumps the generation synchronously (so older queued writes are invalidated) then encodes and
     * writes on the writer thread. Used by lifecycle stop/save checkpoints so the UI thread never
     * Base64-encodes a long queue while the system is measuring it; latest-write-wins still holds.
     */
    fun scheduleNowAsync(session: PlaybackSession?) {
        val gen = generation.incrementAndGet()
        executor.execute { write(gen, session) }
    }

    /** Removes the record and cancels any write that is still queued. */
    fun clear() = scheduleNow(null)

    /**
     * @return true when this call actually reached the sink (it was still the
     *   newest generation), false when a later state superseded it.
     */
    internal fun write(generation: Long, session: PlaybackSession?): Boolean {
        // Serialisation stays outside the lock: it is the expensive part and a
        // fresh generation arriving during it simply wins afterwards.
        val encoded = session?.encode()
        synchronized(storeLock) {
            if (generation != this.generation.get()) return false
            sink.store(encoded)
            return true
        }
    }
}
