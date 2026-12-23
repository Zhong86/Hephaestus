package com.askos.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.askos.app.data.FileCategory

// Dynamic (wallpaper) colour is deliberately not used so this palette always applies.
private val LightColors = lightColorScheme(
    primary = DeepGold,
    onPrimary = Color.White,
    primaryContainer = AntiqueGold,
    onPrimaryContainer = NearBlack,
    secondary = Taupe,
    onSecondary = Color.White,
    secondaryContainer = Cream,
    onSecondaryContainer = Charcoal,
    background = Pearl,
    onBackground = Charcoal,
    surface = Pearl,
    onSurface = Charcoal,
    surfaceVariant = Cream,
    onSurfaceVariant = Taupe,
    surfaceContainerLowest = Color(0xFFF7F3EC),
    surfaceContainerLow = Color(0xFFF1EBDD),
    surfaceContainer = Cream,
    surfaceContainerHigh = Color(0xFFE8DBBB),
    surfaceContainerHighest = Color(0xFFE1D3B0),
    outline = Taupe,
    outlineVariant = Color(0xFFD5CBB6),
    inverseSurface = Charcoal,
    inverseOnSurface = Cream,
    inversePrimary = LightGold,
    error = ErrorLight,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = LightGold,
    onPrimary = DarkOnPrimary,
    primaryContainer = AntiqueGold,
    onPrimaryContainer = NearBlack,
    secondary = Mist,
    onSecondary = DarkOnPrimary,
    secondaryContainer = Charcoal,
    onSecondaryContainer = Cream,
    background = DeepCharcoal,
    onBackground = Cream,
    surface = DeepCharcoal,
    onSurface = Cream,
    surfaceVariant = Charcoal,
    onSurfaceVariant = Mist,
    surfaceContainerLowest = Color(0xFF1B1714),
    surfaceContainerLow = Color(0xFF2E2723),
    surfaceContainer = Charcoal,
    surfaceContainerHigh = Color(0xFF453C36),
    surfaceContainerHighest = Color(0xFF50463F),
    outline = Mist,
    outlineVariant = Color(0xFF574D46),
    inverseSurface = Cream,
    inverseOnSurface = Charcoal,
    inversePrimary = DeepGold,
    error = ErrorDark,
    onError = Color(0xFF690005),
)

/** Colours for file categories; each mode has its own set so all stay >= 3:1 on the background. */
class CategoryColors(private val colors: Map<FileCategory, Color>, val freeSpace: Color) {
    operator fun get(category: FileCategory): Color = colors.getValue(category)
}

private val LightCategoryColors = CategoryColors(
    mapOf(
        FileCategory.VIDEO to Color(0xFF8C7038),
        FileCategory.IMAGE to Color(0xFFB5603A),
        FileCategory.AUDIO to Color(0xFF7D7A3A),
        FileCategory.DOCUMENT to Color(0xFF6B6058),
        FileCategory.ARCHIVE to Color(0xFF8A5A44),
        FileCategory.APK to Color(0xFF7A4E5A),
        FileCategory.OTHER to Color(0xFF857F77),
    ),
    freeSpace = Cream,
)

private val DarkCategoryColors = CategoryColors(
    mapOf(
        FileCategory.VIDEO to Color(0xFFC9A96A),
        FileCategory.IMAGE to Color(0xFFD98A66),
        FileCategory.AUDIO to Color(0xFFB3AF6A),
        FileCategory.DOCUMENT to Color(0xFFA8998C),
        FileCategory.ARCHIVE to Color(0xFFC4977E),
        FileCategory.APK to Color(0xFFC08A9A),
        FileCategory.OTHER to Color(0xFF8E8880),
    ),
    freeSpace = Charcoal,
)

val LocalCategoryColors = staticCompositionLocalOf { LightCategoryColors }

@Composable
fun AskosTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCategoryColors provides if (darkTheme) DarkCategoryColors else LightCategoryColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}
