package dev.shizugameguard.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val GamingDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = Color(0xFF002429),
    primaryContainer = NeonCyanDim,
    onPrimaryContainer = Color(0xFFB3FAFF),
    secondary = NeonGreen,
    onSecondary = Color(0xFF002914),
    secondaryContainer = NeonGreenDim,
    onSecondaryContainer = Color(0xFFA6FFCA),
    tertiary = NeonMagenta,
    onTertiary = Color(0xFF330018),
    tertiaryContainer = NeonMagentaDim,
    onTertiaryContainer = Color(0xFFFFB8D5),
    error = NeonRed,
    onError = Color(0xFF3B000E),
    errorContainer = Color(0xFF5C0A1E),
    onErrorContainer = Color(0xFFFFCCD5),
    background = NavyDeepBg,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavySurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = NavyOutline
)

@Composable
fun ShizuGameGuardTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = GamingDarkColorScheme,
        typography = AppTypography,
        content = content
    )
}
