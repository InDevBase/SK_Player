import io

p = 'app/src/test/java/com/skplayer/app/AudioSyncTest.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace("import com.skplayer.app.playback.DelayAudioProcessor",
              "import com.skplayer.app.playback.AudioDelayClock\nimport com.skplayer.app.playback.DelayAudioProcessor")
extra = '''
    // ---- audit fix: the audio clock, not just the silence ------------------

    @Test
    fun theOutputDurationGrowsByExactlyTheDelay() {
        assertEquals(1_000_000L, AudioDelayClock.outputDurationUs(1_000_000L, 200L))
        assertEquals(1_000_000L, AudioDelayClock.outputDurationUs(1_000_000L, 0L))
        assertEquals(1_000_000L, AudioDelayClock.outputDurationUs(1_000_000L, -500L))
    }

    @Test
    fun mediaDurationIsTheExactInverseSoTheClockCannotDrift() {
        val media = 5_000_000L
        val output = AudioDelayClock.outputDurationUs(media, 250L)
        assertEquals(media, AudioDelayClock.mediaDurationUs(output, 250L))
        // Never negative, even if the sink reports a position inside the prefix.
        assertEquals(0L, AudioDelayClock.mediaDurationUs(100_000L, 500L))
        assertEquals(42L, AudioDelayClock.mediaDurationUs(42L, 0L))
    }

    @Test
    fun theProcessorDeclaresTheSameDurationTheChainSubtracts() {
        // This is the invariant that keeps A/V aligned: what the processor adds, the
        // chain removes again.
        val delayMs = 120L
        val mediaUs = 2_000_000L
        val processor = processor(delayMs)
        processor.configure(format)
        val declared = processor.getDurationAfterProcessorApplied(mediaUs)
        assertEquals(AudioDelayClock.outputDurationUs(mediaUs, delayMs), declared)
        assertEquals(mediaUs, AudioDelayClock.mediaDurationUs(declared, delayMs))
    }

    @Test
    fun silenceFramesMatchTheSampleRate() {
        assertEquals(4_800, AudioDelayClock.silenceFrames(100L, 48_000, 2))
        assertEquals(0, AudioDelayClock.silenceFrames(0L, 48_000, 2))
        assertEquals(0, AudioDelayClock.silenceFrames(-100L, 48_000, 2))
        assertEquals(0, AudioDelayClock.silenceFrames(100L, 0, 2))
        // 5 s is the maximum the UI can ask for.
        assertEquals(240_000, AudioDelayClock.silenceFrames(5_000L, 48_000, 2))
    }
}
'''
s = s.rstrip()
s = s[:s.rfind('}')].rstrip('\n') + '\n' + extra
io.open(p, 'w', encoding='utf-8').write(s)
print('audio clock tests added')

p2 = 'app/src/test/java/com/skplayer/app/FeaturePolicyTest.kt'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("import com.skplayer.app.playback.EqualizerModel",
              "import com.skplayer.app.playback.EqualizerFailure\nimport com.skplayer.app.playback.EqualizerModel")
extra2 = '''
    // ---- subtitle shift arithmetic (the decoder uses exactly these) --------

    @Test
    fun theSubtitleDecoderPositionIsShiftedAndClamped() {
        // With +500 ms, the cues that belong at 10 s live at 9.5 s in the file.
        assertEquals(9_500_000L, SyncOffsetPolicy.decoderPositionUs(10_000_000L, 500_000L))
        // A large offset near the start must not produce a negative position.
        assertEquals(0L, SyncOffsetPolicy.decoderPositionUs(100_000L, 500_000L))
        assertEquals(10_000_000L, SyncOffsetPolicy.decoderPositionUs(10_000_000L, 0L))
        // Negative offsets read further ahead, never backwards.
        assertEquals(10_500_000L, SyncOffsetPolicy.decoderPositionUs(10_000_000L, -500_000L))
    }

    @Test
    fun aParsedChunkIsStampedSoItsCuesLandLater() {
        assertEquals(1_500_000L, SyncOffsetPolicy.inputTimeUs(1_000_000L, 500_000L))
        assertEquals(1_000_000L, SyncOffsetPolicy.inputTimeUs(1_000_000L, 0L))
        // Shifting the position and the chunk stamp are inverses: a cue at T shows
        // at T + offset, and the decoder was asked from P - offset.
        val offsetUs = 750_000L
        val cueAtUs = 3_000_000L
        val stamped = SyncOffsetPolicy.inputTimeUs(cueAtUs, offsetUs)
        val decoderStart = SyncOffsetPolicy.decoderPositionUs(cueAtUs, offsetUs)
        assertEquals(stamped - cueAtUs, cueAtUs - decoderStart)
    }

    // ---- equalizer failure reporting ---------------------------------------

    @Test
    fun platformEffectFailuresGetDistinctHonestMessages() {
        import_assertDistinct()
    }
}
'''
extra2 = extra2.replace("    @Test\n    fun platformEffectFailuresGetDistinctHonestMessages() {\n        import_assertDistinct()\n    }\n",
'''    @Test
    fun platformEffectFailuresGetDistinctHonestMessages() {
        val messages = List(5) { EqualizerFailure.describe(null) }
        assertEquals(1, messages.toSet().size)
        // Different platform codes must not collapse into one vague message.
        val codes = listOf(0, -1, -2, -3, -4, -5, -1234)
        val distinct = codes.map { EqualizerFailure.describe(it) }.toSet()
        assertTrue("expected several distinct reasons, got $distinct", distinct.size >= 4)
        distinct.forEach { assertTrue(it.isNotBlank()) }
    }
''')
t = t.rstrip()
t = t[:t.rfind('}')].rstrip('\n') + '\n' + extra2
io.open(p2, 'w', encoding='utf-8').write(t)
print('feature tests extended')
