package com.neccit.ic705remote.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.neccit.ic705remote.settings.AppSettings
import com.neccit.ic705remote.settings.AppTheme
import com.neccit.ic705remote.settings.Palette

/** Colours a palette is built from. [darkText] is the main text colour on dark backgrounds. */
private class Tones(val darkAccent: Color, val darkBase: Color, val darkText: Color, val lightAccent: Color)

private val Palette.tones: Tones
    get() = when (this) {
        Palette.GREEN, Palette.WALLPAPER -> Tones(Color(0xFF00FF41), Color(0xFF050505), Color(0xFFCCFFCC), Color(0xFF006D2C))
        Palette.HACKER -> Tones(Color(0xFF00FF66), Color.Black, Color(0xFF39FF7A), Color(0xFF006D2C))
        Palette.GRAPHITE -> Tones(Color(0xFFD6D6D6), Color.Black, Color(0xFFEDEDED), Color(0xFF3A3A3A))
        Palette.ICOM -> Tones(Color(0xFF4DA3FF), Color(0xFF04060A), Color(0xFFF2F6FF), Color(0xFF0B57A8))
        Palette.AMBER -> Tones(Color(0xFFFFB000), Color(0xFF0A0600), Color(0xFFFFE0A3), Color(0xFF8A5000))
        Palette.CYBER -> Tones(Color(0xFFFF3DCB), Color(0xFF0B0616), Color(0xFFBFF6FF), Color(0xFF9C1F7D))
        Palette.NIGHT_RED -> Tones(Color(0xFFE0261C), Color.Black, Color(0xFFD9544B), Color(0xFF9C1C14))
    }

private fun Tones.darkScheme(): ColorScheme {
    fun tint(amount: Float) = lerp(darkBase, darkAccent, amount)
    val dimText = lerp(darkText, darkBase, 0.28f)
    return darkColorScheme(
        primary = darkAccent, onPrimary = lerp(darkAccent, Color.Black, 0.92f),
        primaryContainer = tint(0.24f), onPrimaryContainer = lerp(darkAccent, Color.White, 0.5f),
        secondary = darkAccent, onSecondary = Color.Black,
        secondaryContainer = tint(0.22f), onSecondaryContainer = lerp(darkAccent, darkText, 0.5f),
        tertiary = darkText, onTertiary = Color.Black,
        error = Color(0xFFFF5449), onError = Color.Black,
        errorContainer = Color(0xFF4D0000), onErrorContainer = Color(0xFFFFB3AB),
        background = darkBase, onBackground = darkText,
        surface = darkBase, onSurface = darkText,
        surfaceVariant = tint(0.12f), onSurfaceVariant = dimText,
        surfaceContainerLowest = lerp(darkBase, Color.Black, 0.6f),
        surfaceContainerLow = tint(0.04f), surfaceContainer = tint(0.06f),
        surfaceContainerHigh = tint(0.08f), surfaceContainerHighest = tint(0.10f),
        outline = tint(0.45f), outlineVariant = tint(0.20f),
        inverseSurface = darkText, inverseOnSurface = darkBase, inversePrimary = lightAccent,
    )
}

private fun Tones.lightScheme(): ColorScheme {
    fun tint(amount: Float) = lerp(Color.White, lightAccent, amount)
    val text = lerp(Color.Black, lightAccent, 0.12f)
    return lightColorScheme(
        primary = lightAccent, onPrimary = Color.White,
        primaryContainer = tint(0.25f), onPrimaryContainer = lerp(lightAccent, Color.Black, 0.65f),
        secondary = lightAccent, onSecondary = Color.White,
        secondaryContainer = tint(0.22f), onSecondaryContainer = lerp(lightAccent, Color.Black, 0.6f),
        tertiary = lightAccent,
        background = tint(0.03f), onBackground = text,
        surface = tint(0.03f), onSurface = text,
        surfaceVariant = tint(0.12f), onSurfaceVariant = lerp(text, Color.White, 0.28f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = tint(0.05f), surfaceContainer = tint(0.07f),
        surfaceContainerHigh = tint(0.09f), surfaceContainerHighest = tint(0.11f),
        outline = lerp(text, Color.White, 0.45f), outlineVariant = tint(0.28f),
    )
}

private class Status(
    val good: Color,
    val warning: Color,
    val bad: Color,
    val redOnly: Boolean = false,
    val fill: Color? = null,
)

private val StandardStatus = Status(Color(0xFF43A047), Color(0xFFFF9800), Color(0xFFE53935))

/** Large light grey areas glare on black, so filled buttons are darker than the accent used for text. */
private val GraphiteStatus = with(StandardStatus) { Status(good, warning, bad, fill = Color(0xFF858585)) }
private val HackerStatus = Status(Color(0xFF00FF66), Color(0xFFD4FF00), Color(0xFFFF2040))

/** Reds only: any other colour would spoil night vision, which is the point of the palette. */
private val NightStatus = Status(Color(0xFF8E1A14), Color(0xFFC4261C), Color(0xFFFF3B2F), redOnly = true)

private val LocalStatus = staticCompositionLocalOf { StandardStatus }

/** Good / warning / bad. The meaning is the same in every palette, the shades are not. */
object StatusColors {
    val Good: Color @Composable @ReadOnlyComposable get() = LocalStatus.current.good
    val Warning: Color @Composable @ReadOnlyComposable get() = LocalStatus.current.warning
    val Bad: Color @Composable @ReadOnlyComposable get() = LocalStatus.current.bad

    /** Background of selected buttons and PTT; text on it uses onPrimary. */
    val Fill: Color @Composable @ReadOnlyComposable get() = LocalStatus.current.fill ?: MaterialTheme.colorScheme.primary

    /** The night palette: nothing on screen may be anything but red. */
    val redOnly: Boolean @Composable @ReadOnlyComposable get() = LocalStatus.current.redOnly
}

/** The accent shown next to the palette's name in Settings. */
val Palette.swatch: Color get() = tones.darkAccent

@Composable
fun AppSettings.isDark(): Boolean = palette.alwaysDark || when (theme) {
    AppTheme.SYSTEM -> isSystemInDarkTheme()
    AppTheme.LIGHT -> false
    AppTheme.DARK -> true
}

@Composable
fun Ic705RemoteTheme(dark: Boolean, palette: Palette, content: @Composable () -> Unit) {
    val colors = when {
        palette == Palette.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> palette.tones.darkScheme()
        else -> palette.tones.lightScheme()
    }
    val status = when (palette) {
        Palette.NIGHT_RED -> NightStatus
        Palette.HACKER -> HackerStatus
        Palette.GRAPHITE -> GraphiteStatus
        else -> StandardStatus
    }
    CompositionLocalProvider(LocalStatus provides status) {
        MaterialTheme(
            colorScheme = colors,
            typography = if (palette == Palette.HACKER) TerminalTypography else Typography,
            content = content,
        )
    }
}
