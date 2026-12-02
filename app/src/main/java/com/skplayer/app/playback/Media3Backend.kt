package com.skplayer.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters

/**
 * The Media3 (ExoPlayer 1.4.1) implementation of [PlaybackBackend].
 *
 * Two deliberate engine settings, both from documented Media3 behaviour:
 *
 * - `setEnableDecoderFallback(true)` — Media3 tries the next lower-priority
 *   decoder (normally the platform software decoder) when the primary decoder
 *   fails to initialise. This is the *only* decoder fallback the app performs,
 *   and it is a real platform behaviour, not a fake "SW mode" switch.
 * - `setExtensionRendererMode(EXTENSION_RENDERER_MODE_OFF)` — no Media3 extension
 *   decoder is packaged (no FFmpeg/AV1 extension dependency), so the mode is set
 *   explicitly rather than relying on the default. `docs/OPEN_SOURCE_REUSE_AUDIT.md`
 *   records why an extension was not added: APK size, ARM64 build cost and a codec
 *   gap that is not yet measured on real devices.
 */
@UnstableApi
class Media3Backend(
    context: Context,
    private val onFailure: (PlaybackFailure) -> Unit = {},
) : PlaybackBackend {

    private val appContext = context.applicationContext

    private val player: ExoPlayer = ExoPlayer.Builder(
        appContext,
        DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF),
    ).build().apply {
        setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true,
        )
        setSeekParameters(SeekParameters.EXACT)
        addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                onFailure(PlaybackFailureClassifier.classify(error.errorCode))
            }
        })
    }

    override val name: String = "Media3 1.4.1"

    /** The underlying player, for the existing PlayerView binding. */
    val exoPlayer: ExoPlayer get() = player

    private var decoder: DecoderDecision? = null

    override fun setMedia(request: MediaRequest) {
        val itemBuilder = MediaItem.Builder()
            .setUri(request.uri)
            .setMediaId(request.uri)
        request.subtitleUri?.let { subtitle ->
            itemBuilder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle))
                        .setMimeType(if (subtitle.endsWith(".vtt", true)) "text/vtt" else "application/x-subrip")
                        .build(),
                ),
            )
        }
        player.setMediaItem(itemBuilder.build(), request.startPositionMs.coerceAtLeast(0L))
        player.prepare()
    }

    override fun play() {
        player.play()
    }

    override fun pause() {
        player.pause()
    }

    override fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
    }

    override fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(if (speed.isFinite()) speed.coerceIn(0.25f, 2f) else 1f)
    }

    override fun selectAudio(trackId: String?) {
        selectTrack(C.TRACK_TYPE_AUDIO, trackId)
    }

    override fun selectText(trackId: String?) {
        selectTrack(C.TRACK_TYPE_TEXT, trackId)
    }

    private fun selectTrack(type: Int, trackId: String?) {
        val parameters = player.trackSelectionParameters
        val builder = parameters.buildUpon()
        val override = if (trackId == null) {
            null
        } else {
            player.currentTracks.groups
                .asSequence()
                .filter { it.type == type }
                .flatMap { group -> (0 until group.length).asSequence().map { group.getTrackFormat(it) } }
                .firstOrNull { it.id == trackId }
                ?.let { format ->
                    androidx.media3.common.TrackSelectionOverride(
                        player.currentTracks.groups.first { group ->
                            group.type == type &&
                                (0 until group.length).any { group.getTrackFormat(it).id == format.id }
                        }.mediaTrackGroup,
                        0,
                    )
                }
        }
        builder.setTrackTypeDisabled(type, trackId == null && type == C.TRACK_TYPE_TEXT)
        player.trackSelectionParameters = builder.build()
    }

    override fun release() {
        runCatching { player.release() }
    }

    override fun activeDecoder(): DecoderDecision? = decoder

    internal fun recordDecoder(decision: DecoderDecision) {
        decoder = decision
    }
}
