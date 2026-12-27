package com.trizon.mibby.data

import com.trizon.mibby.audio.EqPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsEnumsTest {

    @Test
    fun themeModeParsesCaseInsensitive() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromName("dark"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromName("LIGHT"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("system"))
    }

    @Test
    fun themeModeFallsBackToSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("unknown"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(""))
    }

    @Test
    fun accentColorParsesCaseInsensitive() {
        assertEquals(AccentColor.BLUE, AccentColor.fromName("blue"))
        assertEquals(AccentColor.PURPLE, AccentColor.fromName("PURPLE"))
    }

    @Test
    fun accentColorFallsBackToWarm() {
        assertEquals(AccentColor.WARM, AccentColor.fromName("neon"))
    }

    @Test
    fun eqPresetFallsBackToFlat() {
        assertEquals(EqPreset.ROCK, EqPreset.fromName("rock"))
        assertEquals(EqPreset.FLAT, EqPreset.fromName("missing"))
    }
}
