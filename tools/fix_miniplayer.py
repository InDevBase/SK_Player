import io

# 1. queue helper: the item that is currently playing
p = 'app/src/main/java/com/skplayer/app/playback/PlaylistQueues.kt'
s = io.open(p, encoding='utf-8').read()
anchor = "    fun addNext(context: Context, item: QueueItem) {"
add = '''    /** The item the queue points at, or null when the queue is empty. */
    fun current(context: Context): QueueItem? = QueueStore(context.applicationContext).load().current

'''
if anchor in s:
    s = s.replace(anchor, add + anchor, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('queue.current() added')

# 2. library: the bar can reopen the player
p2 = 'app/src/main/java/com/skplayer/app/ui/LibraryScreen.kt'
t = io.open(p2, encoding='utf-8').read()
old2 = """fun LibraryScreen(
    onOpen: (VideoItem, List<VideoItem>, Boolean) -> Unit,
    onPickFile: () -> Unit = {},
    onOpenNetwork: (String?) -> Unit = {},
    clipboardTick: Int = 0,
) {"""
new2 = """fun LibraryScreen(
    onOpen: (VideoItem, List<VideoItem>, Boolean) -> Unit,
    onPickFile: () -> Unit = {},
    onOpenNetwork: (String?) -> Unit = {},
    clipboardTick: Int = 0,
    /** Reopens the player for the item that is playing in the background. */
    onResumePlayback: (() -> Unit)? = null,
) {"""
if old2 in t:
    t = t.replace(old2, new2, 1)
old3 = """        bottomBar = { NowPlayingBar() },"""
new3 = """        bottomBar = { NowPlayingBar(onOpenPlayer = onResumePlayback) },"""
if old3 in t:
    t = t.replace(old3, new3, 1)
io.open(p2, 'w', encoding='utf-8').write(t)
print('library passes the reopen callback')

# 3. activity: reopen the playing item without restarting it
p3 = 'app/src/main/java/com/skplayer/app/MainActivity.kt'
u = io.open(p3, encoding='utf-8').read()
old4 = """                                    clipboardTick = resumeTick,
                                )"""
new4 = """                                    clipboardTick = resumeTick,
                                    // Tapping the now-playing bar reopens the player for
                                    // the item that is already loaded: PlayerScreen
                                    // attaches instead of re-preparing, so playback is
                                    // not restarted (audit round 4).
                                    onResumePlayback = {
                                        val playing = com.skplayer.app.playback
                                            .PlaylistQueues.current(this@MainActivity)
                                        val match = playing?.let { item ->
                                            playQueue.firstOrNull { it.uri.toString() == item.uri }
                                        }
                                        if (match != null) {
                                            queueIndex = playQueue.indexOf(match)
                                            selectedVideo = match
                                            restorePending = false
                                            persistSession()
                                        }
                                    },
                                )"""
if old4 in u:
    u = u.replace(old4, new4, 1)
else:
    raise SystemExit('library call site not found')
io.open(p3, 'w', encoding='utf-8').write(u)
print('activity reopens the playing item')
