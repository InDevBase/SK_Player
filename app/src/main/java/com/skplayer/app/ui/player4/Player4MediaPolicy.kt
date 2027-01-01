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
     * Preserves manual orientation override, speed, zoom/pan, and lock state (`R2-04`).
     */
    data class EngineRebuildSnapshot(
        val entries: List<MediaEntry>,
        val queueIndex: Int,
        val positionMs: Long,
        val playWhenReady: Boolean,
        val subtitlesDisabled: Boolean,
        val manualOrientationLandscape: Boolean? = null,
        val speed: Float = 1f,
        val zoomMode: ZoomMode = ZoomMode.FIT,
        val zoomScale: Float = 1f,
        val panX: Float = 0f,
        val panY: Float = 0f,
        val locked: Boolean = false,
    )

    fun encodeManualOrientation(overrideLandscape: Boolean?): Int = when (overrideLandscape) {
        true -> 1
        false -> 0
        null -> -1
    }

    fun decodeManualOrientation(raw: Int): Boolean? = when (raw) {
        1 -> true
        0 -> false
        else -> null
    }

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

    // ---- Per-media persistent audio & subtitle track selection -----------------------

    enum class TrackSelectionMode { DEFAULT, DISABLED, TRACK }

    /**
     * Media-independent metadata describing one supported audio or subtitle track, used both for
     * persisting the user's choice and deterministically restoring it when tracks are discovered.
     */
    data class TrackCandidate(
        val index: Int,
        val trackId: String?,
        val language: String?,
        val label: String?,
        val channelCount: Int = -1,
        val roleFlags: Int = 0,
        val mimeType: String? = null,
    )

    data class SavedTrackSelection(
        val mode: TrackSelectionMode,
        val trackId: String? = null,
        val language: String? = null,
        val label: String? = null,
        val channelCount: Int = -1,
        val roleFlags: Int = 0,
        val mimeType: String? = null,
        val occurrenceIndex: Int = 0,
        val trackOrderIndex: Int = -1,
    ) {
        fun encode(): String {
            fun esc(s: String?): String =
                if (s.isNullOrEmpty()) "" else java.net.URLEncoder.encode(s, "UTF-8")
            return listOf(
                "v1",
                mode.name,
                esc(trackId),
                esc(normalizeLanguage(language)),
                esc(label),
                channelCount.toString(),
                roleFlags.toString(),
                esc(mimeType),
                occurrenceIndex.toString(),
                trackOrderIndex.toString(),
            ).joinToString("|")
        }

        companion object {
            fun decode(raw: String?): SavedTrackSelection? {
                if (raw.isNullOrBlank()) return null
                val parts = raw.split('|')
                if (parts.size < 10 || parts[0] != "v1") return null
                val mode = runCatching { TrackSelectionMode.valueOf(parts[1]) }.getOrNull() ?: return null
                fun unesc(s: String): String? =
                    if (s.isEmpty()) null else runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrNull()
                return SavedTrackSelection(
                    mode = mode,
                    trackId = unesc(parts[2]),
                    language = normalizeLanguage(unesc(parts[3])),
                    label = unesc(parts[4]),
                    channelCount = parts[5].toIntOrNull() ?: -1,
                    roleFlags = parts[6].toIntOrNull() ?: 0,
                    mimeType = unesc(parts[7]),
                    occurrenceIndex = parts[8].toIntOrNull() ?: 0,
                    trackOrderIndex = parts[9].toIntOrNull() ?: -1,
                )
            }
        }
    }

    /** Collision-free SHA-256 identity key for per-media preferences. */
    fun stableMediaKey(rawKey: String): String {
        val normalized = rawKey.trim()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append("%02x".format(b))
        return sb.toString()
    }

    /**
     * Canonical ISO-639-2/T, ISO-639-2/B, and display-name aliases mapped to ISO-639-1 (`P1-AUDIO-01`).
     * Ensures Matroska/FFmpeg 3-letter tags (e.g. `"tam"`, `"hin"`, `"tel"`, `"mal"`, `"kan"`,
     * `"eng"`, `"fre"`, `"ger"`) always match ISO-639-1 preferences and saved track selections (`"ta"`).
     */
    private val LANGUAGE_ALIASES = mapOf(
        "tam" to "ta", "tamil" to "ta",
        "eng" to "en", "english" to "en",
        "hin" to "hi", "hindi" to "hi",
        "tel" to "te", "telugu" to "te",
        "mal" to "ml", "malayalam" to "ml",
        "kan" to "kn", "kannada" to "kn",
        "mar" to "mr", "marathi" to "mr",
        "ben" to "bn", "bengali" to "bn",
        "guj" to "gu", "gujarati" to "gu",
        "pan" to "pa", "punjabi" to "pa",
        "urd" to "ur", "urdu" to "ur",
        "sin" to "si", "sinhala" to "si",
        "jpn" to "ja", "japanese" to "ja",
        "kor" to "ko", "korean" to "ko",
        "fra" to "fr", "fre" to "fr", "french" to "fr",
        "deu" to "de", "ger" to "de", "german" to "de",
        "spa" to "es", "spanish" to "es",
        "rus" to "ru", "russian" to "ru",
        "ara" to "ar", "arabic" to "ar",
        "zho" to "zh", "chi" to "zh", "chinese" to "zh",
        "ita" to "it", "italian" to "it",
        "por" to "pt", "portuguese" to "pt",
        "nld" to "nl", "dut" to "nl",
        "ces" to "cs", "cze" to "cs",
        "ell" to "el", "gre" to "el",
        "ron" to "ro", "rum" to "ro",
        "fas" to "fa", "per" to "fa",
        "msa" to "ms", "may" to "ms",
        "ind" to "id", "tur" to "tr", "vie" to "vi", "tha" to "th",
    )

    /** Normalizes BCP-47 / ISO-639-1 / ISO-639-2 language codes (e.g. `"ta-IN"` / `"tam"` -> `"ta"`, `"und"` -> `null`). */
    fun normalizeLanguage(raw: String?): String? {
        val cleaned = raw?.trim()?.lowercase()?.replace('_', '-') ?: return null
        if (cleaned.isEmpty() || cleaned == "und" || cleaned == "unknown") return null
        val primary = cleaned.substringBefore('-')
        LANGUAGE_ALIASES[primary]?.let { return it }
        if (primary.length == 3) {
            val mapped = runCatching { java.util.Locale.forLanguageTag(primary).language }
                .getOrNull()?.lowercase()?.takeIf { it.length == 2 && it != "und" }
            if (mapped != null) return mapped
        }
        return primary
    }

    /** Human-readable audio codec name for dialogs & compatibility notices (`R2-02`). */
    fun audioCodecDisplayName(mimeType: String?): String {
        val sub = mimeType?.substringAfter('/')?.lowercase() ?: return "Audio"
        return when {
            sub == "ac3" -> "AC-3 (Dolby Digital)"
            sub == "eac3" -> "E-AC-3 (Dolby Digital Plus)"
            sub == "eac3-joc" -> "E-AC-3 Atmos"
            sub == "ac4" -> "AC-4 (Dolby)"
            sub == "vnd.dts" -> "DTS"
            sub == "vnd.dts.hd" -> "DTS-HD"
            sub == "vnd.dts.uhd" -> "DTS:X"
            sub == "true-hd" -> "Dolby TrueHD"
            sub.contains("mp4a") || sub == "aac" -> "AAC"
            sub == "opus" -> "Opus"
            sub == "flac" -> "FLAC"
            sub == "vorbis" -> "Vorbis"
            sub == "mpeg" -> "MP3"
            sub == "raw" -> "PCM"
            else -> sub.uppercase()
        }
    }

    /** Compact codec tag for top-bar telemetry & diagnostics (`R2-02`). */
    fun audioCodecShortTag(mimeType: String?): String {
        val sub = mimeType?.substringAfter('/')?.lowercase() ?: return "AUD"
        return when {
            sub == "ac3" -> "AC3"
            sub == "eac3" || sub == "eac3-joc" -> "EAC3"
            sub == "ac4" -> "AC4"
            sub == "vnd.dts" -> "DTS"
            sub == "vnd.dts.hd" || sub == "vnd.dts.uhd" -> "DTS-HD"
            sub == "true-hd" -> "TRUEHD"
            sub.contains("mp4a") || sub == "aac" -> "AAC"
            sub == "opus" -> "OPUS"
            sub == "flac" -> "FLAC"
            sub == "vorbis" -> "VORBIS"
            sub == "mpeg" -> "MP3"
            else -> sub.uppercase().take(6)
        }
    }

    /** Clear, honest reason shown when a container audio stream has no platform decoder (`R2-02`). */
    fun unsupportedAudioReason(mimeType: String?): String =
        "${audioCodecDisplayName(mimeType)} decoder is not available on this device"

    /**
     * Truthful top-bar audio badge (`R2-02`):
     * - Active track -> `"TA · 5.1"` / `"EN · 1.0"`
     * - Container has unsupported audio track(s) and none active -> `"EN · AC3!"` / `"TA · EAC3!"`
     * - Explicitly muted or genuinely no audio tracks -> `"AUD · OFF"`
     */
    fun audioTelemetryBadge(
        selectedLanguage: String?,
        selectedChannels: Int,
        hasSelectedTrack: Boolean,
        audioExplicitlyDisabled: Boolean,
        firstUnsupportedLanguage: String?,
        firstUnsupportedMimeType: String?,
    ): String {
        if (hasSelectedTrack) {
            val code = normalizeLanguage(selectedLanguage)?.uppercase() ?: "AUD"
            val ch = when (selectedChannels) {
                1 -> "1.0"
                2 -> "2.0"
                6 -> "5.1"
                8 -> "7.1"
                else -> if (selectedChannels > 0) "${selectedChannels}ch" else null
            }
            return if (ch != null) "$code · $ch" else code
        }
        if (!audioExplicitlyDisabled && firstUnsupportedMimeType != null) {
            val lang = normalizeLanguage(firstUnsupportedLanguage)?.uppercase()
            val codec = audioCodecShortTag(firstUnsupportedMimeType)
            return if (lang != null) "$lang · $codec!" else "$codec · N/A"
        }
        return "AUD · OFF"
    }

    /** Human-readable English display name for an ISO-639 / BCP-47 language code (e.g. "ta" -> "Tamil"). */
    fun languageDisplayName(rawLanguage: String?): String? {
        val code = normalizeLanguage(rawLanguage) ?: return null
        return runCatching {
            java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.ENGLISH)
        }.getOrNull()?.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
            ?: code.uppercase()
    }

    /** Human-readable display label for an audio or subtitle track (e.g. "Tamil · Stereo"). */
    fun formatTrackLabel(
        rawLabel: String?,
        rawLanguage: String?,
        channelCount: Int,
        fallbackIndex: Int,
        isSubtitle: Boolean,
        includeChannelHint: Boolean = false,
    ): String {
        val langCode = normalizeLanguage(rawLanguage)
        val langName = languageDisplayName(langCode)
        val cleanLabel = rawLabel?.trim()?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }
        val base = when {
            cleanLabel != null && langName != null &&
                !cleanLabel.contains(langName, ignoreCase = true) &&
                !cleanLabel.equals(langCode, ignoreCase = true) -> "$langName · $cleanLabel"
            cleanLabel != null && !cleanLabel.equals(langCode, ignoreCase = true) -> cleanLabel
            langName != null -> langName
            else -> if (isSubtitle) "Subtitle ${fallbackIndex + 1}" else "Track ${fallbackIndex + 1}"
        }
        if (isSubtitle || !includeChannelHint || channelCount <= 0) return base
        val ch = when (channelCount) {
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> "${channelCount}ch"
        }
        return if (base.contains(ch, ignoreCase = true)) base else "$base · $ch"
    }

    /** Builds a durable descriptor for the selected track at [selectedIndex] within [candidates]. */
    fun buildSavedSelection(
        candidates: List<TrackCandidate>,
        selectedIndex: Int,
    ): SavedTrackSelection? {
        val target = candidates.getOrNull(selectedIndex) ?: return null
        val targetLang = normalizeLanguage(target.language)
        val targetLabel = target.label?.trim()?.lowercase()
        var occurrence = 0
        for (i in 0 until selectedIndex) {
            val c = candidates[i]
            if (normalizeLanguage(c.language) == targetLang &&
                c.label?.trim()?.lowercase() == targetLabel
            ) {
                occurrence++
            }
        }
        return SavedTrackSelection(
            mode = TrackSelectionMode.TRACK,
            trackId = target.trackId?.takeIf { it.isNotBlank() },
            language = targetLang,
            label = target.label?.trim()?.takeIf { it.isNotEmpty() },
            channelCount = target.channelCount,
            roleFlags = target.roleFlags,
            mimeType = target.mimeType?.takeIf { it.isNotBlank() },
            occurrenceIndex = occurrence,
            trackOrderIndex = selectedIndex,
        )
    }

    /**
     * Deterministically resolves a previously saved track selection against live [candidates].
     *
     * Handles exact trackId re-matching, duplicate language tracks (disambiguated by channel
     * layout, role flags, MIME type, label, and occurrence index), and gracefully returns `null`
     * when the saved track is no longer present in the media.
     */
    fun matchSavedTrack(
        saved: SavedTrackSelection,
        candidates: List<TrackCandidate>,
    ): Int? {
        if (saved.mode != TrackSelectionMode.TRACK || candidates.isEmpty()) return null
        val savedLang = normalizeLanguage(saved.language)
        val savedLabel = saved.label?.trim()?.lowercase()

        // Tier 1: exact trackId match (verified against language when both are known).
        if (!saved.trackId.isNullOrBlank()) {
            val byId = candidates.filter { it.trackId == saved.trackId }
            if (byId.size == 1) {
                val cand = byId.first()
                val candLang = normalizeLanguage(cand.language)
                if (savedLang == null || candLang == null || savedLang == candLang) {
                    return cand.index
                }
            } else if (byId.size > 1) {
                val langFiltered = byId.firstOrNull { normalizeLanguage(it.language) == savedLang }
                if (langFiltered != null) return langFiltered.index
            }
        }

        // Tier 2: exact metadata match (language + label + channelCount + roleFlags + mimeType).
        if (savedLang != null || savedLabel != null) {
            val exactMeta = candidates.filter { c ->
                normalizeLanguage(c.language) == savedLang &&
                    c.label?.trim()?.lowercase() == savedLabel &&
                    (saved.channelCount <= 0 || c.channelCount == saved.channelCount) &&
                    (saved.roleFlags == 0 || c.roleFlags == saved.roleFlags) &&
                    (saved.mimeType == null || c.mimeType.equals(saved.mimeType, ignoreCase = true))
            }
            if (exactMeta.isNotEmpty()) {
                return (exactMeta.getOrNull(saved.occurrenceIndex) ?: exactMeta.first()).index
            }
        }

        // Tier 3: language + label (preserving duplicate occurrence index).
        if (savedLang != null && savedLabel != null) {
            val byLangLabel = candidates.filter {
                normalizeLanguage(it.language) == savedLang &&
                    it.label?.trim()?.lowercase() == savedLabel
            }
            if (byLangLabel.isNotEmpty()) {
                return (byLangLabel.getOrNull(saved.occurrenceIndex) ?: byLangLabel.first()).index
            }
        }

        // Tier 4: language + channelCount (disambiguates duplicate language Stereo vs 5.1).
        if (savedLang != null && saved.channelCount > 0) {
            val byLangCh = candidates.filter {
                normalizeLanguage(it.language) == savedLang && it.channelCount == saved.channelCount
            }
            if (byLangCh.isNotEmpty()) {
                return (byLangCh.getOrNull(saved.occurrenceIndex) ?: byLangCh.first()).index
            }
        }

        // Tier 5: language match (respecting occurrence index for duplicate language tracks).
        if (savedLang != null) {
            val byLang = candidates.filter { normalizeLanguage(it.language) == savedLang }
            if (byLang.isNotEmpty()) {
                return (byLang.getOrNull(saved.occurrenceIndex) ?: byLang.first()).index
            }
        }

        // Tier 6: label-only match for unlabeled-language tracks (e.g. "Director Commentary").
        if (savedLang == null && savedLabel != null) {
            val byLabel = candidates.filter { it.label?.trim()?.lowercase() == savedLabel }
            if (byLabel.isNotEmpty()) {
                return (byLabel.getOrNull(saved.occurrenceIndex) ?: byLabel.first()).index
            }
        }

        // Saved track is unavailable in this media -> let Media3 keep default audio/subtitle.
        return null
    }
}

/** Which sync offset a dialog edits. */
enum class SyncKind { SUBTITLE, AUDIO }
