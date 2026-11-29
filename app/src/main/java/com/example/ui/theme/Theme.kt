package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeId

val LocalSimpleChatPalette = staticCompositionLocalOf { ThemeCatalog.ALL_THEMES.first() }

private val SimpleChatShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun SimpleChatTheme(
    themeId: ThemeId = ThemeId.AMETHYST_NOIR,
    fontSizeKey: String = "medium",
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val palette = ThemeCatalog.resolve(themeId, systemDark)
    val fontScale = when (fontSizeKey) {
        "small" -> 0.9f
        "large" -> 1.12f
        else -> 1.0f
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentContrast,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.bubbleOut,
            onSecondary = palette.bubbleOutText,
            background = palette.bgPrimary,
            onBackground = palette.textPrimary,
            surface = palette.bgSecondary,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgElevated,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.bgPrimary,
            surfaceContainerLow = palette.glassSurface,
            surfaceContainer = palette.bgSecondary,
            surfaceContainerHigh = palette.bgElevated,
            surfaceContainerHighest = palette.bgElevated,
            outline = palette.borderSubtle,
            outlineVariant = palette.glassBorder,
            error = Color(0xFFFB7185),
            onError = Color(0xFF1F0509),
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentContrast,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.bubbleOut,
            onSecondary = palette.bubbleOutText,
            background = palette.bgPrimary,
            onBackground = palette.textPrimary,
            surface = palette.bgSecondary,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgElevated,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = palette.glassSurface,
            surfaceContainer = palette.bgSecondary,
            surfaceContainerHigh = palette.bgElevated,
            surfaceContainerHighest = palette.bgElevated,
            outline = palette.borderSubtle,
            outlineVariant = palette.glassBorder,
            error = Color(0xFFE11D48),
            onError = Color.White,
        )
    }

    CompositionLocalProvider(
        LocalSimpleChatPalette provides palette,
        LocalContentColor provides palette.textPrimary,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildSimpleChatTypography(fontScale),
            shapes = SimpleChatShapes,
            content = content,
        )
    }
}
