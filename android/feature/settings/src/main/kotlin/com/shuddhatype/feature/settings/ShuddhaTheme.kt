package com.shuddhatype.feature.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

// Brand colours follow the keyboard: the blue and crimson of the Nepali flag on warm neutrals.
private val LightColors = lightColorScheme(
    primary = Color(0xFF003893),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDAE2FF),
    onPrimaryContainer = Color(0xFF001847),
    secondary = Color(0xFFC8232B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDAD7),
    onSecondaryContainer = Color(0xFF410006),
    tertiary = Color(0xFF6B5E2F),
    onTertiary = Color(0xFFFFFFFF),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFFBF9F6),
    onBackground = Color(0xFF1C1B1A),
    surface = Color(0xFFFBF9F6),
    onSurface = Color(0xFF1C1B1A),
    surfaceVariant = Color(0xFFE9E5DF),
    onSurfaceVariant = Color(0xFF4A4642),
    outline = Color(0xFF7A746E),
    outlineVariant = Color(0xFFD3CEC7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F3EF),
    surfaceContainer = Color(0xFFF0EDE8),
    surfaceContainerHigh = Color(0xFFEAE7E2),
    surfaceContainerHighest = Color(0xFFE4E1DC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB1C5FF),
    onPrimary = Color(0xFF002C71),
    primaryContainer = Color(0xFF00419E),
    onPrimaryContainer = Color(0xFFDAE2FF),
    secondary = Color(0xFFFFB3AE),
    onSecondary = Color(0xFF68000F),
    secondaryContainer = Color(0xFF930019),
    onSecondaryContainer = Color(0xFFFFDAD7),
    tertiary = Color(0xFFD7C68D),
    onTertiary = Color(0xFF3A3005),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    background = Color(0xFF121212),
    onBackground = Color(0xFFF2EFEA),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFF2EFEA),
    surfaceVariant = Color(0xFF2B2B2E),
    onSurfaceVariant = Color(0xFFCAC5BF),
    outline = Color(0xFF948F89),
    outlineVariant = Color(0xFF3A3A3D),
    surfaceContainerLowest = Color(0xFF0D0D0D),
    surfaceContainerLow = Color(0xFF1A1A1B),
    surfaceContainer = Color(0xFF1E1E20),
    surfaceContainerHigh = Color(0xFF29292B),
    surfaceContainerHighest = Color(0xFF343436),
)

/**
 * Devanagari stacks marks above and below the letters (ि ँ ु ृ), so every text style gets a
 * roomier line than the Latin-tuned defaults. Without it, large titles clip their vowel signs.
 */
private fun TextStyle.roomy(factor: Float): TextStyle = copy(lineHeight = fontSize * factor)

private val ShuddhaTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.roomy(1.4f),
        headlineSmall = base.headlineSmall.roomy(1.4f),
        titleLarge = base.titleLarge.roomy(1.4f),
        titleMedium = base.titleMedium.roomy(1.5f),
        titleSmall = base.titleSmall.roomy(1.5f),
        bodyLarge = base.bodyLarge.roomy(1.55f),
        bodyMedium = base.bodyMedium.roomy(1.55f),
        bodySmall = base.bodySmall.roomy(1.55f),
        labelLarge = base.labelLarge.roomy(1.5f),
        labelMedium = base.labelMedium.roomy(1.5f),
    )
}

/** The look shared by the settings screens and the app's set-up screens. Follows the phone's light or dark mode. */
@Composable
fun ShuddhaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = ShuddhaTypography,
        content = content,
    )
}
