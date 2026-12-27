package com.trizon.mibby.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.trizon.mibby.R
import com.trizon.mibby.audio.AudioOutputInfo
import com.trizon.mibby.data.AccentColor
import com.trizon.mibby.data.MibbySettings
import com.trizon.mibby.data.ThemeMode

@Composable
fun SettingsScreen(
    settings: MibbySettings,
    deviceInfo: AudioOutputInfo,
    onUpdateSettings: ((MibbySettings) -> MibbySettings) -> Unit,
) {
    val context = LocalContext.current
    var isIgnoringBatteryOptimizations by remember { mutableStateOf(false) }

    LifecycleResumeEffect(context) {
        isIgnoringBatteryOptimizations = checkBatteryExemption(context)
        onPauseOrDispose { }
    }

    val versionName = remember(context) {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: context.getString(R.string.settings_version_unknown)
        } catch (_: Exception) {
            context.getString(R.string.settings_version_unknown)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
        )

        SettingsCard(title = stringResource(R.string.settings_appearance)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_dynamic_color),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                R.string.settings_dynamic_color_on
                            } else {
                                R.string.settings_dynamic_color_off
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.dynamicColor,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(dynamicColor = checked) }
                    },
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text(
                text = stringResource(R.string.settings_theme_mode),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = ThemeMode.fromName(settings.themeMode) == mode,
                        onClick = { onUpdateSettings { it.copy(themeMode = mode.name) } },
                        label = { Text(themeLabel(mode)) },
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_accent),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val dynamicAvailable = settings.dynamicColor &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                AccentColor.entries.forEach { accent ->
                    FilterChip(
                        selected = AccentColor.fromName(settings.accentColor) == accent,
                        enabled = !dynamicAvailable,
                        onClick = { onUpdateSettings { it.copy(accentColor = accent.name) } },
                        label = { Text(accentLabel(accent)) },
                    )
                }
            }
        }

        SettingsCard(title = stringResource(R.string.settings_background)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_battery_optimization),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(
                            if (isIgnoringBatteryOptimizations) {
                                R.string.settings_exempt
                            } else {
                                R.string.settings_optimized
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { openBatteryOptimizationSettings(context) },
                    enabled = !isIgnoringBatteryOptimizations,
                ) {
                    Text(
                        stringResource(
                            if (isIgnoringBatteryOptimizations) {
                                R.string.settings_done
                            } else {
                                R.string.settings_exempt_action
                            }
                        )
                    )
                }
            }
            Text(
                text = stringResource(R.string.settings_notification_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val empty = stringResource(R.string.home_value_empty)
        SettingsCard(title = stringResource(R.string.settings_device_info)) {
            InfoRow(stringResource(R.string.settings_name), deviceInfo.name)
            InfoRow(stringResource(R.string.settings_type), deviceInfo.type)
            InfoRow(stringResource(R.string.settings_id), deviceInfo.id.toString())
            InfoRow(
                stringResource(R.string.settings_channels),
                deviceInfo.channels.joinToString(" / ").ifEmpty { empty },
            )
            InfoRow(
                stringResource(R.string.settings_encodings),
                deviceInfo.encodings.joinToString(", ").ifEmpty { empty },
            )
            InfoRow(
                stringResource(R.string.settings_sample_rates),
                deviceInfo.sampleRates.joinToString(", ") { "$it Hz" }.ifEmpty { empty },
            )
        }

        SettingsCard(title = stringResource(R.string.settings_about)) {
            InfoRow(stringResource(R.string.settings_app), stringResource(R.string.app_name))
            InfoRow(stringResource(R.string.settings_version), versionName)
            InfoRow(stringResource(R.string.settings_package), context.packageName)
        }
    }
}

@Composable
private fun themeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
)

@Composable
private fun accentLabel(accent: AccentColor): String = stringResource(
    when (accent) {
        AccentColor.WARM -> R.string.accent_warm
        AccentColor.BLUE -> R.string.accent_blue
        AccentColor.GREEN -> R.string.accent_green
        AccentColor.PURPLE -> R.string.accent_purple
    }
)

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            content()
        }
    }
}

private fun checkBatteryExemption(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return false
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

private fun openBatteryOptimizationSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (_: Exception) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                )
            )
        } catch (_: Exception) {
            // No settings screen is available on this device.
        }
    }
}
