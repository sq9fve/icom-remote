package com.neccit.ic705remote.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.neccit.ic705remote.R

/** Close to the squared, rounded digits on the IC-705's own display. SIL Open Font License. */
@OptIn(ExperimentalTextApi::class)
val FrequencyFont = FontFamily(
    Font(R.font.oxanium, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
)

val Typography = Typography(
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 36.sp),
)

/** Everything in monospace, like a terminal. */
val TerminalTypography: Typography = with(Typography) {
    fun TextStyle.mono() = copy(fontFamily = FontFamily.Monospace, letterSpacing = 0.sp)
    Typography(
        displayLarge.mono(), displayMedium.mono(), displaySmall.mono(),
        headlineLarge.mono(), headlineMedium.mono(), headlineSmall.mono(),
        titleLarge.mono(), titleMedium.mono(), titleSmall.mono(),
        bodyLarge.mono(), bodyMedium.mono(), bodySmall.mono(),
        labelLarge.mono(), labelMedium.mono(), labelSmall.mono(),
    )
}
