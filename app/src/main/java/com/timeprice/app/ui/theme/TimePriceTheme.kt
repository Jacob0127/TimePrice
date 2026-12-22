package com.timeprice.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Pine = Color(0xFF173C35)
val Forest = Color(0xFF255248)
val Leaf = Color(0xFF4C7668)
val Cream = Color(0xFFF6F1E8)
val Paper = Color(0xFFFFFBF4)
val Sand = Color(0xFFECE4D7)
val Ink = Color(0xFF1B2B28)
val Muted = Color(0xFF687771)
val Accent = Color(0xFFE16A3D)
val Gold = Color(0xFFF3B857)
val GoldSoft = Color(0xFFFFEBC8)
val Good = Color(0xFF2F7D60)
val GoodSoft = Color(0xFFE0EFE7)
val Danger = Color(0xFFB34532)
val DangerSoft = Color(0xFFFFE9E3)
val Line = Color(0xFFE0D8CC)
val White = Color(0xFFFFFEFB)

private val colors = lightColorScheme(
    primary = Pine,
    onPrimary = White,
    primaryContainer = GoodSoft,
    onPrimaryContainer = Pine,
    secondary = Accent,
    onSecondary = White,
    secondaryContainer = GoldSoft,
    onSecondaryContainer = Ink,
    tertiary = Good,
    onTertiary = White,
    background = Cream,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = Muted,
    outline = Line,
    outlineVariant = Line,
    error = Danger,
    onError = White,
    errorContainer = DangerSoft,
    onErrorContainer = Danger,
    surfaceContainer = Paper,
    surfaceContainerLow = Paper,
    surfaceContainerHigh = Sand,
    surfaceContainerHighest = Sand
)

private val typography = Typography(
    displayLarge = TextStyle(fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp),
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
)

@Composable
fun TimePriceTheme(content: @Composable () -> Unit) {
    // The first version keeps the warm paper theme readable in every system mode.
    @Suppress("UNUSED_VARIABLE")
    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
