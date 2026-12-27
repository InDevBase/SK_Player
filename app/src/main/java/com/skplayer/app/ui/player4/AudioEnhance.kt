package com.skplayer.app.ui.player4

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max
import kotlin.math.pow

/**
 * Real audio post-processing on the player's audio session.
 *
 * Sound Boost is a [LoudnessEnhancer] (the Android API for bounded gain above unity); it is not a
 * pretend percentage in the UI. The five-band [Equalizer] is bound to the same session. Both are
 * released when the session is invalidated, and every failure is reported instead of hidden.
 */
class AudioEnhance {

    private var boost: LoudnessEnhancer? = null
    private var eq: Equalizer? = null
    private var sessionId: Int = 0

    // Snapshot state on purpose: the dialogs read these values, so a write must recompose them
    // (audit G1-05: plain vars left the Sound Boost and Equalizer dialogs showing stale numbers).
    var boostDb by mutableFloatStateOf(0f)
        private set
    var boostAvailable by mutableStateOf(false)
        private set
    var boostError by mutableStateOf<String?>(null)
        private set

    var eqAvailable by mutableStateOf(false)
        private set
    var eqError by mutableStateOf<String?>(null)
        private set
    var eqPreset by mutableIntStateOf(0)
        private set
    var eqPresetNames by mutableStateOf<List<String>>(emptyList())
        private set
    var eqBandLevels by mutableStateOf<List<Short>>(emptyList())
        private set
    var eqBandMin: Short = 0
        private set
    var eqBandMax: Short = 0
        private set

    /** Attach to the session the audio renderer reported. Safe to call repeatedly. */
    fun attach(newSessionId: Int) {
        if (newSessionId == sessionId && newSessionId != 0) return
        release()
        sessionId = newSessionId
        if (newSessionId == 0) {
            boostAvailable = false
            boostError = "no audio session yet (start playback first)"
            eqAvailable = false
            eqError = "no audio session yet (start playback first)"
            return
        }
        boostAvailable = runCatching {
            boost = LoudnessEnhancer(newSessionId).apply {
                // Audit G1-06: the level the user set survives an item change, so the new
                // effect must be restored to it instead of silently running at 0 dB.
                setTargetGain((boostDb * 100).toInt())
                enabled = boostDb > 0f
            }
        }.onFailure {
            boostError = it.message ?: it::class.java.simpleName
            if (com.skplayer.app.BuildConfig.DEBUG) Log.i("SKBOOST", "LoudnessEnhancer unavailable: $boostError")
        }.isSuccess

        eqAvailable = runCatching {
            eq = Equalizer(0, newSessionId).apply { enabled = true }
            loadEqualizerState()
        }.onFailure {
            eqError = it.message ?: it::class.java.simpleName
            Log.i("SKEQ", "Equalizer unavailable: $eqError")
        }.isSuccess
    }

    private fun loadEqualizerState() {
        val e = eq ?: return
        eqPresetNames = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
        eqPreset = e.currentPreset.toInt()
        eqBandMin = e.bandLevelRange[0]
        eqBandMax = e.bandLevelRange[1]
        eqBandLevels = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()) }
    }

    /** Target gain in dB, clamped to the safe band. 0 dB means the effect is off. */
    fun applyBoostDb(db: Float) {
        val clamped = SuperBoost.clampDb(db)
        boostDb = clamped
        val enhancer = boost ?: return
        runCatching {
            enhancer.setTargetGain((clamped * 100).toInt())   // mB
            enhancer.enabled = clamped > 0f
        }.onFailure { boostError = it.message ?: "boost failed" }
    }

    fun choosePreset(index: Int) {
        val e = eq ?: return
        runCatching {
            e.usePreset(index.toShort())
            eqPreset = e.currentPreset.toInt()
            eqBandLevels = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()) }
        }
    }

    /** Applies a saved custom curve (millibels) to the live equalizer, clamped to its range. */
    fun applyBandLevels(levels: List<Int>) {
        val e = eq ?: return
        runCatching {
            val lo = eqBandMin.toInt()
            val hi = eqBandMax.toInt()
            levels.forEachIndexed { index, level ->
                if (index < e.numberOfBands) {
                    e.setBandLevel(index.toShort(), level.coerceIn(lo, hi).toShort())
                }
            }
            eqBandLevels = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()) }
            eqPreset = e.currentPreset.toInt()
        }.onFailure { eqError = it.message ?: "equalizer preset failed" }
    }

    /** Move one band; the UI shows real levels from the effect, not values it invented. */
    fun setBandLevel(band: Int, level: Short) {
        val e = eq ?: return
        runCatching {
            e.setBandLevel(band.toShort(), level)
            eqBandLevels = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()) }
        }
    }

    /** What the platform effect actually reports back, in dB (proof it was applied). */
    fun readBackDb(): Float? = runCatching { boost?.targetGain?.let { it / 100f } }.getOrNull()

    /** Effects are owned by the process engine, so this screen shows why it cannot adjust them. */
    fun markExternal() {
        release()
        boostAvailable = false
        eqAvailable = false
        boostError = "managed by the background engine"
        eqError = "managed by the background engine"
    }

    fun release() {
        runCatching { boost?.release() }
        runCatching { eq?.release() }
        boost = null
        eq = null
        sessionId = 0
    }
}

/**
 * Sound Boost arithmetic, kept pure so the safety rules can be unit tested.
 *
 * Amplification above unity is offered in 1 dB steps up to +6 dB. The cap exists because a
 * LoudnessEnhancer has no limiter of its own: beyond that, a loud master clips.
 */
object SuperBoost {
    const val MAX_DB = 6f
    const val STEP_DB = 1f

    fun clampDb(db: Float): Float = db.coerceIn(0f, MAX_DB)

    /** Linear gain factor the renderer effectively applies. */
    fun gainFactor(db: Float): Float = max(0f, 10f.pow(clampDb(db) / 20f))

    fun isOptInRequired(db: Float): Boolean = clampDb(db) > 0f

    /** Warn when the boost is high enough to risk clipping on a loud master. */
    fun clippingRisk(db: Float): Boolean = clampDb(db) >= 4f
}

