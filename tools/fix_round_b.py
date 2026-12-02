import io

# ---------- F7: the queue is authoritative for the engine timeline ----------
p = 'app/src/main/java/com/skplayer/app/playback/PlaybackQueueManager.kt'
s = io.open(p, encoding='utf-8').read()
anchor = "    fun add(item: QueueItem, playNext: Boolean = false) {"
add = '''    /**
     * Plays queue item [index], keeping the engine timeline equal to the queue.
     *
     * Audit: the player used to load a single item directly, which left a one-item
     * engine timeline behind a multi-item queue — next/previous then acted on the
     * wrong list. Every load now goes through here when the item is queued.
     */
    fun playAt(index: Int, startPositionMs: Long = 0L) {
        if (index !in state.items.indices) return
        state = PlaylistQueuePolicy.select(state, index)
        if (player.mediaItemCount == state.items.size) {
            player.seekTo(index, startPositionMs.coerceAtLeast(0L))
        } else {
            player.setMediaItems(
                state.items.map { MediaItems.of(it.uri, it.subtitleUri, it.title) },
                index,
                startPositionMs.coerceAtLeast(0L),
            )
            player.prepare()
        }
        player.shuffleModeEnabled = state.shuffle
        player.repeatMode = state.repeat
        persist()
    }

    /** Index of [uri] in the queue, or -1. */
    fun indexOf(uri: String): Int = state.items.indexOfFirst { it.uri == uri }

'''
if anchor in s:
    s = s.replace(anchor, add + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('F7: playAt added')

# ---------- PlayerScreen: route through the queue, single next/prev ----------
p2 = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
t = io.open(p2, encoding='utf-8').read()

old_media = """    fun replaceMedia(playUri: Uri, subtitle: Uri?, startMs: Long) {
        pendingRestore = null
        pendingRestoreMediaId = null
        backend.setMedia("""
new_media = """    fun replaceMedia(playUri: Uri, subtitle: Uri?, startMs: Long) {
        pendingRestore = null
        pendingRestoreMediaId = null
        // The queue is the authority: when this video is queued, load the whole queue
        // at that index so the engine timeline and the queue can never diverge.
        val queueIndex = queueManager.indexOf(playUri.toString())
        if (queueIndex >= 0 && queueManager.state.items.size > 1) {
            queueManager.playAt(queueIndex, startMs)
            engineHolder?.refreshOffsets(playUri.toString())
            return
        }
        backend.setMedia("""
if old_media in t:
    t = t.replace(old_media, new_media, 1)

old_prev = """                                onPrev = {
                                    savePosition()
                                    interactionTick++
                                    onPlayPrev?.invoke()
                                },"""
new_prev = """                                onPrev = {
                                    savePosition()
                                    interactionTick++
                                    when (
                                        PlaybackNavigation.decide(
                                            queueSize = queueManager.state.items.size,
                                            engineSize = player.mediaItemCount,
                                            hasCallback = onPlayPrev != null,
                                        )
                                    ) {
                                        PlaybackNavigation.Target.QUEUE -> queueManager.previous()
                                        PlaybackNavigation.Target.LIBRARY -> onPlayPrev?.invoke()
                                        PlaybackNavigation.Target.NONE -> Unit
                                    }
                                },"""
if old_prev in t:
    t = t.replace(old_prev, new_prev, 1)

old_next = """                                onNext = {
                                    savePosition()
                                    interactionTick++
                                    onPlayNext?.invoke()
                                },"""
new_next = """                                onNext = {
                                    savePosition()
                                    interactionTick++
                                    when (
                                        PlaybackNavigation.decide(
                                            queueSize = queueManager.state.items.size,
                                            engineSize = player.mediaItemCount,
                                            hasCallback = onPlayNext != null,
                                        )
                                    ) {
                                        PlaybackNavigation.Target.QUEUE -> queueManager.next()
                                        PlaybackNavigation.Target.LIBRARY -> onPlayNext?.invoke()
                                        PlaybackNavigation.Target.NONE -> Unit
                                    }
                                },"""
if old_next in t:
    t = t.replace(old_next, new_next, 1)

# repeat labels + cycling from the single source
t = t.replace("""                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL""",
              """                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL""")
if "import com.skplayer.app.playback.PlaybackNavigation" not in t:
    t = t.replace("import com.skplayer.app.playback.PlaybackOwnership",
                  "import com.skplayer.app.playback.PlaybackNavigation\nimport com.skplayer.app.playback.PlaybackOwnership", 1)
io.open(p2, 'w', encoding='utf-8').write(t)
print('F3/F7: navigation routed through the queue')
