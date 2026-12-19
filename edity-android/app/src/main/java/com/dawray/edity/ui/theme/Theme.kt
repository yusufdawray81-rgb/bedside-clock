package com.dawray.edity.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawray.edity.R

/**
 * Design tokens from docs/DESIGN.md: one near-black background, one gold
 * accent. Everything else is ink or grey. (Old names kept: "Navy" is now the
 * background and "Cream" the text colour.)
 */
object EdityColors {
    val Navy = Color(0xFF0B0D12)
    val Surface = Color(0xFF161A22)
    val SurfaceHigh = Color(0xFF232935)
    val Line = Color(0xFF2E3542)
    val Golden = Color(0xFFF5B82E)
    /** Edi's glow only. */
    val Orange = Color(0xFFFF8A3D)
    val Cream = Color(0xFFF4F1EA)
    val Muted = Color(0xFF8A93A3)
    val Danger = Color(0xFFFF6B5E)
}

/** One spacing scale and one corner radius, used everywhere. */
object EditySpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val radius = 12.dp
}

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: Int) = Font(
    R.font.nunito,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Nunito = FontFamily(nunito(400), nunito(600), nunito(700), nunito(800), nunito(900))

private val Base = TextStyle(fontFamily = Nunito, color = EdityColors.Cream)

private val EdityTypography = Typography(
    displaySmall = Base.copy(fontSize = 34.sp, fontWeight = FontWeight.Black, lineHeight = 40.sp),
    headlineMedium = Base.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp),
    titleLarge = Base.copy(fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 28.sp),
    titleMedium = Base.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp),
    bodyLarge = Base.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 23.sp),
    bodyMedium = Base.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    labelLarge = Base.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 20.sp),
    labelMedium = Base.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp),
)

private val EdityColorScheme = darkColorScheme(
    primary = EdityColors.Golden,
    onPrimary = EdityColors.Navy,
    secondary = EdityColors.Orange,
    onSecondary = EdityColors.Navy,
    background = EdityColors.Navy,
    onBackground = EdityColors.Cream,
    surface = EdityColors.Navy,
    onSurface = EdityColors.Cream,
    surfaceVariant = EdityColors.Surface,
    onSurfaceVariant = EdityColors.Muted,
    surfaceContainer = EdityColors.Surface,
    surfaceContainerHigh = EdityColors.SurfaceHigh,
    surfaceContainerHighest = EdityColors.SurfaceHigh,
    outline = EdityColors.Muted,
)

private val EdityShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp),
)

@Composable
fun EdityTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EdityColorScheme,
        typography = EdityTypography,
        shapes = EdityShapes,
        content = content,
    )
}
