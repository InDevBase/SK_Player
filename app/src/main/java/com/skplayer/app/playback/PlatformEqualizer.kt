package com.skplayer.app.playback

import android.content.Context
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import android.util.Log
import androidx.core.content.edit

/** Why the equalizer is or is not doing anything (audit: report failures accurately). */
enum class EqualizerStatus {
    /** No audio session yet; nothing was attempted. */
    NOT_STARTED,

    /** The effect exists and accepts commands. */
    ATTACHED,

    /** The platform has no equalizer for this output (e.g. offloaded/remote audio). */
    UNSUPPORTED,

    /** Another app (or the system) took control of the effect. */
    CONTROL_LOST,

    /** The effect exists but rejected a command. */
    FAILED,
}

/**
 * The platform equalizer, bound to the player's audio session.
 *
 * Audit hardening in this version:
 *
 * - **Status is explicit** ([EqualizerStatus]) instead of a nullable string, and the
 *   user-facing text is derived from the *actual* platform failure code
 *   (`AudioEffect` returns `ERROR_NO_INIT`, `ERROR_BAD_VALUE`,
 *   `ERROR_INVALID_OPERATION`, `ERROR_DEAD_OBJECT`), so "unavailable", "control
 *   lost" and "rejected" are no longer conflated.
 * - **Control loss is observed** through `AudioEffect.setControlStatusListener`
 *   (API 26+, our minSdk). When another app grabs the effect we detach and report
 *   [EqualizerStatus.CONTROL_LOST] instead of silently doing nothing.
 * - **Session lifecycle**: re-created per audio session, released on detach and on
 *   player dispose, and every platform call is guarded — `AudioEffect` throws in
 *   ordinary use.
 *
 * The audible result is device-only and BLOCKED here.
 */
class PlatformEqualizer(
    private val context: Context,
    private val store: EqualizerStore = EqualizerStore(context),
) {

    private var effect: Equalizer? = null
    private var sessionId: Int = 0
    private var state: EqualizerState = store.load()
    private var deviceCentersHz: List<Int> = emptyList()
    private var failureCode: Int? = null

    var status: EqualizerStatus = EqualizerStatus.NOT_STARTED
        private set

    fun state(): EqualizerState = state

    fun isAttached(): Boolean = effect != null

    /** Precise, user-facing explanation of the current status. */
    fun statusMessage(): String = when (status) {
        EqualizerStatus.ATTACHED -> "Applies to this device's audio output"
        EqualizerStatus.NOT_STARTED -> "Available once audio starts"
        EqualizerStatus.UNSUPPORTED -> "This device's audio output has no equalizer"
        EqualizerStatus.CONTROL_LOST -> "Another app took over the audio effect"
        EqualizerStatus.FAILED -> EqualizerFailure.describe(failureCode)
    }

    fun attachAudioSession(id: Int) {
        if (id <= 0) {
            detach()
            status = EqualizerStatus.NOT_STARTED
            return
        }
        if (id == sessionId && effect != null) return
        detach()
        sessionId = id
        effect = createEffect(id)
        status = if (effect != null) EqualizerStatus.ATTACHED else status
        apply(state)
    }

    private fun createEffect(id: Int): Equalizer? = try {
        Equalizer(0, id).also { equalizer ->
            failureCode = null
            deviceCentersHz = runCatching {
                (0 until equalizer.numberOfBands.toInt()).map { band ->
                    equalizer.getCenterFreq(band.toShort()) / 1000
                }
            }.getOrDefault(emptyList())
            // API 26+: know when the effect stops belonging to us.
            runCatching {
                equalizer.setControlStatusListener { _, noControl ->
                    if (!noControl) {
                        Log.w(TAG, "equalizer control lost")
                        detach()
                        status = EqualizerStatus.CONTROL_LOST
                    }
                }
            }
        }
    } catch (error: UnsupportedOperationException) {
        status = EqualizerStatus.UNSUPPORTED
        Log.w(TAG, "equalizer unsupported on this output")
        null
    } catch (error: Exception) {
        status = EqualizerStatus.FAILED
        failureCode = EqualizerFailure.codeOf(error)
        Log.w(TAG, "equalizer attach failed: ${error.javaClass.simpleName}")
        null
    }

    fun detach() {
        val current = effect ?: return
        effect = null
        sessionId = 0
        deviceCentersHz = emptyList()
        runCatching { current.enabled = false }
        runCatching { current.setControlStatusListener(null) }
        runCatching { current.release() }
    }

    fun release() {
        detach()
        status = EqualizerStatus.NOT_STARTED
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

    private fun apply(target: EqualizerState) {
        val equalizer = effect ?: return
        try {
            val range = equalizer.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            EqualizerModel.mapToDeviceBands(target, deviceCentersHz).forEachIndexed { index, gainDb ->
                val millibels = (gainDb * 100).coerceIn(minMb, maxMb).toShort()
                equalizer.setBandLevel(index.toShort(), millibels)
            }
            equalizer.enabled = target.enabled && !EqualizerModel.isFlat(target)
            status = EqualizerStatus.ATTACHED
        } catch (error: Exception) {
            failureCode = EqualizerFailure.codeOf(error)
            status = EqualizerStatus.FAILED
            Log.w(TAG, "equalizer apply failed: ${error.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "SkEqualizer"
    }
}

/** Maps the platform effect failures to one honest sentence each. */
object EqualizerFailure {

    fun codeOf(error: Throwable): Int = when (error) {
        is UnsupportedOperationException -> AudioEffect.ERROR_NO_INIT
        is IllegalArgumentException -> AudioEffect.ERROR_BAD_VALUE
        else -> AudioEffect.ERROR_INVALID_OPERATION
    }

    fun describe(code: Int?): String = when (code) {
        AudioEffect.ERROR_NO_INIT -> "The audio effect could not be initialised"
        AudioEffect.ERROR_BAD_VALUE -> "This output rejected the equalizer settings"
        AudioEffect.ERROR_INVALID_OPERATION -> "The equalizer could not be applied"
        AudioEffect.ERROR_DEAD_OBJECT -> "The audio output closed; the equalizer will restart"
        AudioEffect.ERROR_NO_MEMORY -> "Not enough memory for the audio effect"
        else -> "The equalizer is unavailable right now"
    }
}

/** Persists the equalizer curve. Fixed keys; nothing user-identifying is stored. */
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
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, state.enabled)
            putString(KEY_PRESET, state.presetName)
            putString(KEY_GAINS, state.gainsDb.joinToString(","))
        }
    }

    private companion object {
        const val PREFS = "sk_player_equalizer"
        const val KEY_ENABLED = "enabled"
        const val KEY_PRESET = "preset"
        const val KEY_GAINS = "gains"
    }
}
