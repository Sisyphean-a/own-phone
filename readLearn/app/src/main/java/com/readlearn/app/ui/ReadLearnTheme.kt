package com.readlearn.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

object ReadLearnColors {
    val Paper = Color(0xFFF6F2E9)
    val Panel = Color(0xFFFFFCF5)
    val Ink = Color(0xFF172327)
    val Muted = Color(0xFF6B7774)
    val Teal = Color(0xFF1F6E67)
    val TealSoft = Color(0xFFDCEBE3)
    val Coral = Color(0xFFD36B52)
    val Yellow = Color(0xFFF1C97A)
    val Line = Color(0xFFD9DED5)
    val White = Color.White
}

private val LightColors = lightColorScheme(
    primary = ReadLearnColors.Coral,
    onPrimary = ReadLearnColors.White,
    primaryContainer = ReadLearnColors.TealSoft,
    onPrimaryContainer = ReadLearnColors.Teal,
    secondary = ReadLearnColors.Teal,
    onSecondary = ReadLearnColors.White,
    secondaryContainer = ReadLearnColors.TealSoft,
    onSecondaryContainer = ReadLearnColors.Ink,
    background = ReadLearnColors.Paper,
    onBackground = ReadLearnColors.Ink,
    surface = ReadLearnColors.Panel,
    onSurface = ReadLearnColors.Ink,
    surfaceVariant = ReadLearnColors.TealSoft,
    onSurfaceVariant = ReadLearnColors.Muted,
    outline = ReadLearnColors.Line,
)

private val ReadLearnTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
        ),
        headlineMedium = headlineMedium.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
        ),
        titleLarge = titleLarge.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
        ),
        titleMedium = titleMedium.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        ),
        bodyLarge = bodyLarge.copy(fontFamily = FontFamily.SansSerif),
        bodyMedium = bodyMedium.copy(fontFamily = FontFamily.SansSerif),
        labelLarge = labelLarge.copy(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}

@Composable
fun ReadLearnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = ReadLearnTypography,
        content = content,
    )
}
