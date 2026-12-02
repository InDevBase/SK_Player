import io

# --- backend: use the subtitle-shifting renderers factory ---
p = 'app/src/main/java/com/skplayer/app/playback/Media3Backend.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace("""class Media3Backend(
    context: Context,
    private val onFailure: (PlaybackFailure) -> Unit = {},
) : PlaybackBackend {""",
"""class Media3Backend(
    context: Context,
    private val onFailure: (PlaybackFailure) -> Unit = {},
    /** Subtitle offset in milliseconds, read live on every decoded cue. */
    private val subtitleOffsetMs: () -> Long = { 0L },
) : PlaybackBackend {""", 1)

s = s.replace("""    private val player: ExoPlayer = ExoPlayer.Builder(
        appContext,
        DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF),
    ).build().apply {""",
"""    private val player: ExoPlayer = ExoPlayer.Builder(
        appContext,
        SkRenderersFactory(appContext) { subtitleOffsetMs() * 1_000L }
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF),
    ).build().apply {""", 1)
io.open(p, 'w', encoding='utf-8').write(s)
print('backend uses SkRenderersFactory')

# --- player screen: offset state, sheet, menu entry ---
p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace("import com.skplayer.app.playback.ThumbnailExtractor",
              "import com.skplayer.app.playback.ThumbnailExtractor\nimport com.skplayer.app.playback.SyncOffset\nimport com.skplayer.app.playback.SyncOffsetPolicy\nimport com.skplayer.app.playback.SyncTarget", 1)

# subtitle offset state (per media, persisted under a hashed key)
s = s.replace("""    val thumbnailExtractor = remember { ThumbnailExtractor(context) }""",
"""    val thumbnailExtractor = remember { ThumbnailExtractor(context) }
    // Subtitle timing: persisted per media under a hashed key and read live by the
    // decoder wrapper, so a change applies to the next cue without a reload.
    var subtitleOffsetMs by remember(uri) {
        mutableStateOf(
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE)
                .getLong(SyncOffsetPolicy.key(uri.toString(), SyncTarget.SUBTITLE), 0L),
        )
    }
    var subtitleSyncSheetOpen by remember { mutableStateOf(false) }""", 1)

# backend needs the live offset
s = s.replace("    val backend = remember { Media3Backend(context) }",
              "    val backend = remember { Media3Backend(context, subtitleOffsetMs = { subtitleOffsetMs }) }", 1)

# menu entry
s = s.replace("""                                equalizerLabel = equalizer.state().presetName,""",
"""                                subtitleSyncLabel = SyncOffset.of(SyncTarget.SUBTITLE, subtitleOffsetMs).label(),
                                onSubtitleSync = { subtitleSyncSheetOpen = true },
                                equalizerLabel = equalizer.state().presetName,""", 1)

s = s.replace("""    equalizerLabel: String,
    onEqualizer: () -> Unit,""",
"""    subtitleSyncLabel: String,
    onSubtitleSync: () -> Unit,
    equalizerLabel: String,
    onEqualizer: () -> Unit,""", 1)

s = s.replace("""            DropdownMenuItem(
                text = { Text("Equalizer · $equalizerLabel") },""",
"""            DropdownMenuItem(
                text = { Text("Subtitle timing · $subtitleSyncLabel") },
                leadingIcon = { Icon(Icons.Filled.Subtitles, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onSubtitleSync()
                },
            )
            DropdownMenuItem(
                text = { Text("Equalizer · $equalizerLabel") },""", 1)

# sheet host
s = s.replace("""    if (equalizerSheetOpen) {""",
"""    if (subtitleSyncSheetOpen) {
        val current = SyncOffset.of(SyncTarget.SUBTITLE, subtitleOffsetMs)
        fun commit(offset: SyncOffset) {
            subtitleOffsetMs = offset.offsetMs
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit()
                .putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.SUBTITLE), offset.offsetMs)
                .apply()
        }
        SubtleSheet(title = "Subtitle timing", onClose = { subtitleSyncSheetOpen = false }) {
            Text(
                current.label(),
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
            )
            Text(
                "Shifts every subtitle cue. Positive shows them later.",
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

    if (equalizerSheetOpen) {""", 1)

# small shared sheet + pill helpers
s = s.rstrip('\n') + '''

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtleSheet(
    title: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Panel,
        contentColor = TextPrimary,
        scrimColor = Color(0x99040A14),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 28.dp),
        ) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ActionPill(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x33FFFFFF))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
'''
io.open(p, 'w', encoding='utf-8').write(s)
print('subtitle sync wired')
