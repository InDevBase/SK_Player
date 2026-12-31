package com.skplayer.app.ui.player4

import android.media.AudioAttributes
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
 * Minimal seam over Android's [LoudnessEnhancer] so gain application, read-back verification,
 * partial platform clamping, runtime failure recovery, and control loss can be tested
 * deterministically on the JVM without changing production behavior (`P1-02`).
 */
interface BoostEffectAdapter {
    /**
     * Requests [gainMb] millibels (`0..600`). Enables the effect when `gainMb > 0` and disables it
     * when `gainMb == 0`. Returns the **confirmed** applied millibels read back from the effect.
     */
    fun applyGainMb(gainMb: Int): Int

    /** Reads back the currently active millibel gain (`0` when disabled). */
    fun readGainMb(): Int

    /** Registers a callback invoked if another app takes over audio effect control. */
    fun setOnControlLost(listener: (() -> Unit)?)

    /** Disables and releases the underlying platform effect. */
    fun release()
}

private class PlatformBoostEffectAdapter(sessionId: Int) : BoostEffectAdapter {
    private val enhancer = LoudnessEnhancer(sessionId).apply {
        setTargetGain(0)
        enabled = false
    }

    override fun applyGainMb(gainMb: Int): Int {
        val safeMb = gainMb.coerceAtLeast(0)
        enhancer.setTargetGain(safeMb)
        enhancer.enabled = safeMb > 0
        if (safeMb == 0) return 0
        if (!enhancer.enabled) {
            throw IllegalStateException("LoudnessEnhancer remained disabled after enable request")
        }
        return enhancer.targetGain.toInt().coerceAtLeast(0)
    }

    override fun readGainMb(): Int =
        if (enhancer.enabled) enhancer.targetGain.toInt().coerceAtLeast(0) else 0

    override fun setOnControlLost(listener: (() -> Unit)?) {
        runCatching {
            if (listener == null) {
                enhancer.setControlStatusListener(null)
            } else {
                enhancer.setControlStatusListener { _, hasControl ->
                    if (!hasControl) listener()
                }
            }
        }
    }

    override fun release() {
        runCatching { enhancer.setControlStatusListener(null) }
        runCatching { enhancer.enabled = false }
        runCatching { enhancer.release() }
    }
}

/**
 * Real audio post-processing bound to the player's audio session.
 *
 * - Owns strictly ONE [LoudnessEnhancer] (bounded up to `+6 dB`; no DSP limiter) and optionally
 *   ONE [Equalizer] when [attachEqualizer] is `true`. When hosted inside `PlaybackEngineHolder`
 *   (where `PlatformEqualizer` already owns the session's EQ), [attachEqualizer] is `false` so
 *   competing `Equalizer` instances are never created on the same audio session (`P2-04`).
 * - [boostDb] is ONLY updated from confirmed platform read-back; any attach failure, runtime
 *   exception, partial rejection, or control loss immediately resets [boostDb] to `0f` and marks
 *   [boostAvailable] `false` (`P1-02`).
 */
class AudioEnhance(
    private val attachEqualizer: Boolean = true,
    private val boostFactory: (Int) -> BoostEffectAdapter = { sid -> PlatformBoostEffectAdapter(sid) },
) {

    private var boost: BoostEffectAdapter? = null
    private var eq: Equalizer? = null
    private var sessionId: Int = 0

    /** Optional observer notified when boost availability or applied gain changes asynchronously. */
    var onStateChanged: (() -> Unit)? = null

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

    /**
     * Attach to the audio session reported by Media3. Always starts cleanly at `0 dB` (disabled)
     * so session transitions never silently restore amplification before output safety is verified.
     */
    fun attach(newSessionId: Int) {
        if (newSessionId == sessionId && newSessionId != 0 && boost != null) return
        release()
        sessionId = newSessionId
        boostDb = 0f
        if (newSessionId <= 0) {
            boostAvailable = false
            boostError = "no audio session yet (start playback first)"
            eqAvailable = false
            eqError = if (attachEqualizer) "no audio session yet (start playback first)"
            else "managed by the background engine"
            onStateChanged?.invoke()
            return
        }
        boostError = null
        boostAvailable = runCatching {
            val adapter = boostFactory(newSessionId)
            adapter.setOnControlLost {
                handleBoostControlLost()
            }
            adapter.applyGainMb(0)
            boost = adapter
        }.onFailure {
            boost = null
            boostDb = 0f
            boostError = it.message ?: it::class.java.simpleName
            if (com.skplayer.app.BuildConfig.DEBUG) {
                runCatching { Log.i("SKBOOST", "LoudnessEnhancer unavailable: $boostError") }
            }
        }.isSuccess

        if (!attachEqualizer) {
            eqAvailable = false
            eqError = "managed by the background engine"
        } else {
            eqError = null
            eqAvailable = runCatching {
                eq = Equalizer(0, newSessionId).apply { enabled = true }
                loadEqualizerState()
            }.onFailure {
                eq = null
                eqError = it.message ?: it::class.java.simpleName
                if (com.skplayer.app.BuildConfig.DEBUG) {
                    runCatching { Log.i("SKEQ", "Equalizer unavailable: $eqError") }
                }
            }.isSuccess
        }
        onStateChanged?.invoke()
    }

    private fun handleBoostControlLost() {
        runCatching { boost?.release() }
        boost = null
        boostDb = 0f
        boostAvailable = false
        boostError = "another app took over audio effects"
        onStateChanged?.invoke()
    }

    private fun loadEqualizerState() {
        val e = eq ?: return
        eqPresetNames = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
        eqPreset = e.currentPreset.toInt()
        eqBandMin = e.bandLevelRange[0]
        eqBandMax = e.bandLevelRange[1]
        eqBandLevels = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()) }
    }

    /**
     * Requests bounded target gain in dB (`0..+6 dB`) and returns the **confirmed** applied gain
     * in dB read back from the platform effect. Never leaves [boostDb] > `0f` on error or when
     * unavailable (`P1-02`).
     */
    fun applyBoostDb(db: Float): Float {
        val clamped = SuperBoost.clampDb(db)
        val adapter = boost
        if (adapter == null || !boostAvailable) {
            boostDb = 0f
            if (clamped > 0f && boostError == null) {
                boostError = "volume boost effect unavailable"
            }
            onStateChanged?.invoke()
            return 0f
        }
        return runCatching {
            val requestedMb = (clamped * 100f).roundToInt().coerceIn(0, (SuperBoost.MAX_DB * 100f).toInt())
            val confirmedMb = adapter.applyGainMb(requestedMb)
            val confirmedDb = SuperBoost.clampDb(confirmedMb / 100f)
            boostDb = confirmedDb
            if (requestedMb > 0 && confirmedMb <= 0) {
                boostError = "device audio effect did not apply gain"
            } else {
                boostError = null
            }
            confirmedDb
        }.getOrElse { err ->
            boostError = err.message ?: "boost failed"
            boostAvailable = false
            boostDb = 0f
            runCatching { adapter.release() }
            boost = null
            0f
        }.also {
            onStateChanged?.invoke()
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
    fun readBackDb(): Float? = runCatching { boost?.readGainMb()?.let { it / 100f } }.getOrNull()

    fun release() {
        runCatching { boost?.release() }
        runCatching { eq?.release() }
        boost = null
        eq = null
        sessionId = 0
        boostDb = 0f
        boostAvailable = false
        eqAvailable = false
    }
}

/**
 * Sound Boost arithmetic, kept pure so the safety rules can be unit tested.
 *
 * Amplification above unity is bounded at `+6 dB` (`~2.0×` linear gain). Android's
 * [LoudnessEnhancer] has **no** dynamic range limiter, so this is a bounded gain cap — NOT true
 * DSP clipping protection; loud masters can still distort above `+4 dB`.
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
 * Fail-closed classification of the current Android audio output route (`P1-03`).
 *
 * Amplification is ONLY permitted when the active route is positively verified as
 * [SAFE_BUILTIN_SPEAKER]. External ear-worn/line/Bluetooth/USB outputs and unknown/failed route
 * queries are strictly treated as unsafe for software amplification.
 */
enum class AudioRouteSafety {
    SAFE_BUILTIN_SPEAKER,
    UNSAFE_EXTERNAL_DEVICE,
    UNSAFE_UNKNOWN_ROUTE,
    ;

    val boostPermitted: Boolean get() = this == SAFE_BUILTIN_SPEAKER
}

/**
 * Pure Volume Boost (0–200% UI scale) policy layered cleanly onto [AudioEnhance] / [SuperBoost].
 *
 * - 0–100% maps directly to normal Android `STREAM_MUSIC` system volume.
 * - 101–200% maps smoothly to bounded [LoudnessEnhancer] gain (`0..+6 dB` ≈ `1.0×..2.0×` linear
 *   gain; bounded gain limit without DSP limiter).
 * - Default OFF (`DEFAULT_ENABLED = false`).
 * - Fail-closed route safety: permits boost ONLY on positively verified built-in speaker.
 */
object VolumeBoostPolicy {
    const val DEFAULT_ENABLED = false
    const val NORMAL_MAX_PERCENT = 100
    const val BOOST_MAX_PERCENT = 200

    /** Maximum permitted UI volume percentage given opt-in toggle, route safety, and effect status. */
    fun maxPercent(
        boostEnabled: Boolean,
        routeSafety: AudioRouteSafety,
        boostEffectAvailable: Boolean,
    ): Int = if (boostEnabled && routeSafety.boostPermitted && boostEffectAvailable) {
        BOOST_MAX_PERCENT
    } else {
        NORMAL_MAX_PERCENT
    }

    /** Backwards-compatible overload for boolean external-device callers. */
    fun maxPercent(
        boostEnabled: Boolean,
        externalHearingDevice: Boolean,
        boostEffectAvailable: Boolean,
    ): Int = maxPercent(
        boostEnabled = boostEnabled,
        routeSafety = if (externalHearingDevice) AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE
        else AudioRouteSafety.SAFE_BUILTIN_SPEAKER,
        boostEffectAvailable = boostEffectAvailable,
    )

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

    /** Reconstructs the truthful 0..200% UI level from live system volume + confirmed boost dB. */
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

    /** True when [deviceType] is built-in speaker (the ONLY route eligible for software boost). */
    fun isBuiltinSpeakerType(deviceType: Int): Boolean =
        deviceType == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
            (Build.VERSION.SDK_INT >= 29 && deviceType == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE)

    /**
     * True when [deviceType] is an ear-worn, Bluetooth, USB, line-out, HDMI, or external output
     * where software amplification must NEVER run silently (`P1-03`).
     */
    fun isExternalHearingDeviceType(deviceType: Int): Boolean = when (deviceType) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_AUX_LINE,
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        AudioDeviceInfo.TYPE_DOCK -> true
        else -> {
            val api31Ble = Build.VERSION.SDK_INT >= 31 && (
                deviceType == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    deviceType == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    deviceType == AudioDeviceInfo.TYPE_HDMI_EARC
                )
            val api33BleBroadcast = Build.VERSION.SDK_INT >= 33 &&
                deviceType == AudioDeviceInfo.TYPE_BLE_BROADCAST
            api31Ble || api33BleBroadcast
        }
    }

    /**
     * Pure, fail-closed route evaluator (`P1-03`):
     * 1. Active external communication device (or non-speaker communication device during an active
     *    call/VoIP mode) -> unsafe.
     * 2. On API 33+, when [routedMediaDeviceTypes] is supplied, EVERY active media target must be
     *    a built-in speaker (empty or non-speaker active target -> unsafe), AND no external hearing
     *    device may be attached in [outputDeviceTypes].
     * 3. On API < 33, [outputDeviceTypes] must be non-empty, contain zero external hearing devices,
     *    and positively confirm built-in speaker.
     * 4. Any null/empty/unrecognized route -> [AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE].
     */
    fun evaluateDeviceTypes(
        outputDeviceTypes: List<Int>?,
        routedMediaDeviceTypes: List<Int>? = null,
        communicationDeviceType: Int? = null,
        audioMode: Int = AudioManager.MODE_NORMAL,
    ): AudioRouteSafety {
        if (communicationDeviceType != null) {
            if (isExternalHearingDeviceType(communicationDeviceType)) {
                return AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE
            }
            if (audioMode != AudioManager.MODE_NORMAL && !isBuiltinSpeakerType(communicationDeviceType)) {
                return AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE
            }
        }
        if (routedMediaDeviceTypes != null) {
            if (routedMediaDeviceTypes.isEmpty()) return AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE
            if (routedMediaDeviceTypes.any { isExternalHearingDeviceType(it) }) {
                return AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE
            }
            if (!routedMediaDeviceTypes.all { isBuiltinSpeakerType(it) }) {
                return AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE
            }
            if (outputDeviceTypes?.any { isExternalHearingDeviceType(it) } == true) {
                return AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE
            }
            return AudioRouteSafety.SAFE_BUILTIN_SPEAKER
        }
        if (outputDeviceTypes.isNullOrEmpty()) return AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE
        if (outputDeviceTypes.any { isExternalHearingDeviceType(it) }) {
            return AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE
        }
        return if (outputDeviceTypes.any { isBuiltinSpeakerType(it) }) {
            AudioRouteSafety.SAFE_BUILTIN_SPEAKER
        } else {
            AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE
        }
    }

    /**
     * Inspects live Android audio outputs fail-closed: any exception or unrecognized route returns
     * [AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE] so software amplification never runs blindly.
     */
    fun evaluateOutputRoute(audioManager: AudioManager): AudioRouteSafety = runCatching {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }
        val routedMedia = if (Build.VERSION.SDK_INT >= 33) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
            audioManager.getAudioDevicesForAttributes(attrs).map { it.type }
        } else {
            null
        }
        val mode = runCatching { audioManager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
        val commType = if (Build.VERSION.SDK_INT >= 31) {
            runCatching { audioManager.communicationDevice?.type }.getOrNull()
        } else {
            null
        }
        evaluateDeviceTypes(
            outputDeviceTypes = outputs,
            routedMediaDeviceTypes = routedMedia,
            communicationDeviceType = commType,
            audioMode = mode,
        )
    }.getOrDefault(AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE)

    /** Fail-closed convenience check: true when amplification must be blocked. */
    fun hasExternalHearingDevice(audioManager: AudioManager): Boolean =
        !evaluateOutputRoute(audioManager).boostPermitted
}
