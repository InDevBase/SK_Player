package com.skplayer.app

import com.skplayer.app.data.PlaybackSession
import com.skplayer.app.data.SessionItem
import com.skplayer.app.data.SessionSink
import com.skplayer.app.data.SessionWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

/**
 * Audit issue #6: session serialisation moved off the UI thread, with a
 * latest-write-wins ordering policy. These tests use the production class with a
 * recording sink and a controllable executor.
 */
class SessionWriterTest {

    private class RecordingSink : SessionSink {
        val writes = mutableListOf<String?>()
        override fun store(encoded: String?) {
            writes.add(encoded)
        }
    }

    /** Collects tasks so a test decides when they run. */
    private class ManualExecutor : Executor {
        val tasks = mutableListOf<Runnable>()
        override fun execute(command: Runnable) {
            tasks.add(command)
        }
        fun runAll() {
            while (tasks.isNotEmpty()) tasks.removeAt(0).run()
        }
    }

    private fun session(position: Long) = PlaybackSession(
        items = listOf(SessionItem(1L, "a", "content://media/external/video/media/1")),
        index = 0,
        positionMs = position,
        playing = true,
        speed = 1f,
    )

    @Test
    fun scheduledWriteRunsOnTheWriterThreadAndStoresTheEncodedRecord() {
        val sink = RecordingSink()
        val executor = ManualExecutor()
        val writer = SessionWriter(sink, executor)

        writer.schedule(session(4_000L))
        assertTrue("nothing may be written before the task runs", sink.writes.isEmpty())

        executor.runAll()
        assertEquals(1, sink.writes.size)
        assertEquals(4_000L, PlaybackSession.decode(sink.writes.single())?.positionMs)
    }

    @Test
    fun aSupersededQueuedWriteIsSkipped() {
        val sink = RecordingSink()
        val executor = ManualExecutor()
        val writer = SessionWriter(sink, executor)

        writer.schedule(session(1_000L))
        writer.schedule(session(2_000L))
        writer.schedule(session(3_000L))
        executor.runAll()

        // Only the newest state reaches the sink.
        assertEquals(1, sink.writes.size)
        assertEquals(3_000L, PlaybackSession.decode(sink.writes.single())?.positionMs)
    }

    @Test
    fun aSynchronousFlushWinsOverAnOlderQueuedWrite() {
        val sink = RecordingSink()
        val executor = ManualExecutor()
        val writer = SessionWriter(sink, executor)

        writer.schedule(session(1_000L))   // queued, e.g. a 5 s checkpoint
        writer.scheduleNow(session(9_000L)) // onStop, process may die

        assertEquals(1, sink.writes.size)
        assertEquals(9_000L, PlaybackSession.decode(sink.writes.single())?.positionMs)

        // The stale queued task must not resurrect the old position.
        executor.runAll()
        assertEquals(1, sink.writes.size)
        assertEquals(9_000L, PlaybackSession.decode(sink.writes.single())?.positionMs)
    }

    @Test
    fun asyncNowBumpsGenerationSynchronouslyAndStillWins() {
        val sink = RecordingSink()
        val executor = ManualExecutor()
        val writer = SessionWriter(sink, executor)

        writer.schedule(session(1_000L))       // older queued checkpoint
        writer.scheduleNowAsync(session(9_000L)) // lifecycle stop/save, off-main encode
        assertTrue("encode must be off the calling thread", sink.writes.isEmpty())

        executor.runAll()
        assertEquals(1, sink.writes.size)
        assertEquals(9_000L, PlaybackSession.decode(sink.writes.single())?.positionMs)
    }

    @Test
    fun clearRemovesTheRecordAndCancelsAQueuedWrite() {
        val sink = RecordingSink()
        val executor = ManualExecutor()
        val writer = SessionWriter(sink, executor)

        writer.schedule(session(5_000L))
        writer.clear()
        executor.runAll()

        // A null record is written once (generation of the clear), the queued
        // write is skipped.
        assertEquals(listOf<String?>(null), sink.writes)
        assertNull(sink.writes.last())
    }

    @Test
    fun everyWriteCarriesTheNewestStateAfterManyCheckpoints() {
        val sink = RecordingSink()
        val executor = ManualExecutor()
        val writer = SessionWriter(sink, executor)

        repeat(50) { index -> writer.schedule(session(index * 1_000L)) }
        executor.runAll()
        assertEquals(1, sink.writes.size)
        assertEquals(49_000L, PlaybackSession.decode(sink.writes.single())?.positionMs)
    }

    @Test
    fun writeReportsWhetherItReachedTheSink() {
        val sink = RecordingSink()
        val writer = SessionWriter(sink, ManualExecutor())

        writer.scheduleNow(session(1_000L))          // generation 1, written
        assertTrue(writer.write(1L, session(2_000L))) // still the current generation
        // A late task from an older generation is refused.
        assertFalse(writer.write(0L, session(3_000L)))
        assertEquals(2, sink.writes.size)
        assertEquals(2_000L, PlaybackSession.decode(sink.writes.last())?.positionMs)
    }
}
