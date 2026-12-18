package com.dawray.edity.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import com.dawray.edity.R
import com.dawray.edity.look.Captions
import com.dawray.edity.look.Layout
import com.dawray.edity.look.Timeline
import com.dawray.edity.look.Zooms
import com.dawray.edity.plan.EditPlan
import java.io.File

/**
 * Draws captions and the hook title for one moment of the finished video.
 * The same code draws the preview (on screen) and the export (into each frame),
 * so what you see is what you get. Sizes are fractions of the frame width.
 */
class OverlayPainter(context: Context, private val plan: EditPlan, private val dir: File? = null) {
    private val groups = if (plan.captions == null) emptyList() else Captions.groups(Timeline(plan).words())
    private val captionsY = plan.captions?.y ?: 0.66
    private val hook = plan.hook

    private val typeface: Typeface = run {
        val base = ResourcesCompat.getFont(context, R.font.nunito) ?: Typeface.DEFAULT_BOLD
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, 900, false) else Typeface.create(base, Typeface.BOLD)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = this@OverlayPainter.typeface; textAlign = Paint.Align.LEFT }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = this@OverlayPainter.typeface
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        color = BLACK
    }
    private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLDEN }
    private val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE; style = Paint.Style.STROKE }
    private val photos = mutableMapOf<String, Bitmap?>()

    private fun photo(file: String): Bitmap? = photos.getOrPut(file) {
        dir?.let { d -> File(d, file).takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) } }
    }

    private fun activeOverlay(t: Double) = plan.overlays.firstOrNull { t >= it.t && t < it.t + it.d }

    /** Changes whenever what's drawn changes, so the export only redraws when it must. */
    fun stateKey(t: Double): Long {
        val g = Captions.at(groups, t)
        val gIndex = g?.let { groups.indexOf(it) } ?: -1
        val active = g?.activeIndex(t) ?: -1
        val pop = if (g != null) (((t - g.start) / POP_TIME).coerceIn(0.0, 1.0) * 8).toInt() else 0
        val hookPop = if (hook != null && t >= hook.start && t < hook.end) (((t - hook.start) / POP_TIME).coerceIn(0.0, 1.0) * 8).toInt() + 1 else 0
        val o = activeOverlay(t)
        val photoStep = if (o == null) 0 else {
            val local = t - o.t
            val step = when {
                local < PHOTO_POP -> (local / PHOTO_POP * 8).toInt()
                local > o.d - PHOTO_POP -> 9 + ((local - (o.d - PHOTO_POP)) / PHOTO_POP * 8).toInt()
                else -> 8
            }
            (plan.overlays.indexOf(o) + 1) * 32 + step
        }
        return (photoStep.toLong() shl 40) or ((gIndex + 1L) shl 24) or ((active + 1L) shl 16) or (pop.toLong() shl 8) or hookPop.toLong()
    }

    fun draw(canvas: Canvas, t: Double, width: Int, height: Int) {
        drawPhoto(canvas, t, width, height)
        drawHook(canvas, t, width, height)
        drawCaption(canvas, t, width, height)
    }

    private fun drawCaption(canvas: Canvas, t: Double, width: Int, height: Int) {
        val g = Captions.at(groups, t) ?: return
        val size = width * 0.075f
        val maxWidth = width * (Layout.SAFE.right - Layout.SAFE.left).toFloat()
        fill.textSize = size
        var widths = g.words.map { fill.measureText(it.text) }
        val space = fill.measureText(" ")
        var total = widths.sum() + space * (g.words.size - 1)
        // Shrink long groups so they stay inside the safe zone.
        val fit = if (total > maxWidth) maxWidth / total else 1f
        fill.textSize = size * fit
        stroke.textSize = size * fit
        stroke.strokeWidth = size * fit * 0.16f
        widths = g.words.map { fill.measureText(it.text) }
        total = widths.sum() + fill.measureText(" ") * (g.words.size - 1)

        // Pop in: grow from 85% to 100% over the first 120 ms.
        val pop = Zooms.easeOutCubic((t - g.start) / POP_TIME)
        val scale = (0.85 + 0.15 * pop).toFloat()
        // While a photo shows, captions move to the spot planned for it.
        val cy = ((activeOverlay(t)?.captionY ?: captionsY) * height).toFloat()
        canvas.save()
        canvas.scale(scale, scale, width / 2f, cy)
        var x = (width - total) / 2f
        val baseline = cy + fill.textSize * 0.35f
        val active = g.activeIndex(t)
        g.words.forEachIndexed { i, w ->
            canvas.drawText(w.text, x, baseline, stroke)
            fill.color = if (i == active) GOLDEN else WHITE
            canvas.drawText(w.text, x, baseline, fill)
            x += widths[i] + fill.measureText(" ")
        }
        canvas.restore()
    }

    private fun drawPhoto(canvas: Canvas, t: Double, width: Int, height: Int) {
        val o = activeOverlay(t) ?: return
        val bmp = photo(o.file) ?: return
        val (x, y, w, h) = o.box
        val rect = RectF((x * width).toFloat(), (y * height).toFloat(), ((x + w) * width).toFloat(), ((y + h) * height).toFloat())
        val local = t - o.t
        // Pops in (grow from 80%), sits, then shrinks away at the end.
        val amount = when {
            local < PHOTO_POP -> Zooms.easeOutCubic(local / PHOTO_POP)
            local > o.d - PHOTO_POP -> Zooms.easeOutCubic((o.d - local) / PHOTO_POP)
            else -> 1.0
        }
        val scale = (0.8 + 0.2 * amount).toFloat()
        photoPaint.alpha = (255 * amount).toInt().coerceIn(0, 255)
        border.alpha = photoPaint.alpha
        border.strokeWidth = width * 0.008f
        val radius = width * 0.03f
        canvas.save()
        canvas.scale(scale, scale, rect.centerX(), rect.centerY())
        // Centre-crop the photo into its box.
        val src = cropRect(bmp.width, bmp.height, rect.width() / rect.height())
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(bmp, src, rect, photoPaint)
        canvas.restore()
        canvas.drawRoundRect(rect, radius, radius, border)
        canvas.restore()
    }

    private fun cropRect(w: Int, h: Int, aspect: Float): Rect {
        return if (w.toFloat() / h > aspect) {
            val cw = (h * aspect).toInt()
            Rect((w - cw) / 2, 0, (w - cw) / 2 + cw, h)
        } else {
            val ch = (w / aspect).toInt()
            Rect(0, (h - ch) / 2, w, (h - ch) / 2 + ch)
        }
    }

    private fun drawHook(canvas: Canvas, t: Double, width: Int, height: Int) {
        val h = hook ?: return
        if (t < h.start || t >= h.end) return
        val maxWidth = width * 0.74f - width * 0.08f
        fill.textSize = width * 0.062f
        val lines = wrap(h.text, maxWidth)
        val lineH = fill.textSize * 1.2f
        val padX = width * 0.04f
        val padY = width * 0.025f
        val textW = lines.maxOf { fill.measureText(it) }
        val boxW = textW + padX * 2
        val boxH = lineH * lines.size + padY * 2
        val top = (h.top * height).toFloat()
        val left = (width - boxW) / 2f
        val pop = Zooms.easeOutCubic((t - h.start) / POP_TIME)
        val scale = (0.8 + 0.2 * pop).toFloat()
        canvas.save()
        canvas.scale(scale, scale, width / 2f, top + boxH / 2)
        canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), width * 0.03f, width * 0.03f, box)
        fill.color = NAVY
        lines.forEachIndexed { i, line ->
            val lw = fill.measureText(line)
            canvas.drawText(line, (width - lw) / 2f, top + padY + lineH * (i + 1) - lineH * 0.25f, fill)
        }
        canvas.restore()
    }

    private fun wrap(text: String, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        for (word in text.split(" ")) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (fill.measureText(next) > maxWidth && line.isNotEmpty()) {
                lines += line
                line = word
            } else {
                line = next
            }
        }
        if (line.isNotEmpty()) lines += line
        // Too long for two lines: shrink the text until it fits.
        if (lines.size > 2) {
            fill.textSize *= 0.85f
            return wrap(text, maxWidth)
        }
        return lines
    }

    companion object {
        const val POP_TIME = 0.12
        const val PHOTO_POP = 0.15
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val GOLDEN = 0xFFF5B82E.toInt()
        const val NAVY = 0xFF0E1A33.toInt()
    }
}
