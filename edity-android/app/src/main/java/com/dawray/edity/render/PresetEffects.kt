package com.dawray.edity.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextureOverlay
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.presets.TransitionMath
import com.google.common.collect.ImmutableList
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/*
 * Transitions and film looks from the preset library. Everything is drawn by
 * code (no downloaded files), the same way in the preview and the export.
 */

/** Moves the frame for zoom, whip, shake and spin transitions (export). */
@OptIn(UnstableApi::class)
class TransitionEffect(private val plan: EditPlan) : MatrixTransformation {
    private var aspect = 9f / 16f

    override fun configure(inputWidth: Int, inputHeight: Int): androidx.media3.common.util.Size {
        aspect = inputWidth.toFloat() / inputHeight.coerceAtLeast(1)
        return androidx.media3.common.util.Size(inputWidth, inputHeight)
    }

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val f = TransitionMath.at(plan.transitions, presentationTimeUs / 1_000_000.0)
        return Matrix().apply {
            setScale(f.scale.toFloat(), f.scale.toFloat())
            // Rotate in true pixel proportions (OpenGL's -1..1 box is squashed), clockwise on screen.
            if (f.rotation != 0.0) {
                postScale(aspect, 1f)
                postRotate(-f.rotation.toFloat())
                postScale(1f / aspect, 1f)
            }
            postTranslate((f.dx * 2).toFloat(), (-f.dy * 2).toFloat())
        }
    }
}

/**
 * Draws the film looks (grain, light leak, vignette, VHS, dust, cinema bars)
 * and the colour washes and glitch bars of transitions. Used by the preview
 * canvas and the export overlay.
 */
class LooksPainter(private val plan: EditPlan) {
    private val looks = plan.looks.toSet()
    private val animated = looks.any { it in setOf("grain", "light_leak", "vhs", "dust") }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grainTiles: List<Bitmap> by lazy { List(4) { noise(it) } }
    private var vignette: Pair<Int, RadialGradient>? = null
    private var scanlines: BitmapShader? = null

    val isEmpty: Boolean get() = looks.isEmpty() && plan.transitions.none { it.kind in DRAWN }

    /** Changes whenever the drawing changes, so the export only redraws when it must. */
    fun stateKey(t: Double): Long {
        val tr = TransitionMath.active(plan.transitions, t)?.takeIf { it.kind in DRAWN }
        val trKey = if (tr != null) (t * 60).toLong() + 1 else 0L
        val lookKey = if (animated) (t * FPS).toLong() + 1 else 0L
        return (lookKey shl 24) xor trKey
    }

    fun draw(canvas: Canvas, t: Double, width: Int, height: Int) {
        val frame = (t * FPS).toLong()
        if ("light_leak" in looks) lightLeak(canvas, t, width, height)
        if ("grain" in looks) grain(canvas, frame, width, height)
        if ("dust" in looks) dust(canvas, frame, width, height)
        if ("vhs" in looks) vhs(canvas, t, width, height)
        if ("vignette" in looks) vignette(canvas, width, height)
        if ("letterbox" in looks) letterbox(canvas, width, height)
        val f = TransitionMath.at(plan.transitions, t)
        if (f.glitch > 0) glitch(canvas, (t * 60).toLong(), f.glitch, width, height)
        if (f.washAlpha > 0) canvas.drawColor(Color.argb((f.washAlpha.coerceIn(0.0, 1.0) * 255).toInt(), Color.red(f.wash), Color.green(f.wash), Color.blue(f.wash)))
    }

    private fun noise(seed: Int): Bitmap {
        val size = 192
        val rnd = Random(seed * 7919 + 13)
        val px = IntArray(size * size) {
            val v = rnd.nextInt(256)
            val a = rnd.nextInt(34)
            Color.argb(a, v, v, v)
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun grain(canvas: Canvas, frame: Long, width: Int, height: Int) {
        val bmp = grainTiles[(frame % grainTiles.size).toInt()]
        val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val m = Matrix()
        val s = width / 540f
        m.setScale(s, s)
        val rnd = Random(frame)
        m.postTranslate(rnd.nextInt(192).toFloat(), rnd.nextInt(192).toFloat())
        shader.setLocalMatrix(m)
        paint.shader = shader
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    private fun lightLeak(canvas: Canvas, t: Double, width: Int, height: Int) {
        val r = hypot(width.toDouble(), height.toDouble()).toFloat() * 0.45f
        // Two warm glows drifting slowly along the edges, breathing in strength.
        val a = (0.5 + 0.5 * sin(t * 0.9)).toFloat()
        val b = (0.5 + 0.5 * sin(t * 0.7 + 2)).toFloat()
        val x1 = (width * (0.1 + 0.25 * sin(t * 0.35))).toFloat()
        val y1 = (height * (0.15 + 0.1 * cos(t * 0.3))).toFloat()
        val x2 = (width * (0.95 - 0.2 * sin(t * 0.25 + 1))).toFloat()
        val y2 = (height * (0.8 + 0.12 * sin(t * 0.4))).toFloat()
        paint.shader = RadialGradient(x1, y1, r, Color.argb((120 * a).toInt() + 30, 255, 140, 50), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = RadialGradient(x2, y2, r * 0.9f, Color.argb((100 * b).toInt() + 20, 255, 70, 120), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    private fun vignette(canvas: Canvas, width: Int, height: Int) {
        val key = width * 31 + height
        val g = vignette?.takeIf { it.first == key }?.second ?: RadialGradient(
            width / 2f, height / 2f, hypot(width.toDouble(), height.toDouble()).toFloat() / 2f,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(150, 0, 0, 0)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        ).also { vignette = key to it }
        paint.shader = g
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    private fun vhs(canvas: Canvas, t: Double, width: Int, height: Int) {
        // Scan lines: one dark line every four pixels of a 1080-wide frame.
        val lines = scanlines ?: run {
            val bmp = Bitmap.createBitmap(1, 4, Bitmap.Config.ARGB_8888)
            bmp.setPixel(0, 3, Color.argb(60, 0, 0, 0))
            BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }.also { scanlines = it }
        lines.setLocalMatrix(Matrix().apply { setScale(1f, width / 1080f) })
        paint.shader = lines
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        // A tracking band rolling down every few seconds.
        val period = 4.0
        val p = (t % period) / period
        val bandH = height * 0.05f
        val y = (p * (height + bandH * 2) - bandH).toFloat()
        paint.color = Color.argb(40, 255, 255, 255)
        canvas.drawRect(0f, y, width.toFloat(), y + bandH, paint)
        paint.color = Color.argb(28, 255, 0, 80)
        canvas.drawRect(0f, y + bandH, width.toFloat(), y + bandH * 1.3f, paint)
        // A faint colour cast, like old tape.
        canvas.drawColor(Color.argb(18, 40, 0, 120))
    }

    private fun dust(canvas: Canvas, frame: Long, width: Int, height: Int) {
        val rnd = Random(frame * 31 + 7)
        repeat(6) {
            paint.color = if (rnd.nextBoolean()) Color.argb(90, 0, 0, 0) else Color.argb(80, 255, 255, 255)
            canvas.drawCircle(rnd.nextFloat() * width, rnd.nextFloat() * height, width * (0.001f + rnd.nextFloat() * 0.003f), paint)
        }
        if (rnd.nextInt(6) == 0) {
            paint.color = Color.argb(50, 255, 255, 255)
            paint.strokeWidth = width * 0.0015f
            val x = rnd.nextFloat() * width
            canvas.drawLine(x, 0f, x + width * 0.01f, height.toFloat(), paint)
        }
    }

    private fun letterbox(canvas: Canvas, width: Int, height: Int) {
        val bar = if (width > height) ((height - width / 2.35f) / 2f).coerceAtLeast(0f) else height * 0.08f
        paint.color = Color.BLACK
        canvas.drawRect(0f, 0f, width.toFloat(), bar, paint)
        canvas.drawRect(0f, height - bar, width.toFloat(), height.toFloat(), paint)
    }

    private fun glitch(canvas: Canvas, frame: Long, amount: Double, width: Int, height: Int) {
        val rnd = Random(frame * 17 + 3)
        repeat(7) {
            val y = rnd.nextFloat() * height
            val h = height * (0.01f + rnd.nextFloat() * 0.05f)
            val dx = (rnd.nextFloat() - 0.5f) * width * 0.2f
            val alpha = (amount * (90 + rnd.nextInt(90))).toInt().coerceIn(0, 255)
            paint.color = when (rnd.nextInt(3)) {
                0 -> Color.argb(alpha, 255, 0, 60)
                1 -> Color.argb(alpha, 0, 230, 255)
                else -> Color.argb(alpha, 255, 255, 255)
            }
            canvas.drawRect(dx, y, width + dx, y + h, paint)
        }
    }

    companion object {
        /** How often moving looks change, like film. */
        const val FPS = 24.0
        /** Transitions that draw over the frame (the rest only move it). */
        val DRAWN = setOf("flash", "dip_black", "dissolve", "whip_left", "whip_right", "glitch", "blur_zoom")
    }
}

/** The looks and transition washes as an export overlay. Redraws only when something changes. */
@OptIn(UnstableApi::class)
class LooksOverlay(plan: EditPlan, private val width: Int, private val height: Int) : BitmapOverlay() {
    private val painter = LooksPainter(plan)
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private var lastKey = Long.MIN_VALUE

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val t = presentationTimeUs / 1_000_000.0
        val key = painter.stateKey(t)
        if (key != lastKey) {
            lastKey = key
            bitmap.eraseColor(Color.TRANSPARENT)
            painter.draw(canvas, t, width, height)
        }
        return bitmap
    }
}

@OptIn(UnstableApi::class)
fun looksEffect(plan: EditPlan, width: Int, height: Int) =
    OverlayEffect(ImmutableList.of<TextureOverlay>(LooksOverlay(plan, width, height)))
