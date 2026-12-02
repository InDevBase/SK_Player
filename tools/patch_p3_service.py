import io

# 1. Populate the persistent queue when a folder is opened (shared by player/library/service).
p = 'app/src/main/java/com/skplayer/app/MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
old = """                                    onOpen = { item, list, fromStart ->
                                        playQueue = list
                                        queueIndex = list.indexOfFirst { it.id == item.id }"""
new = """                                    onOpen = { item, list, fromStart ->
                                        playQueue = list
                                        queueIndex = list.indexOfFirst { it.id == item.id }
                                        // The persistent queue is the single source of
                                        // order for the player, the library and the
                                        // service; opening a folder replaces it.
                                        com.skplayer.app.playback.PlaylistQueues.replace(
                                            context = this@MainActivity,
                                            items = list.map { video ->
                                                com.skplayer.app.playback.QueueItem(
                                                    uri = video.uri.toString(),
                                                    title = video.name,
                                                )
                                            },
                                            index = queueIndex.coerceAtLeast(0),
                                        )"""
if old in s:
    s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('main activity: queue population wired')

# 2. Service hardening (audit P3-03): never swallow a startup failure.
p2 = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
t = io.open(p2, encoding='utf-8').read()
old2 = """    override fun onCreate() {
        super.onCreate()
        val holder = PlaybackEngineHolder.get(this)"""
new2 = """    override fun onCreate() {
        super.onCreate()
        // A failure to build the session must not leave a foreground service running
        // with nothing to show (audit P3-03): log it, stop, and let the player report
        // that background audio is unavailable.
        val built = runCatching { buildSession() }
        if (built.isFailure) {
            android.util.Log.e(TAG, "playback session could not start", built.exceptionOrNull())
            stopSelf()
        }
    }

    private fun buildSession() {
        val holder = PlaybackEngineHolder.get(this)"""
if old2 in t:
    t = t.replace(old2, new2, 1)
old3 = """        mediaSession = MediaSession.Builder(this, holder.backend.exoPlayer)
            .setSessionActivity(openAppIntent)
            .setCallback(SessionCallback())
            .build()
    }"""
new3 = """        mediaSession = MediaSession.Builder(this, holder.backend.exoPlayer)
            .setSessionActivity(openAppIntent)
            .setCallback(SessionCallback())
            .build()
        // A queue persisted by a previous run is restored paused, so reopening the app
        // or the notification shows the same order instead of an empty session.
        runCatching { holder.queue.restoreIntoPlayer() }
    }"""
if old3 in t:
    t = t.replace(old3, new3, 1)
if "private companion object" not in t:
    t = t.rstrip().rstrip('}')
    t += """

    private companion object {
        const val TAG = "SkPlaybackService"
    }
}
"""
io.open(p2, 'w', encoding='utf-8').write(t)
print('service hardened')
