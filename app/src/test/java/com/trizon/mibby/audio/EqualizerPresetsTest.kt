package com.trizon.mibby.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerPresetsTest {

    private val bands = listOf(60, 230, 910, 3600, 14000)

    @Test
    fun flatAndCustomAreSilent() {
        assertTrue(EqualizerPresets.gainsMb(EqPreset.FLAT, bands).all { it == 0 })
        assertTrue(EqualizerPresets.gainsMb(EqPreset.CUSTOM, bands).all { it == 0 })
    }

    @Test
    fun gainsMatchBandCount() {
        EqPreset.entries.forEach { preset ->
            assertEquals(bands.size, EqualizerPresets.gainsMb(preset, bands).size)
        }
    }

    @Test
    fun bassBoostsLowFrequenciesOnly() {
        val gains = EqualizerPresets.gainsMb(EqPreset.BASS, bands)
        assertTrue(gains[0] > 0)
        assertTrue(gains[1] > 0)
        assertEquals(0, gains[4])
    }

    @Test
    fun vocalCutsLowAndBoostsMid() {
        val gains = EqualizerPresets.gainsMb(EqPreset.VOCAL, bands)
        assertTrue(gains[0] < 0)
        assertTrue(gains[2] > 0)
        assertTrue(gains[3] > 0)
    }

    @Test
    fun emptyBandListGivesEmptyGains() {
        assertTrue(EqualizerPresets.gainsMb(EqPreset.ROCK, emptyList()).isEmpty())
    }
}
