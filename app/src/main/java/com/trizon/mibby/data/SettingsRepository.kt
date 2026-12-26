package com.trizon.mibby.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.mibbyDataStore: DataStore<Preferences> by preferencesDataStore(name = "mibby_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
        val BASS_ENABLED = booleanPreferencesKey("bass_enabled")
        val BASS_STRENGTH = intPreferencesKey("bass_strength")
        val LOUDNESS_ENABLED = booleanPreferencesKey("loudness_enabled")
        val LOUDNESS_GAIN_MB = intPreferencesKey("loudness_gain_mb")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels")
        val DYNAMICS_ENABLED = booleanPreferencesKey("dynamics_enabled")
        val DYNAMICS_INPUT_GAIN_DB = floatPreferencesKey("dynamics_input_gain_db")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
    }

    val settings: Flow<MibbySettings> = context.mibbyDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { it.toSettings() }

    suspend fun update(transform: (MibbySettings) -> MibbySettings) {
        context.mibbyDataStore.edit { preferences ->
            val updated = transform(preferences.toSettings())
            preferences.write(updated)
        }
    }

    private fun Preferences.toSettings(): MibbySettings = MibbySettings(
        masterEnabled = this[Keys.MASTER_ENABLED] ?: false,
        bassEnabled = this[Keys.BASS_ENABLED] ?: false,
        bassStrength = this[Keys.BASS_STRENGTH] ?: 500,
        loudnessEnabled = this[Keys.LOUDNESS_ENABLED] ?: false,
        loudnessGainMb = this[Keys.LOUDNESS_GAIN_MB] ?: 0,
        eqEnabled = this[Keys.EQ_ENABLED] ?: false,
        eqPreset = this[Keys.EQ_PRESET] ?: "FLAT",
        eqBandLevels = decodeBands(this[Keys.EQ_BAND_LEVELS] ?: ""),
        dynamicsEnabled = this[Keys.DYNAMICS_ENABLED] ?: false,
        dynamicsInputGainDb = this[Keys.DYNAMICS_INPUT_GAIN_DB] ?: 0f,
        dynamicColor = this[Keys.DYNAMIC_COLOR] ?: true,
        themeMode = this[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name,
        accentColor = this[Keys.ACCENT_COLOR] ?: AccentColor.WARM.name,
    )

    private fun androidx.datastore.preferences.core.MutablePreferences.write(settings: MibbySettings) {
        this[Keys.MASTER_ENABLED] = settings.masterEnabled
        this[Keys.BASS_ENABLED] = settings.bassEnabled
        this[Keys.BASS_STRENGTH] = settings.bassStrength
        this[Keys.LOUDNESS_ENABLED] = settings.loudnessEnabled
        this[Keys.LOUDNESS_GAIN_MB] = settings.loudnessGainMb
        this[Keys.EQ_ENABLED] = settings.eqEnabled
        this[Keys.EQ_PRESET] = settings.eqPreset
        this[Keys.EQ_BAND_LEVELS] = encodeBands(settings.eqBandLevels)
        this[Keys.DYNAMICS_ENABLED] = settings.dynamicsEnabled
        this[Keys.DYNAMICS_INPUT_GAIN_DB] = settings.dynamicsInputGainDb
        this[Keys.DYNAMIC_COLOR] = settings.dynamicColor
        this[Keys.THEME_MODE] = settings.themeMode
        this[Keys.ACCENT_COLOR] = settings.accentColor
    }

    private fun encodeBands(bands: Map<Int, Int>): String =
        bands.entries.sortedBy { it.key }.joinToString(";") { "${it.key}:${it.value}" }

    private fun decodeBands(raw: String): Map<Int, Int> {
        if (raw.isBlank()) return emptyMap()
        return raw.split(";").mapNotNull { part ->
            val pieces = part.split(":")
            if (pieces.size != 2) return@mapNotNull null
            val band = pieces[0].toIntOrNull() ?: return@mapNotNull null
            val level = pieces[1].toIntOrNull() ?: return@mapNotNull null
            band to level
        }.toMap()
    }
}
