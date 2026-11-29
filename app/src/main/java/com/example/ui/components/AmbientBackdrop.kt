package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.WallpaperId
import com.example.ui.theme.LocalSimpleChatPalette

@Composable
fun AmbientBackdrop(
    wallpaperId: WallpaperId = WallpaperId.AMETHYST_NEBULA,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val baseBrush = when (wallpaperId) {
                WallpaperId.AMETHYST_NEBULA -> Brush.linearGradient(
                    colors = listOf(
                        palette.bgPrimary,
                        palette.orb2.copy(alpha = 0.28f),
                        palette.bgPrimary,
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                WallpaperId.AURORA_GLASS -> Brush.linearGradient(
                    colors = listOf(
                        palette.bgPrimary,
                        palette.orb1.copy(alpha = 0.32f),
                        palette.orb3.copy(alpha = 0.22f),
                        palette.bgPrimary,
                    ),
                    start = Offset(0f, h),
                    end = Offset(w, 0f),
                )
                WallpaperId.MIDNIGHT_SILK -> Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A0712), Color(0xFF171029), Color(0xFF05040A)),
                )
                WallpaperId.CHAMPAGNE -> Brush.verticalGradient(
                    colors = listOf(palette.accentSoft, palette.bgPrimary),
                )
                WallpaperId.LINEN -> Brush.verticalGradient(
                    colors = listOf(palette.bgSecondary, palette.bgPrimary),
                )
                WallpaperId.SLATE -> Brush.linearGradient(
                    colors = listOf(Color(0xFF020617), Color(0xFF131D36), Color(0xFF03050A)),
                )
                WallpaperId.OBSIDIAN -> null
            }

            if (baseBrush != null && palette.isDark) {
                drawRect(brush = baseBrush)
            } else if (!palette.isDark) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.accentSoft.copy(alpha = 0.35f), palette.bgPrimary)
                    )
                )
            }

            if (!reducedMotion) {
                // Atmospheric glowing orbs that refract visibly behind frosted glass panels
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.orb1, palette.orb1.copy(alpha = 0.25f), Color.Transparent),
                        center = Offset(w * 0.16f, h * 0.14f),
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.16f, h * 0.14f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.orb2, palette.orb2.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(w * 0.86f, h * 0.70f),
                        radius = w * 0.68f,
                    ),
                    radius = w * 0.68f,
                    center = Offset(w * 0.86f, h * 0.70f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.orb3, Color.Transparent),
                        center = Offset(w * 0.50f, h * 0.42f),
                        radius = w * 0.56f,
                    ),
                    radius = w * 0.56f,
                    center = Offset(w * 0.50f, h * 0.42f),
                )
            }
        }
        CompositionLocalProvider(LocalContentColor provides palette.textPrimary) {
            content()
        }
    }
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    elevated: Boolean = false,
    highlighted: Boolean = false,
    contentColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val resolvedText = contentColor ?: palette.textPrimary
    val fillBase = when {
        highlighted -> palette.accentSoft
        elevated -> palette.bgElevated
        else -> palette.glassSurface
    }

    val topSheen = if (palette.isDark) {
        Color.White.copy(alpha = if (elevated) 0.14f else 0.10f)
    } else {
        Color.White.copy(alpha = 0.65f)
    }
    val bottomSheen = if (palette.isDark) {
        palette.accentSoft.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.18f)
    }

    val rimBrush = if (highlighted) {
        Brush.verticalGradient(
            listOf(palette.accent, palette.accent.copy(alpha = 0.55f))
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (palette.isDark) 0.28f else 0.85f),
                palette.glassBorder,
                palette.glassBorder.copy(alpha = 0.35f),
            )
        )
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (elevated) 10.dp else 4.dp,
                shape = shape,
                ambientColor = palette.glowSoft,
                spotColor = palette.glowSoft,
            )
            .clip(shape)
            .background(fillBase)
            .background(
                Brush.verticalGradient(
                    colors = listOf(topSheen, Color.Transparent, bottomSheen)
                )
            )
            .border(BorderStroke(1.dp, rimBrush), shape),
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedText) {
            content()
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    elevated: Boolean = false,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        elevated = elevated,
        highlighted = highlighted,
    ) {
        Column(content = content)
    }
}

@Composable
fun glassTextFieldColors(): TextFieldColors {
    val palette = LocalSimpleChatPalette.current
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        cursorColor = palette.accent,
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.glassBorder,
        focusedContainerColor = palette.glassSurface,
        unfocusedContainerColor = palette.glassSurface,
        focusedPlaceholderColor = palette.textSecondary,
        unfocusedPlaceholderColor = palette.textSecondary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
        focusedLeadingIconColor = palette.accent,
        unfocusedLeadingIconColor = palette.textSecondary,
        focusedTrailingIconColor = palette.accent,
        unfocusedTrailingIconColor = palette.textSecondary,
    )
}
