package com.skplayer.app.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.EbmlProcessor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser

/**
 * R2-01 root-cause fix: `MatroskaExtractor` in Media3 1.4.1 does not parse EBML `CueTrack (0xF7)`,
 * so Matroska `Cues` entries belonging exclusively to subtitle or audio tracks (for example,
 * muxers such as `mkvmerge` / `ffmpeg` emitting Track-4 subtitle CuePoints at `18.1 s` inside a
 * 10 s video GOP with IDR keyframes at `10.0 s` and `20.0 s`) are inserted into the container's
 * `SeekMap`. When seeking to `18.5 s`, `ProgressiveMediaPeriod` jumps to the `18.1 s` cluster
 * (which contains no video keyframe), causing `SampleQueue` to discard inter-frames until the next
 * video IDR at `20.0 s` while `exo.currentPosition` remains at `18.5 s`.
 *
 * This subclass uses only public/protected `MatroskaExtractor` EBML callbacks (zero reflection) to
 * parse `CueTrack (0xF7)` and filter `Cues` to video-track keyframes whenever video tracks and
 * video-track CuePoints are present. Audio-only Matroska/WebM files or containers without
 * `CueTrack` elements fall back transparently to all CuePoints (identical to stock Media3).
 */
@UnstableApi
class VideoKeyframeAwareMatroskaExtractor(
    subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory(),
    flags: Int = 0,
) : MatroskaExtractor(subtitleParserFactory, flags) {

    data class CueTrackPosition(
        val trackNumber: Long?,
        val clusterPosition: Long,
    )

    data class RawCuePoint(
        val timecode: Long,
        val positions: List<CueTrackPosition>,
    )

    data class FilteredCuePoint(
        val timecode: Long,
        val clusterPosition: Long,
    )

    private val videoTrackNumbers = LinkedHashSet<Long>()
    private var inTrackEntry = false
    private var parsingTrackNumber = -1L
    private var parsingTrackType = -1L

    private var inCues = false
    private var inCuePoint = false
    private var inCueTrackPositions = false
    private var currentCueTime = -1L
    private val currentCuePositions = ArrayList<CueTrackPosition>(2)
    private var currentTrackNumber: Long? = null
    private var currentClusterPosition = -1L
    private val bufferedCues = ArrayList<RawCuePoint>(64)

    override fun getElementType(id: Int): Int =
        if (id == ID_CUE_TRACK) EbmlProcessor.ELEMENT_TYPE_UNSIGNED_INT
        else super.getElementType(id)

    override fun startMasterElement(id: Int, contentPosition: Long, contentSize: Long) {
        when (id) {
            ID_TRACK_ENTRY -> {
                inTrackEntry = true
                parsingTrackNumber = -1L
                parsingTrackType = -1L
                super.startMasterElement(id, contentPosition, contentSize)
            }
            ID_CUES -> {
                inCues = true
                inCuePoint = false
                inCueTrackPositions = false
                bufferedCues.clear()
                super.startMasterElement(id, contentPosition, contentSize)
            }
            ID_CUE_POINT -> if (inCues) {
                inCuePoint = true
                currentCueTime = -1L
                currentCuePositions.clear()
            } else {
                super.startMasterElement(id, contentPosition, contentSize)
            }
            ID_CUE_TRACK_POSITIONS -> if (inCues && inCuePoint) {
                inCueTrackPositions = true
                currentTrackNumber = null
                currentClusterPosition = -1L
            } else {
                super.startMasterElement(id, contentPosition, contentSize)
            }
            else -> super.startMasterElement(id, contentPosition, contentSize)
        }
    }

    override fun integerElement(id: Int, value: Long) {
        if (inTrackEntry) {
            when (id) {
                ID_TRACK_NUMBER -> parsingTrackNumber = value
                ID_TRACK_TYPE -> parsingTrackType = value
            }
        }
        if (inCues) {
            when (id) {
                ID_CUE_TIME -> if (inCuePoint) {
                    currentCueTime = value
                    return
                }
                ID_CUE_TRACK -> if (inCueTrackPositions) {
                    currentTrackNumber = value
                    return
                }
                ID_CUE_CLUSTER_POSITION -> if (inCueTrackPositions) {
                    currentClusterPosition = value
                    return
                }
            }
        }
        if (id == ID_CUE_TRACK) return
        super.integerElement(id, value)
    }

    override fun endMasterElement(id: Int) {
        when (id) {
            ID_TRACK_ENTRY -> {
                if (inTrackEntry &&
                    parsingTrackType == TRACK_TYPE_VIDEO &&
                    parsingTrackNumber >= 0L &&
                    videoTrackNumbers.size < MAX_VIDEO_TRACKS
                ) {
                    videoTrackNumbers.add(parsingTrackNumber)
                }
                inTrackEntry = false
                super.endMasterElement(id)
            }
            ID_CUE_TRACK_POSITIONS -> if (inCues && inCuePoint && inCueTrackPositions) {
                if (currentClusterPosition >= 0L && currentCuePositions.size < MAX_POSITIONS_PER_CUE) {
                    currentCuePositions.add(
                        CueTrackPosition(
                            trackNumber = currentTrackNumber,
                            clusterPosition = currentClusterPosition,
                        ),
                    )
                }
                inCueTrackPositions = false
            } else {
                super.endMasterElement(id)
            }
            ID_CUE_POINT -> if (inCues && inCuePoint) {
                if (currentCueTime >= 0L &&
                    currentCuePositions.isNotEmpty() &&
                    bufferedCues.size < MAX_BUFFERED_CUES
                ) {
                    bufferedCues.add(
                        RawCuePoint(
                            timecode = currentCueTime,
                            positions = currentCuePositions.toList(),
                        ),
                    )
                }
                currentCuePositions.clear()
                inCuePoint = false
            } else {
                super.endMasterElement(id)
            }
            ID_CUES -> if (inCues) {
                val filtered = filterVideoCuePoints(videoTrackNumbers, bufferedCues)
                for (cue in filtered) {
                    super.startMasterElement(ID_CUE_POINT, 0L, 0L)
                    super.integerElement(ID_CUE_TIME, cue.timecode)
                    super.integerElement(ID_CUE_CLUSTER_POSITION, cue.clusterPosition)
                    super.endMasterElement(ID_CUE_POINT)
                }
                bufferedCues.clear()
                inCues = false
                inCuePoint = false
                inCueTrackPositions = false
                super.endMasterElement(id)
            } else {
                super.endMasterElement(id)
            }
            else -> super.endMasterElement(id)
        }
    }

    companion object {
        private const val ID_TRACK_ENTRY = 0xAE
        private const val ID_TRACK_NUMBER = 0xD7
        private const val ID_TRACK_TYPE = 0x83
        private const val ID_CUES = 0x1C53BB6B
        private const val ID_CUE_POINT = 0xBB
        private const val ID_CUE_TIME = 0xB3
        private const val ID_CUE_TRACK_POSITIONS = 0xB7
        private const val ID_CUE_TRACK = 0xF7
        private const val ID_CUE_CLUSTER_POSITION = 0xF1
        private const val TRACK_TYPE_VIDEO = 1L

        /** Defensive parser caps against crafted hostile Matroska Cue tables (SEC-03). */
        const val MAX_VIDEO_TRACKS = 32
        const val MAX_BUFFERED_CUES = 100_000
        const val MAX_POSITIONS_PER_CUE = 64

        /**
         * Filters Matroska CuePoints to video-track keyframes whenever at least one video track
         * is declared and at least one CuePoint references a video track. Otherwise returns all
         * CuePoints (preserving stock Media3 behavior for audio-only MKA/WebM or trackless cues).
         */
        fun filterVideoCuePoints(
            videoTrackNumbers: Set<Long>,
            rawCues: List<RawCuePoint>,
        ): List<FilteredCuePoint> {
            if (rawCues.isEmpty()) return emptyList()
            if (videoTrackNumbers.isNotEmpty()) {
                val videoOnly = ArrayList<FilteredCuePoint>(rawCues.size)
                for (cue in rawCues) {
                    val videoPos = cue.positions.firstOrNull { pos ->
                        pos.trackNumber != null && pos.trackNumber in videoTrackNumbers
                    }
                    if (videoPos != null) {
                        videoOnly.add(FilteredCuePoint(cue.timecode, videoPos.clusterPosition))
                    }
                }
                if (videoOnly.isNotEmpty()) return videoOnly
            }
            return rawCues.mapNotNull { cue ->
                cue.positions.firstOrNull()?.let { pos ->
                    FilteredCuePoint(cue.timecode, pos.clusterPosition)
                }
            }
        }
    }
}

/**
 * Drop-in [ExtractorsFactory] that delegates to [DefaultExtractorsFactory] and replaces stock
 * [MatroskaExtractor] instances with [VideoKeyframeAwareMatroskaExtractor], preserving Media3's
 * subtitle transcoding configuration across all local, asset, content, and network media sources.
 */
@UnstableApi
class SkExtractorsFactory : ExtractorsFactory {
    private val delegate = DefaultExtractorsFactory()
    private var subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var textTrackTranscodingEnabled = true

    override fun experimentalSetTextTrackTranscodingEnabled(
        textTrackTranscodingEnabled: Boolean,
    ): ExtractorsFactory {
        this.textTrackTranscodingEnabled = textTrackTranscodingEnabled
        delegate.experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled)
        return this
    }

    override fun setSubtitleParserFactory(
        subtitleParserFactory: SubtitleParser.Factory,
    ): ExtractorsFactory {
        this.subtitleParserFactory = subtitleParserFactory
        delegate.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }

    override fun createExtractors(): Array<Extractor> =
        replaceMatroska(delegate.createExtractors())

    override fun createExtractors(
        uri: Uri,
        responseHeaders: MutableMap<String, MutableList<String>>,
    ): Array<Extractor> =
        replaceMatroska(delegate.createExtractors(uri, responseHeaders))

    private fun replaceMatroska(extractors: Array<Extractor>): Array<Extractor> {
        val flags = if (textTrackTranscodingEnabled) 0 else MatroskaExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA
        for (i in extractors.indices) {
            if (extractors[i].javaClass == MatroskaExtractor::class.java) {
                extractors[i] = VideoKeyframeAwareMatroskaExtractor(subtitleParserFactory, flags)
            }
        }
        return extractors
    }
}
