package com.skplayer.app

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.skplayer.app.playback.MediaItems
import com.skplayer.app.playback.PlaylistQueuePolicy
import com.skplayer.app.playback.QueueItem
import com.skplayer.app.playback.QueueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * First real on-device tests for SK Player 4.0.
 *
 * These run on an emulator/device (`connectedDebugAndroidTest`) and cover the parts
 * that a JVM test cannot: real `SharedPreferences` persistence, the real
 * `MediaItem`/`MediaMetadata` built for the notification, and the queue store used by
 * the player, the library and the service.
 *
 * They are deliberately small and hermetic (no playback, no network), so they can run
 * on every CI emulator run and give the instrumentation job something real to verify.
 */
@RunWith(AndroidJUnit4::class)
class QueuePersistenceInstrumentedTest {

    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theQueueSurvivesARealPreferenceRoundTrip() {
        val store = QueueStore(context)
        val original = PlaylistQueuePolicy.setAll(
            items = listOf(
                QueueItem("content://media/external/video/media/1", "First"),
                QueueItem("https://example.com/v.mp4?token=abc", "Second"),
            ),
            index = 1,
            shuffle = true,
            repeat = 2,
        )
        store.save(original)
        val restored = store.load()
        assertEquals(original.items, restored.items)
        assertEquals(1, restored.index)
        assertTrue(restored.shuffle)
        assertEquals(2, restored.repeat)
        // Leave no state behind for the next test.
        store.save(com.skplayer.app.playback.QueueState())
    }

    @Test
    fun aCorruptStoredQueueIsIgnoredInsteadOfCrashingThePlayer() {
        context.getSharedPreferences("sk_player_queue", Context.MODE_PRIVATE).edit()
            .putString("queue", "garbage\u001Fnot-a-queue")
            .commit()
        val restored = QueueStore(context).load()
        assertTrue(restored.items.isEmpty())
        assertEquals(0, restored.index)
    }

    @Test
    fun theMediaItemCarriesASanitisedTitleAndNoUriInMetadata() {
        val item: MediaItem = MediaItems.of(
            uri = "https://cdn.example.com/v/movie.mp4?token=SECRET",
            subtitleUri = null,
            title = null,
        )
        val title = item.mediaMetadata.title?.toString().orEmpty()
        assertFalse(title.contains("SECRET"))
        assertFalse(title.contains("token="))
        assertFalse(title.contains("https://"))
        assertTrue(title.isNotBlank())
        // The media id may be the URI (that is internal identity), but the *title* the
        // notification shows must not be.
        assertEquals("https://cdn.example.com/v/movie.mp4?token=SECRET", item.mediaId)
    }

    @Test
    fun anExplicitTitleWinsForTheNotification() {
        val item = MediaItems.of(uri = "content://media/external/video/media/7", title = "Holiday 2019")
        assertEquals("Holiday 2019", item.mediaMetadata.title?.toString())
    }
}
