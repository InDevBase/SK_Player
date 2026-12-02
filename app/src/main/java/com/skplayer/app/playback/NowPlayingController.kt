package com.skplayer.app.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.skplayer.app.service.PlaybackService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The UI side of the P3 playback session.
 *
 * A `MediaController` binds to [PlaybackService]'s `MediaSession` from the library
 * screen, which is what makes background audio observable and controllable outside
 * the player: the bar shows the current title and its play/pause state, and the
 * buttons drive the same single engine the session owns.
 *
 * Lifecycle: connected once per screen, released with it. If the session is not
 * running (background audio off, or nothing played yet) the connection simply fails
 * and [state] stays idle — the bar hides itself, nothing is created.
 */
@OptIn(UnstableApi::class)
class NowPlayingController(private val context: Context) {

    data class State(
        val connected: Boolean = false,
        val title: String? = null,
        val playing: Boolean = false,
    ) {
        val visible: Boolean get() = connected && !title.isNullOrBlank()
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = publish()
        override fun onIsPlayingChanged(isPlaying: Boolean) = publish()
        override fun onPlaybackStateChanged(playbackState: Int) = publish()
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private var controller: MediaController? = null
    private var future: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null

    /** Guards against a connection completing after the screen was disposed. */
    @Volatile
    private var released = false

    /** Connects once. Safe to call repeatedly. */
    fun connect() {
        if (controller != null || future != null) return
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        val pending = MediaController.Builder(context, token).buildAsync()
        future = pending
        pending.addListener(
            {
                if (released) {
                    // Disposed while connecting: release the late controller instead
                    // of leaking a session connection.
                    runCatching { pending.get() }.getOrNull()?.let { late ->
                        runCatching { late.release() }
                    }
                    return@addListener
                }
                controller = runCatching { pending.get() }.getOrNull()?.also { it.addListener(listener) }
                publish()
            },
            androidx.core.content.ContextCompat.getMainExecutor(context),
        )
    }

    fun playPause() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    /** Reopens the session's current item is the app's job; the bar only controls it. */
    fun currentTitle(): String? = _state.value.title

    private fun publish() {
        val player = controller ?: return
        if (released) return
        // P3-05: never show the media id (a URI) — only the sanitised title.
        val title = runCatching { player.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } }
            .getOrNull()
        _state.value = State(
            connected = true,
            title = title,
            playing = player.isPlaying,
        )
    }

    fun release() {
        released = true
        val player = controller
        controller = null
        if (player != null) {
            runCatching { player.removeListener(listener) }
            runCatching { player.release() }
        }
        future?.let { runCatching { MediaController.releaseFuture(it) } }
        future = null
        _state.value = State()
    }
}
