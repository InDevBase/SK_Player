package com.skplayer.app.ui.player4

import android.content.Context
import android.content.SharedPreferences
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.playback.BackgroundPlayback

/**
 * Immutable snapshot of every setting shared between Main Settings → Playback and in-player
 * Settings / Decoder / Subtitle sheets so both screens always display the exact same source of truth.
 */
data class PlayerSettingsSnapshot(
    val resumeEnabled: Boolean,
    val autoPlayNext: Boolean,
    val backgroundAudio: Boolean,
    val keepScreenOn: Boolean,
    val seekStepS: Int,
    val autoHideMs: Long,
    val orientationLock: Int,
    val preferSoftwareDecoder: Boolean,
    val decoderMode: DecoderMode,
    val landscapeSeekButtons: Boolean,
    val subtitleSize: Float,
    val subtitleColorIndex: Int,
    val subtitleBackgroundIndex: Int,
    val subtitleRaised: Boolean,
    val aspectForAll: String?,
    val volumeBoostEnabled: Boolean,
    val preferredAudioLanguage: String?,
    val customization: PlayerCustomization,
)

/**
 * Pure, non-destructive one-time migration mapping 3.5.2 / 4.1 settings stored in
 * `sk_player_settings.xml` (orientation) and `sk_player_subtitle_style.xml` (subtitle typography)
 * into 4.2's unified `sk_player_p4.xml` when 4.2 has no explicit values yet.
 *
 * Legacy files are never deleted or modified so downgrades and legacy paths remain intact.
 */
object LegacySettingsMigration {

    const val LEGACY_SETTINGS_PREFS = "sk_player_settings"
    const val LEGACY_SUBTITLE_PREFS = "sk_player_subtitle_style"
    const val MIGRATED_SETTINGS_FLAG = "legacy_settings_migrated_v1"
    const val MIGRATED_CUSTOMIZATION_FLAG = "legacy_customization_migrated_v1"

    /**
     * Pure non-destructive resolution of `custom_show_seek_buttons` (`P2-05`):
     * - Explicitly saved `custom_show_seek_buttons` wins.
     * - Otherwise an explicitly saved legacy `landscape_seek_buttons` value (`true` OR `false`)
     *   is preserved verbatim.
     * - Fresh installs with neither key present default to `true`.
     */
    fun resolveInitialShowSeekButtons(
        hasExplicitCustomKey: Boolean,
        customValue: Boolean,
        hasExplicitLegacyKey: Boolean,
        legacyValue: Boolean,
    ): Boolean = when {
        hasExplicitCustomKey -> customValue
        hasExplicitLegacyKey -> legacyValue
        else -> true
    }

    fun mapOrientationMode(raw: String?): Int? = when (raw?.trim()?.uppercase()) {
        "AUTO" -> 0
        "PORTRAIT" -> 1
        "LANDSCAPE" -> 2
        else -> null
    }

    /** Maps 3.5.2/4.1 sp text size (12..32 sp, default 18 sp) to 4.2 fractional scale (0.6..2.0). */
    fun mapSubtitleSizeScale(sizeSp: Float): Float =
        (sizeSp / 18f).coerceIn(0.6f, 2.0f)

    /** Maps 3.5.2/4.1 ARGB subtitle colour to 4.2 colour index (0=White, 1=Yellow, 2=Cyan). */
    fun mapSubtitleColorIndex(argb: Int): Int {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return when {
            r >= 220 && g >= 200 && b <= 160 -> 1 // Yellow / warm yellow
            r <= 180 && g >= 210 && b >= 220 -> 2 // Cyan / ice blue
            else -> 0 // White default
        }
    }

    /** Maps 3.5.2/4.1 bottom padding fraction (>0.22 means raised above chrome). */
    fun mapSubtitleRaised(bottomFraction: Float): Boolean = bottomFraction > 0.22f
}

/**
 * Small persistent store for the integrated player.
 *
 * Resume positions and durations are delegated to the unified [PlaybackHistory] store
 * (`sk_positions.xml`, hashed keys) so the 4.2 player and the Library read and write the exact
 * same history. The old `pos:<uri>` / `dur:<uri>` records are migrated once by
 * [PlaybackHistory.ensureMigrated]. Player-only preferences (resume enabled, aspect, offsets,
 * decoder, sleep timer, subtitle style) stay in `sk_player_p4.xml`.
 *
 * Values are written on a throttle (every 2 s while playing and once on release) so playback does
 * not hammer the disk.
 */
class Player4Prefs(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        PlaybackHistory.ensureMigrated(appContext)
        migrateLegacySettingsOnce()
        migrateLegacyCustomizationOnce()
    }

    /**
     * Idempotent, non-destructive one-time migration (`P2-05`): preserves an explicitly saved
     * `landscape_seek_buttons` preference into `custom_show_seek_buttons` without resetting fresh
     * installs or altering unrelated preferences, history, audio tracks, or Premium ownership.
     */
    private fun migrateLegacyCustomizationOnce() {
        if (prefs.getBoolean(LegacySettingsMigration.MIGRATED_CUSTOMIZATION_FLAG, false)) return
        val editor = prefs.edit()
        val hasCustom = prefs.contains("custom_show_seek_buttons")
        val hasLegacy = prefs.contains("landscape_seek_buttons")
        if (!hasCustom && hasLegacy) {
            val resolved = LegacySettingsMigration.resolveInitialShowSeekButtons(
                hasExplicitCustomKey = false,
                customValue = true,
                hasExplicitLegacyKey = true,
                legacyValue = prefs.getBoolean("landscape_seek_buttons", true),
            )
            editor.putBoolean("custom_show_seek_buttons", resolved)
        }
        editor.putBoolean(LegacySettingsMigration.MIGRATED_CUSTOMIZATION_FLAG, true)
        editor.apply()
    }

    private fun migrateLegacySettingsOnce() {
        if (prefs.getBoolean(LegacySettingsMigration.MIGRATED_SETTINGS_FLAG, false)) return
        val editor = prefs.edit()
        // 1. 3.5.2 / 4.1 orientation_mode from sk_player_settings.xml
        if (!prefs.contains("orientation_lock")) {
            val legacySettings = appContext.getSharedPreferences(
                LegacySettingsMigration.LEGACY_SETTINGS_PREFS,
                Context.MODE_PRIVATE,
            )
            LegacySettingsMigration.mapOrientationMode(legacySettings.getString("orientation_mode", null))
                ?.let { editor.putInt("orientation_lock", it) }
        }
        // 2. 3.5.2 / 4.1 subtitle styling from sk_player_subtitle_style.xml
        val legacySub = appContext.getSharedPreferences(
            LegacySettingsMigration.LEGACY_SUBTITLE_PREFS,
            Context.MODE_PRIVATE,
        )
        if (!prefs.contains("subtitle_size") && legacySub.contains("size")) {
            editor.putFloat(
                "subtitle_size",
                LegacySettingsMigration.mapSubtitleSizeScale(legacySub.getFloat("size", 18f)),
            )
        }
        if (!prefs.contains("subtitle_color_idx") && legacySub.contains("color")) {
            editor.putInt(
                "subtitle_color_idx",
                LegacySettingsMigration.mapSubtitleColorIndex(legacySub.getInt("color", -1)),
            )
        }
        if (!prefs.contains("subtitle_bg_idx") && legacySub.contains("background")) {
            editor.putInt(
                "subtitle_bg_idx",
                if (legacySub.getBoolean("background", false)) 1 else 0,
            )
        }
        if (!prefs.contains("subtitle_raised") && legacySub.contains("bottom")) {
            editor.putBoolean(
                "subtitle_raised",
                LegacySettingsMigration.mapSubtitleRaised(legacySub.getFloat("bottom", 0.16f)),
            )
        }
        editor.putBoolean(LegacySettingsMigration.MIGRATED_SETTINGS_FLAG, true)
        editor.apply()
    }

    /** Reads a consistent point-in-time snapshot of all shared Main/Player settings. */
    fun snapshot(): PlayerSettingsSnapshot = PlayerSettingsSnapshot(
        resumeEnabled = resumeEnabled,
        autoPlayNext = autoPlayNext,
        backgroundAudio = BackgroundPlayback.isEnabled(appContext),
        keepScreenOn = keepScreenOn,
        seekStepS = seekStepS,
        autoHideMs = autoHideMs,
        orientationLock = orientationLock,
        preferSoftwareDecoder = preferSoftwareDecoder,
        decoderMode = decoderMode,
        landscapeSeekButtons = landscapeSeekButtons,
        subtitleSize = subtitleSize,
        subtitleColorIndex = subtitleColorIndex,
        subtitleBackgroundIndex = subtitleBackgroundIndex,
        subtitleRaised = subtitleRaised,
        aspectForAll = aspectForAll,
        volumeBoostEnabled = volumeBoostEnabled,
        preferredAudioLanguage = preferredAudioLanguage,
        customization = playerCustomization,
    )

    /**
     * Subscribes to live changes across both `sk_player_p4` and `sk_player_background` so Main
     * Settings and Player Settings stay synchronized automatically. Returns an unregister callback.
     */
    fun observeSharedSettings(onChange: () -> Unit): () -> Unit {
        val bgPrefs = appContext.getSharedPreferences(BACKGROUND_PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onChange() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        bgPrefs.registerOnSharedPreferenceChangeListener(listener)
        return {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            bgPrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    // ---- resume / history -------------------------------------------------------------

    fun positionMs(key: String): Long =
        PlaybackHistory.resumePoint(appContext, key)?.positionMs ?: 0L

    fun durationMs(key: String): Long = PlaybackHistory.durationMs(appContext, key)

    /** Per-item subtitle offset in milliseconds (0 when never set). */
    // G11-12: String.hashCode() collides across a real library, which would apply one file's
    // offset to an unrelated file. The shipped SHA-256 key helper is used instead, so this screen
    // and the process engine store offsets under exactly the same identity.
    private fun offsetKey(itemKey: String, target: com.skplayer.app.playback.SyncTarget): String =
        com.skplayer.app.playback.SyncOffsetPolicy.key(itemKey, target)

    fun subtitleOffsetMs(itemKey: String): Long =
        prefs.getLong(offsetKey(itemKey, com.skplayer.app.playback.SyncTarget.SUBTITLE), 0L)

    fun subtitleOffsetMs(itemKey: String, value: Long) {
        prefs.edit()
            .putLong(offsetKey(itemKey, com.skplayer.app.playback.SyncTarget.SUBTITLE), value)
            .apply()
    }

    /** Per-item audio delay in milliseconds (0 when never set). */
    fun audioOffsetMs(itemKey: String): Long =
        prefs.getLong(offsetKey(itemKey, com.skplayer.app.playback.SyncTarget.AUDIO), 0L)

    fun audioOffsetMs(itemKey: String, value: Long) {
        prefs.edit()
            .putLong(offsetKey(itemKey, com.skplayer.app.playback.SyncTarget.AUDIO), value)
            .apply()
    }

    // ---- per-media audio & subtitle track persistence --------------------------------

    private fun audioTrackKey(itemKey: String): String =
        "aud_sel:" + Player4MediaPolicy.stableMediaKey(itemKey)

    private fun subtitleTrackKey(itemKey: String): String =
        "sub_sel:" + Player4MediaPolicy.stableMediaKey(itemKey)

    fun audioSelection(itemKey: String): Player4MediaPolicy.SavedTrackSelection? =
        Player4MediaPolicy.SavedTrackSelection.decode(prefs.getString(audioTrackKey(itemKey), null))

    fun saveAudioSelection(itemKey: String, selection: Player4MediaPolicy.SavedTrackSelection?) {
        val editor = prefs.edit()
        val key = audioTrackKey(itemKey)
        if (selection == null || selection.mode == Player4MediaPolicy.TrackSelectionMode.DEFAULT) {
            editor.remove(key)
        } else {
            editor.putString(key, selection.encode())
        }
        editor.apply()
    }

    fun subtitleSelection(itemKey: String): Player4MediaPolicy.SavedTrackSelection? =
        Player4MediaPolicy.SavedTrackSelection.decode(prefs.getString(subtitleTrackKey(itemKey), null))

    fun saveSubtitleSelection(itemKey: String, selection: Player4MediaPolicy.SavedTrackSelection?) {
        val editor = prefs.edit()
        val key = subtitleTrackKey(itemKey)
        if (selection == null || selection.mode == Player4MediaPolicy.TrackSelectionMode.DEFAULT) {
            editor.remove(key)
        } else {
            editor.putString(key, selection.encode())
        }
        editor.apply()
    }

    /**
     * Where playback should start.
     *
     * A clip is only resumed when the saved point is past [RESUME_MIN_MS] and before the end
     * guard, so a finished clip starts over instead of replaying its last two seconds.
     */
    fun resumeAt(key: String): Long {
        val pos = positionMs(key)
        val dur = durationMs(key)
        return if (shouldResume(pos, dur, resumeEnabled)) pos else 0L
    }

    fun savePosition(key: String, positionMs: Long, durationMs: Long) {
        PlaybackHistory.save(appContext, key, positionMs, durationMs)
    }

    fun markCompleted(key: String, durationMs: Long) {
        PlaybackHistory.markCompleted(appContext, key, durationMs)
    }

    fun clearPosition(key: String) {
        PlaybackHistory.clear(appContext, key)
    }

    /**
     * Resume history now lives in [PlaybackHistory] with timestamps per clip; opening a clip no
     * longer stores a second raw-URI list here. Kept as a no-op for existing call sites.
     */
    fun markWatched(key: String) {
        // Intentionally empty: PlaybackHistory records the position and timestamp as playback runs.
    }

    fun history(): List<String> = emptyList()

    // ---- preferences --------------------------------------------------------------------

    var resumeEnabled: Boolean
        get() = prefs.getBoolean("resume", true)
        set(value) = prefs.edit().putBoolean("resume", value).apply()

    /** Continue to the next queue item when the current one ends (B2 Playback settings). */
    var autoPlayNext: Boolean
        get() = prefs.getBoolean("auto_play_next", true)
        set(value) = prefs.edit().putBoolean("auto_play_next", value).apply()

    /** Aspect chosen for "apply to all videos"; null means each clip keeps its default. */
    var aspectForAll: String?
        get() = prefs.getString("aspect_all", null)
        set(value) = prefs.edit().putString("aspect_all", value).apply()

    /** Software decoder preference for the next engine construction (Media3 renderer order). */
    var preferSoftwareDecoder: Boolean
        get() = decoderMode.preferSoftware
        set(value) {
            val nextMode = if (value) {
                DecoderMode.SOFTWARE
            } else {
                val cur = DecoderMode.fromId(prefs.getString("decoder_mode", null), false)
                if (cur == DecoderMode.HARDWARE) DecoderMode.HARDWARE else DecoderMode.AUTO
            }
            prefs.edit()
                .putBoolean("prefer_sw", value)
                .putString("decoder_mode", nextMode.id)
                .apply()
        }

    /** Truthful 3-mode decoder selector (Auto / Hardware / Software), synced with `prefer_sw`. */
    var decoderMode: DecoderMode
        get() = DecoderMode.fromId(
            raw = prefs.getString("decoder_mode", null),
            fallbackPreferSoftware = prefs.getBoolean("prefer_sw", false),
        )
        set(value) {
            prefs.edit()
                .putString("decoder_mode", value.id)
                .putBoolean("prefer_sw", value.preferSoftware)
                .apply()
        }

    /** Opt-in Volume Boost up to 200% UI scale (default OFF). */
    var volumeBoostEnabled: Boolean
        get() = prefs.getBoolean("volume_boost_enabled", VolumeBoostPolicy.DEFAULT_ENABLED)
        set(value) = prefs.edit().putBoolean("volume_boost_enabled", value).apply()

    /**
     * Optional default preferred audio language code (e.g. `"ta"`, `"en"`, `"hi"`, or `null` for
     * stream default). Per-video saved audio selections always override this default.
     */
    var preferredAudioLanguage: String?
        get() = prefs.getString("preferred_audio_lang", null)?.takeIf { it.isNotBlank() }
        set(value) {
            val clean = value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val editor = prefs.edit()
            if (clean == null) editor.remove("preferred_audio_lang")
            else editor.putString("preferred_audio_lang", clean)
            editor.apply()
        }

    // ---- Player Customization (Settings → Player Customization) -------------------------

    var playerCustomization: PlayerCustomization
        get() = PlayerCustomization(
            controlsPosition = PlaybackControlsPosition.fromId(
                prefs.getString("custom_controls_position", null),
            ),
            showRotate = prefs.getBoolean("custom_show_rotate", false),
            showFit = prefs.getBoolean("custom_show_fit", true),
            showPip = prefs.getBoolean("custom_show_pip", true),
            showSpeed = prefs.getBoolean("custom_show_speed", true),
            showPrevNext = prefs.getBoolean("custom_show_prev_next", true),
            showSeekButtons = LegacySettingsMigration.resolveInitialShowSeekButtons(
                hasExplicitCustomKey = prefs.contains("custom_show_seek_buttons"),
                customValue = prefs.getBoolean("custom_show_seek_buttons", true),
                hasExplicitLegacyKey = prefs.contains("landscape_seek_buttons"),
                legacyValue = prefs.getBoolean("landscape_seek_buttons", true),
            ),
            showStatusIndicators = prefs.getBoolean("custom_show_status_indicators", true),
        )
        set(value) {
            prefs.edit()
                .putString("custom_controls_position", value.controlsPosition.id)
                .putBoolean("custom_show_rotate", value.showRotate)
                .putBoolean("custom_show_fit", value.showFit)
                .putBoolean("custom_show_pip", value.showPip)
                .putBoolean("custom_show_speed", value.showSpeed)
                .putBoolean("custom_show_prev_next", value.showPrevNext)
                .putBoolean("custom_show_seek_buttons", value.showSeekButtons)
                .putBoolean("custom_show_status_indicators", value.showStatusIndicators)
                .putBoolean("landscape_seek_buttons", value.showSeekButtons)
                .apply()
        }

    fun resetPlayerCustomization() {
        playerCustomization = PlayerCustomization.DEFAULT
    }

    var autoHideMs: Long
        get() = if (prefs.getBoolean("auto_hide_ms_explicit", false)) {
            prefs.getLong("auto_hide_ms", MX.AUTO_HIDE_MS)
        } else {
            MX.AUTO_HIDE_MS
        }
        set(value) = prefs.edit()
            .putLong("auto_hide_ms", value)
            .putBoolean("auto_hide_ms_explicit", true)
            .apply()

    var seekStepS: Int
        get() = prefs.getInt("seek_step_s", Behaviour.SEEK_STEP_S)
        set(value) = prefs.edit().putInt("seek_step_s", value).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean("keep_screen_on", true)
        set(value) = prefs.edit().putBoolean("keep_screen_on", value).apply()

    var orientationLock: Int
        get() = prefs.getInt("orientation_lock", 0)
        set(value) = prefs.edit().putInt("orientation_lock", value).apply()

    var landscapeSeekButtons: Boolean
        get() = LegacySettingsMigration.resolveInitialShowSeekButtons(
            hasExplicitCustomKey = prefs.contains("custom_show_seek_buttons"),
            customValue = prefs.getBoolean("custom_show_seek_buttons", true),
            hasExplicitLegacyKey = prefs.contains("landscape_seek_buttons"),
            legacyValue = prefs.getBoolean("landscape_seek_buttons", true),
        )
        set(value) {
            prefs.edit()
                .putBoolean("landscape_seek_buttons", value)
                .putBoolean("custom_show_seek_buttons", value)
                .apply()
        }

    // ---- persisted subtitle styling (UX-06) ---------------------------------------------

    var subtitleSize: Float
        get() = prefs.getFloat("subtitle_size", 1f).coerceIn(0.6f, 2f)
        set(value) = prefs.edit().putFloat("subtitle_size", value.coerceIn(0.6f, 2f)).apply()

    var subtitleColorIndex: Int
        get() = prefs.getInt("subtitle_color_idx", 0).coerceIn(0, 2)
        set(value) = prefs.edit().putInt("subtitle_color_idx", value.coerceIn(0, 2)).apply()

    var subtitleBackgroundIndex: Int
        get() = prefs.getInt("subtitle_bg_idx", 0).coerceIn(0, 1)
        set(value) = prefs.edit().putInt("subtitle_bg_idx", value.coerceIn(0, 1)).apply()

    var subtitleRaised: Boolean
        get() = prefs.getBoolean("subtitle_raised", false)
        set(value) = prefs.edit().putBoolean("subtitle_raised", value).apply()

    // ---- sleep timer (process-scoped) ----------------------------------------------------

    /** Wall-clock deadline of the pending pause, or 0 when off. */
    val sleepDeadlineMs: Long
        get() = prefs.getLong("sleep_deadline_wall_ms", 0L)

    /** The chip the dialog shows as selected (0 = off). */
    val sleepMinutes: Int
        get() = prefs.getInt("sleep_minutes", 0)

    fun saveSleepTimer(deadlineWallMs: Long, minutes: Int) {
        prefs.edit()
            .putLong("sleep_deadline_wall_ms", deadlineWallMs)
            .putInt("sleep_minutes", minutes)
            .apply()
    }

    fun clearSleepTimer() {
        prefs.edit().remove("sleep_deadline_wall_ms").remove("sleep_minutes").apply()
    }

    companion object {
        const val PREFS_NAME = "sk_player_p4"
        const val BACKGROUND_PREFS_NAME = "sk_player_background"
        const val RESUME_MIN_MS = 5_000L
        const val END_GUARD_MS = 5_000L
        const val MAX_HISTORY = 20

        /**
         * The resume rule, pure so it is testable: past the minimum, not inside the end guard,
         * and never when the user turned resume off.
         */
        fun shouldResume(positionMs: Long, durationMs: Long, enabled: Boolean): Boolean =
            enabled && positionMs >= RESUME_MIN_MS &&
                (durationMs <= 0L || positionMs < durationMs - END_GUARD_MS)
    }
}
