package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): ThemeMode =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

private val ForgeDarkColorScheme = darkColorScheme(
    primary = ForgeGreen400,
    onPrimary = ForgeGray950,
    primaryContainer = ForgeGreen900,
    onPrimaryContainer = ForgeGreen200,
    secondary = ForgeTealGreen400,
    onSecondary = ForgeGray950,
    secondaryContainer = ForgeTealGreen900,
    onSecondaryContainer = ForgeTextGreenSoft,
    tertiary = ForgeAmber400,
    onTertiary = ForgeGray950,
    tertiaryContainer = ForgeAmber900,
    onTertiaryContainer = ForgeAmber400,
    error = ForgeCoral400,
    onError = ForgeGray950,
    errorContainer = ForgeCoral900,
    onErrorContainer = ForgeCoral400,
    background = ForgeGray950,
    onBackground = ForgeGreen300,
    surface = ForgeGray900,
    onSurface = ForgeGreen300,
    surfaceVariant = ForgeGray800,
    onSurfaceVariant = ForgeTextGreenMuted,
    surfaceContainerLowest = ForgeGray950,
    surfaceContainerLow = ForgeGray900,
    surfaceContainer = ForgeGray800,
    surfaceContainerHigh = ForgeGray700,
    surfaceContainerHighest = ForgeGray600,
    outline = ForgeGray600,
    outlineVariant = ForgeGray700,
)

private val ForgeLightColorScheme = lightColorScheme(
    primary = ForgeGreen700,
    onPrimary = Color.White,
    primaryContainer = ForgeGreen100,
    onPrimaryContainer = ForgeGreen950,
    secondary = ForgeGreen800,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = ForgeGreen950,
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF451A03),
    error = Color(0xFFDC2626),
    onError = Color.White,
    background = ForgeLightGrayBg,
    onBackground = ForgeGreen950,
    surface = ForgeLightGraySurface,
    onSurface = ForgeGreen950,
    surfaceVariant = ForgeLightGraySurfaceVar,
    onSurfaceVariant = ForgeGreen800,
    surfaceContainerLowest = Color(0xFFF8F9FA),
    surfaceContainerLow = ForgeLightGraySurface,
    surfaceContainer = Color(0xFFE9ECEF),
    surfaceContainerHigh = ForgeLightGraySurfaceVar,
    surfaceContainerHighest = ForgeLightGrayHigh,
    outline = Color(0xFF9CA3AF),
    outlineVariant = Color(0xFFD1D5DB),
)

val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ApkForgeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    languageCode: String = "my",
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (isDark) ForgeDarkColorScheme else ForgeLightColorScheme
    val typography = when (languageCode) {
        "my", "blk" -> buildTypographyForFont(MyanmarFontFamily, MyanmarFontFamily)
        "th" -> buildTypographyForFont(ThaiFontFamily, ThaiFontFamily)
        else -> buildTypographyForFont(SpaceGroteskFamily, SpaceGroteskFamily)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = ForgeShapes,
        content = content,
    )
}
