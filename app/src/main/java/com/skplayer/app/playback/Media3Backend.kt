package com.skplayer.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The Media3 (ExoPlayer 1.4.1) implementation of [PlaybackBackend].
 *
 * Engine settings, both taken from documented Media3 behaviour:
 *
 * - `setEnableDecoderFallback(true)` — Media3 tries its next priority decoder
 *   (normally the platform software decoder) when the primary decoder fails to
 *   initialise. This is a **real** engine behaviour; the app does not select the
 *   codec itself on the retry path (see [PlaybackRetry]).
 * - `setExtensionRendererMode(OFF)` — no Media3 extension decoder is packaged, so
 *   the mode is explicit rather than defaulted.
 *
 * Audit E05: the decoder that is *actually* initialised is captured from
 * `AnalyticsListener.onVideoDecoderInitialized`, never inferred from the file.
 */
@UnstableApi
class Media3Backend(
    context: Context,
    private val onFailure: (PlaybackFailure) -> Unit = {},
    /** Subtitle offset in milliseconds, read live on every decoded cue. */
    private val subtitleOffsetMs: () -> Long = { 0L },
    /** Audio offset in milliseconds; positive delays audio. */
    private val audioOffsetMs: () -> Long = { 0L },
    /** Order decoders software-first. Read at construction by Media3 (B-12). */
    private val preferSoftwareDecoder: Boolean = false,
) : PlaybackBackend {

    private val appContext = context.applicationContext

    private val player: ExoPlayer = ExoPlayer.Builder(
        appContext,
        SyncAwareRenderersFactory(
            appContext,
            subtitleOffsetUs = { subtitleOffsetMs() * 1_000L },
            audioOffsetMs = audioOffsetMs,
            preferSoftwareDecoder = preferSoftwareDecoder,
        )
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
        // Real device-behaviour handling (Media3 built-ins, no custom code):
        // pause when headphones are unplugged, and keep the CPU awake while playing.
        setHandleAudioBecomingNoisy(true)
        setWakeMode(C.WAKE_MODE_LOCAL)
        addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val failure = PlaybackFailureClassifier.classify(error.errorCode)
                onFailure(failure)
                // G6-03: a screen can attach to an engine it did not build (background audio),
                // so the failure channel must be settable after construction as well.
                externalFailure?.invoke(failure)
            }
        })
    }

    override val name: String = "Media3 1.4.1"

    /** The underlying player, for the existing PlayerView binding. */
    val exoPlayer: ExoPlayer get() = player

    /**
     * The decoder state, observable so the UI reacts to real decoder changes
     * instead of reading once (audit item 3).
     */
    val decoderStatus = MutableStateFlow(DecoderStatusClassifier.unknown())

    /**
     * Bumped on every media replacement and on release. Analytics callbacks that
     * belong to an older generation are dropped, so a late event from the previous
     * video can never label the current one.
     */
    private val generation = AtomicInteger(0)

    @Volatile
    private var audioDecoderName: String? = null

    /** The video decoder Media3 reported as initialised, else unknown. */
    override fun activeDecoder(): DecoderStatus = decoderStatus.value

    /** Audio decoder name, for diagnostics only. */
    fun activeAudioDecoder(): String? = audioDecoderName

    /** Media id the current generation belongs to; used to drop stale events. */
    @Volatile
    private var generationMediaId: String? = null

    init {
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                // The check uses the event's OWN timeline identity, not the player's
                // current item: `currentMediaItem` may already point at the next
                // video while this callback still describes the previous decoder,
                // which would label the new media with the old codec.
                if (eventMediaId(eventTime) != generationMediaId) return
                decoderStatus.value = DecoderStatusClassifier.active(
                    codecName = decoderName,
                    mimeType = currentVideoMime(),
                    capabilities = CodecProbe.cachedOrNull().orEmpty(),
                )
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                if (eventMediaId(eventTime) != generationMediaId) return
                audioDecoderName = decoderName
            }
        })
    }

    /**
     * The media id carried by the analytics event itself.
     *
     * Returns null when the event has no usable timeline, which the callers treat
     * as "not mine": reporting a decoder under an unknown media is worse than
     * reporting none.
     */
    private fun eventMediaId(eventTime: AnalyticsListener.EventTime): String? = runCatching {
        val window = Timeline.Window()
        eventTime.timeline.getWindow(eventTime.windowIndex, window)
        window.mediaItem.mediaId
    }.getOrNull()

    private fun currentVideoMime(): String? = runCatching {
        val tracks = player.currentTracks
        tracks.groups.asSequence()
            .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
            ?.getTrackFormat(0)
            ?.sampleMimeType
    }.getOrNull()

    /**
     * Tells the backend which media id the player is about to receive when the caller sets the
     * item itself (G5-01). Without it the decoder callbacks are dropped as belonging to another
     * generation, and the app could never report the component it really used.
     */
    /** Screens that attach to this engine can surface failures here (G6-03). */
    var externalFailure: ((PlaybackFailure) -> Unit)? = null

    fun noteMediaId(id: String) {
        // Repeat-one (and a timeline transition that keeps the same media id) reuses the
        // already-initialised decoders without emitting onVideoDecoderInitialized again.
        // Resetting here made the read-back fall to `none` while hardware playback continued.
        if (id == generationMediaId) return
        decoderStatus.value = DecoderStatusClassifier.unknown()
        audioDecoderName = null
        generation.incrementAndGet()
        generationMediaId = id
    }

    override fun setMedia(request: MediaRequest) {
        decoderStatus.value = DecoderStatusClassifier.unknown()
        audioDecoderName = null
        generation.incrementAndGet()
        generationMediaId = request.uri
        player.setMediaItem(MediaItems.of(request), request.startPositionMs.coerceAtLeast(0L))
        player.prepare()
    }

    override fun play() = player.play()

    override fun pause() = player.pause()

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs.coerceAtLeast(0L))

    override fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(if (speed.isFinite()) speed.coerceIn(0.25f, 2f) else 1f)
    }

    /**
     * Audit E03: the previous version built an override, never applied it, and
     * always used index 0 of the wrong group. This version resolves the actual
     * `Tracks.Group` and the actual track index inside it.
     */
    override fun selectAudio(trackId: String?) {
        val parameters = player.trackSelectionParameters.buildUpon()
        if (trackId == null) {
            // Default audio: clear our override, never disable audio.
            parameters.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        } else {
            val match = findTrack(C.TRACK_TYPE_AUDIO, trackId) ?: return
            parameters
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setOverrideForType(TrackSelectionOverride(match.group.mediaTrackGroup, match.index))
        }
        player.trackSelectionParameters = parameters.build()
    }

    /** `null` means subtitles off, which is a different state from "default track". */
    override fun selectText(trackId: String?) {
        val parameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (trackId == null) {
            parameters.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val match = findTrack(C.TRACK_TYPE_TEXT, trackId) ?: return
            parameters
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(match.group.mediaTrackGroup, match.index))
        }
        player.trackSelectionParameters = parameters.build()
    }

    private data class TrackMatch(val group: Tracks.Group, val index: Int)

    /**
     * Finds a track by the id the UI shows. `Format.id` is per track, so the index
     * inside the group is resolved instead of assumed to be 0.
     */
    private fun findTrack(type: Int, trackId: String): TrackMatch? {
        player.currentTracks.groups.forEach { group ->
            if (group.type != type) return@forEach
            for (index in 0 until group.length) {
                val format: Format = group.getTrackFormat(index)
                if (format.id == trackId) return TrackMatch(group, index)
            }
        }
        return null
    }

    override fun release() {
        // Audit item 3: a released backend reports nothing as active.
        generation.incrementAndGet()
        generationMediaId = null
        decoderStatus.value = DecoderStatusClassifier.unknown()
        audioDecoderName = null
        runCatching { player.release() }
    }
}
