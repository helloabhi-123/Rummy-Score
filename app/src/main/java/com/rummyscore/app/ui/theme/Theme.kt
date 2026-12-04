package com.rummyscore.app.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Gold = Color(0xFFE5B85C)
val Emerald = Color(0xFF16A36A)
val PlayerColors = listOf(Color(0xFFE5B85C), Color(0xFF65C9AB), Color(0xFF91ACF0), Color(0xFFE89B90), Color(0xFFBEA0E3), Color(0xFF8DC1D1))
private val Dark = darkColorScheme(primary = Gold, onPrimary = Color(0xFF27200F), secondary = Color(0xFF65C9AB),
    background = Color(0xFF101A17), onBackground = Color(0xFFF6F4ED), surface = Color(0xFF192923),
    onSurface = Color(0xFFF6F4ED), surfaceVariant = Color(0xFF22372F), onSurfaceVariant = Color(0xFFB5C5BC),
    outline = Color(0xFF52665A), error = Color(0xFFFFADA6))
private val Light = lightColorScheme(primary = Color(0xFF73520B), onPrimary = Color.White, secondary = Color(0xFF176747),
    background = Color(0xFFF6F5EF), onBackground = Color(0xFF14271E), surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14271E), surfaceVariant = Color(0xFFE6EDE5), onSurfaceVariant = Color(0xFF475D4F),
    outline = Color(0xFF718477))
private val AppType = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 34.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp, fontFeatureSettings = "tnum"),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.4.sp)
)
@Composable fun RummyScoreTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppType, content = content)
}
