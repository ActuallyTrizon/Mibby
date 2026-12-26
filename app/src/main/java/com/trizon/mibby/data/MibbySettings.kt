package com.trizon.mibby.data

data class MibbySettings(
    val masterEnabled: Boolean = false,
    val bassEnabled: Boolean = false,
    val bassStrength: Int = 500,
    val loudnessEnabled: Boolean = false,
    val loudnessGainMb: Int = 0,
    val eqEnabled: Boolean = false,
    val eqPreset: String = "FLAT",
    val eqBandLevels: Map<Int, Int> = emptyMap(),
    val dynamicsEnabled: Boolean = false,
    val dynamicsInputGainDb: Float = 0f,
)
