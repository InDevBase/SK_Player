import io

p = 'app/src/main/java/com/skplayer/app/playback/SubtitleSync.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace("""@UnstableApi
class SkRenderersFactory(
    context: Context,
    private val subtitleOffsetUs: () -> Long,
) : DefaultRenderersFactory(context.setDefaultRenderersFactoryDefaults()) {

    /** Compile-time placeholder so the subclass constructor stays a normal call. */
    constructor(context: Context, offsetUs: () -> Long, unused: Unit) : this(context, offsetUs)
""", """@UnstableApi
class SkRenderersFactory(
    context: Context,
    private val subtitleOffsetUs: () -> Long,
) : DefaultRenderersFactory(context) {
""")

s = s.replace("""
/** Identity helper: keeps the `DefaultRenderersFactory` chain readable. */
private fun Context.setDefaultRenderersFactoryDefaults(): Context = this

/** Silence for unused import when the Subtitle interface is only referenced in docs. */
private typealias SubtitleRef = Subtitle
""", "")

s = s.replace("import androidx.media3.extractor.text.Subtitle\n", "")
io.open(p, 'w', encoding='utf-8').write(s)
print('subtitle sync cleaned')
