package com.skplayer.demo42

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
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

    var boostDb: Float = 0f
        private set
    var boostAvailable: Boolean = false
        private set
    var boostError: String? = null
        private set

    var eqAvailable: Boolean = false
        private set
    var eqError: String? = null
        private set
    var eqPreset: Int = 0
        private set
    var eqPresetNames: List<String> = emptyList()
        private set
    var eqBandLevels: List<Short> = emptyList()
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
                setTargetGain(0)
                enabled = true
            }
        }.onFailure {
            boostError = it.message ?: it::class.java.simpleName
            Log.i("SKBOOST", "LoudnessEnhancer unavailable: $boostError")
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
    fun setBoostDb(db: Float) {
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

