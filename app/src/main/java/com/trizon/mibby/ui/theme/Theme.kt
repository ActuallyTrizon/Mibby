package com.trizon.mibby.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.trizon.mibby.data.AccentColor
import com.trizon.mibby.data.ThemeMode

@Composable
fun MibbyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    accentColor: AccentColor = AccentColor.WARM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        dark -> darkScheme(accentColor)
        else -> lightScheme(accentColor)
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

private fun lightScheme(accent: AccentColor): ColorScheme {
    val primary = when (accent) {
        AccentColor.WARM -> Color(0xFF8A4F1E)
        AccentColor.BLUE -> Color(0xFF2A5FA8)
        AccentColor.GREEN -> Color(0xFF2E6B4F)
        AccentColor.PURPLE -> Color(0xFF6250A8)
    }
    val primaryContainer = when (accent) {
        AccentColor.WARM -> Color(0xFFFFDCC6)
        AccentColor.BLUE -> Color(0xFFD5E3FF)
        AccentColor.GREEN -> Color(0xFFB4F1D1)
        AccentColor.PURPLE -> Color(0xFFE6DEFF)
    }
    val onPrimaryContainer = when (accent) {
        AccentColor.WARM -> Color(0xFF301400)
        AccentColor.BLUE -> Color(0xFF001B3D)
        AccentColor.GREEN -> Color(0xFF002114)
        AccentColor.PURPLE -> Color(0xFF1D0F52)
    }
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = Color(0xFF6E5B4F),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFF8DDCC),
        onSecondaryContainer = Color(0xFF28180E),
        tertiary = Color(0xFF6B5D2F),
        onTertiary = Color.White,
        background = Color(0xFFFFF8F5),
        onBackground = Color(0xFF221A15),
        surface = Color(0xFFFFF8F5),
        onSurface = Color(0xFF221A15),
        surfaceVariant = Color(0xFFF1DFD5),
        onSurfaceVariant = Color(0xFF52443B),
        outline = Color(0xFF85746A),
    )
}

private fun darkScheme(accent: AccentColor): ColorScheme {
    val primary = when (accent) {
        AccentColor.WARM -> Color(0xFFFFB68C)
        AccentColor.BLUE -> Color(0xFFA8C8FF)
        AccentColor.GREEN -> Color(0xFF98D5B6)
        AccentColor.PURPLE -> Color(0xFFCBBEFF)
    }
    val onPrimary = when (accent) {
        AccentColor.WARM -> Color(0xFF4E2600)
        AccentColor.BLUE -> Color(0xFF003064)
        AccentColor.GREEN -> Color(0xFF003825)
        AccentColor.PURPLE -> Color(0xFF32217A)
    }
    val primaryContainer = when (accent) {
        AccentColor.WARM -> Color(0xFF6E3A00)
        AccentColor.BLUE -> Color(0xFF124680)
        AccentColor.GREEN -> Color(0xFF14513A)
        AccentColor.PURPLE -> Color(0xFF4A3A91)
    }
    val onPrimaryContainer = when (accent) {
        AccentColor.WARM -> Color(0xFFFFDCC6)
        AccentColor.BLUE -> Color(0xFFD5E3FF)
        AccentColor.GREEN -> Color(0xFFB4F1D1)
        AccentColor.PURPLE -> Color(0xFFE6DEFF)
    }
    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = Color(0xFFE0BFA8),
        onSecondary = Color(0xFF402C20),
        secondaryContainer = Color(0xFF584234),
        onSecondaryContainer = Color(0xFFFFDCC6),
        tertiary = Color(0xFFD8C58A),
        onTertiary = Color(0xFF3A3000),
        background = Color(0xFF17130F),
        onBackground = Color(0xFFEFE0D8),
        surface = Color(0xFF17130F),
        onSurface = Color(0xFFEFE0D8),
        surfaceVariant = Color(0xFF2A211B),
        onSurfaceVariant = Color(0xFFD8C2B8),
        outline = Color(0xFFA08D83),
    )
}
