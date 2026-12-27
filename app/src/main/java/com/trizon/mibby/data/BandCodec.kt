package com.trizon.mibby.data

internal const val MIN_EQ_BAND_LEVEL_MB = -1500
internal const val MAX_EQ_BAND_LEVEL_MB = 1500
internal const val MIN_BASS_STRENGTH = 0
internal const val MAX_BASS_STRENGTH = 1000
internal const val MIN_LOUDNESS_GAIN_MB = 0
internal const val MAX_LOUDNESS_GAIN_MB = 1500
internal const val MIN_DYNAMICS_INPUT_GAIN_DB = 0f
internal const val MAX_DYNAMICS_INPUT_GAIN_DB = 12f

internal fun encodeBands(bands: Map<Int, Int>): String =
    bands.entries.sortedBy { it.key }.joinToString(";") { "${it.key}:${it.value}" }

internal fun decodeBands(raw: String): Map<Int, Int> {
    if (raw.isBlank()) return emptyMap()
    return raw.split(";").mapNotNull { part ->
        val pieces = part.split(":")
        if (pieces.size != 2) return@mapNotNull null
        val band = pieces[0].toIntOrNull() ?: return@mapNotNull null
        val level = pieces[1].toIntOrNull() ?: return@mapNotNull null
        band to level.coerceIn(MIN_EQ_BAND_LEVEL_MB, MAX_EQ_BAND_LEVEL_MB)
    }.toMap()
}

internal fun sanitizeDynamicsGainDb(value: Float): Float =
    if (value.isFinite()) value.coerceIn(MIN_DYNAMICS_INPUT_GAIN_DB, MAX_DYNAMICS_INPUT_GAIN_DB) else 0f
