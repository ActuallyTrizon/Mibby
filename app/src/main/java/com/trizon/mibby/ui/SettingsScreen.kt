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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
        )

        SettingsCard(title = "Appearance") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dynamic Color",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            "Use wallpaper colors (Android 12+)"
                        } else {
                            "Needs Android 12 or newer"
                        },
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
                text = "Theme mode",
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
                        label = { Text(mode.label) },
                    )
                }
            }

            Text(
                text = "Fallback accent",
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
                        label = { Text(accent.label) },
                    )
                }
            }
        }

        SettingsCard(title = "Background persistence") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Battery optimization",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = if (isIgnoringBatteryOptimizations) "Exempt" else "Optimized",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { requestBatteryExemption(context) },
                    enabled = !isIgnoringBatteryOptimizations,
                ) {
                    Text(if (isIgnoringBatteryOptimizations) "Done" else "Exempt")
                }
            }
            Text(
                text = "Mibby shows a small ongoing notification while the audio engine is on.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingsCard(title = "Device info") {
            InfoRow("Name", deviceInfo.name)
            InfoRow("Type", deviceInfo.type)
            InfoRow("ID", deviceInfo.id.toString())
            InfoRow("Channels", deviceInfo.channels.joinToString(" / ").ifEmpty { "—" })
            InfoRow("Encodings", deviceInfo.encodings.joinToString(", ").ifEmpty { "—" })
            InfoRow(
                "Sample rates",
                deviceInfo.sampleRates.joinToString(", ") { "$it Hz" }.ifEmpty { "—" },
            )
        }

        SettingsCard(title = "About") {
            InfoRow("App", "Mibby")
            InfoRow("Version", "0.1.0")
            InfoRow("Package", "com.trizon.mibby")
        }
    }
}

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

private fun requestBatteryExemption(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            // No settings screen is available on this device.
        }
    }
}
