import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace("import com.skplayer.app.playback.PlatformEqualizer",
              "import com.skplayer.app.playback.PlatformEqualizer\nimport com.skplayer.app.playback.ThumbnailExtractor", 1)

# state
s = s.replace("""    val equalizer = remember { PlatformEqualizer(context) }""",
"""    val equalizer = remember { PlatformEqualizer(context) }
    // Seek preview thumbnails: extraction runs off the main thread, keyed by the
    // frame index, so dragging cancels the frames it no longer needs.
    val thumbnailExtractor = remember { ThumbnailExtractor(context) }
    var previewFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }""", 1)

# release with the player
s = s.replace("""            equalizer.release()
            backend.release()""",
"""            equalizer.release()
            thumbnailExtractor.release()
            backend.release()""", 1)

# load the frame while scrubbing (cancels automatically when the key changes)
s = s.replace("""        // Seeking preview.
        if (dragging && !inPip) {""",
"""        // Seek preview frame: the LaunchedEffect is keyed by the frame position and
        // duration, so a fast drag cancels the previous extraction instead of
        // queueing it. Nothing is extracted for live or unknown timelines.
        LaunchedEffect(dragging, seekPreview, durationMs, uriKey) {
            if (!dragging || inPip) {
                previewFrame = null
                return@LaunchedEffect
            }
            previewFrame = thumbnailExtractor.cached(
                mediaId = uriKey,
                positionMs = seekPreview,
                durationMs = durationMs,
            ) ?: thumbnailExtractor.thumbnail(
                mediaId = uriKey,
                source = uriKey,
                positionMs = seekPreview,
                durationMs = durationMs,
            )
        }

        // Seeking preview.
        if (dragging && !inPip) {""", 1)

# show the bitmap above the time
s = s.replace("""            ) {
                Text(
                    formatDuration(seekPreview),
                    color = TextPrimary,
                    style = TextStyle(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        fontFeatureSettings = "tnum",
                    ),
                )""",
"""            ) {
                previewFrame?.let { frame ->
                    Image(
                        bitmap = frame.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(bottom = 10.dp)
                            .width(160.dp)
                            .heightIn(max = 96.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
                Text(
                    formatDuration(seekPreview),
                    color = TextPrimary,
                    style = TextStyle(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        fontFeatureSettings = "tnum",
                    ),
                )""", 1)

# imports for Image/asImageBitmap/ContentScale/heightIn
for anchor, add in [
    ("import androidx.compose.foundation.Image", "import androidx.compose.foundation.Image"),
]:
    pass
if "import androidx.compose.foundation.Image" not in s:
    s = s.replace("import androidx.compose.foundation.background",
                  "import androidx.compose.foundation.Image\nimport androidx.compose.foundation.background", 1)
if "import androidx.compose.ui.graphics.asImageBitmap" not in s:
    s = s.replace("import androidx.compose.ui.graphics.Color",
                  "import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.asImageBitmap", 1)
if "import androidx.compose.ui.layout.ContentScale" not in s:
    s = s.replace("import androidx.compose.ui.graphics.asImageBitmap",
                  "import androidx.compose.ui.graphics.asImageBitmap\nimport androidx.compose.ui.layout.ContentScale", 1)
if "import androidx.compose.foundation.layout.heightIn" not in s:
    s = s.replace("import androidx.compose.foundation.layout.height",
                  "import androidx.compose.foundation.layout.height\nimport androidx.compose.foundation.layout.heightIn", 1)
if "import androidx.compose.foundation.layout.width" not in s:
    s = s.replace("import androidx.compose.foundation.layout.heightIn",
                  "import androidx.compose.foundation.layout.heightIn\nimport androidx.compose.foundation.layout.width", 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('thumbnails wired')
