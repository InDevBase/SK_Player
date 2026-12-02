import io

# 1. MediaRequest gains a title (safe display name for notification/bar)
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackBackend.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace("""    val subtitleUri: String? = null,
    val mimeTypeHint: String? = null,""", """    val subtitleUri: String? = null,
    /** Display name for the notification / now-playing bar; never a raw URI. */
    val title: String? = null,
    val mimeTypeHint: String? = null,""", 1)
io.open(p, 'w', encoding='utf-8').write(s)

# 2. backend uses the shared item builder
p2 = 'app/src/main/java/com/skplayer/app/playback/Media3Backend.kt'
t = io.open(p2, encoding='utf-8').read()
start = t.index("    override fun setMedia(request: MediaRequest) {")
end = t.index("    override fun play() = player.play()")
t = t[:start] + '''    override fun setMedia(request: MediaRequest) {
        decoderStatus.value = DecoderStatusClassifier.unknown()
        audioDecoderName = null
        generation.incrementAndGet()
        generationMediaId = request.uri
        player.setMediaItem(MediaItems.of(request), request.startPositionMs.coerceAtLeast(0L))
        player.prepare()
    }

''' + t[end:]
io.open(p2, 'w', encoding='utf-8').write(t)

# 3. NowPlayingController: safe title only, late-connection guard
p3 = 'app/src/main/java/com/skplayer/app/playback/NowPlayingController.kt'
u = io.open(p3, encoding='utf-8').read()
u = u.replace("""        _state.value = State(
            connected = true,
            title = runCatching { player.mediaMetadata.title?.toString() }
                .getOrNull() ?: player.currentMediaItem?.mediaId,
            playing = player.isPlaying,
        )""", """        if (released) return
        // P3-05: never show the media id (a URI) — only the sanitised title.
        val title = runCatching { player.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } }
            .getOrNull()
        _state.value = State(
            connected = true,
            title = title,
            playing = player.isPlaying,
        )""")
u = u.replace("""    private var controller: MediaController? = null
    private var future: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null""",
"""    private var controller: MediaController? = null
    private var future: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null

    /** Guards against a connection completing after the screen was disposed. */
    @Volatile
    private var released = false""")
u = u.replace("""            {
                controller = runCatching { pending.get() }.getOrNull()?.also { it.addListener(listener) }
                publish()
            },""", """            {
                if (released) {
                    // Disposed while connecting: release the late controller instead
                    // of leaking a session connection.
                    runCatching { pending.get() }.getOrNull()?.let { late ->
                        runCatching { late.release() }
                    }
                    return@addListener
                }
                controller = runCatching { pending.get() }.getOrNull()?.also { it.addListener(listener) }
                publish()
            },""")
u = u.replace("""    fun release() {
        val player = controller""", """    fun release() {
        released = true
        val player = controller""")
io.open(p3, 'w', encoding='utf-8').write(u)
print('media items, backend, controller updated')
