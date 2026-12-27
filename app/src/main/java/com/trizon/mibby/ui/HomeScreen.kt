package com.trizon.mibby.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.trizon.mibby.R
import com.trizon.mibby.audio.AudioEffectManager
import com.trizon.mibby.audio.AudioOutputInfo
import com.trizon.mibby.audio.EngineState
import com.trizon.mibby.audio.EqInfo
import com.trizon.mibby.audio.EqPreset
import com.trizon.mibby.audio.EqualizerPresets
import com.trizon.mibby.data.MibbySettings
import java.util.Locale

@Composable
fun HomeScreen(
    settings: MibbySettings,
    engineState: EngineState,
    deviceInfo: AudioOutputInfo,
    eqInfo: EqInfo?,
    onUpdateSettings: ((MibbySettings) -> MibbySettings) -> Unit,
    onStartEngine: () -> Unit,
    onStopEngine: () -> Unit,
) {
    val context = LocalContext.current
    var notificationsGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsGranted = granted }

    LifecycleResumeEffect(context) {
        notificationsGranted = hasNotificationPermission(context)
        onPauseOrDispose { }
    }

    val onMasterChange: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            onStartEngine()
        } else {
            onStopEngine()
        }
    }

    val unavailable = engineState.unavailableReasons
    val bassAvailable = AudioEffectManager.EFFECT_BASS !in unavailable
    val eqAvailable = AudioEffectManager.EFFECT_EQUALIZER !in unavailable
    val dynamicsAvailable = AudioEffectManager.EFFECT_DYNAMICS !in unavailable
    val loudnessAvailable = AudioEffectManager.EFFECT_LOUDNESS !in unavailable
    val errors = engineState.effectErrors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(
                    if (engineState.running) R.string.home_subtitle_on else R.string.home_subtitle_off,
                    deviceInfo.name,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        DeviceStatusCard(deviceInfo = deviceInfo, running = engineState.running)

        MasterCard(
            running = engineState.running,
            onMasterChange = onMasterChange,
        )

        if (engineState.running &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationsGranted
        ) {
            Text(
                text = stringResource(R.string.home_notifications_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = stringResource(R.string.home_enhancers),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = settings.bassEnabled && bassAvailable,
                enabled = bassAvailable,
                onClick = { onUpdateSettings { it.copy(bassEnabled = !it.bassEnabled) } },
                label = { Text(stringResource(R.string.enhancer_bass)) },
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = settings.eqEnabled && eqAvailable,
                enabled = eqAvailable,
                onClick = { onUpdateSettings { it.copy(eqEnabled = !it.eqEnabled) } },
                label = { Text(stringResource(R.string.enhancer_equalizer)) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = settings.dynamicsEnabled && dynamicsAvailable,
                enabled = dynamicsAvailable,
                onClick = { onUpdateSettings { it.copy(dynamicsEnabled = !it.dynamicsEnabled) } },
                label = { Text(stringResource(R.string.enhancer_dynamics)) },
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = settings.loudnessEnabled && loudnessAvailable,
                enabled = loudnessAvailable,
                onClick = { onUpdateSettings { it.copy(loudnessEnabled = !it.loudnessEnabled) } },
                label = { Text(stringResource(R.string.enhancer_loudness)) },
                modifier = Modifier.weight(1f),
            )
        }

        if (unavailable.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.home_unavailable,
                    unavailable.keys.joinToString(", "),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (engineState.error != null) {
            Text(
                text = stringResource(R.string.home_audio_error, engineState.error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        ControlSlider(
            label = stringResource(R.string.slider_bass_strength),
            value = settings.bassStrength.toFloat(),
            valueRange = 0f..1000f,
            enabled = settings.bassEnabled && bassAvailable,
            formatValue = { value -> "${(value / 10).toInt()}%" },
            onValueChangeFinished = { value ->
                onUpdateSettings { it.copy(bassStrength = value.toInt()) }
            },
        )
        errors[AudioEffectManager.EFFECT_BASS]?.let { message ->
            EffectError(stringResource(R.string.error_bass, message))
        }

        ControlSlider(
            label = stringResource(R.string.slider_loudness_gain),
            value = settings.loudnessGainMb.toFloat(),
            valueRange = 0f..1500f,
            enabled = settings.loudnessEnabled && loudnessAvailable,
            formatValue = { value -> formatMb(value.toInt()) },
            onValueChangeFinished = { value ->
                onUpdateSettings { it.copy(loudnessGainMb = value.toInt()) }
            },
        )
        errors[AudioEffectManager.EFFECT_LOUDNESS]?.let { message ->
            EffectError(stringResource(R.string.error_loudness, message))
        }

        ControlSlider(
            label = stringResource(R.string.slider_dynamics_gain),
            value = settings.dynamicsInputGainDb,
            valueRange = 0f..12f,
            enabled = settings.dynamicsEnabled && dynamicsAvailable,
            formatValue = { value -> formatDb(value) },
            onValueChangeFinished = { value ->
                onUpdateSettings { it.copy(dynamicsInputGainDb = value) }
            },
            steps = 11,
        )
        errors[AudioEffectManager.EFFECT_DYNAMICS]?.let { message ->
            EffectError(stringResource(R.string.error_dynamics, message))
        }

        EqualizerControls(
            settings = settings,
            eqInfo = eqInfo,
            available = eqAvailable,
            error = errors[AudioEffectManager.EFFECT_EQUALIZER],
            onUpdateSettings = onUpdateSettings,
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun EffectError(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun DeviceStatusCard(deviceInfo: AudioOutputInfo, running: Boolean) {
    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deviceInfo.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = deviceInfo.type,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (running) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (running) R.string.home_status_running else R.string.home_status_off
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            val empty = stringResource(R.string.home_value_empty)
            InfoRow(
                label = stringResource(R.string.home_sample_rates),
                value = deviceInfo.sampleRates
                    .joinToString(", ") { "$it Hz" }
                    .ifEmpty { empty },
            )
            InfoRow(
                label = stringResource(R.string.home_encoding),
                value = deviceInfo.encodings.joinToString(", ").ifEmpty { empty },
            )
            InfoRow(
                label = stringResource(R.string.home_channels),
                value = deviceInfo.channels.joinToString(" / ").ifEmpty { empty },
            )
        }
    }
}

@Composable
private fun MasterCard(running: Boolean, onMasterChange: (Boolean) -> Unit) {
    ElevatedCard(
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_engine_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(
                        if (running) R.string.home_engine_on else R.string.home_engine_off
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = running,
                onCheckedChange = onMasterChange,
            )
        }
    }
}

@Composable
private fun EqualizerControls(
    settings: MibbySettings,
    eqInfo: EqInfo?,
    available: Boolean,
    error: String?,
    onUpdateSettings: ((MibbySettings) -> MibbySettings) -> Unit,
) {
    val enabled = settings.eqEnabled && available
    val freqs = eqInfo?.centerFreqsHz.orEmpty()
    val preset = EqPreset.fromName(settings.eqPreset)

    Text(
        text = stringResource(R.string.equalizer_title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!available) {
        Text(
            text = stringResource(R.string.eq_not_available),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .alpha(if (enabled) 1f else 0.5f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { option ->
            FilterChip(
                selected = preset == option,
                enabled = enabled,
                onClick = {
                    onUpdateSettings {
                        it.copy(eqPreset = option.name, eqBandLevels = emptyMap())
                    }
                },
                label = { Text(presetLabel(option)) },
            )
        }
    }

    if (!enabled) {
        Text(
            text = stringResource(R.string.eq_turn_on),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    if (freqs.isEmpty()) {
        Text(
            text = stringResource(R.string.eq_bands_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    error?.let { message ->
        EffectError(stringResource(R.string.error_equalizer, message))
    }

    val gainsMb = if (settings.eqBandLevels.isNotEmpty()) {
        freqs.indices.map { band -> settings.eqBandLevels[band] ?: 0 }
    } else {
        EqualizerPresets.gainsMb(preset, freqs)
    }
    val minDb = (eqInfo?.minLevelMb ?: -1500) / 100f
    val maxDb = (eqInfo?.maxLevelMb ?: 1500) / 100f
    val range = if (minDb < maxDb) minDb..maxDb else -15f..15f

    freqs.forEachIndexed { index, frequencyHz ->
        val gainMb = gainsMb.getOrElse(index) { 0 }
        key(frequencyHz) {
            ControlSlider(
                label = formatFrequency(frequencyHz),
                value = (gainMb / 100f).coerceIn(range.start, range.endInclusive),
                valueRange = range,
                enabled = enabled,
                formatValue = { value -> formatMb((value * 100f).toInt()) },
                onValueChangeFinished = { newDb ->
                    onUpdateSettings { current ->
                        val bandLevels = if (current.eqBandLevels.isNotEmpty()) {
                            current.eqBandLevels.toMutableMap()
                        } else {
                            EqualizerPresets.gainsMb(
                                EqPreset.fromName(current.eqPreset),
                                freqs,
                            )
                                .mapIndexed { band, level -> band to level }
                                .toMap()
                                .toMutableMap()
                        }
                        bandLevels[index] = (newDb * 100f).toInt()
                        current.copy(
                            eqBandLevels = bandLevels,
                            eqPreset = EqPreset.CUSTOM.name,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun presetLabel(preset: EqPreset): String = stringResource(
    when (preset) {
        EqPreset.FLAT -> R.string.preset_flat
        EqPreset.BASS -> R.string.preset_bass
        EqPreset.VOCAL -> R.string.preset_vocal
        EqPreset.ROCK -> R.string.preset_rock
        EqPreset.CUSTOM -> R.string.preset_custom
    }
)

private fun formatMb(millibels: Int): String =
    String.format(Locale.US, "%.1f dB", millibels / 100f)

private fun formatDb(decibels: Float): String =
    String.format(Locale.US, "%.1f dB", decibels)

private fun formatFrequency(frequencyHz: Int): String =
    if (frequencyHz >= 1000) {
        String.format(Locale.US, "%.1f kHz", frequencyHz / 1000f)
    } else {
        "$frequencyHz Hz"
    }

private fun hasNotificationPermission(context: android.content.Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
