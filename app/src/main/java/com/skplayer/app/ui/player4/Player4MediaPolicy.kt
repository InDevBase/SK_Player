package com.skplayer.app.ui.player4

/**
 * Pure rules behind the real-media integration.
 *
 * Everything here is a decision, not an Android call, so it can be tested on the JVM: which index
 * a queue request may use, whether a file can be renamed or deleted in place, and the exact text
 * the properties sheet shows. The device harness covers the parts that need a real provider.
 */
object Player4MediaPolicy {

    /** A requested queue index clamped into the real list (0 when empty). */
    fun clampIndex(size: Int, requested: Int): Int = when {
        size <= 0 -> 0
        requested < 0 -> 0
        requested > size - 1 -> size - 1
        else -> requested
    }

    /**
     * Whether the player may modify this file itself.
     *
     * Bundled assets live inside the APK: there is nothing to rename or delete, and pretending
     * otherwise is exactly the kind of dead control the audits keep finding.
     */
    fun canModify(uri: String?): Boolean {
        val scheme = uri?.substringBefore(':', missingDelimiterValue = "")?.lowercase()
        return scheme == "content" || scheme == "file"
    }

    /** One-line description of a video format for the properties sheet. */
    fun videoSummary(
        mimeType: String?,
        codecs: String?,
        width: Int,
        height: Int,
    ): String {
        if (mimeType.isNullOrBlank()) return "no video track"
        val parts = buildList {
            add(mimeType.substringAfter('/'))
            codecs?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (width > 0 && height > 0) add("$width x $height")
        }
        return parts.joinToString(" · ")
    }

    /** One-line description of an audio format for the properties sheet. */
    fun audioSummary(mimeType: String?, channelCount: Int, sampleRate: Int): String {
        if (mimeType.isNullOrBlank()) return "no audio track"
        val parts = buildList {
            add(mimeType.substringAfter('/'))
            if (channelCount > 0) add("$channelCount ch")
            if (sampleRate > 0) add("$sampleRate Hz")
        }
        return parts.joinToString(" · ")
    }

    /** The notification title: the item's name, never a raw URI or a blank line. */
    fun notificationTitle(mediaTitle: String?, fallback: String = "SK Player"): String =
        mediaTitle?.takeIf { it.isNotBlank() } ?: fallback

    /** Step and bounds for the sync dialogs (subtitle 100 ms, audio 50 ms). */
    fun clampOffset(kind: SyncKind, valueMs: Long): Long {
        val max = if (kind == SyncKind.SUBTITLE) 30_000L else 5_000L
        return valueMs.coerceIn(-max, max)
    }

    fun offsetStep(kind: SyncKind): Long = if (kind == SyncKind.SUBTITLE) 100L else 50L

    // ---- start position convention -------------------------------------------------------

    enum class StartPolicy { RESUME, FROM_BEGINNING, AT_POSITION }

    /**
     * `EXTRA_START_MS` convention: a negative value asks to resume from the saved position, 0
     * means play from the beginning (the library's "Play from beginning" / replay path), and a
     * positive value is an explicit restore position.
     */
    fun startPolicy(startMs: Long): StartPolicy = when {
        startMs < 0L -> StartPolicy.RESUME
        startMs == 0L -> StartPolicy.FROM_BEGINNING
        else -> StartPolicy.AT_POSITION
    }

    /**
     * Whether the player must pause at the end of each media item.
     *
     * With Auto Play Next off and loop mode OFF, playback stops at the end of the current clip.
     * Explicit Loop One / Loop All choices stay in control of their own repeat behaviour.
     */
    fun pauseAtEndOfMediaItems(autoPlayNext: Boolean, loopOff: Boolean): Boolean =
        !autoPlayNext && loopOff

    /**
     * Whether a cold start may restore the durable playback session.
     *
     * An external VIEW open (consumed or parked for permission) and any explicit in-app target
     * always win over a stored session, so the two launch intents can never race each other.
     */
    fun shouldRestoreDurableSession(
        savedStateIsNull: Boolean,
        externalHandled: Boolean,
        pendingExternal: Boolean,
        hasStream: Boolean,
        hasPicked: Boolean,
    ): Boolean = savedStateIsNull && !externalHandled && !pendingExternal && !hasStream && !hasPicked

    /** Stable identity reference for a Media3 track group (pure for JVM tests). */
    data class TrackGroupRef(val type: Int, val identity: String?)

    /**
     * Resolves a track selection by stable group identity first, then by bounded index fallback.
     * Returns null when the group disappeared or changed type between sheet render and tap.
     */
    fun resolveTrackGroupIndex(
        groups: List<TrackGroupRef>,
        preferredIdentity: String?,
        fallbackIndex: Int,
        expectedType: Int,
    ): Int? {
        if (preferredIdentity != null) {
            // A known identity must match exactly; never silently swap to another group at the
            // old index after a queue transition.
            return groups.indexOfFirst {
                it.type == expectedType && it.identity == preferredIdentity
            }.takeIf { it >= 0 }
        }
        return fallbackIndex.takeIf {
            it in groups.indices && groups[it].type == expectedType
        }
    }

    // ---- external opens (round 19 G19-02) -------------------------------------------------

    /**
     * Whether an incoming VIEW/open should play immediately instead of waiting for the storage
     * permission screen.
     *
     * A `content://` share carries its own read grant from the system, and a `file://` with a
     * grant flag is already readable; a bare `file://` on a fresh install still needs the
     * storage permission first.
     */
    fun externalOpensImmediately(
        scheme: String?,
        hasReadGrant: Boolean,
        hasStoragePermission: Boolean,
    ): Boolean = when (scheme?.lowercase()) {
        "content", "asset" -> true
        null, "file" -> hasReadGrant || hasStoragePermission
        else -> hasReadGrant || hasStoragePermission
    }

    // ---- queue entry / timeline reconciliation (round 20 G20-08) --------------------------

    /**
     * Maps the engine's current item back to an entry of this screen's list.
     *
     * The engine's index is only authoritative when the timeline length matches the list; an
     * unrelated timeline (a restored background queue with more items) must not overwrite the
     * displayed title with a wrong entry.
     */
    fun resolveQueueEntry(
        entries: List<MediaEntry>,
        mediaId: String?,
        index: Int,
        mediaItemCount: Int,
    ): MediaEntry? {
        entries.firstOrNull { it.key == mediaId || it.uri == mediaId }?.let { return it }
        return if (mediaItemCount == entries.size) entries.getOrNull(index) else null
    }

    /**
     * Whether a delete may be applied by shortening the live timeline instead of rebuilding it.
     *
     * Only when the deleted item is not playing and the timeline is this screen's own list;
     * otherwise [Player4State.afterDelete] has to rebuild the queue (G20-05).
     */
    fun shouldRemoveInPlace(
        deletingCurrent: Boolean,
        index: Int,
        entryCount: Int,
        mediaItemCount: Int,
    ): Boolean = !deletingCurrent && index >= 0 && entryCount == mediaItemCount

    // ---- share intent kind (round 20 G20-06) ----------------------------------------------

    enum class ShareKind { VIDEO, TEXT }

    /**
     * A network URL is shared as text: sending an `http(s)` Uri as EXTRA_STREAM breaks most
     * receivers, while the URL itself is the useful share.
     */
    fun shareKind(uri: String?): ShareKind {
        val scheme = uri?.substringBefore(':', missingDelimiterValue = "")?.lowercase()
        return when (scheme) {
            "http", "https", "rtsp", "rtmp", "udp", "asset", null, "" -> ShareKind.TEXT
            else -> ShareKind.VIDEO
        }
    }

    // ---- honest properties sheet (round 20 G20-09) ---------------------------------------

    /** Details line for the properties sheet: an empty source description says so. */
    fun detailsSummary(description: String): String =
        description.takeIf { it.isNotBlank() } ?: "not provided by the source"

    /** Duration shown in the properties sheet: never a fake 0:00 for unknown media. */
    fun durationLabel(durationMs: Long, knownDurationMs: Long): String {
        val value = when {
            durationMs > 0L -> durationMs
            knownDurationMs > 0L -> knownDurationMs
            else -> return "unknown"
        }
        val total = value / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    // ---- queue metadata carried through the player intent --------------------------------

    data class EncodedQueue(
        val uris: Array<String>,
        val titles: Array<String>,
        val subtitleUris: Array<String>,
        val subtitleMimes: Array<String>,
        val descriptions: Array<String>,
        val durations: LongArray,
        val widths: IntArray,
        val heights: IntArray,
        val buckets: Array<String>,
    )

    /** Flattens a queue to arrays the activity intent can carry without losing metadata. */
    fun encodeQueue(entries: List<MediaEntry>): EncodedQueue = EncodedQueue(
        uris = entries.map { it.uri }.toTypedArray(),
        titles = entries.map { it.title }.toTypedArray(),
        subtitleUris = entries.map { it.subtitleUri ?: "" }.toTypedArray(),
        subtitleMimes = entries.map { it.subtitleMime ?: "" }.toTypedArray(),
        descriptions = entries.map { it.description }.toTypedArray(),
        durations = entries.map { it.knownDurationMs }.toLongArray(),
        widths = entries.map { it.width }.toIntArray(),
        heights = entries.map { it.height }.toIntArray(),
        buckets = entries.map { it.bucket ?: "" }.toTypedArray(),
    )

    /** Desired activity orientation resolved from video dimensions, manual rotate, and user lock. */
    enum class OrientationDecision { SENSOR_LANDSCAPE, SENSOR_PORTRAIT, SENSOR_AUTO }

    /**
     * Pure video-aware orientation policy:
     * 1. Explicit Settings lock (`1` = Portrait, `2` = Landscape) wins.
     * 2. Manual Rotate button override flips cleanly regardless of system Auto-Rotate.
     * 3. Auto (`0`) adapts to the video's natural aspect ratio so landscape videos open in
     *    landscape and portrait videos open in portrait.
     */
    fun resolveOrientation(
        orientationLock: Int,
        manualOverrideLandscape: Boolean?,
        videoWidth: Int,
        videoHeight: Int,
    ): OrientationDecision = when {
        orientationLock == 1 -> OrientationDecision.SENSOR_PORTRAIT
        orientationLock == 2 -> OrientationDecision.SENSOR_LANDSCAPE
        manualOverrideLandscape == true -> OrientationDecision.SENSOR_LANDSCAPE
        manualOverrideLandscape == false -> OrientationDecision.SENSOR_PORTRAIT
        videoWidth > 0 && videoHeight > 0 && videoWidth > videoHeight -> OrientationDecision.SENSOR_LANDSCAPE
        videoWidth > 0 && videoHeight > 0 && videoHeight > videoWidth -> OrientationDecision.SENSOR_PORTRAIT
        else -> OrientationDecision.SENSOR_AUTO
    }

    /** Clamps 1-finger pan offsets so a zoomed video can never be dragged off-screen. */
    fun clampPan(panPx: Float, viewportPx: Float, zoomScale: Float): Float {
        if (!panPx.isFinite() || !viewportPx.isFinite() || !zoomScale.isFinite()) return 0f
        if (viewportPx <= 0f || zoomScale <= 1.02f) return 0f
        val maxOffset = viewportPx * (zoomScale - 1f) * 0.5f
        return panPx.coerceIn(-maxOffset, maxOffset)
    }

    /** Cycles quick display modes reliably: Fit -> Fill (Crop) -> Stretch -> Fit (or resets Custom zoom). */
    fun nextFitFillMode(current: ZoomMode, zoomScale: Float): ZoomMode = when {
        zoomScale > 1.05f || current == ZoomMode.CUSTOM -> ZoomMode.FIT
        current == ZoomMode.FIT -> ZoomMode.CROP
        current == ZoomMode.CROP -> ZoomMode.STRETCH
        else -> ZoomMode.FIT
    }

    /**
     * Snapshot of live playback state captured right before an engine-ownership or decoder rebuild
     * (`setBackgroundAudio` / `setPreferSoftwareDecoder`), before any engine detach/release occurs.
     */
    data class EngineRebuildSnapshot(
        val entries: List<MediaEntry>,
        val queueIndex: Int,
        val positionMs: Long,
        val playWhenReady: Boolean,
        val subtitlesDisabled: Boolean,
    )

    /** Pure plan for opening a queue, distinguishing explicit launches from engine rebuilds. */
    data class OpenQueuePlan(
        val startAtMs: Long,
        val shouldClearResume: Boolean,
        val shouldSeekSavedResume: Boolean,
        val startPlaying: Boolean,
    )

    fun planOpenQueue(
        startMs: Long,
        isEngineRebuild: Boolean,
        rebuildPlayWhenReady: Boolean,
    ): OpenQueuePlan {
        if (isEngineRebuild) {
            return OpenQueuePlan(
                startAtMs = startMs.coerceAtLeast(0L),
                shouldClearResume = false,
                shouldSeekSavedResume = false,
                startPlaying = rebuildPlayWhenReady,
            )
        }
        val policy = startPolicy(startMs)
        return OpenQueuePlan(
            startAtMs = if (policy == StartPolicy.AT_POSITION) startMs else 0L,
            shouldClearResume = policy == StartPolicy.FROM_BEGINNING,
            shouldSeekSavedResume = policy == StartPolicy.RESUME,
            startPlaying = true,
        )
    }

    /**
     * Whether [Player4Activity.onNewIntent] should replace the activity's stored launch intent.
     *
     * An adopt-only reopen (notification body / PiP restore) must keep the original queue/URI
     * intent intact when the screen already adopted live playback; overwriting it caused a later
     * engine-rebuild `recreate()` (background audio or decoder toggle) to hit the adopt-only exit
     * guard and finish the player.
     */
    fun shouldReplaceIntentOnNewIntent(
        adoptRequested: Boolean,
        adoptedLivePlayback: Boolean,
    ): Boolean = !(adoptRequested && adoptedLivePlayback)

    /** Rebuilds a queue from intent arrays; missing parallel arrays fall back safely. */
    fun decodeQueue(
        uris: Array<String>?,
        titles: Array<String>?,
        descriptions: Array<String>?,
        durations: LongArray?,
        widths: IntArray?,
        heights: IntArray?,
        buckets: Array<String>?,
        subtitleUris: Array<String>? = null,
        subtitleMimes: Array<String>? = null,
    ): List<MediaEntry> {
        if (uris.isNullOrEmpty()) return emptyList()
        return uris.mapIndexed { i, uri ->
            MediaEntry(
                key = uri,
                title = titles?.getOrNull(i) ?: uri.substringAfterLast('/'),
                uri = uri,
                subtitleUri = subtitleUris?.getOrNull(i)?.takeIf { it.isNotBlank() },
                subtitleMime = subtitleMimes?.getOrNull(i)?.takeIf { it.isNotBlank() },
                description = descriptions?.getOrNull(i).orEmpty(),
                knownDurationMs = durations?.getOrNull(i) ?: 0L,
                width = widths?.getOrNull(i) ?: 0,
                height = heights?.getOrNull(i) ?: 0,
                bucket = buckets?.getOrNull(i)?.takeIf { it.isNotBlank() },
            )
        }
    }
}

/** Which sync offset a dialog edits. */
enum class SyncKind { SUBTITLE, AUDIO }
