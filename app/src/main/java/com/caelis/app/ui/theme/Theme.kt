package com.caelis.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Palette {
    val Night = Color(0xFF0A1422)
    val NightSurface = Color(0xFF111F33)
    val NightRaised = Color(0xFF182A45)
    val Gold = Color(0xFFE2B857)
    val GoldSoft = Color(0xFFF4D58D)
    val GoldDeep = Color(0xFF9C7A22)
    val Aegean = Color(0xFF4F8FD9)
    val Marble = Color(0xFFF5F1E8)
    val MarbleText = Color(0xFFEDE8DC)
    val Ink = Color(0xFF1B2433)
    val Olive = Color(0xFF8BA26B)
    val Terracotta = Color(0xFFD9775A)
}

private val Dark = darkColorScheme(
    primary = Palette.Gold, onPrimary = Color(0xFF241A04),
    primaryContainer = Color(0xFF3A2E10), onPrimaryContainer = Palette.GoldSoft,
    secondary = Palette.Aegean, onSecondary = Color.White,
    secondaryContainer = Color(0xFF16345A), onSecondaryContainer = Color(0xFFD6E6FF),
    tertiary = Palette.Olive,
    background = Palette.Night, onBackground = Palette.MarbleText,
    surface = Palette.Night, onSurface = Palette.MarbleText,
    surfaceVariant = Palette.NightRaised, onSurfaceVariant = Color(0xFFB8B2A5),
    surfaceContainer = Palette.NightSurface, surfaceContainerHigh = Palette.NightRaised,
    surfaceContainerLow = Color(0xFF0E1A2B), surfaceContainerHighest = Color(0xFF203556),
    outline = Color(0xFF3A4A63), outlineVariant = Color(0xFF26364F),
    error = Palette.Terracotta,
)

private val Light = lightColorScheme(
    primary = Palette.GoldDeep, onPrimary = Color.White,
    primaryContainer = Color(0xFFF6E6BC), onPrimaryContainer = Color(0xFF3A2C05),
    secondary = Color(0xFF1F4E8C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9E6F7), onSecondaryContainer = Color(0xFF0B2444),
    tertiary = Color(0xFF5E7A3E),
    background = Palette.Marble, onBackground = Palette.Ink,
    surface = Palette.Marble, onSurface = Palette.Ink,
    surfaceVariant = Color(0xFFECE5D6), onSurfaceVariant = Color(0xFF5B5446),
    surfaceContainer = Color(0xFFF0EADD), surfaceContainerHigh = Color(0xFFE9E2D2),
    surfaceContainerLow = Color(0xFFF8F5EE), surfaceContainerHighest = Color(0xFFE2DAC8),
    outline = Color(0xFFBDB29C), outlineVariant = Color(0xFFDCD3C1),
    error = Color(0xFFB4492D),
)

private val Serif = FontFamily.Serif
private val base = Typography()
private val CaelisType = Typography(
    displaySmall = base.displaySmall.copy(fontFamily = Serif, fontWeight = FontWeight.Medium, letterSpacing = 2.sp),
    headlineMedium = base.headlineMedium.copy(fontFamily = Serif, fontWeight = FontWeight.Medium),
    headlineSmall = base.headlineSmall.copy(fontFamily = Serif, fontWeight = FontWeight.Medium),
    titleLarge = base.titleLarge.copy(fontFamily = Serif, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
    labelSmall = base.labelSmall.copy(letterSpacing = 1.sp),
)

val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)

@Composable
fun CaelisTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = CaelisType, content = content)
}
