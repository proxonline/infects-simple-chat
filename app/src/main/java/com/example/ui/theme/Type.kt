package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val CormorantGaramondFontFamily = FontFamily(
    Font(R.font.cormorant_garamond, FontWeight.Normal),
    Font(R.font.cormorant_garamond, FontWeight.Medium),
    Font(R.font.cormorant_garamond, FontWeight.SemiBold),
)

val DmSansFontFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold),
)

val ItaliannoFontFamily = FontFamily(
    Font(R.font.italianno, FontWeight.Normal),
)

fun buildSimpleChatTypography(fontScaleMultiplier: Float = 1.0f): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = CormorantGaramondFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (36f * fontScaleMultiplier).sp,
        lineHeight = (42f * fontScaleMultiplier).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = CormorantGaramondFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (28f * fontScaleMultiplier).sp,
        lineHeight = (34f * fontScaleMultiplier).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = CormorantGaramondFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (24f * fontScaleMultiplier).sp,
        lineHeight = (30f * fontScaleMultiplier).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = DmSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (20f * fontScaleMultiplier).sp,
        lineHeight = (26f * fontScaleMultiplier).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = DmSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (16f * fontScaleMultiplier).sp,
        lineHeight = (22f * fontScaleMultiplier).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = DmSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (15f * fontScaleMultiplier).sp,
        lineHeight = (21f * fontScaleMultiplier).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = DmSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (14f * fontScaleMultiplier).sp,
        lineHeight = (19f * fontScaleMultiplier).sp,
    ),
    bodySmall = TextStyle(
        fontFamily = DmSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = (12f * fontScaleMultiplier).sp,
        lineHeight = (16f * fontScaleMultiplier).sp,
    ),
    labelLarge = TextStyle(
        fontFamily = DmSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (14f * fontScaleMultiplier).sp,
        lineHeight = (20f * fontScaleMultiplier).sp,
    ),
    labelSmall = TextStyle(
        fontFamily = DmSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (11f * fontScaleMultiplier).sp,
        lineHeight = (14f * fontScaleMultiplier).sp,
    ),
)
