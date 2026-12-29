@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4


/**
 * Resolves a tap that landed inside the chrome to the control under the finger.
 *
 * On this platform a native child view (the video surface) draws above the Compose canvas,
 * so a button's own pointer input is not reliably reached. One resolver over the whole
 * surface is deterministic, keeps a single gesture vocabulary, and uses exactly the same
 * measured rectangles the bands are laid out with.
 *
 * Geometry (1920 x 1080 landscape): seek row 702-833 with 21 px side insets and 120 px
 * timestamp boxes, so the bar runs 141-1779; transport 833-954 with lock 24-173,
 * prev/play/next 102.5 dp each centred on the screen, and - when they are enabled - the
 * seek pair 1597-1895. Toolbar 0,63-1920,189: back 0-147, then four 48 dp actions ending
 * at 1815, then the 40 dp overflow.
 *
 * Returns true when the tap was inside the chrome and has been handled.
 */
/** Single source of truth for TopBand action buttons, shared by rendering and touch hit-testing. */
enum class TopBarAction(val label: String) {
    QUEUE("Playlist"),
    DECODER("Decoder"),
    SUBTITLE("Subtitle"),
    AUDIO("Audio track"),
    FIT_FILL("Display mode"),
    ROTATE("Rotate screen"),
    ASPECT_RATIO("Aspect ratio"),
    PIP("Picture-in-Picture"),
}

object TopBarPolicy {
    fun actionsFor(landscape: Boolean): List<TopBarAction> = if (landscape) {
        listOf(
            TopBarAction.QUEUE,
            TopBarAction.DECODER,
            TopBarAction.SUBTITLE,
            TopBarAction.AUDIO,
            TopBarAction.FIT_FILL,
            TopBarAction.ROTATE,
        )
    } else {
        listOf(
            TopBarAction.FIT_FILL,
            TopBarAction.ROTATE,
        )
    }
}

/**
 * Unified identifiers for every interactive button in the redesigned SK Player chrome.
 *
 * Each rendered control registers its actual root-coordinate bounds in [ChromeHitRegistry] via
 * `onGloballyPositioned`, guaranteeing 1:1 pixel accuracy between visual controls and touch
 * hit-testing across all screen widths, DPIs, display cutouts, and orientations.
 */
enum class ChromeActionId {
    BACK,
    DECODER,
    ASPECT_RATIO,
    PIP,
    MORE,
    SETTINGS,
    PREV,
    REWIND,
    PLAY_PAUSE,
    FORWARD,
    NEXT,
    LOCK,
    SPEED,
    AUDIO,
    SUBTITLE,
    PLAYLIST,
    FIT_FILL,
    ROTATE,
    TIME_ELAPSED,
    TIME_TOTAL,
}

/** Pure, JVM-testable registry of measured chrome control rectangles in root pixels. */
class ChromeHitRegistry {
    data class HitRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun contains(x: Float, y: Float): Boolean =
            x >= left && x <= right && y >= top && y <= bottom
    }

    private val entries = LinkedHashMap<String, Pair<ChromeActionId, HitRect>>()

    fun register(
        id: ChromeActionId,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        slotKey: String = id.name,
    ) {
        if (right > left && bottom > top) {
            entries[slotKey] = id to HitRect(left, top, right, bottom)
        }
    }

    fun unregister(id: ChromeActionId, slotKey: String = id.name) {
        entries.remove(slotKey)
    }

    fun clear() {
        entries.clear()
    }

    fun hitTest(x: Float, y: Float): ChromeActionId? {
        for ((_, pair) in entries) {
            if (pair.second.contains(x, y)) return pair.first
        }
        return null
    }

    fun boundsOf(id: ChromeActionId, slotKey: String = id.name): HitRect? =
        entries[slotKey]?.second ?: entries.values.firstOrNull { it.first == id }?.second
}

/** Pure policy describing the redesigned top bar and bottom utility bar controls. */
object PlayerChromePolicy {
    fun topActions(landscape: Boolean, pipSupported: Boolean): List<ChromeActionId> = buildList {
        add(ChromeActionId.DECODER)
        if (landscape) add(ChromeActionId.ASPECT_RATIO)
        if (pipSupported) add(ChromeActionId.PIP)
        add(ChromeActionId.MORE)
    }

    fun utilityActions(): List<ChromeActionId> = listOf(
        ChromeActionId.LOCK,
        ChromeActionId.SPEED,
        ChromeActionId.AUDIO,
        ChromeActionId.SUBTITLE,
        ChromeActionId.PLAYLIST,
        ChromeActionId.FIT_FILL,
        ChromeActionId.ROTATE,
    )

    fun centerTransportActions(): List<ChromeActionId> = listOf(
        ChromeActionId.PREV,
        ChromeActionId.REWIND,
        ChromeActionId.PLAY_PAUSE,
        ChromeActionId.FORWARD,
        ChromeActionId.NEXT,
    )

    /**
     * Compact, clip-free bottom utility labels shared across portrait and landscape so compact
     * 640 dp landscape phones never truncate labels like "Subtit..." or "Audio ·...".
     */
    fun audioUtilityLabel(audioLangShort: String?, audioTrackCount: Int): String {
        val code = audioLangShort?.trim()?.takeIf { it.isNotEmpty() && it.length <= 3 }
        return if (audioTrackCount > 1 && code != null) code else "Audio"
    }

    fun subtitleUtilityLabel(): String = "Subs"

    fun queueUtilityLabel(): String = "Queue"
}

/** Dispatches a single tap on the redesigned SK Player chrome using measured control bounds. */
fun resolveChromeTap(
    state: Player4State,
    x: Float,
    y: Float,
    hitRegistry: ChromeHitRegistry,
    landscape: Boolean,
    onExit: () -> Unit,
): Boolean {
    val hit = hitRegistry.hitTest(x, y)
    if (hit != null) {
        TapLog.d("hit $hit at $x,$y")
        when (hit) {
            ChromeActionId.BACK -> onExit()
            ChromeActionId.DECODER -> state.showDialog(PlayerDialog.Decoder)
            ChromeActionId.ASPECT_RATIO -> state.showDialog(PlayerDialog.AspectRatio)
            ChromeActionId.PIP -> state.enterPip()
            ChromeActionId.MORE -> state.openDrawer(null)
            ChromeActionId.SETTINGS -> state.showDialog(PlayerDialog.Settings)
            ChromeActionId.PREV -> state.previousClip()
            ChromeActionId.REWIND -> state.seekBy(-state.seekStepS)
            ChromeActionId.PLAY_PAUSE -> state.togglePlay()
            ChromeActionId.FORWARD -> state.seekBy(state.seekStepS)
            ChromeActionId.NEXT -> state.nextClip()
            ChromeActionId.LOCK -> state.toggleLock()
            ChromeActionId.SPEED -> state.showDialog(PlayerDialog.Speed)
            ChromeActionId.AUDIO -> state.showDialog(PlayerDialog.AudioTrack)
            ChromeActionId.SUBTITLE -> state.showDialog(PlayerDialog.SubtitleTrack)
            ChromeActionId.PLAYLIST -> state.showDialog(PlayerDialog.Queue)
            ChromeActionId.FIT_FILL -> state.cycleFitFillZoom()
            ChromeActionId.ROTATE -> state.toggleManualOrientation(landscape)
            ChromeActionId.TIME_ELAPSED, ChromeActionId.TIME_TOTAL -> state.toggleRemaining()
        }
        return true
    }

    // Tap directly on the seek bar track jumps immediately to that fraction.
    if (state.seekRowHeightPx > 0f &&
        y >= state.seekRowTopPx &&
        y <= state.seekRowTopPx + state.seekRowHeightPx &&
        state.seekBarRightPx > state.seekBarLeftPx
    ) {
        if (x in state.seekBarLeftPx..state.seekBarRightPx && state.durationMs > 0) {
            val fraction = ((x - state.seekBarLeftPx) / (state.seekBarRightPx - state.seekBarLeftPx)).coerceIn(0f, 1f)
            state.seekTo((state.durationMs * fraction).toLong())
            return true
        }
        state.toggleRemaining()
        return true
    }

    // Swallow taps on empty background inside the top bar or bottom dock so an accidental 2 px miss
    // between two utility buttons does not unexpectedly hide the controls.
    if (state.topBandBottomPx > 0f && y <= state.topBandBottomPx) return true
    if (state.chromeTopPx > 0f && y >= state.chromeTopPx) return true

    return false
}

/**
 * Pure geometry for the 6-slot bottom transport row (`lock | prev | play | next | -step | +step`).
 *
 * Shared by both [TransportRow] (rendering) and [chromeTap] (touch hit-testing) so drawn controls
 * and touch targets can never disagree — including on narrow portrait widths (~360 dp) where the
 * outer lock and seek buttons compact slightly to stay inside [width] without clipping or overlap.
 */
data class TransportRowGeometry(
    val slotW: Float,
    val lockBtnW: Float,
    val seekBtnW: Float,
    val leftGap: Float,
    val rightGap: Float,
    val lockEnd: Float,
    val prevStart: Float,
    val prevEnd: Float,
    val playStart: Float,
    val playEnd: Float,
    val nextStart: Float,
    val nextEnd: Float,
    val rewStart: Float,
    val rewEnd: Float,
    val fwdStart: Float,
    val fwdEnd: Float,
)

object TransportLayout {
    fun compute(
        width: Float,
        slot: Float,
        lockW: Float,
        edge: Float,
        showSeekPair: Boolean,
        minTouchW: Float = lockW * (48f / 54f),
    ): TransportRowGeometry {
        val trio = slot * 3f
        val pair = lockW * 2f
        val rawRightGap = (width - edge - pair) - (width / 2f + trio / 2f)
        val compact = showSeekPair && rawRightGap < 0f
        // On narrow portrait widths (320-360 dp), compact all 6 slots together toward 48 dp
        // (scale-invariant via minTouchW) so every button keeps a >= 48 dp touch target width
        // with zero clipping or overlap.
        val available = (width - edge * 2f).coerceAtLeast(0f)
        val effSlot: Float
        val lockBtnW: Float
        val seekBtnW: Float
        if (compact) {
            val equalShare = available / 6f
            val targetBtn = equalShare.coerceIn(minTouchW.coerceAtMost(equalShare), lockW)
            effSlot = targetBtn.coerceAtMost(slot)
            lockBtnW = targetBtn
            seekBtnW = targetBtn
        } else {
            effSlot = slot
            lockBtnW = lockW
            seekBtnW = lockW
        }
        val effTrio = effSlot * 3f
        val used = edge * 2f + lockBtnW + effTrio + if (showSeekPair) seekBtnW * 2f else 0f
        val remaining = (width - used).coerceAtLeast(0f)
        val leftGap = if (compact) {
            remaining / 2f
        } else {
            ((width / 2f - effTrio / 2f) - edge - lockBtnW).coerceAtLeast(0f)
        }
        val rightGap = if (compact) {
            remaining - leftGap
        } else {
            rawRightGap.coerceAtLeast(0f)
        }

        val lockEnd = edge + lockBtnW
        val prevStart = lockEnd + leftGap
        val prevEnd = prevStart + effSlot
        val playStart = prevEnd
        val playEnd = playStart + effSlot
        val nextStart = playEnd
        val nextEnd = nextStart + effSlot
        val rewStart = nextEnd + rightGap
        val rewEnd = rewStart + seekBtnW
        val fwdStart = rewEnd
        val fwdEnd = fwdStart + seekBtnW

        return TransportRowGeometry(
            slotW = effSlot,
            lockBtnW = lockBtnW,
            seekBtnW = seekBtnW,
            leftGap = leftGap,
            rightGap = rightGap,
            lockEnd = lockEnd,
            prevStart = prevStart,
            prevEnd = prevEnd,
            playStart = playStart,
            playEnd = playEnd,
            nextStart = nextStart,
            nextEnd = nextEnd,
            rewStart = rewStart,
            rewEnd = rewEnd,
            fwdStart = fwdStart,
            fwdEnd = fwdEnd,
        )
    }
}

fun chromeTap(
    state: Player4State,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    seek: Float,
    transport: Float,
    slot: Float,
    lockW: Float,
    edge: Float,
    clockW: Float,
    seekInset: Float,
    actionW: Float,
    overflowPx: Float,
    backPx: Float,
    topPx: Float,
    navPx: Float,
    seekButtonsVisible: Boolean,
    landscape: Boolean,
    onExit: () -> Unit,
    leftInsetPx: Float = 0f,
    rightInsetPx: Float = 0f,
): Boolean {
    val contentW = (w - leftInsetPx - rightInsetPx).coerceAtLeast(1f)
    val localX = x - leftInsetPx
    // Measure, do not assume: the band's own layout publishes its top edge, and the transport
    // row is a touch taller than the 46 dp visual constant (48 dp accessibility floor). Using
    // the constant here made the last 2 dp of the row fall into the seek row, so a play tap
    // seeked instead of pausing.
    val bandTop = if (state.seekRowTopPx > 0f) state.seekRowTopPx else h - navPx - seek - transport
    TapLog.d("resolve " + x + "," + y + " h=" + h + " w=" + w + " bandTop=" + bandTop)

    // ---- transport row ----
    if (y >= bandTop + seek) {
        val g = TransportLayout.compute(
            width = contentW,
            slot = slot,
            lockW = lockW,
            edge = edge,
            showSeekPair = seekButtonsVisible,
        )
        when {
            localX < g.lockEnd -> state.toggleLock()
            localX in g.prevStart..g.prevEnd -> state.previousClip()
            localX in g.playStart..g.playEnd -> state.togglePlay()
            localX in g.nextStart..g.nextEnd -> state.nextClip()
            seekButtonsVisible && localX in g.rewStart..g.rewEnd -> state.seekBy(-state.seekStepS)
            seekButtonsVisible && localX >= g.fwdStart -> state.seekBy(state.seekStepS)
            else -> Unit   // empty part of the row: swallow it, do not toggle the chrome
        }
        return true
    }

    // ---- seek row: a tap on the bar seeks to that fraction ----
    if (y >= bandTop) {
        val barLeft = seekInset + clockW
        val barRight = contentW - seekInset - clockW
        if (localX in barLeft..barRight && state.durationMs > 0) {
            val fraction = ((localX - barLeft) / (barRight - barLeft)).coerceIn(0f, 1f)
            state.seekTo((state.durationMs * fraction).toLong())
            return true
        }
        // tapping a timestamp flips the remaining-time display, like the reference
        if (localX < barLeft || localX > barRight) {
            state.toggleRemaining()
            return true
        }
        return false
    }

    // ---- toolbar: back, then actions anchored to the right ----
    if (y <= topPx) {
        val overflowLeft = contentW - overflowPx
        if (localX < backPx) { onExit(); return true }
        if (localX > overflowLeft) { state.openDrawer(null); return true }
        // Actions sit 48 dp apart, immediately left of the overflow, matching TopBarPolicy order.
        val actions = TopBarPolicy.actionsFor(landscape)
        val idxFromRight = ((overflowLeft - localX) / actionW).toInt()
        val actionIndex = actions.lastIndex - idxFromRight
        val action = actions.getOrNull(actionIndex) ?: return true
        when (action) {
            TopBarAction.QUEUE -> state.showDialog(PlayerDialog.Queue)
            TopBarAction.DECODER -> state.showDialog(PlayerDialog.Decoder)
            TopBarAction.SUBTITLE -> state.showDialog(PlayerDialog.SubtitleTrack)
            TopBarAction.AUDIO -> state.showDialog(PlayerDialog.AudioTrack)
            TopBarAction.FIT_FILL -> state.cycleFitFillZoom()
            TopBarAction.ROTATE -> state.toggleManualOrientation(landscape)
            TopBarAction.ASPECT_RATIO -> state.showDialog(PlayerDialog.AspectRatio)
            TopBarAction.PIP -> state.enterPip()
        }
        return true
    }
    return false
}
