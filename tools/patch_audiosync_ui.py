import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

# audio offset state next to the subtitle one
s = s.replace("""    var subtitleSyncSheetOpen by remember { mutableStateOf(false) }""",
"""    var subtitleSyncSheetOpen by remember { mutableStateOf(false) }
    // Audio timing: a real PCM delay prefix (playback/DelayAudioProcessor.kt).
    var audioOffsetMs by remember(uri) {
        mutableStateOf(
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE)
                .getLong(SyncOffsetPolicy.key(uri.toString(), SyncTarget.AUDIO), 0L),
        )
    }
    var audioSyncSheetOpen by remember { mutableStateOf(false) }""", 1)

# backend gets the audio provider
s = s.replace("Media3Backend(context, subtitleOffsetMs = { subtitleOffsetMs })",
              "Media3Backend(\n            context,\n            subtitleOffsetMs = { subtitleOffsetMs },\n            audioOffsetMs = { audioOffsetMs },\n        )", 1)

# menu entry
s = s.replace("""                                subtitleSyncLabel = SyncOffset.of(SyncTarget.SUBTITLE, subtitleOffsetMs).label(),""",
"""                                audioSyncLabel = SyncOffset.of(SyncTarget.AUDIO, audioOffsetMs).label(),
                                onAudioSync = { audioSyncSheetOpen = true },
                                subtitleSyncLabel = SyncOffset.of(SyncTarget.SUBTITLE, subtitleOffsetMs).label(),""", 1)

s = s.replace("""    subtitleSyncLabel: String,
    onSubtitleSync: () -> Unit,""",
"""    audioSyncLabel: String,
    onAudioSync: () -> Unit,
    subtitleSyncLabel: String,
    onSubtitleSync: () -> Unit,""", 1)

s = s.replace("""            DropdownMenuItem(
                text = { Text("Subtitle timing · $subtitleSyncLabel") },""",
"""            DropdownMenuItem(
                text = { Text("Audio timing · $audioSyncLabel") },
                leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onAudioSync()
                },
            )
            DropdownMenuItem(
                text = { Text("Subtitle timing · $subtitleSyncLabel") },""", 1)

# sheet host
s = s.replace("""    if (subtitleSyncSheetOpen) {""",
"""    if (audioSyncSheetOpen) {
        val current = SyncOffset.of(SyncTarget.AUDIO, audioOffsetMs)
        fun commit(offset: SyncOffset) {
            audioOffsetMs = offset.offsetMs
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit()
                .putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.AUDIO), offset.offsetMs)
                .apply()
        }
        SubtleSheet(title = "Audio timing", onClose = { audioSyncSheetOpen = false }) {
            Text(
                current.label(),
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
            )
            Text(
                if (audioOffsetMs < 0L) {
                    "Delaying audio later is supported; pulling audio earlier is not."
                } else {
                    "Adds a short silence so the audio plays this much later than video."
                },
                color = TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill("− 0.1 s") { commit(current.nudged(-2)) }
                ActionPill("Reset") { commit(current.reset()) }
                ActionPill("+ 0.1 s") { commit(current.nudged(2)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionPill("− 0.05 s") { commit(current.nudged(-1)) }
                ActionPill("+ 0.05 s") { commit(current.nudged(1)) }
            }
        }
    }

    if (subtitleSyncSheetOpen) {""", 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('audio sync ui wired')
