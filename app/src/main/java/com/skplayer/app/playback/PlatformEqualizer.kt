package com.skplayer.app.playback

import android.content.Context
import android.media.audiofx.Equalizer
import android.util.Log

/**
 * The platform equalizer, bound to the player's audio session.
 *
 * Real `android.media.audiofx.Equalizer` (no dependency, no native code, works on
 * every device since API 9). The lifecycle rules below are the ones that make it
 * safe:
 *
 * - The effect needs a **live audio session id**. Media3 reports it through
 *   `Player.Listener.onAudioSessionIdChanged`; before that, and for session 0, the
 *   effect is simply not created.
 * - A new session (a new video, an output change) **releases the old effect** and
 *   re-creates it with the persisted state. Reusing an effect across sessions is
 *   the classic source of "equalizer stopped working after the second video".
 * - Every platform call is wrapped: `AudioEffect` throws
 *   `UnsupportedOperationException`, `IllegalArgumentException` and
 *   `RuntimeException(ERROR_NO_INIT)` in normal use (another app holds the effect,
 *   the session is not ready yet). None of those may crash playback; the equalizer
 *   degrades to "unavailable" and says so.
 * - `release()` is idempotent and is called from the player's dispose path.
 *
 * Device verification of the audible result is BLOCKED (no hardware here): this
 * class is compile-verified and its mapping/persistence are unit tested.
 */
class PlatformEqualizer(
    private val context: Context,
    private val store: EqualizerStore = EqualizerStore(context),
) {

    private var effect: Equalizer? = null
    private var sessionId: Int = 0
    private var state: EqualizerState = store.load()

    /** Device band centres in Hz, once the effect exists. */
    private var deviceCentersHz: List<Int> = emptyList()

    /** Last failure reason, for the UI ("unavailable") and diagnostics. */
    var lastError: String? = null
        private set

    fun state(): EqualizerState = state

    fun isAttached(): Boolean = effect != null

    /**
     * Attaches to a media audio session. Safe to call repeatedly: the same session
     * is ignored, a different one replaces the effect.
     */
    fun attachAudioSession(id: Int) {
        if (id <= 0) {
            detach()
            return
        }
        if (id == sessionId && effect != null) return
        detach()
        sessionId = id
        effect = createEffect(id)
        apply(state)
    }

    private fun createEffect(id: Int): Equalizer? = try {
        Equalizer(0, id).also { equalizer ->
            lastError = null
            deviceCentersHz = runCatching {
                (0 until equalizer.numberOfBands.toInt()).map { band ->
                    equalizer.getCenterFreq(band.toShort()) / 1000
                }
            }.getOrDefault(emptyList())
        }
    } catch (error: Exception) {
        // java.lang.Exception covers UnsupportedOperationException,
        // IllegalArgumentException and the RuntimeExceptions AudioEffect throws.
        lastError = "Equalizer unavailable on this output"
        Log.w(TAG, "equalizer attach failed: ${error.javaClass.simpleName}")
        null
    }

    /** Releases the effect but keeps the persisted settings. */
    fun detach() {
        val current = effect ?: return
        effect = null
        sessionId = 0
        deviceCentersHz = emptyList()
        runCatching { current.enabled = false }
        runCatching { current.release() }
    }

    /** Idempotent; also used when the player is released. */
    fun release() {
        detach()
    }

    fun setEnabled(enabled: Boolean) {
        state = EqualizerModel.toggle(state, enabled)
        store.save(state)
        apply(state)
    }

    fun setPreset(name: String) {
        state = EqualizerModel.applyPreset(state, name)
        store.save(state)
        apply(state)
    }

    fun setBandGain(index: Int, gainDb: Int) {
        state = EqualizerModel.setBandGain(state, index, gainDb)
        store.save(state)
        apply(state)
    }

    /** Applies [target] to the live effect, if there is one. */
    private fun apply(target: EqualizerState) {
        val equalizer = effect ?: return
        try {
            val range = equalizer.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val mapped = EqualizerModel.mapToDeviceBands(target, deviceCentersHz)
            mapped.forEachIndexed { deviceIndex, gainDb ->
                val millibels = (gainDb * 100).coerceIn(minMb, maxMb).toShort()
                runCatching { equalizer.setBandLevel(deviceIndex.toShort(), millibels) }
            }
            // A flat curve is a no-op: skipping the effect avoids pointless DSP.
            equalizer.enabled = target.enabled && !EqualizerModel.isFlat(target)
        } catch (error: Exception) {
            Log.w(TAG, "equalizer apply failed: ${error.javaClass.simpleName}")
            lastError = "Equalizer could not be applied"
        }
    }

    private companion object {
        const val TAG = "SkEqualizer"
    }
}

/** Persists the equalizer curve. Keys are fixed, so nothing user-specific is stored. */
class EqualizerStore(private val context: Context) {

    fun load(): EqualizerState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val gains = prefs.getString(KEY_GAINS, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == EqualizerModel.CENTER_FREQUENCIES_HZ.size }
            ?: EqualizerModel.CENTER_FREQUENCIES_HZ.map { 0 }
        return EqualizerState(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            presetName = prefs.getString(KEY_PRESET, EqualizerState.PRESET_FLAT)
                ?: EqualizerState.PRESET_FLAT,
            gainsDb = gains,
        )
    }

    fun save(state: EqualizerState) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, state.enabled)
            .putString(KEY_PRESET, state.presetName)
            .putString(KEY_GAINS, state.gainsDb.joinToString(","))
            .apply()
    }

    private companion object {
        const val PREFS = "sk_player_equalizer"
        const val KEY_ENABLED = "enabled"
        const val KEY_PRESET = "preset"
        const val KEY_GAINS = "gains"
    }
}
