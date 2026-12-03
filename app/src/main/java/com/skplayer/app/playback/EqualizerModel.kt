package com.skplayer.app.playback

/**
 * Equalizer model (master plan P3, first slice).
 *
 * Pure band/preset arithmetic that a future `android.media.audiofx.Equalizer`
 * binding would consume. No audio effect is created here and none is claimed: the
 * effect requires a device audio session, so device acceptance stays BLOCKED.
 *
 * Design rules:
 * - Bands are the five centre frequencies every Android equalizer exposes;
 *   [mapToDeviceBands] converts them onto whatever bands the hardware reports.
 * - Gains are integers in millibels-free dB with [MIN_GAIN_DB]..[MAX_GAIN_DB],
 *   which is narrower than the platform's ±15 dB so a preset can never clip.
 * - Presets are plain data, so they are testable and cannot drift.
 */
data class EqualizerBand(val centerHz: Int, val gainDb: Int)

data class EqualizerPreset(val name: String, val gainsDb: List<Int>)

data class EqualizerState(
    val enabled: Boolean = false,
    val presetName: String = PRESET_FLAT,
    val gainsDb: List<Int> = CENTER_FREQUENCIES_HZ.map { 0 },
) {
    companion object {
        const val PRESET_FLAT = "Flat"
        val CENTER_FREQUENCIES_HZ = listOf(60, 230, 910, 3_600, 14_000)
    }
}

object EqualizerModel {

    const val MIN_GAIN_DB = -12
    const val MAX_GAIN_DB = 12

    val CENTER_FREQUENCIES_HZ = EqualizerState.CENTER_FREQUENCIES_HZ

    val PRESETS: List<EqualizerPreset> = listOf(
        EqualizerPreset(EqualizerState.PRESET_FLAT, listOf(0, 0, 0, 0, 0)),
        EqualizerPreset("Bass", listOf(6, 4, 0, 0, -1)),
        EqualizerPreset("Vocal", listOf(-2, 0, 4, 3, 0)),
        EqualizerPreset("Rock", listOf(5, 2, -1, 2, 4)),
        EqualizerPreset("Classical", listOf(3, 2, -1, 2, 3)),
        EqualizerPreset("Podcast", listOf(-4, -1, 5, 4, -2)),
    )

    /** Clamps a user gain into the safe range. */
    fun clampGain(gainDb: Int): Int = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)

    fun preset(name: String): EqualizerPreset = PRESETS.firstOrNull { it.name == name } ?: PRESETS.first()

    fun applyPreset(state: EqualizerState, name: String): EqualizerState {
        val preset = preset(name)
        return state.copy(presetName = preset.name, gainsDb = preset.gainsDb.map(::clampGain))
    }

    /** A manual band change leaves the preset name behind ("Custom"). */
    fun setBandGain(state: EqualizerState, index: Int, gainDb: Int): EqualizerState {
        if (index !in state.gainsDb.indices) return state
        val gains = state.gainsDb.toMutableList()
        gains[index] = clampGain(gainDb)
        return state.copy(presetName = "Custom", gainsDb = gains)
    }

    fun toggle(state: EqualizerState, enabled: Boolean): EqualizerState = state.copy(enabled = enabled)

    /** True when no band is boosted, i.e. the effect is a no-op and can be skipped. */
    fun isFlat(state: EqualizerState): Boolean = state.gainsDb.all { it == 0 }

    /**
     * Maps the five model bands onto the device's own bands, which may be fewer or
     * more numerous and have different centres. Each device band takes the gain of
     * the nearest model band — never the average, which would smear a bass boost
     * into the midrange.
     */
    fun mapToDeviceBands(state: EqualizerState, deviceCenterHz: List<Int>): List<Int> {
        if (deviceCenterHz.isEmpty()) return emptyList()
        return deviceCenterHz.map { deviceHz ->
            val nearestIndex = CENTER_FREQUENCIES_HZ.indices.minByOrNull { index ->
                kotlin.math.abs(CENTER_FREQUENCIES_HZ[index] - deviceHz)
            } ?: 0
            clampGain(state.gainsDb.getOrElse(nearestIndex) { 0 })
        }
    }
}
