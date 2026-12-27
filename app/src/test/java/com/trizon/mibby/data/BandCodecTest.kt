package com.trizon.mibby.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BandCodecTest {

    @Test
    fun encodeSortsByBand() {
        val encoded = encodeBands(mapOf(2 to 300, 0 to -100, 1 to 0))
        assertEquals("0:-100;1:0;2:300", encoded)
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val bands = mapOf(0 to -250, 1 to 150, 4 to 600)
        assertEquals(bands, decodeBands(encodeBands(bands)))
    }

    @Test
    fun decodeSkipsMalformedEntries() {
        val decoded = decodeBands("0:100;broken;1:bad;2:200:extra;3:-50")
        assertEquals(mapOf(0 to 100, 3 to -50), decoded)
    }

    @Test
    fun decodeClampsOutOfRangeLevels() {
        val decoded = decodeBands("0:99999;1:-99999")
        assertEquals(MAX_EQ_BAND_LEVEL_MB, decoded[0])
        assertEquals(MIN_EQ_BAND_LEVEL_MB, decoded[1])
    }

    @Test
    fun decodeEmptyInputGivesEmptyMap() {
        assertTrue(decodeBands("").isEmpty())
        assertTrue(decodeBands("   ").isEmpty())
    }

    @Test
    fun dynamicsGainIsSanitized() {
        assertEquals(0f, sanitizeDynamicsGainDb(Float.NaN))
        assertEquals(0f, sanitizeDynamicsGainDb(Float.NEGATIVE_INFINITY))
        assertEquals(MAX_DYNAMICS_INPUT_GAIN_DB, sanitizeDynamicsGainDb(50f))
        assertEquals(MIN_DYNAMICS_INPUT_GAIN_DB, sanitizeDynamicsGainDb(-5f))
        assertEquals(6f, sanitizeDynamicsGainDb(6f))
    }
}
