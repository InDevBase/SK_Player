import io

p = 'app/src/test/java/com/skplayer/app/AbRepeatTest.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace("import com.skplayer.app.playback.AbRepeatKeys",
              "import com.skplayer.app.playback.AbRepeatKeys\nimport com.skplayer.app.playback.AbRepeatPolicy")
extra = '''
    // ---- integration-review bounds: short, live, non-seekable ------------

    @Test
    fun loopingIsRefusedForLiveNonSeekableAndVeryShortMedia() {
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 600_000L, isLive = true, isSeekable = true))
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 600_000L, isLive = false, isSeekable = false))
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 0L, isLive = false, isSeekable = true))
        // A 1.1 s clip cannot hold a valid A->B pair plus the end tolerance.
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 1_100L, isLive = false, isSeekable = true))
        assertTrue(AbRepeatPolicy.canLoop(durationMs = 1_200L, isLive = false, isSeekable = true))
        assertTrue(AbRepeatPolicy.canLoop(durationMs = 600_000L, isLive = false, isSeekable = true))
    }

    @Test
    fun anExtremelyShortClipNeverProducesASegment() {
        val state = AbRepeatState().markA(200L, durationMs = 900L)
        assertNull(state.aMs)
        assertFalse(state.isActive)
    }

    @Test
    fun theControllerRefusesToArmOnLiveOrNonSeekableMedia() {
        val controller = AbRepeatController()
        controller.onMediaReady(durationMs = 600_000L, isLive = true, isSeekable = true)
        assertFalse(controller.canLoop())
        controller.cycle(10_000L, 600_000L)
        assertFalse(controller.isActive)
        assertNull(controller.onPosition(10_000L))

        val seekable = AbRepeatController()
        seekable.onMediaReady(durationMs = 600_000L, isLive = false, isSeekable = false)
        assertFalse(seekable.canLoop())
        seekable.cycle(10_000L, 600_000L)
        assertFalse(seekable.isActive)
    }

    @Test
    fun aSegmentIsDroppedWhenTheNextMediaCannotLoop() {
        val controller = AbRepeatController()
        controller.onMediaReady(600_000L, isLive = false, isSeekable = true)
        controller.cycle(10_000L, 600_000L)
        controller.cycle(40_000L, 600_000L)
        assertTrue(controller.isActive)
        // Switching to a live stream must clear the loop, not carry it over.
        controller.onMediaReady(0L, isLive = true, isSeekable = false)
        assertFalse(controller.isActive)
        assertNull(controller.onPosition(40_000L))
    }
}
'''
assert s.rstrip().endswith('}')
s = s.rstrip()
s = s[:s.rfind('}')].rstrip('\n') + '\n' + extra
io.open(p, 'w', encoding='utf-8').write(s)
print('ab tests extended')

p2 = 'app/src/test/java/com/skplayer/app/FeaturePolicyTest.kt'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("import com.skplayer.app.playback.ThumbnailPolicy",
              "import com.skplayer.app.playback.SubtitleMime\nimport com.skplayer.app.playback.ThumbnailPolicy")
t = t.replace("import org.junit.Assert.assertEquals",
              "import androidx.media3.common.MimeTypes\nimport org.junit.Assert.assertEquals")
extra2 = '''
    // ---- subtitle MIME mapping (one path for every media replacement) -----

    @Test
    fun subtitleMimeIsDerivedFromTheFileExtensionConsistently() {
        assertEquals(MimeTypes.TEXT_VTT, SubtitleMime.of("content://x/movie.en.vtt"))
        assertEquals(MimeTypes.TEXT_SSA, SubtitleMime.of("/storage/emulated/0/movie.ass"))
        assertEquals(MimeTypes.TEXT_SSA, SubtitleMime.of("/storage/emulated/0/movie.SSA"))
        assertEquals(MimeTypes.APPLICATION_TTML, SubtitleMime.of("https://x/sub.ttml"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleMime.of("/storage/x/movie.srt"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleMime.of(null))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleMime.of("no-extension"))
    }
}
'''
t = t.rstrip()
t = t[:t.rfind('}')].rstrip('\n') + '\n' + extra2
io.open(p2, 'w', encoding='utf-8').write(t)
print('feature tests extended')
