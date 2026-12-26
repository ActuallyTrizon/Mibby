package com.trizon.mibby.data

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(name: String): ThemeMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AccentColor(val label: String) {
    WARM("Warm"),
    BLUE("Blue"),
    GREEN("Green"),
    PURPLE("Purple");

    companion object {
        fun fromName(name: String): AccentColor =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: WARM
    }
}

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
    val dynamicColor: Boolean = true,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val accentColor: String = AccentColor.WARM.name,
)
