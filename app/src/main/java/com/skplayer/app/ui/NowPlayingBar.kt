package com.skplayer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.playback.BackgroundPlayback
import com.skplayer.app.playback.NowPlayingController

/**
 * "Now playing" strip for the library while background audio is running (P3).
 *
 * This is the legacy 4.1 `MediaController` consumer: it binds to the playback service's
 * session and shows — and controls — the same single engine the player uses. It is kept for
 * the 4.1 builds only: the 4.2 `preview` and `release` build types return immediately (their
 * integrated player owns background audio through Player4NotificationService), and when
 * background audio is off or the session is not running nothing is shown and no connection
 * is attempted.
 */
@Composable
fun NowPlayingBar(onOpenPlayer: (() -> Unit)? = null) {
    val context = LocalContext.current
    // Preview (4.2) build: the integrated player owns background audio through
    // Player4NotificationService. Binding the legacy PlaybackService here (a MediaSessionService)
    // created a second notification (id 1001) next to the 4.2 one (4201) and restored an old
    // paused queue into the shared engine, which made a file opened from an external VIEW start
    // paused. The release/debug 4.1 builds keep the bar and their session unchanged.
    if (com.skplayer.app.BuildConfig.BUILD_TYPE == "preview" ||
        com.skplayer.app.BuildConfig.BUILD_TYPE == "release") return
    if (!BackgroundPlayback.isEnabled(context)) return

    val controller = remember { NowPlayingController(context) }
    val state by controller.state.collectAsState()

    LaunchedEffect(Unit) { controller.connect() }
    DisposableEffect(Unit) { onDispose { controller.release() } }

    if (!state.visible) return

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B1626))
            .clickable(enabled = onOpenPlayer != null) { onOpenPlayer?.invoke() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                state.title.orEmpty(),
                color = Color(0xFFF2F5FA),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (state.playing) "Playing in background" else "Paused",
                color = Color(0xFF9AA7BC),
                fontSize = 11.sp,
            )
        }
        // 48dp touch target around a 40dp glyph (release candidate): a 40dp clickable is below the
        // minimum interactive size every platform guideline asks for, and this control is used with
        // the screen off, where hitting it matters most. The description is set once - it used to be
        // overwritten with a bare "Pause", which told a screen reader less than the icon already did.
        Icon(
            imageVector = if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (state.playing) "Pause background audio" else "Resume background audio",
            tint = Color(0xFFF2F5FA),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clickable(role = Role.Button) { controller.playPause() },
        )
    }
}
