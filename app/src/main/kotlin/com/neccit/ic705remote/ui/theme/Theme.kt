package com.neccit.ic705remote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Phosphor-terminal aesthetic: bright green on near-black
private val HackScheme = darkColorScheme(
    primary            = Color(0xFF00FF41),
    onPrimary          = Color(0xFF001A08),
    primaryContainer   = Color(0xFF003312),
    onPrimaryContainer = Color(0xFF80FFA1),
    secondary          = Color(0xFF33FF88),
    onSecondary        = Color(0xFF001A0D),
    secondaryContainer = Color(0xFF00331A),
    onSecondaryContainer = Color(0xFF80FFBB),
    tertiary           = Color(0xFF00E5FF),
    onTertiary         = Color(0xFF001A1F),
    error              = Color(0xFFFF3333),
    onError            = Color(0xFF1A0000),
    errorContainer     = Color(0xFF4D0000),
    onErrorContainer   = Color(0xFFFF9999),
    background         = Color(0xFF050505),
    onBackground       = Color(0xFFCCFFCC),
    surface            = Color(0xFF0A0A0A),
    onSurface          = Color(0xFFCCFFCC),
    surfaceVariant     = Color(0xFF0F1A0F),
    onSurfaceVariant   = Color(0xFF99CC99),
    outline            = Color(0xFF336633),
    outlineVariant     = Color(0xFF1A331A),
    inverseSurface     = Color(0xFF00FF41),
    inverseOnSurface   = Color(0xFF001A08),
    inversePrimary     = Color(0xFF003312),
)

enum class AppTheme { SYSTEM, DARK, LIGHT }

@Composable
fun Ic705RemoteTheme(
    theme: AppTheme = AppTheme.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = HackScheme, typography = Typography, content = content)
}
