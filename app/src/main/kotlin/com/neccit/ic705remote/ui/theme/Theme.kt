package com.neccit.ic705remote.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.neccit.ic705remote.settings.AppTheme

// Phosphor-terminal aesthetic: bright green on near-black
private val PhosphorDark = darkColorScheme(
    primary = Color(0xFF00FF41),
    onPrimary = Color(0xFF001A08),
    primaryContainer = Color(0xFF003312),
    onPrimaryContainer = Color(0xFF80FFA1),
    secondary = Color(0xFF33FF88),
    onSecondary = Color(0xFF001A0D),
    secondaryContainer = Color(0xFF00401F),
    onSecondaryContainer = Color(0xFF80FFBB),
    tertiary = Color(0xFF00E5FF),
    onTertiary = Color(0xFF001A1F),
    error = Color(0xFFFF5449),
    onError = Color(0xFF1A0000),
    errorContainer = Color(0xFF4D0000),
    onErrorContainer = Color(0xFFFFB3AB),
    background = Color(0xFF050505),
    onBackground = Color(0xFFCCFFCC),
    surface = Color(0xFF050505),
    onSurface = Color(0xFFCCFFCC),
    surfaceVariant = Color(0xFF16241A),
    onSurfaceVariant = Color(0xFF99CC99),
    // The container roles default to Material's purple-grey, so they need explicit greens too.
    surfaceContainerLowest = Color(0xFF020302),
    surfaceContainerLow = Color(0xFF0A110C),
    surfaceContainer = Color(0xFF0D1610),
    surfaceContainerHigh = Color(0xFF122017),
    surfaceContainerHighest = Color(0xFF17281D),
    outline = Color(0xFF4A854F),
    outlineVariant = Color(0xFF1F3D24),
    inverseSurface = Color(0xFFCCFFCC),
    inverseOnSurface = Color(0xFF001A08),
    inversePrimary = Color(0xFF006D1F),
)

private val PhosphorLight = lightColorScheme(
    primary = Color(0xFF006D2C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB5F2C0),
    onPrimaryContainer = Color(0xFF00210A),
    secondary = Color(0xFF3B6847),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFBDEFC8),
    onSecondaryContainer = Color(0xFF00210D),
    tertiary = Color(0xFF00677A),
    background = Color(0xFFF6FBF4),
    onBackground = Color(0xFF171D18),
    surface = Color(0xFFF6FBF4),
    onSurface = Color(0xFF171D18),
    surfaceVariant = Color(0xFFDCE5DB),
    onSurfaceVariant = Color(0xFF414942),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F5EE),
    surfaceContainer = Color(0xFFEAF0E8),
    surfaceContainerHigh = Color(0xFFE4EAE2),
    surfaceContainerHighest = Color(0xFFDEE4DC),
    outline = Color(0xFF717971),
    outlineVariant = Color(0xFFC0C9BF),
)

/** Status colours that keep their meaning in every theme. */
object StatusColors {
    val Good = Color(0xFF43A047)
    val Warning = Color(0xFFFF9800)
    val Bad = Color(0xFFE53935)
}

@Composable
fun AppTheme.isDark(): Boolean = when (this) {
    AppTheme.SYSTEM -> isSystemInDarkTheme()
    AppTheme.LIGHT -> false
    AppTheme.DARK -> true
}

@Composable
fun Ic705RemoteTheme(dark: Boolean, dynamicColor: Boolean, content: @Composable () -> Unit) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> PhosphorDark
        else -> PhosphorLight
    }
    MaterialTheme(colorScheme = colors, typography = Typography, content = content)
}
