import io, re, sys

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

# 1. single replacement path replaces buildItem + direct setMediaItem calls
start = s.index("    fun buildItem(playUri: Uri, subtitle: Uri?): MediaItem {")
end = s.index("\n    }\n", start) + len("\n    }\n")
helper = '''    /**
     * The single media-replacement path (integration review).
     *
     * Every replacement - first load, retry, restart, playlist advance - goes
     * through the backend, so decoder status, the analytics generation and the
     * pending track restore are reset by exactly one code path.
     */
    fun replaceMedia(playUri: Uri, subtitle: Uri?, startMs: Long) {
        pendingRestore = null
        pendingRestoreMediaId = null
        backend.setMedia(
            MediaRequest(
                uri = playUri.toString(),
                startPositionMs = startMs.coerceAtLeast(0L),
                subtitleUri = subtitle?.toString(),
            ),
        )
    }
'''
s = s[:start] + helper + s[end:]

s = s.replace("""        player.setMediaItem(buildItem(uri, subtitleUri), start.coerceAtLeast(0L))
        player.prepare()""", """        replaceMedia(uri, subtitleUri, start)""", 1)

s = s.replace("""        pendingRestore = snapshot
        player.setMediaItem(buildItem(uri, externalSubtitle), startAt)
        player.prepare()
        player.setPlaybackSpeed(snapshot.speed)""", """        pendingRestore = snapshot
        pendingRestoreMediaId = uri.toString()
        replaceMedia(uri, externalSubtitle, startAt)
        player.setPlaybackSpeed(snapshot.speed)""", 1)

s = s.replace("""                                player.setMediaItem(
                                    buildItem(uri, subtitleUri),
                                    retryPosition,
                                )
                                player.prepare()""", """                                replaceMedia(uri, subtitleUri, retryPosition)""", 1)

s = s.replace("    var pendingRestore by remember { mutableStateOf<PlaybackSnapshot?>(null) }",
"""    var pendingRestore by remember { mutableStateOf<PlaybackSnapshot?>(null) }
    var pendingRestoreMediaId by remember { mutableStateOf<String?>(null) }""", 1)

old_apply = """                pendingRestore?.let { restore ->
                    pendingRestore = null"""
new_apply = """                pendingRestore?.let { restore ->
                    // Only the media that parked it may consume it: a late
                    // onTracksChanged from an older timeline must not rewrite the
                    // selection of the video we are watching now.
                    if (player.currentMediaItem?.mediaId != pendingRestoreMediaId) {
                        pendingRestore = null
                        pendingRestoreMediaId = null
                        return@let
                    }
                    pendingRestore = null
                    pendingRestoreMediaId = null"""
if old_apply not in s:
    raise SystemExit('pendingRestore block not found')
s = s.replace(old_apply, new_apply, 1)

s = s.replace("""                    retryCoordinator.onPlaybackReady(player.currentPosition)""",
"""                    retryCoordinator.onPlaybackReady(player.currentPosition)
                    abRepeat.onMediaReady(
                        durationMs = player.duration.coerceAtLeast(0L),
                        isLive = player.isCurrentMediaItemLive,
                        isSeekable = player.isCurrentMediaItemSeekable,
                    )
                    abEnabled = abRepeat.canLoop()
                    abLabel = abRepeat.state().label()""", 1)

s = s.replace('    var abLabel by remember(uri) { mutableStateOf("Set A") }',
              '    var abLabel by remember(uri) { mutableStateOf("Set A") }\n    var abEnabled by remember(uri) { mutableStateOf(true) }', 1)

s = s.replace("""                                abLabel = abLabel,
                                onAbRepeat = { cycleAbRepeat() },""",
"""                                abLabel = abLabel,
                                abEnabled = abEnabled,
                                onAbRepeat = { cycleAbRepeat() },""", 1)

s = s.replace("""    abLabel: String,
    onAbRepeat: () -> Unit,""", """    abLabel: String,
    abEnabled: Boolean,
    onAbRepeat: () -> Unit,""", 1)

s = s.replace("""            DropdownMenuItem(
                text = { Text("A-B repeat · $abLabel") },
                leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null) },
                onClick = {""",
"""            DropdownMenuItem(
                text = {
                    Text(if (abEnabled) "A-B repeat · $abLabel" else "A-B repeat · not available")
                },
                leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null) },
                enabled = abEnabled,
                onClick = {""", 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('player screen patched')
