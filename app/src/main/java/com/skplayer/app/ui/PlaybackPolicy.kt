package com.skplayer.app.ui

import com.skplayer.app.formatDuration

/**
 * Which clock the left time label shows. MX Player documents "touch elapsed time
 * text to toggle elapsed/remaining", so the label is a control, not decoration.
 */
enum class TimeLabelMode { ELAPSED, REMAINING }

/** The text for the left time label. Unknown duration always shows elapsed. */
fun formatTimeLabel(mode: TimeLabelMode, positionMs: Long, durationMs: Long): String {
    if (mode == TimeLabelMode.ELAPSED || durationMs <= 0L) {
        return formatDuration(positionMs.coerceAtLeast(0L))
    }
    val remaining = (durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    return "-" + formatDuration(remaining)
}


/**
 * The spoken form of the time label (release candidate, session 33).
 *
 * The label is a control: a tap switches elapsed to remaining. A screen reader that only heard
 * "0:12" had no way to know that, and neither could the QA run, so the label now describes both
 * the state it is in and what activating it does.
 */
fun timeLabelDescription(
    mode: TimeLabelMode,
    positionMs: Long,
    durationMs: Long,
): String {
    val elapsed = formatDuration(positionMs.coerceAtLeast(0L))
    if (durationMs <= 0L) return "Elapsed $elapsed. Playback length unknown"
    val total = formatDuration(durationMs)
    return if (mode == TimeLabelMode.REMAINING) {
        val remaining = formatDuration((durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L))
        "Remaining $remaining of $total. Activate to show elapsed"
    } else {
        "Elapsed $elapsed of $total. Activate to show remaining"
    }
}

/**
 * Short, human codec name for the header chip (P2: "decoder indicator where
 * supported"). Returns null when there is nothing useful to show, so the chip
 * never appears empty.
 */
fun codecShortName(mimeType: String?): String? {
    val mime = mimeType?.trim()?.lowercase().orEmpty()
    if (mime.isEmpty()) return null
    return when {
        mime.startsWith("video/avc") -> "H.264"
        mime.startsWith("video/hevc") -> "HEVC"
        mime.startsWith("video/x-vnd.on2.vp8") -> "VP8"
        mime.startsWith("video/x-vnd.on2.vp9") -> "VP9"
        mime.startsWith("video/av01") -> "AV1"
        mime.startsWith("video/mp4v") -> "MPEG-4"
        mime.startsWith("video/mpeg2") -> "MPEG-2"
        mime.startsWith("video/3gpp") -> "H.263"
        else -> null
    }
}

/**
 * Which position a newly opened video starts from (audit issue #2).
 *
 * A pending restore is authoritative even when it says 0: an explicit "the user
 * was at the start" must never be replaced by a stale history position.
 */
fun startPositionFor(
    sameVideo: Boolean,
    currentPositionMs: Long,
    startFromBeginning: Boolean,
    restorePending: Boolean,
    restorePositionMs: Long?,
    savedPositionMs: Long,
): Long = when {
    sameVideo -> currentPositionMs.coerceAtLeast(0L)
    startFromBeginning -> 0L
    restorePending -> (restorePositionMs ?: 0L).coerceAtLeast(0L)
    else -> savedPositionMs.coerceAtLeast(0L)
}

/**
 * Whether a newly opened video starts playing (audit issue #2). A restored
 * paused state stays paused; the history/queue default only applies when no
 * restore is pending.
 */
fun playWhenReadyFor(
    sameVideo: Boolean,
    wasPlaying: Boolean,
    restorePending: Boolean,
    restorePlaying: Boolean?,
): Boolean = if (!sameVideo && restorePending && restorePlaying != null) {
    restorePlaying
} else {
    wasPlaying
}

internal fun nextRepeatIndex(index: Int, size: Int): Int? =
    if (size > 1 && index in 0 until size) (index + 1) % size else null

internal fun pipRatio(width: Int, height: Int): Pair<Int, Int>? = when {
    width <= 0 || height <= 0 -> null
    width * 100L > height * 239L -> 239 to 100
    height * 100L > width * 239L -> 100 to 239
    else -> width to height
}

/**
 * Single source of truth for the small playback status chip.
 * Returning null means "show nothing"; the chip is never driven by a hide timer.
 */
fun playbackStatusText(
    isNetwork: Boolean,
    playbackStarted: Boolean,
    showInitHint: Boolean,
    buffering: Boolean,
    hasError: Boolean,
): String? {
    if (hasError) return null
    if (isNetwork && !playbackStarted) return "Connecting…"
    if (!isNetwork && !playbackStarted && showInitHint) return "Preparing video…"
    if (isNetwork && playbackStarted && buffering) return "Buffering…"
    return null
}

/**
 * Automatic PiP is only allowed for active playback: never paused, ended,
 * errored or while already in PiP.
 */
fun shouldAutoEnterPip(
    isPlaying: Boolean,
    isPrepared: Boolean,
    hasError: Boolean,
    inPip: Boolean,
): Boolean = isPlaying && isPrepared && !hasError && !inPip

/**
 * BUG06: the auto-hide timer may only run when nothing is being touched.
 * Any active gesture (seek, brightness, volume, pinch), a long press, a panel
 * or the lock screen suspends it.
 */
fun shouldAutoHide(
    playing: Boolean,
    controlsVisible: Boolean,
    gestureActive: Boolean,
    longPress: Boolean,
    panelOpen: Boolean,
    locked: Boolean,
    inPip: Boolean,
): Boolean = playing && controlsVisible && !gestureActive && !longPress &&
    !panelOpen && !locked && !inPip

/**
 * BUG01: the large centre play affordance is only usable while the bottom deck
 * is hidden, so the two Play/Pause controls are never on screen together.
 */
fun showsCentrePlay(
    controlsVisible: Boolean,
    playing: Boolean,
    locked: Boolean,
    inPip: Boolean,
    prepared: Boolean,
    gestureActive: Boolean,
    hasError: Boolean,
): Boolean = !controlsVisible && !playing && !locked && !inPip && prepared &&
    !gestureActive && !hasError

/**
 * P1-067: the sleep control states both the chosen duration and the live
 * remaining time, so it is never a stale label.
 */
fun sleepMenuLabel(minutes: Int, remainingSec: Long): String = when {
    minutes <= 0 -> "Sleep timer"
    remainingSec <= 0L -> "Sleep · ${minutes} min"
    else -> {
        val mins = remainingSec / 60L
        val secs = remainingSec % 60L
        "Sleep · $mins:${secs.toString().padStart(2, '0')} left"
    }
}
