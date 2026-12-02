import io

# renderers factory accepts an optional decoder selector
p = 'app/src/main/java/com/skplayer/app/playback/SubtitleSync.kt'
s = io.open(p, encoding='utf-8').read()
old = """open class SkRenderersFactory(
    context: Context,
    private val subtitleOffsetUs: () -> Long,
) : DefaultRenderersFactory(context) {"""
new = """open class SkRenderersFactory(
    context: Context,
    private val subtitleOffsetUs: () -> Long,
    /** Optional decoder ordering; Media3 reads it when the player is built. */
    mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector? = null,
) : DefaultRenderersFactory(context) {

    init {
        mediaCodecSelector?.let { setMediaCodecSelector(it) }
    }"""
if old in s:
    s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# sync-aware factory passes the policy selector
p2 = 'app/src/main/java/com/skplayer/app/playback/AudioSync.kt'
t = io.open(p2, encoding='utf-8').read()
old2 = """class SyncAwareRenderersFactory(
    context: Context,
    subtitleOffsetUs: () -> Long,
    private val audioOffsetMs: () -> Long,
) : SkRenderersFactory(context, subtitleOffsetUs) {"""
new2 = """class SyncAwareRenderersFactory(
    context: Context,
    subtitleOffsetUs: () -> Long,
    private val audioOffsetMs: () -> Long,
    preferSoftwareDecoder: Boolean = false,
) : SkRenderersFactory(
    context,
    subtitleOffsetUs,
    DecoderSelectorFactory.create(preferSoftware = preferSoftwareDecoder),
) {"""
if old2 in t:
    t = t.replace(old2, new2, 1)
io.open(p2, 'w', encoding='utf-8').write(t)

# backend exposes the switch at construction time
p3 = 'app/src/main/java/com/skplayer/app/playback/Media3Backend.kt'
u = io.open(p3, encoding='utf-8').read()
old3 = """    /** Audio offset in milliseconds; positive delays audio. */
    private val audioOffsetMs: () -> Long = { 0L },
) : PlaybackBackend {"""
new3 = """    /** Audio offset in milliseconds; positive delays audio. */
    private val audioOffsetMs: () -> Long = { 0L },
    /** Order decoders software-first. Read at construction by Media3 (B-12). */
    private val preferSoftwareDecoder: Boolean = false,
) : PlaybackBackend {"""
if old3 in u:
    u = u.replace(old3, new3, 1)
old4 = """            audioOffsetMs = audioOffsetMs,
        )"""
new4 = """            audioOffsetMs = audioOffsetMs,
            preferSoftwareDecoder = preferSoftwareDecoder,
        )"""
if old4 in u:
    u = u.replace(old4, new4, 1)
io.open(p3, 'w', encoding='utf-8').write(u)
print('decoder selector wired at construction')
