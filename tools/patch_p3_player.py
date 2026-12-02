import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

# service start when the background engine is in use
old = "    val player = remember(backend) { backend.exoPlayer }"
new = """    val player = remember(backend) { backend.exoPlayer }
    // The media service promotes the same engine to a foreground playback session,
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
if old in s:
    s = s.replace(old, new, 1)

# equalizer belongs to the engine owner
old2 = "    val equalizer = remember { PlatformEqualizer(context) }"
new2 = """    val equalizer = remember {
        engineHolder?.equalizer ?: PlatformEqualizer(context)
    }"""
if old2 in s:
    s = s.replace(old2, new2, 1)

# only the screen-owned engine is attached here
old3 = """            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                // Media3 reports the real session; the effect is (re)created here,
                // never guessed, and released when the session goes away.
                equalizer.attachAudioSession(audioSessionId)
                equalizerRevision++
            }"""
new3 = """            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                // With the process-owned engine the holder attaches the effect (it
                // outlives this screen); otherwise this screen owns it.
                if (!useBackgroundEngine) {
                    equalizer.attachAudioSession(audioSessionId)
                }
                equalizerRevision++
            }"""
if old3 in s:
    s = s.replace(old3, new3, 1)

# release only what this screen owns
old4 = """            savePosition()
            player.setPlaybackSpeed(1f)
            equalizer.release()
            thumbnailExtractor.release()
            backend.release()"""
new4 = """            savePosition()
            player.setPlaybackSpeed(1f)
            thumbnailExtractor.release()
            if (!useBackgroundEngine) {
                equalizer.release()
                backend.release()
            }"""
if old4 in s:
    s = s.replace(old4, new4, 1)

# settings sheet: opt-in switch
old5 = '                                subtitleStyleLabel = "${subtitleStyle.textSizeSp.toInt()} sp",'
new5 = """                                backgroundAudio = BackgroundPlayback.isEnabled(context),
                                onBackgroundAudio = { enabled ->
                                    BackgroundPlayback.setEnabled(context, enabled)
                                },
                                subtitleStyleLabel = "${subtitleStyle.textSizeSp.toInt()} sp","""
if old5 in s:
    s = s.replace(old5, new5, 1)

old6 = """    subtitleStyleLabel: String,
    onSubtitleStyle: () -> Unit,"""
new6 = """    backgroundAudio: Boolean,
    onBackgroundAudio: (Boolean) -> Unit,
    subtitleStyleLabel: String,
    onSubtitleStyle: () -> Unit,"""
if old6 in s:
    s = s.replace(old6, new6, 1)

# imports
if "import com.skplayer.app.playback.BackgroundPlayback" not in s:
    s = s.replace("import com.skplayer.app.playback.PlatformEqualizer",
                  "import com.skplayer.app.playback.BackgroundPlayback\nimport com.skplayer.app.playback.PlatformEqualizer", 1)
if "import com.skplayer.app.playback.PlaybackEngineHolder" not in s:
    s = s.replace("import com.skplayer.app.playback.PlatformEqualizer",
                  "import com.skplayer.app.playback.PlatformEqualizer\nimport com.skplayer.app.playback.PlaybackEngineHolder", 1)
if "import com.skplayer.app.service.PlaybackService" not in s:
    s = s.replace("import com.skplayer.app.formatDuration",
                  "import com.skplayer.app.service.PlaybackService\nimport com.skplayer.app.formatDuration", 1)
for imp in ["import android.content.Intent", "import androidx.core.content.ContextCompat"]:
    if imp not in s.split('\n'):
        s = s.replace("import android.content.Context\n", "import android.content.Context\n" + imp + "\n", 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('player screen patched')
