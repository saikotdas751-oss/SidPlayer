package com.sid.player.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.sid.player.R

object SidColors {
    val Background = Color(0xFF050505)
    val Surface = Color(0xFF101010)
    val Card = Color(0xFF151515)
    val Red = Color(0xFFFF2020)
    val RedSoft = Color(0xFFFF3535)
    val Glow = Color(0xFFFF1515)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA0A0A0)
    val Divider = Color(0xFF292929)
    val Success = Color(0xFF35D07F)
}

/**
 * Display = a bold, wide-tracked display face for the SID PLAYER wordmark and numbers.
 * Body = Inter. Both are bundled in res/font, nothing is downloaded at runtime.
 * Bengali (and any other script Inter lacks) falls back to the system font automatically.
 */
val DisplayFont = FontFamily(
    Font(R.font.sid_display_bold, FontWeight.Bold),
    Font(R.font.sid_display_black, FontWeight.Black),
)

val BodyFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Distinct face for playback time and media info readouts. */
val MonoishFont = FontFamily(
    Font(R.font.sid_display_bold, FontWeight.Bold),
)

private fun body(size: Int, weight: FontWeight, line: Int, spacing: Double = 0.0) = TextStyle(
    fontFamily = BodyFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
    lineBreak = LineBreak.Paragraph,
)

val SidTypography = Typography(
    displayLarge = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = 6.sp),
    displayMedium = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = 4.sp),
    headlineMedium = body(24, FontWeight.Bold, 30),
    headlineSmall = body(20, FontWeight.Bold, 26),
    titleLarge = body(20, FontWeight.SemiBold, 26),
    titleMedium = body(16, FontWeight.SemiBold, 22),
    titleSmall = body(14, FontWeight.SemiBold, 20),
    bodyLarge = body(16, FontWeight.Normal, 24),
    bodyMedium = body(14, FontWeight.Normal, 20),
    bodySmall = body(12, FontWeight.Normal, 16),
    labelLarge = body(14, FontWeight.Medium, 20, 0.2),
    labelMedium = body(12, FontWeight.Medium, 16, 0.4),
    labelSmall = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.5.sp),
)

val SidShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val SidScheme = darkColorScheme(
    primary = SidColors.Red,
    onPrimary = Color.White,
    secondary = SidColors.RedSoft,
    onSecondary = Color.White,
    background = SidColors.Background,
    onBackground = SidColors.TextPrimary,
    surface = SidColors.Surface,
    onSurface = SidColors.TextPrimary,
    surfaceVariant = SidColors.Card,
    onSurfaceVariant = SidColors.TextSecondary,
    outline = SidColors.Divider,
    outlineVariant = SidColors.Divider,
    error = Color(0xFFFF6B6B),
)

/** Motion switch read by every animated component. */
val LocalReducedMotion = compositionLocalOf { false }

/** Standard durations so the whole app moves at one tempo. */
object Motion {
    const val Fast = 140
    const val Medium = 260
    const val Slow = 420
}

@Composable
fun SidTheme(reducedMotion: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        MaterialTheme(
            colorScheme = SidScheme,
            typography = SidTypography,
            shapes = SidShapes,
            content = content,
        )
    }
}
