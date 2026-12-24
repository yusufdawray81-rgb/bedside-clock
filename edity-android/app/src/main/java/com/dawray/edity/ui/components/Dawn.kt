package com.dawray.edity.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.dawray.edity.ui.theme.EdityColors
import kotlin.math.roundToInt

/**
 * First light: the sky before sunrise over two dunes, the nearer one the same
 * colour as the page, so the page seems to grow out of it. [behind] is drawn
 * between the dunes (that's where Edi comes up) and [content] in front.
 */
@Composable
fun Dawn(modifier: Modifier = Modifier, behind: @Composable BoxScope.() -> Unit = {}, content: @Composable BoxScope.() -> Unit = {}) {
    Box(
        modifier.clipToBounds().drawWithCache {
            val sky = sky()
            val dune = farDune()
            onDrawBehind { sky(sky); drawPath(dune, EdityColors.FarDune) }
        },
    ) {
        behind()
        Box(
            Modifier.matchParentSize().drawWithCache {
                val dune = nearDune()
                onDrawBehind { drawPath(dune, EdityColors.Navy) }
            },
        )
        content()
    }
}

/** Only the sky, for behind a video. Fades into the page at the bottom. */
fun Modifier.dawnSky(): Modifier = drawWithCache {
    val sky = sky()
    val fade = Brush.verticalGradient(listOf(EdityColors.Navy.copy(alpha = 0f), EdityColors.Navy), startY = size.height * 0.72f, endY = size.height)
    onDrawBehind { sky(sky); drawRect(fade) }
}

/** A strip of sky between two colours, on whole pixels so no seam shows. */
private class Strip(val top: Float, val height: Float, val brush: Brush)

/**
 * The sky as strips of two colours each. One gradient with all five colours
 * looks the same, but crashes the Android emulator's software graphics.
 */
private fun CacheDrawScope.sky(): List<Strip> = EdityColors.Dawn.zipWithNext { (from, above), (to, below) ->
    val top = (size.height * from).roundToInt().toFloat()
    val bottom = (size.height * to).roundToInt().toFloat()
    Strip(top, bottom - top, Brush.verticalGradient(listOf(above, below), startY = top, endY = bottom))
}

private fun DrawScope.sky(strips: List<Strip>) = strips.forEach { drawRect(it.brush, Offset(0f, it.top), Size(size.width, it.height)) }

private fun CacheDrawScope.farDune() = dune(0.52f, 0.18f, 0.45f, 0.33f)

private fun CacheDrawScope.nearDune() = dune(0.74f, 0.40f, 0.69f, 0.62f)

/**
 * One long slope: heights are from the top of a strip along the bottom. Made
 * once per size, not on every frame that Edi moves in front of it.
 */
private fun CacheDrawScope.dune(left: Float, crest: Float, middle: Float, right: Float): Path {
    val h = 118.dp.toPx()
    val top = size.height - h
    val w = size.width
    return Path().apply {
        moveTo(0f, top + h * left)
        quadraticTo(w * 0.24f, top + h * crest, w * 0.54f, top + h * middle)
        quadraticTo(w * 0.80f, top + h * (2 * middle - crest) * 0.98f, w, top + h * right)
        lineTo(w, size.height + 1f)
        lineTo(0f, size.height + 1f)
        close()
    }
}
