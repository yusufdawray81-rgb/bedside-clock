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
import com.dawray.edity.ui.components.TouchGlow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.CompositionLocalProvider
import com.dawray.edity.R

/**
 * Design tokens from docs/DESIGN.md, "First light": the room just before
 * sunrise. Warm near-black, three steps of it for depth, one gold accent for
 * the thing to tap, and a dawn sky that only shows behind Edi. (Old names kept: "Navy" is
 * the background and "Cream" the text colour.)
 */
object EdityColors {
    val Navy = Color(0xFF141210)
    /** Cards and grouped rows. */
    val Surface = Color(0xFF1F1C19)
    /** Things that sit on a card: chips, fields, the track of a control. */
    val SurfaceHigh = Color(0xFF2B2622)
    /** The picked part of a control, and sheets' raised bits. */
    val SurfaceTop = Color(0xFF453E37)
    val Sheet = Color(0xFF211D1A)
    val Line = Color(0xFF342F2A)
    val Golden = Color(0xFFF5B82E)
    /** Edi's glow only. */
    val Orange = Color(0xFFFF8A3D)
    val Cream = Color(0xFFF4EFE6)
    /** Second-level text: 7:1 on the background, 5:1 on the lightest card. */
    val Muted = Color(0xFFADA498)
    val Danger = Color(0xFFFF7A6B)

    /** The sky at first light, from the top down. */
    val Dawn = listOf(0f to Color(0xFF0B0D16), 0.34f to Color(0xFF1B1A2A), 0.62f to Color(0xFF4A2F35), 0.82f to Color(0xFFA85A35), 1f to Color(0xFFEDA444))
    val FarDune = Color(0xFF3A2320)
}

/** One spacing scale and one set of corners, used everywhere. */
object EditySpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    /** The margin down both sides of every screen. */
    val edge = 20.dp
    /** Cards and groups. */
    val radius = 20.dp
    /** Things inside a card. */
    val inner = 12.dp
    /** The smallest thing a finger has to hit. */
    val touch = 44.dp
}

/**
 * Motion the way Apple describes it: springs, so anything can be caught and
 * turned round mid-way. "Response" is how fast it gets there; damping 1 never
 * overshoots, and only things that were thrown get a bounce.
 */
object Motion {
    private fun stiffness(response: Double) = (2 * Math.PI / response).let { (it * it).toFloat() }

    fun <T> smooth(threshold: T? = null): SpringSpec<T> = spring(Spring.DampingRatioNoBouncy, stiffness(0.38), threshold)
    fun <T> quick(threshold: T? = null): SpringSpec<T> = spring(Spring.DampingRatioNoBouncy, stiffness(0.26), threshold)
    fun <T> lively(threshold: T? = null): SpringSpec<T> = spring(0.78f, stiffness(0.34), threshold)
}

/** Inter, with its own drawing for big sizes ("opsz"), like a system font. */
@OptIn(ExperimentalTextApi::class)
private fun inter(weight: Int, optical: Float) = Font(
    R.font.inter,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", optical)),
)

val InterText = FontFamily(inter(400, 14f), inter(500, 14f), inter(600, 14f), inter(700, 14f))

/** The lowercase serif of the titles on the videos themselves. For headings only. */
val Serif = FontFamily(Font(R.font.instrument_serif))

private val Body = TextStyle(fontFamily = InterText, color = EdityColors.Cream)
private val Display = TextStyle(fontFamily = Serif, color = EdityColors.Cream, fontWeight = FontWeight.Normal)

// Big text is set tight and small text a touch loose, so both read evenly.
private val EdityTypography = Typography(
    displaySmall = Display.copy(fontSize = 46.sp, lineHeight = 47.sp, letterSpacing = (-0.012).em),
    headlineMedium = Display.copy(fontSize = 40.sp, lineHeight = 43.sp, letterSpacing = (-0.01).em),
    headlineSmall = Display.copy(fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.008).em),
    titleLarge = Display.copy(fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.005).em),
    titleMedium = Body.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp, letterSpacing = (-0.013).em),
    titleSmall = Body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp, letterSpacing = (-0.009).em),
    bodyLarge = Body.copy(fontSize = 17.sp, fontWeight = FontWeight.Normal, lineHeight = 24.sp, letterSpacing = (-0.012).em),
    bodyMedium = Body.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp, letterSpacing = (-0.008).em),
    bodySmall = Body.copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp, letterSpacing = (-0.002).em),
    labelLarge = Body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp, letterSpacing = (-0.011).em),
    labelMedium = Body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp, letterSpacing = 0.sp),
    labelSmall = Body.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp, letterSpacing = 0.005.em),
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
    inverseSurface = EdityColors.SurfaceTop,
    inverseOnSurface = EdityColors.Cream,
    outline = EdityColors.Muted,
    outlineVariant = EdityColors.Line,
    error = EdityColors.Danger,
)

private val EdityShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun EdityTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EdityColorScheme,
        typography = EdityTypography,
        shapes = EdityShapes,
    ) {
        // A soft light under the finger the moment it lands, instead of a spreading ripple.
        CompositionLocalProvider(LocalIndication provides TouchGlow, content = content)
    }
}
