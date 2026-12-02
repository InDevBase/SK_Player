import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

# --- 1. ownership transitions instead of a raw holder lookup (P3-02) ---
old = """    val useBackgroundEngine = remember { BackgroundPlayback.isEnabled(context) }
    val engineHolder = remember { if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null }"""
new = """    val useBackgroundEngine = remember { BackgroundPlayback.isEnabled(context) }
    // P3-02: ownership is explicit. Entering with background audio enabled releases any
    // previous engine first; entering without it stops the service and releases the
    // process-owned engine, so a local engine and a background engine never coexist.
    val engineHolder = remember {
        PlaybackOwnership.enter(
            context = context,
            to = PlaybackOwnershipPolicy.desiredOwner(useBackgroundEngine),
            startService = { ctx ->
                // Started on READY (see below), not here: a foreground service that
                // never begins playback would hit the platform's start deadline.
            },
            stopService = { ctx ->
                runCatching { ctx.stopService(Intent(ctx, PlaybackService::class.java)) }
            },
        )
        if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null
    }"""
if old in s:
    s = s.replace(old, new, 1)

# --- 2. service start only once there is something to play (P3-03) ---
old2 = """    // The media service promotes the same engine to a foreground playback session,
    // which is what keeps decoding alive with the screen off.
    LaunchedEffect(useBackgroundEngine) {
        if (useBackgroundEngine) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, PlaybackService::class.java),
                )
            }
        }
    }"""
new2 = """    // The media service promotes the same engine to a foreground playback session,
    // which is what keeps decoding alive with the screen off. It is started when the
    // player is actually ready (or playing), never on a bare screen open: a foreground
    // service that has nothing to play violates the platform's start deadline.
    var serviceStartError by remember { mutableStateOf<String?>(null) }
    fun ensureBackgroundService() {
        if (!useBackgroundEngine) return
        if (!Notifications.canPost(context)) {
            // Android 13+ without the notification permission: a foreground media
            // service cannot show its controls, so stay in the foreground instead of
            // starting something the user cannot control.
            serviceStartError = "Allow notifications to keep audio playing in the background"
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, PlaybackService::class.java),
            )
        }.onFailure {
            // Never swallowed: the user is told background audio did not start.
            serviceStartError = "Background audio could not start"
        }
    }"""
if old2 in s:
    s = s.replace(old2, new2, 1)

# --- 3. start it from READY / first playing ---
old3 = """                if (state == Player.STATE_READY) {
                    prepared = true"""
new3 = """                if (state == Player.STATE_READY) {
                    prepared = true
                    ensureBackgroundService()"""
if old3 in s:
    s = s.replace(old3, new3, 1)

old4 = """            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
                if (value) prepared = true
            }"""
new4 = """            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
                if (value) {
                    prepared = true
                    ensureBackgroundService()
                }
            }"""
if old4 in s:
    s = s.replace(old4, new4, 1)

# --- 4. reopen the same media without restarting it (P3-05) ---
old5 = """        replaceMedia(uri, subtitleUri, start)"""
new5 = """        // P3-05: with the process-owned engine the media may already be loaded (the
        // user is reopening the player from the notification or the now-playing bar).
        // Replacing it would restart playback from the saved position; attach instead.
        val alreadyLoaded = useBackgroundEngine &&
            player.currentMediaItem?.mediaId == key &&
            player.playbackState != Player.STATE_IDLE
        if (!alreadyLoaded) {
            replaceMedia(uri, subtitleUri, start)
        }"""
if old5 in s:
    s = s.replace(old5, new5, 1)

# --- 5. ownership exit on dispose ---
old6 = """            savePosition()
            player.setPlaybackSpeed(1f)
            thumbnailExtractor.release()"""
new6 = """            savePosition()
            player.setPlaybackSpeed(1f)
            PlaybackOwnership.onScreenExit()
            thumbnailExtractor.release()"""
if old6 in s:
    s = s.replace(old6, new6, 1)

# --- 6. queue manager ---
old7 = """    val equalizer = remember {
        engineHolder?.equalizer ?: PlatformEqualizer(context)
    }"""
new7 = """    val equalizer = remember {
        engineHolder?.equalizer ?: PlatformEqualizer(context)
    }
    // The queue is shared with the library and the service when the process owns the
    // engine; a screen-local manager keeps the same persisted order otherwise.
    val queueManager = remember {
        engineHolder?.queue ?: PlaybackQueueManager(context, player)
    }
    var queueRevision by remember { mutableStateOf(0) }
    var queueSheetOpen by remember { mutableStateOf(false) }"""
if old7 in s:
    s = s.replace(old7, new7, 1)

# --- 7. queue menu entry ---
old8 = """                                subtitleStyleLabel = "${subtitleStyle.textSizeSp.toInt()} sp","""
new8 = """                                queueLabel = "${queueManager.state.items.size}",
                                onQueue = { queueSheetOpen = true },
                                subtitleStyleLabel = "${subtitleStyle.textSizeSp.toInt()} sp","""
if old8 in s:
    s = s.replace(old8, new8, 1)

old9 = """    subtitleStyleLabel: String,
    onSubtitleStyle: () -> Unit,"""
new9 = """    queueLabel: String,
    onQueue: () -> Unit,
    subtitleStyleLabel: String,
    onSubtitleStyle: () -> Unit,"""
if old9 in s:
    s = s.replace(old9, new9, 1)

old10 = """            DropdownMenuItem(
                text = { Text("Subtitle style · $subtitleStyleLabel") },"""
new10 = """            DropdownMenuItem(
                text = { Text("Queue · $queueLabel items") },
                leadingIcon = { Icon(Icons.Filled.List, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onQueue()
                },
            )
            DropdownMenuItem(
                text = { Text("Subtitle style · $subtitleStyleLabel") },"""
if old10 in s:
    s = s.replace(old10, new10, 1)

# --- 8. queue sheet ---
old11 = """    if (subtitleStyleSheetOpen) {"""
new11 = """    if (queueSheetOpen) {
        val queueState = queueManager.state
        SubtleSheet(title = "Queue", onClose = { queueSheetOpen = false }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill(if (queueState.shuffle) "Shuffle · on" else "Shuffle · off") {
                    queueManager.setShuffle(!queueState.shuffle)
                    queueRevision++
                }
                ActionPill(
                    when (queueState.repeat) {
                        1 -> "Repeat · all"
                        2 -> "Repeat · one"
                        else -> "Repeat · off"
                    },
                ) {
                    queueManager.setRepeat((queueState.repeat + 1) % 3)
                    queueRevision++
                }
            }
            Spacer(Modifier.height(10.dp))
            if (queueState.items.isEmpty()) {
                Text(
                    "Nothing queued yet. Opening a folder fills the queue.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            } else {
                queueState.items.take(40).forEachIndexed { index, item ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${if (index == queueState.index) "▶ " else ""}${item.title}",
                            color = if (index == queueState.index) Accent else TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    queueManager.move(index, index - 1)
                                    queueRevision++
                                }
                            },
                            enabled = index > 0,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", tint = TextSecondary)
                        }
                        IconButton(
                            onClick = {
                                if (index < queueState.items.lastIndex) {
                                    queueManager.move(index, index + 1)
                                    queueRevision++
                                }
                            },
                            enabled = index < queueState.items.lastIndex,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", tint = TextSecondary)
                        }
                        IconButton(
                            onClick = {
                                queueManager.removeAt(index)
                                queueRevision++
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove from queue", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }

    if (subtitleStyleSheetOpen) {"""
if old11 in s:
    s = s.replace(old11, new11, 1)

# --- imports ---
imports = [
    ("import com.skplayer.app.playback.PlatformEqualizer",
     "import com.skplayer.app.playback.PlatformEqualizer\nimport com.skplayer.app.playback.PlaybackOwnership\nimport com.skplayer.app.playback.PlaybackOwnershipPolicy\nimport com.skplayer.app.playback.PlaybackQueueManager"),
    ("import com.skplayer.app.service.PlaybackService",
     "import com.skplayer.app.service.PlaybackService\nimport com.skplayer.app.service.Notifications"),
]
for old_i, new_i in imports:
    if new_i.split('\n')[-1] not in s:
        s = s.replace(old_i, new_i, 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('player screen patched for P3 lifecycle + queue')
