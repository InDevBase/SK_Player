package com.skplayer.app.ui.player4

/**
 * The three approved interchangeable SK Player 4.2 presentation styles.
 *
 * All three styles drive the exact same playback engine (`Media3Backend`), state owner
 * (`Player4State`), gesture engine (`PlayerGestures`), hit registry (`ChromeHitRegistry`),
 * and Premium entitlement system (`PremiumEntitlement`).
 */
enum class PlayerStyle(
    val id: String,
    val displayName: String,
    val shortName: String,
    val tagline: String,
    val summary: String,
    val requiresPremium: Boolean,
) {
    CINEMATIC_MINIMAL(
        id = "cinematic_minimal",
        displayName = "Cinematic Minimal",
        shortName = "Minimal",
        tagline = "Free · Default",
        summary = "Borderless theatre chrome, whisper-thin edge scrims & tabbed side sheets.",
        requiresPremium = false,
    ),
    PREMIUM_MODERN(
        id = "premium_modern",
        displayName = "Premium Modern",
        shortName = "Modern",
        tagline = "Premium · Glass Islands",
        summary = "Sculpted floating glass capsules, 3-cluster dock & luminous HUDs.",
        requiresPremium = true,
    ),
    POWER_PLAYER(
        id = "power_player",
        displayName = "Professional Power Player",
        shortName = "Power",
        tagline = "Premium · Studio Pro Deck",
        summary = "Tappable audio/decoder chips, split rail & ergonomic portrait deck.",
        requiresPremium = true,
    );

    companion object {
        val DEFAULT: PlayerStyle = CINEMATIC_MINIMAL
    }
}

data class ResolvedPlayerStyle(
    val style: PlayerStyle,
    val isPreview: Boolean,
)

/** Looks up a style by persisted [id], falling back safely to [PlayerStyle.CINEMATIC_MINIMAL]. */
fun playerStyleById(id: String?): PlayerStyle {
    val clean = id?.trim()?.lowercase() ?: return PlayerStyle.DEFAULT
    return PlayerStyle.entries.firstOrNull { it.id == clean } ?: PlayerStyle.DEFAULT
}

/**
 * Resolves the effective persisted style allowed for the current Premium entitlement.
 *
 * When Premium expires or is revoked, Premium-only styles safely fall back to
 * [PlayerStyle.CINEMATIC_MINIMAL] without erasing playback history or saved preferences.
 */
fun accessiblePlayerStyle(id: String?, premiumActive: Boolean): PlayerStyle {
    val requested = playerStyleById(id)
    return if (premiumActive || !requested.requiresPremium) requested else PlayerStyle.DEFAULT
}

/** Whether [style] may be saved as the user's persistent preference. */
fun canPersistPlayerStyle(style: PlayerStyle, premiumActive: Boolean): Boolean =
    !style.requiresPremium || premiumActive

/**
 * Resolves the active presentation style for a player or Appearance preview session.
 *
 * Free users may transiently preview Premium styles via [previewId] without modifying saved
 * preferences or granting Premium entitlement (`isPreview = true`).
 */
fun resolvePlayerStyle(
    savedId: String?,
    previewId: String?,
    premiumActive: Boolean,
): ResolvedPlayerStyle {
    val preview = previewId?.takeIf { it.isNotBlank() }?.let(::playerStyleById)
    if (preview != null) {
        val isFreePreview = preview.requiresPremium && !premiumActive
        return ResolvedPlayerStyle(style = preview, isPreview = isFreePreview)
    }
    return ResolvedPlayerStyle(
        style = accessiblePlayerStyle(savedId, premiumActive),
        isPreview = false,
    )
}

/**
 * Pure isolation rules for transient Player Style previews launched from Settings → Appearance.
 *
 * Guarantees:
 * - Real user videos can NEVER receive a free Premium preview style.
 * - Process-death recreation (`restoredFromSavedState == true`) never resurrects a free preview.
 * - Switching between a preview session and normal playback via `onNewIntent` never leaks preview
 *   chrome or ephemeral state into real playback (and vice versa).
 * - Backgrounding a free preview session ends it cleanly so free users never retain Premium styles.
 */
object PreviewSessionPolicy {

    /**
     * Resolves an authorized preview style ID only for an explicit demo preview session.
     * Returns null for real media or restored process-death instances.
     */
    fun authorizePreviewStyleId(
        requestedPreviewStyleId: String?,
        previewSessionFlag: Boolean,
        demoMediaFlag: Boolean,
        restoredFromSavedState: Boolean,
    ): String? {
        if (!previewSessionFlag || !demoMediaFlag || restoredFromSavedState) return null
        val clean = requestedPreviewStyleId?.trim().takeUnless { it.isNullOrEmpty() } ?: return null
        return playerStyleById(clean).id
    }

    /** True when leaving to background (`onStop` without config change) must close a preview session. */
    fun shouldClosePreviewOnStop(
        isPreviewSession: Boolean,
        isChangingConfigurations: Boolean,
    ): Boolean = isPreviewSession && !isChangingConfigurations

    /** True when an incoming `onNewIntent` crosses the preview/real-playback boundary and needs a fresh activity. */
    fun shouldRecreateOnIntentTransition(
        wasPreviewSession: Boolean,
        nextIsPreviewSession: Boolean,
    ): Boolean = wasPreviewSession != nextIsPreviewSession
}

/** Responsive viewport classes shared across all three player styles and sheet hosts. */
enum class PlayerViewportClass { COMPACT, STANDARD, TABLET }

object PlayerResponsivePolicy {
    fun viewportClass(screenWidthDp: Int): PlayerViewportClass = when {
        screenWidthDp >= 600 -> PlayerViewportClass.TABLET
        screenWidthDp < 380 -> PlayerViewportClass.COMPACT
        else -> PlayerViewportClass.STANDARD
    }

    /** Right-anchored translucent side sheets are used in landscape and on tablets. */
    fun useSideSheet(landscape: Boolean, screenWidthDp: Int): Boolean =
        landscape || screenWidthDp >= 600

    /** Adaptive sheet width in dp, guaranteed to leave the movie visible on the left. */
    fun sideSheetWidthDp(screenWidthDp: Int): Int = when {
        screenWidthDp >= 840 -> 380
        screenWidthDp >= 700 -> 340
        screenWidthDp >= 560 -> 310
        else -> (screenWidthDp * 0.56f).toInt().coerceIn(260, 300)
    }

    /**
     * True when a horizontal video (e.g. 16:9) is held in portrait orientation, allowing
     * split-ergonomic / theatre canvas layouts without overlapping the video frame.
     */
    fun isHorizontalVideoInPortrait(
        landscape: Boolean,
        videoWidth: Int,
        videoHeight: Int,
    ): Boolean {
        if (landscape) return false
        if (videoWidth <= 0 || videoHeight <= 0) return true // default 16:9 assumption until measured
        return videoWidth.toFloat() / videoHeight.toFloat() >= 1.15f
    }
}
