import io

# 1. simplify the processor's queueInput
p = 'app/src/main/java/com/skplayer/app/playback/AudioSync.kt'
s = io.open(p, encoding='utf-8').read()

start = s.index("    override fun isActive(): Boolean")
end = s.index("    override fun onFlush()")
s = s[:start] + s[end:]

qs = s.index("    override fun queueInput(inputBuffer: ByteBuffer) {")
qe = s.index("\n}\n\n/**\n * Renderers factory")
s = s[:qs] + '''    override fun queueInput(inputBuffer: ByteBuffer) {
        val channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        val bytesPerFrame = 2 * channelCount
        val inputBytes = inputBuffer.remaining()
        if (pendingFrames > 0) {
            // One output buffer: the silence prefix followed by the real samples, so
            // the ordered stream stays contiguous.
            val silenceBytes = pendingFrames * bytesPerFrame
            val out = replaceOutputBuffer(silenceBytes + inputBytes)
            out.put(ByteArray(silenceBytes))
            pendingFrames = 0
            out.put(inputBuffer)
            out.flip()
            return
        }
        if (hasPendingOutput()) return
        val out = replaceOutputBuffer(inputBytes)
        out.put(inputBuffer)
        out.flip()
    }
''' + s[qe:]
io.open(p, 'w', encoding='utf-8').write(s)

# 2. SkRenderersFactory must be open
p2 = 'app/src/main/java/com/skplayer/app/playback/SubtitleSync.kt'
t = io.open(p2, encoding='utf-8').read()
t = t.replace("@UnstableApi\nclass SkRenderersFactory(", "@UnstableApi\nopen class SkRenderersFactory(")
io.open(p2, 'w', encoding='utf-8').write(t)

# 3. backend uses the sync-aware factory
p3 = 'app/src/main/java/com/skplayer/app/playback/Media3Backend.kt'
u = io.open(p3, encoding='utf-8').read()
u = u.replace("""    private val subtitleOffsetMs: () -> Long = { 0L },
) : PlaybackBackend {""", """    private val subtitleOffsetMs: () -> Long = { 0L },
    /** Audio offset in milliseconds; positive delays audio. */
    private val audioOffsetMs: () -> Long = { 0L },
) : PlaybackBackend {""", 1)
u = u.replace("""        SkRenderersFactory(appContext) { subtitleOffsetMs() * 1_000L }
            .setEnableDecoderFallback(true)""", """        SyncAwareRenderersFactory(
            appContext,
            subtitleOffsetUs = { subtitleOffsetMs() * 1_000L },
            audioOffsetMs = audioOffsetMs,
        )
            .setEnableDecoderFallback(true)""", 1)
io.open(p3, 'w', encoding='utf-8').write(u)
print('audio sync wired')
