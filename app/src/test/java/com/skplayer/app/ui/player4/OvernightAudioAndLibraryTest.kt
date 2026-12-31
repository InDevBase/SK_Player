package com.skplayer.app.ui.player4

import com.skplayer.app.data.MediaObserverDebouncePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Targeted regression suite for P1-AUDIO-01 (Tamil & multilingual audio persistence across
 * ISO-639-1 / ISO-639-2/T / ISO-639-2/B container tags) and P1-LIBRARY-01 (MediaStore
 * ContentObserver URI relevance & coalescing debounce policy).
 */
class OvernightAudioAndLibraryTest {

    // ---- P1-AUDIO-01 --------------------------------------------------------------

    @Test
    fun normalizeLanguageCanonicalizesTamilAndMultilingualIso639Codes() {
        // Tamil variants across MP4, MKV (Matroska ISO-639-2), HLS, and display labels
        assertEquals("ta", Player4MediaPolicy.normalizeLanguage("ta"))
        assertEquals("ta", Player4MediaPolicy.normalizeLanguage("ta-IN"))
        assertEquals("ta", Player4MediaPolicy.normalizeLanguage("ta_IN"))
        assertEquals("ta", Player4MediaPolicy.normalizeLanguage("tam"))
        assertEquals("ta", Player4MediaPolicy.normalizeLanguage("TAM"))
        assertEquals("ta", Player4MediaPolicy.normalizeLanguage("Tamil"))

        // Regional Indian & global ISO-639-2/T and ISO-639-2/B codes
        assertEquals("en", Player4MediaPolicy.normalizeLanguage("eng"))
        assertEquals("hi", Player4MediaPolicy.normalizeLanguage("hin"))
        assertEquals("te", Player4MediaPolicy.normalizeLanguage("tel"))
        assertEquals("ml", Player4MediaPolicy.normalizeLanguage("mal"))
        assertEquals("kn", Player4MediaPolicy.normalizeLanguage("kan"))
        assertEquals("fr", Player4MediaPolicy.normalizeLanguage("fre"))
        assertEquals("fr", Player4MediaPolicy.normalizeLanguage("fra"))
        assertEquals("de", Player4MediaPolicy.normalizeLanguage("ger"))
        assertEquals("de", Player4MediaPolicy.normalizeLanguage("deu"))
        assertEquals("zh", Player4MediaPolicy.normalizeLanguage("chi"))
        assertEquals("ja", Player4MediaPolicy.normalizeLanguage("jpn"))

        // Unknown / undetermined values return null
        assertNull(Player4MediaPolicy.normalizeLanguage(null))
        assertNull(Player4MediaPolicy.normalizeLanguage(""))
        assertNull(Player4MediaPolicy.normalizeLanguage("und"))
        assertNull(Player4MediaPolicy.normalizeLanguage("unknown"))
    }

    @Test
    fun savedTamilSelectionMatchesMkvThreeLetterTamTagAcrossReopenAndDecoderSwitch() {
        val initialCandidates = listOf(
            Player4MediaPolicy.TrackCandidate(index = 0, trackId = "1", language = "eng", label = "English", channelCount = 2),
            Player4MediaPolicy.TrackCandidate(index = 1, trackId = "2", language = "tam", label = "Tamil", channelCount = 6),
        )
        val saved = Player4MediaPolicy.buildSavedSelection(initialCandidates, selectedIndex = 1)!!
        assertEquals("ta", saved.language)

        // Round-trip encode/decode across cold restart
        val restored = Player4MediaPolicy.SavedTrackSelection.decode(saved.encode())!!
        assertEquals("ta", restored.language)

        // Even when reopened with different trackId / container tag ("ta-IN" vs "tam"), Tamil matches index 1
        val reopenedCandidates = listOf(
            Player4MediaPolicy.TrackCandidate(index = 0, trackId = "a0", language = "en-US", label = "English", channelCount = 2),
            Player4MediaPolicy.TrackCandidate(index = 1, trackId = "a1", language = "ta-IN", label = "Tamil", channelCount = 6),
        )
        assertEquals(1, Player4MediaPolicy.matchSavedTrack(restored, reopenedCandidates))
    }

    // ---- P1-LIBRARY-01 ------------------------------------------------------------

    @Test
    fun mediaObserverFiltersRelevantMediaStoreUrisAndIgnoresUnrelatedProviders() {
        assertTrue(MediaObserverDebouncePolicy.isRelevantUri(null))
        assertTrue(MediaObserverDebouncePolicy.isRelevantUri("content://media/external/video/media"))
        assertTrue(MediaObserverDebouncePolicy.isRelevantUri("content://media/external/video/media/42"))
        assertTrue(MediaObserverDebouncePolicy.isRelevantUri("content://media/external_primary/video/media/99"))
        assertTrue(MediaObserverDebouncePolicy.isRelevantUri("content://media/external/file/104"))
        assertTrue(MediaObserverDebouncePolicy.isRelevantUri("content://media/external"))

        // Ignore unrelated MediaStore collections and non-media content providers
        assertFalse(MediaObserverDebouncePolicy.isRelevantUri("content://media/external/images/media/12"))
        assertFalse(MediaObserverDebouncePolicy.isRelevantUri("content://media/external/audio/media/7"))
        assertFalse(MediaObserverDebouncePolicy.isRelevantUri("content://com.android.contacts/contacts"))
    }

    @Test
    fun mediaObserverDebounceCoalescesBurstsWithBoundedMaxLatency() {
        // First notification schedules standard 450 ms debounce
        assertEquals(
            MediaObserverDebouncePolicy.DEBOUNCE_MS,
            MediaObserverDebouncePolicy.nextDelayMs(nowMs = 1_000L, firstPendingAtMs = 1_000L),
        )
        // Notification at +1200 ms is capped by remaining 300 ms of MAX_COALESCE_MS (1500 ms)
        assertEquals(
            300L,
            MediaObserverDebouncePolicy.nextDelayMs(nowMs = 2_200L, firstPendingAtMs = 1_000L),
        )
        // Past MAX_COALESCE_MS fires immediately (0 ms)
        assertEquals(
            0L,
            MediaObserverDebouncePolicy.nextDelayMs(nowMs = 2_600L, firstPendingAtMs = 1_000L),
        )
    }
}
