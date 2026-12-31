package com.skplayer.app.ui.player4

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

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
        val enhancer = boost
        if (enhancer == null) {
            boostDb = if (clamped == 0f) 0f else if (boostAvailable) clamped else 0f
            return
        }
        runCatching {
            enhancer.setTargetGain((clamped * 100).toInt())   // mB
            enhancer.enabled = clamped > 0f
            boostDb = clamped
        }.onFailure {
            boostError = it.message ?: "boost failed"
            boostAvailable = false
            boostDb = 0f
            runCatching { enhancer.enabled = false }
        }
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

/**
 * Pure Volume Boost (0–200% UI scale) policy layered cleanly onto [AudioEnhance] / [SuperBoost].
 *
 * - 0–100% maps directly to normal Android `STREAM_MUSIC` system volume.
 * - 101–200% maps smoothly to bounded [LoudnessEnhancer] gain (`0..+6 dB` ≈ `1.0×..2.0×` linear
 *   gain with safe upper cap to prevent severe clipping).
 * - Default OFF (`DEFAULT_ENABLED = false`).
 * - Never silently boosts wired headphones, USB headsets, Bluetooth audio, or hearing aids.
 */
object VolumeBoostPolicy {
    const val DEFAULT_ENABLED = false
    const val NORMAL_MAX_PERCENT = 100
    const val BOOST_MAX_PERCENT = 200

    /** Maximum permitted UI volume percentage given opt-in toggle, output device, and effect status. */
    fun maxPercent(
        boostEnabled: Boolean,
        externalHearingDevice: Boolean,
        boostEffectAvailable: Boolean,
    ): Int = if (boostEnabled && !externalHearingDevice && boostEffectAvailable) {
        BOOST_MAX_PERCENT
    } else {
        NORMAL_MAX_PERCENT
    }

    /** Maps a 0..200% UI volume level to bounded software gain in dB (0 dB at <= 100%). */
    fun percentToBoostDb(percent: Int): Float {
        val clamped = percent.coerceIn(0, BOOST_MAX_PERCENT)
        if (clamped <= NORMAL_MAX_PERCENT) return 0f
        val extra = (clamped - NORMAL_MAX_PERCENT) / 100f
        return SuperBoost.clampDb(extra * SuperBoost.MAX_DB)
    }

    /** Maps a 0..200% UI volume level to the system `STREAM_MUSIC` fraction (`0f..1f`). */
    fun percentToSystemFraction(percent: Int): Float =
        (percent.coerceIn(0, NORMAL_MAX_PERCENT) / 100f).coerceIn(0f, 1f)

    /** Reconstructs the truthful 0..200% UI level from live system volume + active boost dB. */
    fun toUiPercent(
        systemFraction: Float,
        boostDb: Float,
        boostAllowed: Boolean,
    ): Int {
        val sysPct = (systemFraction.coerceIn(0f, 1f) * 100f).roundToInt()
        if (!boostAllowed || sysPct < NORMAL_MAX_PERCENT || boostDb <= 0.05f) {
            return sysPct.coerceIn(0, NORMAL_MAX_PERCENT)
        }
        val extraPct = ((SuperBoost.clampDb(boostDb) / SuperBoost.MAX_DB) * 100f).roundToInt()
        return (NORMAL_MAX_PERCENT + extraPct).coerceIn(NORMAL_MAX_PERCENT, BOOST_MAX_PERCENT)
    }

    /** True when [deviceType] is headphones, headset, Bluetooth audio, or hearing aid. */
    fun isExternalHearingDeviceType(deviceType: Int): Boolean = when (deviceType) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID -> true
        else -> {
            if (Build.VERSION.SDK_INT >= 31 &&
                (deviceType == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    deviceType == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            ) {
                true
            } else {
                false
            }
        }
    }

    /** Inspects connected Android audio outputs; returns true when any headphone/BT device is active. */
    fun hasExternalHearingDevice(audioManager: AudioManager): Boolean = runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { isExternalHearingDeviceType(it.type) }
    }.getOrDefault(false)
}

