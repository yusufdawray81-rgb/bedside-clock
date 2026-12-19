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
import com.dawray.edity.look.CaptionStyles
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
class OverlayPainter(
    context: Context,
    private val plan: EditPlan,
    private val dir: File? = null,
    private val layerPainter: LayerPainter = LayerPainter(context, dir),
) {
    private val captionStyle = CaptionStyles.of(plan.captions)
    private val groups = if (plan.captions == null) emptyList() else Captions.groups(Timeline(plan).words(), captionStyle.maxWords)
    private val captionsY = plan.captions?.y ?: 0.66
    private val captionFont: Typeface = layerPainter.typeface(captionStyle.font)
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
        val layers = plan.layers.filter { t >= it.start && t < it.end }.map { it.id }.hashCode().toLong() and 0xFFFF
        return (layers shl 48) or (photoStep.toLong() shl 40) or ((gIndex + 1L) shl 24) or ((active + 1L) shl 16) or (pop.toLong() shl 8) or hookPop.toLong()
    }

    /** The topmost layer showing at time [t] under the point (px, py), allowing for its rotation. */
    fun layerAt(t: Double, px: Float, py: Float, width: Int, height: Int): com.dawray.edity.plan.Layer? =
        plan.layers.lastOrNull { l ->
            if (t < l.start || t >= l.end) return@lastOrNull false
            val r = layerPainter.bounds(l, width, height)
            val a = Math.toRadians(-l.rotation)
            val dx = px - r.centerX()
            val dy = py - r.centerY()
            val lx = (dx * Math.cos(a) - dy * Math.sin(a)).toFloat() + r.centerX()
            val ly = (dx * Math.sin(a) + dy * Math.cos(a)).toFloat() + r.centerY()
            val slop = width * 0.03f
            lx >= r.left - slop && lx <= r.right + slop && ly >= r.top - slop && ly <= r.bottom + slop
        }

    fun layerBounds(layer: com.dawray.edity.plan.Layer, width: Int, height: Int): RectF = layerPainter.bounds(layer, width, height)

    fun draw(canvas: Canvas, t: Double, width: Int, height: Int) {
        drawPhoto(canvas, t, width, height)
        for (layer in plan.layers) if (t >= layer.start && t < layer.end) layerPainter.draw(canvas, layer, width, height)
        drawHook(canvas, t, width, height)
        drawCaption(canvas, t, width, height)
    }

    private fun drawCaption(canvas: Canvas, t: Double, width: Int, height: Int) {
        val g = Captions.at(groups, t) ?: return
        val style = captionStyle
        val size = width * style.size
        val maxWidth = width * (Layout.SAFE.right - Layout.SAFE.left).toFloat()
        fill.typeface = captionFont
        stroke.typeface = captionFont
        fill.textSize = size
        val texts = g.words.map { if (style.uppercase) it.text.uppercase() else it.text }
        var widths = texts.map { fill.measureText(it) }
        val space = fill.measureText(" ")
        var total = widths.sum() + space * (g.words.size - 1)
        // Shrink long groups so they stay inside the safe zone.
        val fit = if (total > maxWidth) maxWidth / total else 1f
        fill.textSize = size * fit
        stroke.textSize = size * fit
        stroke.strokeWidth = size * fit * 0.16f
        widths = texts.map { fill.measureText(it) }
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
        style.box?.let { color ->
            val padX = fill.textSize * 0.45f
            val padY = fill.textSize * 0.3f
            box.color = color
            canvas.drawRoundRect(
                RectF(x - padX, cy - fill.textSize * 0.62f - padY, x + total + padX, cy + fill.textSize * 0.55f + padY),
                fill.textSize * 0.3f, fill.textSize * 0.3f, box,
            )
            box.color = GOLDEN
        }
        texts.forEachIndexed { i, w ->
            if (style.outline) canvas.drawText(w, x, baseline, stroke)
            else if (style.box == null) fill.setShadowLayer(fill.textSize * 0.12f, 0f, fill.textSize * 0.05f, 0x99000000.toInt())
            fill.color = if (i == active) style.active else style.text
            canvas.drawText(w, x, baseline, fill)
            fill.clearShadowLayer()
            x += widths[i] + fill.measureText(" ")
        }
        fill.typeface = typeface
        stroke.typeface = typeface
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
        if (o.full) {
            // A cut-away: fills the frame, fades in and out quickly, no frame or border.
            photoPaint.alpha = (255 * amount).toInt().coerceIn(0, 255)
            canvas.drawBitmap(bmp, cropRect(bmp.width, bmp.height, rect.width() / rect.height()), rect, photoPaint)
            return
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

    private val hookStyle = hook?.look?.let(CaptionStyles::from)
    private val hookFont: Typeface = hookStyle?.let { layerPainter.typeface(it.font) } ?: typeface

    private fun drawHook(canvas: Canvas, t: Double, width: Int, height: Int) {
        val h = hook ?: return
        if (t < h.start || t >= h.end) return
        val style = hookStyle
        val maxWidth = width * 0.74f - width * 0.08f
        fill.typeface = hookFont
        stroke.typeface = hookFont
        fill.textSize = width * (style?.size ?: 0.062f)
        val text = if (style?.uppercase == true) h.text.uppercase() else h.text
        val lines = wrap(text, maxWidth)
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
        // Learned look: its own box (or none). Default: white on a dark box, no yellow.
        val boxColor = if (style == null) HOOK_BOX else style.box
        boxColor?.let {
            box.color = it
            canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), width * 0.03f, width * 0.03f, box)
            box.color = GOLDEN
        }
        stroke.textSize = fill.textSize
        stroke.strokeWidth = fill.textSize * 0.16f
        fill.color = style?.text ?: WHITE
        lines.forEachIndexed { i, line ->
            val lw = fill.measureText(line)
            val x = (width - lw) / 2f
            val y = top + padY + lineH * (i + 1) - lineH * 0.25f
            if (style != null && style.outline && style.box == null) canvas.drawText(line, x, y, stroke)
            else if (boxColor == null) fill.setShadowLayer(fill.textSize * 0.12f, 0f, fill.textSize * 0.05f, 0x99000000.toInt())
            canvas.drawText(line, x, y, fill)
            fill.clearShadowLayer()
        }
        fill.typeface = typeface
        stroke.typeface = typeface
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
        const val HOOK_BOX = 0xCC000000.toInt()
    }
}
