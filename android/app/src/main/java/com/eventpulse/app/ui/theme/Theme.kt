package com.eventpulse.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val LocalDarkTheme = staticCompositionLocalOf { false }

private val DarkColorScheme = darkColorScheme(
    primary = Indigo400,
    onPrimary = Color(0xFF091326),
    primaryContainer = Indigo900,
    onPrimaryContainer = Indigo100,
    secondary = Cyan400,
    onSecondary = MidnightBg,
    secondaryContainer = Slate800,
    onSecondaryContainer = Cyan100,
    tertiary = Pink400,
    onTertiary = MidnightBg,
    tertiaryContainer = Slate800,
    onTertiaryContainer = Slate200,
    background = MidnightBg,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate400,
    surfaceContainerLowest = Color(0xFF0A0C10),
    surfaceContainerLow = Color(0xFF12151C),
    surfaceContainer = Slate900,
    surfaceContainerHigh = Color(0xFF1C2028),
    surfaceContainerHighest = Slate800,
    outline = Slate700,
    outlineVariant = Color(0xFF232732),
    scrim = Color(0xCC000000),
    error = UrgencyCriticalDark,
    onError = Color(0xFF1F0A0A),
    errorContainer = CriticalContainerDark,
    onErrorContainer = CriticalContentDark
)

private val LightColorScheme = lightColorScheme(
    primary = Indigo500,
    onPrimary = Color.White,
    primaryContainer = Indigo100,
    onPrimaryContainer = Indigo900,
    secondary = Cyan500,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = Color(0xFF1F2937),
    tertiary = Pink500,
    onTertiary = Color.White,
    tertiaryContainer = LightSurfaceVariant,
    onTertiaryContainer = Color(0xFF1F2937),
    background = LightBg,
    onBackground = Color(0xFF111827),
    surface = LightSurface,
    onSurface = Color(0xFF111827),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Slate600,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFB),
    surfaceContainer = LightSurface,
    surfaceContainerHigh = Color(0xFFF1F3F7),
    surfaceContainerHighest = LightSurfaceVariant,
    outline = Slate200,
    outlineVariant = Color(0xFFECEEF3),
    scrim = Color(0x80000000),
    error = UrgencyCritical,
    onError = Color.White,
    errorContainer = CriticalContainerLight,
    onErrorContainer = CriticalContentLight
)

@Composable
fun EventPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
