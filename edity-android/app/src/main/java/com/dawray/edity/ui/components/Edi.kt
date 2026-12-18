package com.dawray.edity.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dawray.edity.ui.theme.EdityColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Edi, the cheeky sun. Phase 1 has only the idle state from the PRD:
 * gently bobbing, rays slowly turning, an occasional blink.
 */
@Composable
fun Edi(modifier: Modifier = Modifier, size: Dp = 140.dp) {
    val t = rememberInfiniteTransition(label = "edi")
    val bob by t.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val spin by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)),
        label = "spin",
    )
    val glow by t.animateFloat(
        initialValue = 0.35f, targetValue = 0.6f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow",
    )
    val eyeOpen by t.animateFloat(
        initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4200
                1f at 0
                1f at 3900
                0.1f at 4000
                1f at 4200
            },
        ),
        label = "blink",
    )

    Canvas(
        modifier
            .size(size)
            .semantics { contentDescription = "Edi the sun" },
    ) {
        val unit = this.size.minDimension / 100f // draw on a 100x100 grid
        val c = Offset(this.size.width / 2f, this.size.height / 2f + bob * 3f * unit)

        // Warm glow
        drawCircle(
            brush = Brush.radialGradient(
                listOf(EdityColors.Orange.copy(alpha = glow), EdityColors.Orange.copy(alpha = 0f)),
                center = c, radius = 50f * unit,
            ),
            radius = 50f * unit, center = c,
        )

        // Rays
        rotate(spin, pivot = c) {
            for (i in 0 until 12) {
                val a = Math.toRadians(i * 30.0)
                val inner = 30f * unit
                val outer = if (i % 2 == 0) 44f * unit else 40f * unit
                val half = 4.2f * unit
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                val path = Path().apply {
                    moveTo(c.x + dx * inner - dy * half, c.y + dy * inner + dx * half)
                    lineTo(c.x + dx * outer, c.y + dy * outer)
                    lineTo(c.x + dx * inner + dy * half, c.y + dy * inner - dx * half)
                    close()
                }
                drawPath(path, EdityColors.Orange, style = Fill)
            }
        }

        // Face
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFD66B), EdityColors.Golden, Color(0xFFF0A21F)),
                center = c + Offset(-6f * unit, -8f * unit), radius = 34f * unit,
            ),
            radius = 29f * unit, center = c,
        )

        // Cheeks
        val cheek = EdityColors.Orange.copy(alpha = 0.45f)
        drawCircle(cheek, 4.5f * unit, c + Offset(-16f * unit, 7f * unit))
        drawCircle(cheek, 4.5f * unit, c + Offset(16f * unit, 7f * unit))

        // Eyes (blink by squashing height)
        val eyeW = 6.4f * unit
        val eyeH = 8f * unit * eyeOpen
        for (side in listOf(-1f, 1f)) {
            val e = c + Offset(side * 10f * unit, -5f * unit)
            drawOval(
                EdityColors.Navy,
                topLeft = Offset(e.x - eyeW / 2, e.y - eyeH / 2),
                size = Size(eyeW, eyeH),
            )
            if (eyeOpen > 0.5f) {
                drawCircle(EdityColors.Cream, 1.4f * unit, e + Offset(-1.2f * unit, -1.6f * unit))
            }
        }

        // Cheeky grin, a little lopsided
        val grin = Path().apply {
            moveTo(c.x - 12f * unit, c.y + 6f * unit)
            quadraticTo(c.x, c.y + 20f * unit, c.x + 13f * unit, c.y + 4f * unit)
            quadraticTo(c.x, c.y + 11f * unit, c.x - 12f * unit, c.y + 6f * unit)
            close()
        }
        drawPath(grin, EdityColors.Navy)
    }
}

