package com.skplayer.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem

/**
 * Builds the `MediaItem` for a request, so the UI path and the service path create
 * byte-identical items (media id, subtitle configuration and MIME included).
 */
object MediaItems {

    fun of(request: MediaRequest): MediaItem {
        val builder = MediaItem.Builder()
            .setUri(request.uri)
            .setMediaId(request.uri)
        request.subtitleUri?.let { subtitle ->
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle))
                        .setMimeType(SubtitleMime.of(subtitle))
                        .setLanguage("und")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
        }
        return builder.build()
    }

    fun of(uri: String, subtitleUri: String? = null): MediaItem =
        of(MediaRequest(uri = uri, subtitleUri = subtitleUri))
}

/**
 * The single playback engine owner (P3).
 *
 * One `ExoPlayer` (inside [Media3Backend]), one equalizer and one pair of sync
 * offsets exist for the whole process, whether the player screen is visible or the
 * service is running in the background. The service wraps that engine in a
 * `MediaSession`; because both live in the same process they share the same player
 * instance, so there is no handover, no second player and no duplicated state.
 *
 * The sync offsets are read from the persisted preferences on every cue/buffer, so a
 * change made in the settings sheet applies to the engine even while the UI is gone.
 */
@androidx.media3.common.util.UnstableApi
class PlaybackEngineHolder private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val syncPrefs = appContext.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE)

    val equalizer = PlatformEqualizer(appContext)

    val backend: Media3Backend = Media3Backend(
        appContext,
        subtitleOffsetMs = { offsetForSyncKey(SyncTarget.SUBTITLE) },
        audioOffsetMs = { offsetForSyncKey(SyncTarget.AUDIO) },
    )

    init {
        backend.exoPlayer.addListener(object : androidx.media3.common.Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                // The effect follows the real audio session, in the foreground and in
                // the background alike.
                equalizer.attachAudioSession(audioSessionId)
            }
        })
    }

    fun player(): Media3Backend = backend

    private fun offsetForSyncKey(target: SyncTarget): Long {
        val mediaId = runCatching { backend.exoPlayer.currentMediaItem?.mediaId }.getOrNull()
            ?: return 0L
        return syncPrefs.getLong(SyncOffsetPolicy.key(mediaId, target), 0L)
    }

    /** Releases everything this process owns. Called by the service on destroy. */
    fun release() {
        runCatching { equalizer.release() }
        backend.release()
    }

    companion object {
        @Volatile
        private var instance: PlaybackEngineHolder? = null

        /** The engine is created lazily on first use and then shared. */
        fun get(context: Context): PlaybackEngineHolder =
            instance ?: synchronized(this) {
                instance ?: PlaybackEngineHolder(context).also { instance = it }
            }

        /** True when an engine already exists (used to decide whether to restore a queue). */
        fun isCreated(): Boolean = instance != null
    }
}
