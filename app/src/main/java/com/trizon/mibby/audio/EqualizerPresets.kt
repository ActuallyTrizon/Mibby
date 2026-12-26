package com.trizon.mibby.audio

enum class EqPreset(val label: String) {
    FLAT("Flat"),
    BASS("Bass"),
    VOCAL("Vocal"),
    ROCK("Rock"),
    CUSTOM("Custom");

    companion object {
        fun fromName(name: String): EqPreset =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: FLAT
    }
}

object EqualizerPresets {

    fun gainsMb(preset: EqPreset, centerFreqsHz: List<Int>): List<Int> =
        centerFreqsHz.map { frequencyHz ->
            when (preset) {
                EqPreset.FLAT, EqPreset.CUSTOM -> 0
                EqPreset.BASS -> when {
                    frequencyHz <= 150 -> 700
                    frequencyHz <= 400 -> 400
                    frequencyHz <= 1000 -> 100
                    else -> 0
                }
                EqPreset.VOCAL -> when {
                    frequencyHz < 200 -> -200
                    frequencyHz <= 1000 -> 400
                    frequencyHz <= 4000 -> 500
                    else -> 100
                }
                EqPreset.ROCK -> when {
                    frequencyHz <= 150 -> 500
                    frequencyHz <= 400 -> 200
                    frequencyHz < 1500 -> -100
                    frequencyHz <= 4000 -> 200
                    else -> 400
                }
            }
        }
}
