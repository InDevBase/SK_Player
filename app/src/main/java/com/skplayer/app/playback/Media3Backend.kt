package com.skplayer.app.playback

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The Media3 (ExoPlayer 1.4.1) implementation of [PlaybackBackend].
 *
 * Engine settings, both taken from documented Media3 behaviour:
 *
 * - `setEnableDecoderFallback(true)` — Media3 tries its next priority decoder
 *   (normally the platform software decoder) when the primary decoder fails to
 *   initialise. On the retry path the app additionally reorders candidates
 *   software-first through the installed dynamic `MediaCodecSelector`
 *   (`forceSoftwarePreferred`); Media3's own fallback remains the second line.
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
    private val streamRuntime = StreamBoostRuntime(appContext)
    private val diagnosticsStore = StreamBoostDiagnosticsStore(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val random = java.util.Random()
    private val streamPrefs = StreamBoostPrefs(appContext)
    private val bandwidthMeter = DefaultBandwidthMeter.Builder(appContext).build()

    @Volatile
    private var released = false

    @Volatile
    private var forceSoftwarePreferred = false

    @Volatile
    private var lastPlayWhenReady = true

    @Volatile
    private var lastFailurePositionMs = -1L

    @Volatile
    private var peakBandwidthBps = 0L

    @Volatile
    private var videoCounters: DecoderCounters? = null

    @Volatile
    private var audioCounters: DecoderCounters? = null

    @Volatile
    var stereoMode = StereoMode.ORIGINAL

    @Volatile
    private var audioSink: AudioSink? = null

    private val audioUnderruns = AtomicInteger(0)
    private val syncSamples = AtomicInteger(0)
    private val syncSumMs = java.util.concurrent.atomic.AtomicLong(0L)
    private val syncMaxAbsMs = java.util.concurrent.atomic.AtomicLong(0L)
    private val metaFrames = AtomicInteger(0)
    private val syncBaseDiffUs = java.util.concurrent.atomic.AtomicLong(Long.MIN_VALUE)
    @Volatile
    private var lastSyncDiffMs: Long? = null

    /** R2-01: Authoritative presentation timestamp (ms) of the last rendered video frame. */
    @Volatile
    var lastRenderedVideoPtsMs: Long = C.TIME_UNSET
        private set

    /** R2-01: Last exact seek target (ms) and measured |renderedPts - target| accuracy error (ms). */
    @Volatile
    var lastExactSeekTargetMs: Long = C.TIME_UNSET
        private set

    @Volatile
    var lastFrameAccuracyErrorMs: Long = -1L
        private set

    @Volatile
    private var seekReconcilePhase: SeekAccuracyPolicy.Phase = SeekAccuracyPolicy.Phase.IDLE

    @Volatile
    private var seekReconcileTargetMs: Long = C.TIME_UNSET

    @Volatile
    private var seekReconcileAttempt: Int = 0

    @Volatile
    private var seekReconcileSeq: Int = 0

    /** Invoked on the main thread if a broken/keyframe-only stream cannot decode closer than rendered PTS. */
    var onSeekPositionReconciled: ((Long) -> Unit)? = null

    private var streamKind = StreamKind.VOD
    private var rebufferCount = 0
    private var lastRebufferAtMs = 0L
    private var wasBuffering = false
    private var hasPlaybackStarted = false
    private var reconnectAttemptsTotal = 0
    private var recoveriesTotal = 0
    private var networkAttempts = 0
    private var softwareAttempts = 0
    private var audioAttempts = 0
    private var subtitleAttempts = 0
    private var rescueTotalAttempts = 0
    private var pendingRescue: Runnable? = null
    private var preRescueTrackParams: androidx.media3.common.TrackSelectionParameters? = null
    private var lastOutcome = ""
    private var lastDiagnosticsCore: StreamBoostDiagnostics? = null
    private var sampleTick = 0
    private var rescueMediaKey: String? = null
    private var noticeOnRecovery = false

    /** Latest StreamBoost diagnostics snapshot (numeric, sanitised). */
    val diagnosticsState = MutableStateFlow<StreamBoostDiagnostics?>(null)

    /** Final sanitised failure message after Rescue gives up (or null). */
    @Volatile
    var lastFailureMessage: String? = null

    /** Human notice when rescue starts or recovers (toast surface in the player). */
    var externalRecoveryNotice: ((String) -> Unit)? = null

    private val player: ExoPlayer = ExoPlayer.Builder(
        appContext,
        SyncAwareRenderersFactory(
            appContext,
            subtitleOffsetUs = { subtitleOffsetMs() * 1_000L },
            audioOffsetMs = audioOffsetMs,
            stereoMode = { stereoMode },
            preferSoftwareDecoder = preferSoftwareDecoder,
            softwareFirstProvider = { forceSoftwarePreferred || preferSoftwareDecoder },
            onAudioSink = { audioSink = it },
        )
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF),
    ).apply {
        setBandwidthMeter(bandwidthMeter)
        // StreamBoost only replaces the default LoadControl when the user opted in. Standard
        // streaming keeps Media3's stock load control and buffer behavior untouched.
        if (streamRuntime.enabledAtStart) setLoadControl(streamRuntime.adaptiveLoadControl)
        val mediaSourceFactory = DefaultMediaSourceFactory(appContext, SkExtractorsFactory())
        val explicitSafeDataSourceFactory = streamRuntime.dataSourceFactory
            ?: androidx.media3.datasource.DefaultDataSource.Factory(
                appContext,
                androidx.media3.datasource.DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(false),
            )
        mediaSourceFactory.setDataSourceFactory(explicitSafeDataSourceFactory)
        setMediaSourceFactory(mediaSourceFactory)
    }.build().apply {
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
        // R2-01: Always observe actual rendered video frame PTS (lightweight volatile write) so
        // paused & playing seeks detect MatroskaExtractor subtitle-cue overshoots and recover
        // exact frame alignment within <= 250 ms across all build types.
        setVideoFrameMetadataListener(object : androidx.media3.exoplayer.video.VideoFrameMetadataListener {
            override fun onVideoFrameAboutToBeRendered(
                presentationTimeUs: Long,
                releaseTimeNs: Long,
                format: Format,
                mediaFormat: android.media.MediaFormat?,
            ) {
                if (released || presentationTimeUs < 0L) return
                val ptsMs = presentationTimeUs / 1_000L
                lastRenderedVideoPtsMs = ptsMs
                val phase = seekReconcilePhase
                val target = seekReconcileTargetMs
                if (phase != SeekAccuracyPolicy.Phase.IDLE && target >= 0L) {
                    val seq = seekReconcileSeq
                    val decision = SeekAccuracyPolicy.evaluateRenderedFrame(
                        phase = phase,
                        targetMs = target,
                        renderedPtsMs = ptsMs,
                        backscanAttempt = seekReconcileAttempt,
                        playWhenReady = lastPlayWhenReady,
                    )
                    when (decision) {
                        is SeekAccuracyPolicy.Decision.Accept -> {
                            seekReconcilePhase = SeekAccuracyPolicy.Phase.IDLE
                            lastFrameAccuracyErrorMs = decision.errorMs
                        }
                        is SeekAccuracyPolicy.Decision.BackscanProbe -> {
                            seekReconcilePhase = SeekAccuracyPolicy.Phase.AWAITING_KEYFRAME_PRELOAD
                            seekReconcileAttempt = decision.nextAttempt
                            mainHandler.post {
                                if (!released && seekReconcileSeq == seq) {
                                    runCatching {
                                        player.setSeekParameters(SeekParameters.PREVIOUS_SYNC)
                                        player.seekTo(decision.probeMs)
                                    }
                                }
                            }
                        }
                        is SeekAccuracyPolicy.Decision.CommitExactForward -> {
                            seekReconcilePhase = SeekAccuracyPolicy.Phase.AWAITING_FINAL_EXACT
                            mainHandler.post {
                                if (!released && seekReconcileSeq == seq) {
                                    runCatching {
                                        player.setSeekParameters(SeekParameters.EXACT)
                                        player.seekTo(decision.targetMs)
                                    }
                                }
                            }
                        }
                        is SeekAccuracyPolicy.Decision.ReconcileToRendered -> {
                            seekReconcilePhase = SeekAccuracyPolicy.Phase.IDLE
                            lastFrameAccuracyErrorMs = kotlin.math.abs(decision.renderedPtsMs - target)
                            mainHandler.post {
                                if (!released && seekReconcileSeq == seq) {
                                    onSeekPositionReconciled?.invoke(decision.renderedPtsMs)
                                }
                            }
                        }
                        SeekAccuracyPolicy.Decision.Ignore -> Unit
                    }
                }
                if (com.skplayer.app.BuildConfig.DEBUG) {
                    metaFrames.incrementAndGet()
                    val sink = audioSink ?: return
                    if (presentationTimeUs <= 0L) return
                    val audioUs = runCatching { sink.getCurrentPositionUs(false) }.getOrNull() ?: return
                    if (audioUs <= 0L) return
                    val diffUs = audioUs - presentationTimeUs
                    // The emulator's AudioSink reports a fixed clock origin offset; sync is the
                    // drift of (audio clock - video PTS) from its first measured sample.
                    syncBaseDiffUs.compareAndSet(Long.MIN_VALUE, diffUs)
                    val base = syncBaseDiffUs.get()
                    val driftMs = (diffUs - base) / 1_000L
                    lastSyncDiffMs = driftMs
                    if (kotlin.math.abs(driftMs) > 60_000L) return
                    syncSamples.incrementAndGet()
                    syncSumMs.addAndGet(driftMs)
                    val prev = syncMaxAbsMs.get()
                    if (kotlin.math.abs(driftMs) > prev) syncMaxAbsMs.compareAndSet(prev, kotlin.math.abs(driftMs))
                }
            }
        })
        addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                handlePlaybackError(error)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                lastPlayWhenReady = playWhenReady
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) {
                    if (!wasBuffering && lastPlayWhenReady && hasPlaybackStarted) {
                        rebufferCount += 1
                        lastRebufferAtMs = SystemClock.elapsedRealtime()
                    }
                    wasBuffering = true
                } else {
                    if (playbackState == Player.STATE_READY) {
                        hasPlaybackStarted = true
                        saveDiagnostics()
                    } else if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                        saveDiagnostics()
                    }
                    wasBuffering = false
                }
                sampleStreamState()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                sampleStreamState()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val key = mediaItem?.mediaId
                if (key != null && key != rescueMediaKey) {
                    // G26-01: engine-owned transitions (queue advance, background service) must
                    // advance the decoder generation even when the screen listener is detached.
                    noteMediaId(key)
                    // G25-02/03: a rescue belongs to the media item that failed. Moving to another
                    // item cancels any queued recovery and clears recovery bookkeeping.
                    pendingRescue?.let { mainHandler.removeCallbacks(it) }
                    pendingRescue = null
                    resetRescueBudget()
                    rescueMediaKey = key
                    forceSoftwarePreferred = false
                    hasPlaybackStarted = false
                    lastFailurePositionMs = -1L
                    noticeOnRecovery = false
                    lastOutcome = ""
                    // G25-01: audio muted for a rescued item must not leak into the next clip.
                    preRescueTrackParams?.let { saved ->
                        runCatching { player.trackSelectionParameters = saved }
                    }
                    preRescueTrackParams = null
                }
                sampleStreamState()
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

    /** Observable live audio decoder name so UI & diagnostics stay truthful. */
    val audioDecoderStatus = MutableStateFlow<String?>(null)

    /** The video decoder Media3 reported as initialised, else unknown. */
    override fun activeDecoder(): DecoderStatus = decoderStatus.value

    /** Audio decoder name, for diagnostics only. */
    fun activeAudioDecoder(): String? = audioDecoderName

    /** Media id the current generation belongs to; used to drop stale events. */
    @Volatile
    private var generationMediaId: String? = null

    private val streamSampler = object : Runnable {
        override fun run() {
            if (released) return
            sampleStreamState()
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    init {
        if (CodecProbe.cachedOrNull() == null) {
            StreamBoostRuntime.submitIo { runCatching { CodecProbe.prefetch() } }
        }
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
                val evId = eventMediaId(eventTime)
                if (generationMediaId != null && evId != generationMediaId) return
                decoderStatus.value = DecoderStatusClassifier.active(
                    codecName = decoderName,
                    mimeType = currentVideoMime(),
                    capabilities = CodecProbe.cachedOrNull().orEmpty(),
                )
            }

            override fun onVideoDecoderReleased(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
            ) {
                val evId = eventMediaId(eventTime)
                if (evId != null && generationMediaId != null && evId != generationMediaId) return
                if (decoderStatus.value.codecName == decoderName &&
                    player.playbackState == Player.STATE_IDLE
                ) {
                    decoderStatus.value = DecoderStatusClassifier.unknown()
                }
            }

            override fun onVideoDisabled(
                eventTime: AnalyticsListener.EventTime,
                decoderCounters: DecoderCounters,
            ) {
                val evId = eventMediaId(eventTime)
                if (evId != null && generationMediaId != null && evId != generationMediaId) return
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    decoderStatus.value = DecoderStatusClassifier.unknown()
                }
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                val evId = eventMediaId(eventTime)
                if (generationMediaId != null && evId != generationMediaId) return
                audioDecoderName = decoderName
                audioDecoderStatus.value = decoderName
            }

            override fun onAudioDecoderReleased(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
            ) {
                val evId = eventMediaId(eventTime)
                if (evId != null && generationMediaId != null && evId != generationMediaId) return
                if (audioDecoderName == decoderName &&
                    player.playbackState == Player.STATE_IDLE
                ) {
                    audioDecoderName = null
                    audioDecoderStatus.value = null
                }
            }

            override fun onAudioDisabled(
                eventTime: AnalyticsListener.EventTime,
                decoderCounters: DecoderCounters,
            ) {
                val evId = eventMediaId(eventTime)
                if (evId != null && generationMediaId != null && evId != generationMediaId) return
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    audioDecoderName = null
                    audioDecoderStatus.value = null
                }
            }

            override fun onVideoEnabled(
                eventTime: AnalyticsListener.EventTime,
                decoderCounters: DecoderCounters,
            ) {
                videoCounters = decoderCounters
            }

            override fun onAudioEnabled(
                eventTime: AnalyticsListener.EventTime,
                decoderCounters: DecoderCounters,
            ) {
                audioCounters = decoderCounters
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long,
            ) {
                audioUnderruns.incrementAndGet()
            }

            override fun onPositionDiscontinuity(
                eventTime: AnalyticsListener.EventTime,
                reason: Int,
            ) {
                resetSyncTelemetry()
            }
        })
        mainHandler.postDelayed(streamSampler, 1_000L)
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

    /** Screens that attach to this engine can surface failures here (G6-03). */
    var externalFailure: ((PlaybackFailure) -> Unit)? = null

    /**
     * Tells the backend which media id the player is about to receive when the caller sets the
     * item itself (G5-01). Without it the decoder callbacks are dropped as belonging to another
     * generation, and the app could never report the component it really used.
     */
    fun noteMediaId(id: String) {
        // Media3 reuses the already-initialised MediaCodec across consecutive same-codec items in
        // a queue without firing onVideoDecoderInitialized again. Clearing decoderStatus here left
        // the UI reporting `none/unknown` while hardware/software decode continued; instead rely on
        // onVideoDisabled / onVideoDecoderReleased / onVideoDecoderInitialized for exact codec life.
        if (id == generationMediaId) return
        resetSyncTelemetry()
        generation.incrementAndGet()
        generationMediaId = id
        val current = decoderStatus.value
        if (current.kind == DecoderStateKind.ACTIVE && !current.codecName.isNullOrBlank()) {
            val mime = currentVideoMime()
            if (mime != null && mime != current.mimeType) {
                decoderStatus.value = current.copy(mimeType = mime)
            }
        }
    }

    private fun resetSyncTelemetry() {
        syncSamples.set(0)
        syncSumMs.set(0L)
        syncMaxAbsMs.set(0L)
        metaFrames.set(0)
        syncBaseDiffUs.set(Long.MIN_VALUE)
        lastSyncDiffMs = null
        cancelExactSeekReconciliation()
        lastRenderedVideoPtsMs = C.TIME_UNSET
    }

    fun cancelExactSeekReconciliation() {
        seekReconcileSeq += 1
        seekReconcilePhase = SeekAccuracyPolicy.Phase.IDLE
        seekReconcileTargetMs = C.TIME_UNSET
        seekReconcileAttempt = 0
    }

    /**
     * Exact seek with rendered-PTS verification & bounded MKV subtitle-cue recovery (`R2-01`).
     * Guarantees rendered video frame agrees with [positionMs] within `<= 250 ms` across paused
     * and playing seeks, varied GOPs, and containers with non-keyframe subtitle CuePoints.
     */
    fun seekToExact(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        seekReconcileSeq += 1
        seekReconcileTargetMs = target
        lastExactSeekTargetMs = target
        seekReconcileAttempt = 0
        lastFrameAccuracyErrorMs = -1L
        seekReconcilePhase = SeekAccuracyPolicy.Phase.AWAITING_INITIAL_EXACT
        runCatching { player.setSeekParameters(SeekParameters.EXACT) }
        player.seekTo(target)
    }

    override fun setMedia(request: MediaRequest) {
        decoderStatus.value = DecoderStatusClassifier.unknown()
        audioDecoderName = null
        resetSyncTelemetry()
        // G28-03: a new media request always starts from the user's real track selection, even
        // when the same media id is loaded again after a muted rescue.
        preRescueTrackParams?.let { saved ->
            runCatching { player.trackSelectionParameters = saved }
        }
        preRescueTrackParams = null
        generation.incrementAndGet()
        generationMediaId = request.uri
        player.setMediaItem(MediaItems.of(request), request.startPositionMs.coerceAtLeast(0L))
        player.prepare()
    }

    override fun play() {
        cancelExactSeekReconciliation()
        player.play()
    }

    override fun pause() = player.pause()

    override fun seekTo(positionMs: Long) = seekToExact(positionMs)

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
        parameters.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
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

    // ---------------------------------------------------------------- StreamBoost + Rescue

    private fun isNetworkUri(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase()
        return scheme == "http" || scheme == "https" || scheme == "rtsp"
    }

    private fun currentNetworkStream(): Boolean =
        isNetworkUri(runCatching { player.currentMediaItem?.localConfiguration?.uri }.getOrNull())

    private fun currentHasSubtitleConfig(): Boolean =
        runCatching {
            player.currentMediaItem?.localConfiguration?.subtitleConfigurations?.isNotEmpty() == true
        }.getOrDefault(false)

    private fun sampleStreamState() {
        if (released) return
        val uri = runCatching { player.currentMediaItem?.localConfiguration?.uri }.getOrNull()
        val network = isNetworkUri(uri)
        val live = runCatching { player.isCurrentMediaItemLive }.getOrDefault(false)
        if (uri != null) {
            streamKind = when {
                !network -> StreamKind.LOCAL
                live -> StreamKind.LIVE
                else -> StreamKind.VOD
            }
        }
        val bandwidth = runCatching { bandwidthMeter.bitrateEstimate }.getOrDefault(0L)
        if (bandwidth > peakBandwidthBps) peakBandwidthBps = bandwidth
        val now = SystemClock.elapsedRealtime()
        val rebufferRecent = rebufferCount > 0 && now - lastRebufferAtMs < 10_000L
        val buffering = runCatching { player.playbackState == Player.STATE_BUFFERING }.getOrDefault(false)
        streamRuntime.update(
            kind = streamKind,
            bandwidthBps = bandwidth,
            buffering = buffering,
            rebufferRecent = rebufferRecent,
        )
        // A rescue is only considered recovered after playback actually advances again.
        val currentKey = runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        if (lastOutcome == "recovering" && lastFailurePositionMs >= 0L && pendingRescue == null &&
            !buffering && (rescueMediaKey == null || currentKey == rescueMediaKey)
        ) {
            val pos = runCatching { player.currentPosition }.getOrDefault(0L)
            if (pos > lastFailurePositionMs + PlaybackRescuePolicy.PROGRESS_RESET_MS) {
                if (rescueTotalAttempts > 0) {
                    recoveriesTotal += 1
                    lastOutcome = "recovered"
                    if (noticeOnRecovery) {
                        noticeOnRecovery = false
                        externalRecoveryNotice?.invoke("Playback recovered")
                    }
                }
                resetRescueBudget()
                lastFailurePositionMs = -1L
                lastFailureMessage = null
            }
        }
        val snapshot = snapshotDiagnostics()
        // G28-09: the wall-clock timestamp made every 1 Hz tick a new StateFlow value. Emit only
        // when the actual diagnostic content changed (the timestamp still updates in the store
        // on the slower save cadence).
        val core = snapshot.copy(timestampMs = 0L)
        if (core != lastDiagnosticsCore) {
            lastDiagnosticsCore = core
            diagnosticsState.value = snapshot
        }
        sampleTick += 1
        // G24-06: persist slowly (10 s cadence); state transitions, errors and release also save,
        // so short streams still leave an accurate last-session snapshot without 1 Hz disk writes.
        if (sampleTick % 10 == 0) diagnosticsStore.save(snapshot)
    }

    private fun resetRescueBudget() {
        networkAttempts = 0
        softwareAttempts = 0
        audioAttempts = 0
        subtitleAttempts = 0
        rescueTotalAttempts = 0
    }

    private fun snapshotDiagnostics(): StreamBoostDiagnostics {
        val plan = streamRuntime.currentPlan
        return StreamBoostDiagnostics(
            mode = plan.mode.name,
            streamKind = streamKind.name,
            peakBandwidthKbps = peakBandwidthBps / 1_000L,
            bufferTargetMs = plan.buffer.maxBufferMs,
            rebufferCount = rebufferCount,
            reconnectAttempts = reconnectAttemptsTotal,
            recoveries = recoveriesTotal,
            cacheActive = plan.cacheAllowed && streamKind == StreamKind.VOD,
            cacheBytes = streamRuntime.cacheBytes(),
            outcome = lastOutcome.ifBlank { "playing" },
            timestampMs = System.currentTimeMillis(),
        )
    }

    private fun saveDiagnostics() {
        val snapshot = snapshotDiagnostics()
        lastDiagnosticsCore = snapshot.copy(timestampMs = 0L)
        diagnosticsState.value = snapshot
        diagnosticsStore.save(snapshot)
    }

    private fun handlePlaybackError(error: PlaybackException) {
        if (released) return
        // G24-07: an error arriving while a recovery timer is already queued is covered by it;
        // never surface a failure verdict while a rescue is still in flight.
        if (pendingRescue != null) return
        val failure = PlaybackFailureClassifier.classify(error.errorCode)
        val network = currentNetworkStream()
        val mediaKey = runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        if (mediaKey != null) rescueMediaKey = mediaKey
        if (preRescueTrackParams == null) {
            preRescueTrackParams = runCatching { player.trackSelectionParameters }.getOrNull()
        }
        lastFailurePositionMs = runCatching { player.currentPosition }.getOrDefault(0L)
        val inputs = RescueInputs(
            failure = failure,
            wasPlaying = lastPlayWhenReady || runCatching { player.playWhenReady }.getOrDefault(false),
            maxReconnectAttempts = streamRuntime.currentPlan.maxReconnectAttempts,
            isNetworkStream = network,
            streamBoostEnabled = streamRuntime.enabledAtStart,
            premiumActive = streamRuntime.premiumActive,
            totalAttempts = rescueTotalAttempts,
            networkAttempts = networkAttempts,
            softwareAttempts = softwareAttempts,
            audioAttempts = audioAttempts,
            subtitleAttempts = subtitleAttempts,
            alreadyForcedSoftware = forceSoftwarePreferred,
            hasSubtitleConfig = currentHasSubtitleConfig(),
        )
        val decision = PlaybackRescuePolicy.decide(inputs)
        if (decision.action == RescueAction.GIVE_UP) {
            lastOutcome = "failed"
            lastFailureMessage = decision.finalMessage ?: failure.message(network)
            // G28-03: a mute rescue must not outlive the rescue itself. If we give up, restore
            // the original track selection so the next play attempt is not silently muted.
            preRescueTrackParams?.let { saved ->
                runCatching { player.trackSelectionParameters = saved }
            }
            preRescueTrackParams = null
            saveDiagnostics()
            onFailure(failure)
            externalFailure?.invoke(failure)
            return
        }
        rescueTotalAttempts += 1
        when (decision.action) {
            RescueAction.RECONNECT -> {
                networkAttempts += 1
                reconnectAttemptsTotal += 1
            }
            RescueAction.RETRY_SOFTWARE -> softwareAttempts += 1
            RescueAction.RETRY_AUDIO, RescueAction.RETRY_MUTED_AUDIO -> audioAttempts += 1
            RescueAction.RETRY_WITHOUT_SUBTITLES -> subtitleAttempts += 1
            RescueAction.GIVE_UP -> Unit
        }
        lastOutcome = "recovering"
        noticeOnRecovery = true
        externalRecoveryNotice?.invoke(
            decision.notice ?: PlaybackRescuePolicy.noticeForAction(decision.action) ?: "Recovering playback…"
        )
        diagnosticsState.value = snapshotDiagnostics()
        val jitter = if (decision.action == RescueAction.RECONNECT) random.nextInt(250) else 0
        val runnable = Runnable {
            pendingRescue = null
            executeRescue(decision.action)
        }
        pendingRescue = runnable
        mainHandler.postDelayed(runnable, decision.delayMs + jitter)
    }

    private fun executeRescue(action: RescueAction) {
        if (released) return
        val activeKey = runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        if (rescueMediaKey != null && activeKey != rescueMediaKey) {
            lastOutcome = "cancelled"
            pendingRescue = null
            lastFailurePositionMs = -1L
            noticeOnRecovery = false
            return
        }
        val wasPlaying = lastPlayWhenReady || runCatching { player.playWhenReady }.getOrDefault(false)
        if (!wasPlaying) {
            lastOutcome = "cancelled"
            lastFailurePositionMs = -1L
            noticeOnRecovery = false
            saveDiagnostics()
            return
        }
        val position = lastFailurePositionMs.coerceAtLeast(runCatching { player.currentPosition }.getOrDefault(0L))
        val speed = runCatching { player.playbackParameters.speed }.getOrDefault(1f)
        val params = runCatching { player.trackSelectionParameters }.getOrNull()
        val live = runCatching { player.isCurrentMediaItemLive }.getOrDefault(false)
        val item = runCatching { player.currentMediaItem }.getOrNull()
        if (item == null) {
            lastOutcome = "failed"
            saveDiagnostics()
            return
        }
        var adjusted = params
        when (action) {
            RescueAction.RETRY_SOFTWARE -> forceSoftwarePreferred = true
            RescueAction.RETRY_MUTED_AUDIO -> if (params != null) {
                adjusted = params.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            }
            RescueAction.RETRY_WITHOUT_SUBTITLES -> {
                val index = runCatching { player.currentMediaItemIndex }.getOrDefault(0)
                val stripped = item.buildUpon().setSubtitleConfigurations(emptyList()).build()
                runCatching { player.replaceMediaItem(index, stripped) }
                if (params != null) {
                    adjusted = params.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                }
            }
            else -> Unit
        }
        if (adjusted != null) runCatching { player.trackSelectionParameters = adjusted }
        runCatching { player.setPlaybackSpeed(speed) }
        runCatching {
            if (live) player.seekToDefaultPosition() else player.seekTo(position)
            player.playWhenReady = true
            player.prepare()
            player.play()
        }.onFailure {
            lastOutcome = "failed"
            saveDiagnostics()
        }
    }

    /** Compact key=value diagnostics appended to the player's debug report. */
    fun diagnosticsSummary(): String {
        val d = diagnosticsState.value ?: snapshotDiagnostics()
        val buffered = runCatching { player.totalBufferedDuration }.getOrDefault(0L)
        val vc = runCatching { videoCounters?.ensureUpdated(); videoCounters }.getOrNull()
        val ac = runCatching { audioCounters?.ensureUpdated(); audioCounters }.getOrNull()
        val audioOn = runCatching {
            player.currentTracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
        }.getOrDefault(false)
        val subCfg = currentHasSubtitleConfig()
        val videoFormat = runCatching {
            player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
                ?.getTrackFormat(0)
        }.getOrNull()
        val color = videoFormat?.colorInfo
        val colorTag = if (color != null) {
            "${color.colorSpace},${color.colorTransfer},${color.lumaBitdepth}"
        } else "na"
        val syncN = syncSamples.get()
        return "sbMode=${d.mode} sbKind=${d.streamKind} sbBufTarget=${d.bufferTargetMs} " +
            "sbBuf=$buffered sbBwKbps=${d.peakBandwidthKbps} sbCache=${d.cacheActive} " +
            "sbRebuf=${d.rebufferCount} sbNet=${d.reconnectAttempts} sbRec=${d.recoveries} " +
            "sbRescue=${if (d.outcome.isBlank()) "idle" else d.outcome} " +
            "sbFrames=${vc?.renderedOutputBufferCount ?: 0} sbDrops=${vc?.droppedBufferCount ?: 0} " +
            "sbAudBuf=${ac?.renderedOutputBufferCount ?: 0} sbUnder=${audioUnderruns.get()} " +
            "sbAudOn=${if (audioOn) 1 else 0} sbSubCfg=${if (subCfg) 1 else 0} " +
            "sbSyncN=$syncN sbSyncAvgMs=${if (syncN > 0) syncSumMs.get() / syncN else 0} " +
            "sbSyncMaxMs=${syncMaxAbsMs.get()} sbSink=${if (audioSink != null) 1 else 0} " +
            "sbMeta=${metaFrames.get()} sbSyncLast=${lastSyncDiffMs ?: "na"} " +
            "sbVid=${videoFormat?.width ?: 0}x${videoFormat?.height ?: 0} " +
            "sbVidMime=${videoFormat?.sampleMimeType ?: "na"} sbColor=$colorTag"
    }

    /**
     * Debug-only fault injection for QA recovery checks. Release builds return immediately.
     * The normal Playback Rescue path and position preservation are exercised unchanged.
     */
    /** Debug-only: attach a real SRT subtitle configuration for QA subtitle-rescue testing. */
    fun debugAttachSubtitle(uriString: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG || released) return
        val item = runCatching { player.currentMediaItem }.getOrNull() ?: return
        val uri = Uri.parse(uriString)
        val subtitle = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(androidx.media3.common.MimeTypes.APPLICATION_SUBRIP)
            .setLanguage("und")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val replaced = item.buildUpon().setSubtitleConfigurations(listOf(subtitle)).build()
        val index = runCatching { player.currentMediaItemIndex }.getOrDefault(0)
        val pos = runCatching { player.currentPosition }.getOrDefault(0L)
        runCatching {
            player.replaceMediaItem(index, replaced)
            player.seekTo(pos)
            player.prepare()
            player.play()
        }
    }

    fun debugInjectFailure(kind: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG || released) return
        val code = when (kind.lowercase()) {
            "audio" -> PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
            "decoder" -> PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
            "network" -> PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            "subtitle", "malformed" -> PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
            else -> return
        }
        // A real decoder failure leaves the player stopped; mirror that so the retry path
        // really re-creates renderers instead of calling prepare() on a still-ready player.
        if (kind.equals("decoder", true)) runCatching { player.stop() }
        handlePlaybackError(PlaybackException("Injected QA failure: $kind", null, code))
    }

    override fun release() {
        // Audit item 3: a released backend reports nothing as active.
        if (released) return
        released = true
        pendingRescue?.let { mainHandler.removeCallbacks(it) }
        pendingRescue = null
        mainHandler.removeCallbacks(streamSampler)
        runCatching { saveDiagnostics() }
        generation.incrementAndGet()
        generationMediaId = null
        decoderStatus.value = DecoderStatusClassifier.unknown()
        audioDecoderName = null
        audioDecoderStatus.value = null
        runCatching { player.release() }
    }
}
