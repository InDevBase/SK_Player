import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace("import com.skplayer.app.playback.SyncTarget",
              "import com.skplayer.app.playback.SyncTarget\nimport com.skplayer.app.playback.SubtitleStyle\nimport com.skplayer.app.playback.SubtitleStyleStore\nimport com.skplayer.app.playback.SubtitleStyling", 1)

# state
s = s.replace("    val thumbnailExtractor = remember { ThumbnailExtractor(context) }",
"""    val thumbnailExtractor = remember { ThumbnailExtractor(context) }
    // Advanced subtitle styling, applied to Media3's own SubtitleView.
    val subtitleStyleStore = remember { SubtitleStyleStore(context) }
    var subtitleStyle by remember { mutableStateOf(subtitleStyleStore.load()) }
    var subtitleStyleSheetOpen by remember { mutableStateOf(false) }
    fun commitSubtitleStyle(next: SubtitleStyle) {
        subtitleStyle = next.clamped()
        subtitleStyleStore.save(subtitleStyle)
    }""", 1)

# view factory: apply the persisted style instead of the fixed padding
s = s.replace("""                        subtitleView?.setBottomPaddingFraction(0.16f)""",
"""                        subtitleView?.let { subtitles ->
                            SubtitleStyling.apply(subtitles, subtitleStyleStore.load())
                        }""", 1)

# re-apply on change
s = s.replace("""    val configuration = LocalConfiguration.current""",
"""    LaunchedEffect(subtitleStyle) {
        playerViewHolder[0]?.subtitleView?.let { view ->
            SubtitleStyling.apply(view, subtitleStyle)
        }
    }

    val configuration = LocalConfiguration.current""", 1)

# menu entry
s = s.replace("""                                audioSyncLabel = SyncOffset.of(SyncTarget.AUDIO, audioOffsetMs).label(),""",
"""                                subtitleStyleLabel = "${subtitleStyle.textSizeSp.toInt()} sp",
                                onSubtitleStyle = { subtitleStyleSheetOpen = true },
                                audioSyncLabel = SyncOffset.of(SyncTarget.AUDIO, audioOffsetMs).label(),""", 1)

s = s.replace("""    audioSyncLabel: String,
    onAudioSync: () -> Unit,""",
"""    subtitleStyleLabel: String,
    onSubtitleStyle: () -> Unit,
    audioSyncLabel: String,
    onAudioSync: () -> Unit,""", 1)

s = s.replace("""            DropdownMenuItem(
                text = { Text("Audio timing · $audioSyncLabel") },""",
"""            DropdownMenuItem(
                text = { Text("Subtitle style · $subtitleStyleLabel") },
                leadingIcon = { Icon(Icons.Filled.FormatSize, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onSubtitleStyle()
                },
            )
            DropdownMenuItem(
                text = { Text("Audio timing · $audioSyncLabel") },""", 1)

# sheet
s = s.replace("""    if (audioSyncSheetOpen) {""",
"""    if (subtitleStyleSheetOpen) {
        SubtleSheet(title = "Subtitle style", onClose = { subtitleStyleSheetOpen = false }) {
            Text(
                "Size · ${subtitleStyle.textSizeSp.toInt()} sp",
                color = TextSecondary,
                fontSize = 12.sp,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                ActionPill("Smaller") { commitSubtitleStyle(SubtitleStyling.nextSize(subtitleStyle, false)) }
                ActionPill("Larger") { commitSubtitleStyle(SubtitleStyling.nextSize(subtitleStyle, true)) }
                ActionPill("Colour") { commitSubtitleStyle(SubtitleStyling.cyclingColor(subtitleStyle)) }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                ActionPill(if (subtitleStyle.bold) "Bold · on" else "Bold · off") {
                    commitSubtitleStyle(subtitleStyle.copy(bold = !subtitleStyle.bold))
                }
                ActionPill(if (subtitleStyle.backgroundEnabled) "Box · on" else "Box · off") {
                    commitSubtitleStyle(
                        subtitleStyle.copy(backgroundEnabled = !subtitleStyle.backgroundEnabled),
                    )
                }
                ActionPill(if (subtitleStyle.useEmbeddedStyle) "File style · on" else "File style · off") {
                    commitSubtitleStyle(
                        subtitleStyle.copy(useEmbeddedStyle = !subtitleStyle.useEmbeddedStyle),
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                ActionPill("Lower") {
                    commitSubtitleStyle(subtitleStyle.copy(bottomFraction = subtitleStyle.bottomFraction - 0.04f))
                }
                ActionPill("Higher") {
                    commitSubtitleStyle(subtitleStyle.copy(bottomFraction = subtitleStyle.bottomFraction + 0.04f))
                }
                ActionPill("Reset") { commitSubtitleStyle(SubtitleStyle()) }
            }
            Text(
                "File style uses the styling authored in ASS/SSA subtitles; turning it off " +
                    "applies your choices to every file.",
                color = TextSecondary.copy(alpha = 0.75f),
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }

    if (audioSyncSheetOpen) {""", 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('subtitle styling wired')
