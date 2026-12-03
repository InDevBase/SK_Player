package com.skplayer.app.playback

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import androidx.core.content.edit

/**
 * Advanced subtitle styling (master plan P2).
 *
 * Real styling through Media3's own `SubtitleView` — the same API the player view
 * already uses for its bottom padding:
 * `setStyle(CaptionStyleCompat)`, `setFixedTextSize`, `setBottomPaddingFraction`,
 * `setApplyEmbeddedStyles`, `setApplyEmbeddedFontSizes`. Nothing is re-rendered or
 * re-implemented, so ASS/SSA styling embedded in the file keeps working when the
 * "use embedded style" option is on.
 *
 * Persisted as plain values; applied on every player-view creation and on change.
 * The visual result is device-only and BLOCKED here (no screen to look at).
 */
data class SubtitleStyle(
    val textSizeSp: Float = 18f,
    /** ARGB colour; the default is the familiar near-white with a dark edge. */
    val textColor: Int = Color.WHITE,
    val bold: Boolean = false,
    val backgroundEnabled: Boolean = true,
    /** 0 = bottom of the frame, 1 = top. Raises subtitles above the transport deck. */
    val bottomFraction: Float = 0.16f,
    /** Apply the styling authored in the file (ASS/SSA). */
    val useEmbeddedStyle: Boolean = true,
) {
    fun clamped(): SubtitleStyle = copy(
        textSizeSp = textSizeSp.coerceIn(MIN_SIZE_SP, MAX_SIZE_SP),
        bottomFraction = bottomFraction.coerceIn(0f, 0.45f),
    )

    companion object {
        const val MIN_SIZE_SP = 12f
        const val MAX_SIZE_SP = 32f
        const val STEP_SP = 2f
    }
}

@androidx.media3.common.util.UnstableApi
object SubtitleStyling {

    /**
     * Applies [style] to the view. Safe to call repeatedly; the view is the only
     * state that changes.
     */
    @SuppressLint("WrongConstant")
    fun apply(view: SubtitleView, style: SubtitleStyle) {
        val safe = style.clamped()
        view.setApplyEmbeddedStyles(safe.useEmbeddedStyle)
        // Embedded font sizes only make sense together with embedded styles.
        view.setApplyEmbeddedFontSizes(safe.useEmbeddedStyle)
        val edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
        val background = if (safe.backgroundEnabled) {
            Color.argb(0x99, 0, 0, 0)
        } else {
            Color.TRANSPARENT
        }
        val typeface = if (safe.bold) android.graphics.Typeface.DEFAULT_BOLD else null
        view.setStyle(
            CaptionStyleCompat(
                safe.textColor,
                background,
                Color.TRANSPARENT,
                edgeType,
                Color.BLACK,
                typeface,
            ),
        )
        // Fixed size keeps subtitles readable at any video resolution; embedded sizes
        // still win when the file carries them and embedded styling is enabled.
        view.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, safe.textSizeSp)
        view.setBottomPaddingFraction(safe.bottomFraction)
    }

    fun nextSize(style: SubtitleStyle, larger: Boolean): SubtitleStyle {
        val delta = if (larger) SubtitleStyle.STEP_SP else -SubtitleStyle.STEP_SP
        return style.copy(textSizeSp = style.textSizeSp + delta).clamped()
    }

    fun cyclingColor(style: SubtitleStyle): SubtitleStyle {
        val palette = listOf(
            Color.WHITE,
            0xFFFFE082.toInt(), // warm yellow
            0xFF9EE7FF.toInt(), // ice blue
            0xFFB9F6CA.toInt(), // mint
        )
        val next = palette[(palette.indexOf(style.textColor) + 1).mod(palette.size)]
        return style.copy(textColor = next)
    }
}

/** Persists the subtitle style. Fixed keys; no media identifiers. */
class SubtitleStyleStore(private val context: Context) {

    fun load(): SubtitleStyle {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return SubtitleStyle(
            textSizeSp = prefs.getFloat(KEY_SIZE, 18f),
            textColor = prefs.getInt(KEY_COLOR, Color.WHITE),
            bold = prefs.getBoolean(KEY_BOLD, false),
            backgroundEnabled = prefs.getBoolean(KEY_BACKGROUND, true),
            bottomFraction = prefs.getFloat(KEY_BOTTOM, 0.16f),
            useEmbeddedStyle = prefs.getBoolean(KEY_EMBEDDED, true),
        ).clamped()
    }

    fun save(style: SubtitleStyle) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putFloat(KEY_SIZE, style.textSizeSp)
            putInt(KEY_COLOR, style.textColor)
            putBoolean(KEY_BOLD, style.bold)
            putBoolean(KEY_BACKGROUND, style.backgroundEnabled)
            putFloat(KEY_BOTTOM, style.bottomFraction)
            putBoolean(KEY_EMBEDDED, style.useEmbeddedStyle)
        }
    }

    private companion object {
        const val PREFS = "sk_player_subtitle_style"
        const val KEY_SIZE = "size"
        const val KEY_COLOR = "color"
        const val KEY_BOLD = "bold"
        const val KEY_BACKGROUND = "background"
        const val KEY_BOTTOM = "bottom"
        const val KEY_EMBEDDED = "embedded"
    }
}
