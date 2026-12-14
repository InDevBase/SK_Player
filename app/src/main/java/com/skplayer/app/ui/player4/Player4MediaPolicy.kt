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
}

/** Which sync offset a dialog edits. */
enum class SyncKind { SUBTITLE, AUDIO }
