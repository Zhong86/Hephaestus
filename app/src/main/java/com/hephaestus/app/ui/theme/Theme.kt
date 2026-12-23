package com.hephaestus.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.hephaestus.app.data.FileCategory

// Dynamic (wallpaper) colour is deliberately not used so this palette always applies.
// Buttons are dark bronze with radiant-gold text (light) or gold with ink text (dark);
// "tertiary" is the brass accent used for icons and highlights.
private val LightColors = lightColorScheme(
    primary = Bronze,
    onPrimary = RadiantGold,
    primaryContainer = Champagne,
    onPrimaryContainer = Ink,
    secondary = Color(0xFF7A7177),
    onSecondary = ArmourWhite,
    secondaryContainer = Color(0xFFE7E2E4),
    onSecondaryContainer = Ink,
    tertiary = Brass,
    onTertiary = ArmourWhite,
    tertiaryContainer = RadiantGold,
    onTertiaryContainer = Ink,
    background = Porcelain,
    onBackground = Ink,
    surface = Porcelain,
    onSurface = Ink,
    surfaceVariant = Ivory,
    onSurfaceVariant = Umber,
    surfaceContainerLowest = ArmourWhite,
    surfaceContainerLow = Color(0xFFF9F6F1),
    surfaceContainer = ArmourWhite,
    surfaceContainerHigh = Color(0xFFFBF7F1),
    surfaceContainerHighest = Color(0xFFF5EFE6),
    outline = Pewter,
    outlineVariant = Color(0xFFE5DCC7),
    inverseSurface = Ink,
    inverseOnSurface = Porcelain,
    inversePrimary = LightGold,
    error = ErrorLight,
    onError = ArmourWhite,
)

private val DarkColors = darkColorScheme(
    primary = LightGold,
    onPrimary = GoldInk,
    primaryContainer = Color(0xFFCBB07C),
    onPrimaryContainer = GoldInk,
    secondary = Color(0xFFB9B0B6),
    onSecondary = Gauntlet,
    secondaryContainer = Color(0xFF332D2C),
    onSecondaryContainer = Porcelain,
    tertiary = Champagne,
    onTertiary = GoldInk,
    tertiaryContainer = Bronze,
    onTertiaryContainer = RadiantGold,
    background = Gauntlet,
    onBackground = Porcelain,
    surface = Gauntlet,
    onSurface = Porcelain,
    surfaceVariant = Color(0xFF110E0D),
    onSurfaceVariant = Silver,
    surfaceContainerLowest = Color(0xFF110E0D),
    surfaceContainerLow = Color(0xFF1C1816),
    surfaceContainer = GauntletRaised,
    surfaceContainerHigh = Color(0xFF2C2622),
    surfaceContainerHighest = Color(0xFF37302B),
    outline = Pewter,
    outlineVariant = Color(0xFF3A322D),
    inverseSurface = Porcelain,
    inverseOnSurface = Ink,
    inversePrimary = Brass,
    error = ErrorDark,
    onError = Color(0xFF690005),
)

/** Colours for file categories; each mode has its own set so all stay >= 3:1 on the background. */
class CategoryColors(private val colors: Map<FileCategory, Color>, val freeSpace: Color) {
    operator fun get(category: FileCategory): Color = colors.getValue(category)
}

private val LightCategoryColors = CategoryColors(
    mapOf(
        FileCategory.VIDEO to Color(0xFF8A6D33),
        FileCategory.IMAGE to Color(0xFFA0604E),
        FileCategory.AUDIO to Color(0xFF6F7340),
        FileCategory.DOCUMENT to Color(0xFF7A7177),
        FileCategory.ARCHIVE to Color(0xFF8C5E3C),
        FileCategory.APK to Color(0xFF7E5F78),
        FileCategory.OTHER to Color(0xFF8E8782),
    ),
    freeSpace = Ivory,
)

private val DarkCategoryColors = CategoryColors(
    mapOf(
        FileCategory.VIDEO to Color(0xFFE9CB86),
        FileCategory.IMAGE to Color(0xFFE0A08C),
        FileCategory.AUDIO to Color(0xFFC5C98A),
        FileCategory.DOCUMENT to Color(0xFFB9B0B6),
        FileCategory.ARCHIVE to Color(0xFFD2A37E),
        FileCategory.APK to Color(0xFFC9A3C0),
        FileCategory.OTHER to Color(0xFF8E8782),
    ),
    freeSpace = Color(0xFF110E0D),
)

val LocalCategoryColors = staticCompositionLocalOf { LightCategoryColors }

@Composable
fun HephaestusTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCategoryColors provides if (darkTheme) DarkCategoryColors else LightCategoryColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}
