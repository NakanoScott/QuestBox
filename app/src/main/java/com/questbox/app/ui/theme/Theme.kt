package com.questbox.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.questbox.app.domain.ThemeMode

@Immutable
data class QuestBoxExtraColors(
    val canvas: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val cardBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentBlue: Color,
    val successGreen: Color,
    val warningOrange: Color,
    val dangerRed: Color
)

private val DarkQuestBoxColors = QuestBoxExtraColors(
    canvas = DarkCanvas,
    cardSurface = DarkCardSurface,
    elevatedSurface = DarkElevatedSurface,
    cardBorder = DarkCardBorder,
    divider = DarkDivider,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    accentBlue = DarkAccentBlue,
    successGreen = DarkSuccessGreen,
    warningOrange = DarkWarningOrange,
    dangerRed = DarkDangerRed
)

private val LightQuestBoxColors = QuestBoxExtraColors(
    canvas = LightCanvas,
    cardSurface = LightCardSurface,
    elevatedSurface = LightElevatedSurface,
    cardBorder = LightCardBorder,
    divider = LightDivider,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    accentBlue = LightAccentBlue,
    successGreen = LightSuccessGreen,
    warningOrange = LightWarningOrange,
    dangerRed = LightDangerRed
)

val LocalQuestBoxColors = staticCompositionLocalOf { DarkQuestBoxColors }

private val DarkMaterialColorScheme = darkColorScheme(
    primary = DarkAccentBlue,
    onPrimary = Color.White,
    primaryContainer = DarkAccentBlue.copy(alpha = 0.16f),
    onPrimaryContainer = DarkAccentBlue,
    secondary = DarkElevatedSurface,
    onSecondary = DarkTextPrimary,
    secondaryContainer = DarkElevatedSurface,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkSuccessGreen,
    onTertiary = Color.White,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkCardSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevatedSurface,
    onSurfaceVariant = DarkTextSecondary,
    surfaceTint = Color.Transparent,
    outline = DarkCardBorder,
    outlineVariant = DarkDivider,
    error = DarkDangerRed,
    onError = Color.White,
    errorContainer = DarkDangerRed.copy(alpha = 0.16f),
    onErrorContainer = DarkDangerRed
)

private val LightMaterialColorScheme = lightColorScheme(
    primary = LightAccentBlue,
    onPrimary = Color.White,
    primaryContainer = LightAccentBlue.copy(alpha = 0.14f),
    onPrimaryContainer = LightAccentBlue,
    secondary = LightElevatedSurface,
    onSecondary = LightTextPrimary,
    secondaryContainer = LightElevatedSurface,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightSuccessGreen,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightCardSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevatedSurface,
    onSurfaceVariant = LightTextSecondary,
    surfaceTint = Color.Transparent,
    outline = LightCardBorder,
    outlineVariant = LightDivider,
    error = LightDangerRed,
    onError = Color.White,
    errorContainer = LightDangerRed.copy(alpha = 0.14f),
    onErrorContainer = LightDangerRed
)

private val QuestBoxShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

object QuestBoxTheme {
    val colors: QuestBoxExtraColors
        @Composable
        get() = LocalQuestBoxColors.current
}

@Composable
fun QuestBoxTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val extraColors = if (isDark) DarkQuestBoxColors else LightQuestBoxColors
    val materialColorScheme = if (isDark) DarkMaterialColorScheme else LightMaterialColorScheme

    CompositionLocalProvider(LocalQuestBoxColors provides extraColors) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = QuestBoxTypography,
            shapes = QuestBoxShapes,
            content = content
        )
    }
}
