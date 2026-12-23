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
    /** Photos already opened. The preview hands the same map to every new painter, so dragging doesn't re-read files. */
    private val photos: MutableMap<String, Bitmap?> = mutableMapOf(),
) {
    /** Where the title and the caption were last drawn, or null when they weren't. For tapping them in the preview. */
    var titleRect: RectF? = null
        private set
    var captionRect: RectF? = null
        private set

    /** The first word (its place in plan.words) of the caption showing at [t]. */
    fun captionAt(t: Double): Int? = Captions.at(groups, t)?.words?.first()?.index

    /** The photo showing at [t] under a point, as its place in plan.overlays. */
    fun photoAt(t: Double, px: Float, py: Float, width: Int, height: Int): Int? = plan.overlays.indices.lastOrNull { i ->
        val o = plan.overlays[i]
        t >= o.t && t < o.t + o.d && photoRect(o, width, height).contains(px, py)
    }

    fun photoRect(o: com.dawray.edity.plan.Overlay, width: Int, height: Int): RectF {
        val (x, y, w, h) = o.box
        return RectF((x * width).toFloat(), (y * height).toFloat(), ((x + w) * width).toFloat(), ((y + h) * height).toFloat())
    }

    private val captionStyle = CaptionStyles.of(plan.captions)
    private val groups = if (plan.captions == null) emptyList() else Captions.forStyle(Timeline(plan).words(), captionStyle)
    private val captionsY = plan.captions?.y ?: 0.66
    private val captionFont: Typeface = layerPainter.typeface(captionStyle.font, captionStyle.weight)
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
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLACK }

    private fun photo(file: String): Bitmap? = photos.getOrPut(file) {
        dir?.let { d -> File(d, file).takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) } }
    }

    /** Every photo showing at [t]: groups have two or three at once. */
    private fun activeOverlays(t: Double) = plan.overlays.filter { t >= it.t && t < it.t + it.d }

    /** Changes whenever what's drawn changes, so the export only redraws when it must. */
    fun stateKey(t: Double): Long {
        val g = Captions.at(groups, t)
        val gIndex = g?.let { groups.indexOf(it) } ?: -1
        val active = g?.activeIndex(t) ?: -1
        val pop = if (g != null) (((t - g.start) / POP_TIME).coerceIn(0.0, 1.0) * 8).toInt() else 0
        val hookPop = if (hook != null && t >= hook.start && t < hook.end) (((t - hook.start) / POP_TIME).coerceIn(0.0, 1.0) * 8).toInt() + 1 else 0
        var photoStep = 0L
        for (o in activeOverlays(t)) {
            val local = t - o.t
            val step = when {
                local < PHOTO_POP -> (local / PHOTO_POP * 12).toInt()
                o.look != CLUSTER && local > o.d - PHOTO_POP -> 13 + ((local - (o.d - PHOTO_POP)) / PHOTO_POP * 12).toInt()
                else -> 12
            }
            photoStep = photoStep * 31 + (plan.overlays.indexOf(o) + 1) * 32 + step
        }
        // Mixed together rather than packed in bits, so long videos with many photos can't collide.
        var key = 17L
        fun mix(v: Long) { key = key * 1_000_003L + v }
        plan.layers.forEachIndexed { i, l -> if (t >= l.start && t < l.end) mix(i + 1L) }
        mix(-1); mix(photoStep); mix(gIndex.toLong()); mix(active.toLong()); mix(pop.toLong()); mix(hookPop.toLong())
        return key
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
        titleRect = null
        captionRect = null
        for (o in activeOverlays(t)) drawPhoto(canvas, o, t, width, height)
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
        fill.letterSpacing = style.letterSpacing
        stroke.letterSpacing = style.letterSpacing
        val texts = g.words.map { if (style.uppercase) it.text.uppercase() else it.text }

        // Lay the words out on one line, or two when the style wraps; shrink if it still doesn't fit.
        fun layout(textSize: Float): Pair<List<List<Int>>, Float> {
            fill.textSize = textSize
            val widths = texts.map { fill.measureText(it) }
            val space = fill.measureText(" ")
            val total = widths.sum() + space * (texts.size - 1)
            val rows = if (style.lines >= 2 && texts.size >= 2 && total > maxWidth * 0.62f) {
                // Split where the two lines come out most even.
                val split = (1 until texts.size).minByOrNull { k ->
                    val a = widths.take(k).sum() + space * (k - 1)
                    val b = widths.drop(k).sum() + space * (texts.size - k - 1)
                    kotlin.math.abs(a - b)
                }!!
                listOf((0 until split).toList(), (split until texts.size).toList())
            } else {
                listOf(texts.indices.toList())
            }
            val widest = rows.maxOf { r -> r.sumOf { widths[it].toDouble() }.toFloat() + space * (r.size - 1) }
            return rows to widest
        }
        var (rows, widest) = layout(size)
        val fit = if (widest > maxWidth) maxWidth / widest else 1f
        if (fit < 1f) layout(size * fit).also { rows = it.first; widest = it.second }
        val textSize = size * fit
        fill.textSize = textSize
        stroke.textSize = textSize
        stroke.strokeWidth = textSize * style.stroke
        stroke.color = style.strokeColor
        val widths = texts.map { fill.measureText(it) }
        val space = fill.measureText(" ")

        // How the caption comes in.
        val local = (t - g.start) / POP_TIME
        val anim = Zooms.easeOutCubic(local)
        var scale = 1f
        var alpha = 1f
        var dy = 0f
        when (style.animation) {
            "pop" -> scale = (0.8 + 0.2 * backOut(local.coerceIn(0.0, 1.0))).toFloat()
            "fade" -> alpha = anim.toFloat()
            "slide" -> { dy = (1 - anim).toFloat() * textSize * 0.6f; alpha = anim.toFloat() }
        }
        // While a photo shows, captions move to the spot planned for it.
        val cy = ((activeOverlays(t).firstNotNullOfOrNull { it.captionY } ?: captionsY) * height).toFloat() + dy
        val lineH = textSize * 1.12f
        val firstBaseline = cy - lineH * (rows.size - 1) / 2f + textSize * 0.35f
        captionRect = RectF((width - widest) / 2f - textSize * 0.4f, firstBaseline - textSize * 1.15f, (width + widest) / 2f + textSize * 0.4f, firstBaseline + lineH * (rows.size - 1) + textSize * 0.45f)
        val active = g.activeIndex(t)
        val shown = if (style.animation == "word") active else texts.size - 1

        canvas.save()
        canvas.scale(scale, scale, width / 2f, cy)
        style.box?.let { color ->
            val padX = textSize * 0.45f
            val padY = textSize * 0.3f
            box.color = color
            box.alpha = (android.graphics.Color.alpha(color) * alpha).toInt()
            val left = (width - widest) / 2f
            canvas.drawRoundRect(
                RectF(left - padX, firstBaseline - textSize * 0.97f - padY, left + widest + padX, firstBaseline + lineH * (rows.size - 1) + textSize * 0.2f + padY),
                textSize * 0.3f, textSize * 0.3f, box,
            )
            box.color = GOLDEN
        }
        // Where each word sits.
        val xs = FloatArray(texts.size)
        val ys = FloatArray(texts.size)
        rows.forEachIndexed { r, row ->
            val rowW = row.sumOf { widths[it].toDouble() }.toFloat() + space * (row.size - 1)
            var x = (width - rowW) / 2f
            row.forEach { i -> xs[i] = x; ys[i] = firstBaseline + lineH * r; x += widths[i] + space }
        }
        val a = (255 * alpha).toInt().coerceIn(0, 255)
        val shadowOn = style.shadow > 0.01f && style.box == null
        fun shadowOn(p: Paint) {
            if (shadowOn) p.setShadowLayer(textSize * (0.05f + 0.1f * style.shadow), 0f, textSize * 0.06f * style.shadow, android.graphics.Color.argb((a * (0.35f + 0.55f * style.shadow)).toInt(), 0, 0, 0))
        }
        // The word being said: a box behind it, or bigger.
        fun wordScale(i: Int) = if (style.highlight == "scale" && i == active) 1.15f else 1f
        if (style.highlight == "box" && active <= shown) {
            box.color = style.activeBox ?: style.active
            box.alpha = (android.graphics.Color.alpha(box.color) * alpha).toInt()
            val pad = textSize * 0.14f
            canvas.drawRoundRect(
                RectF(xs[active] - pad, ys[active] - textSize * 0.8f, xs[active] + widths[active] + pad, ys[active] + textSize * 0.18f),
                textSize * 0.16f, textSize * 0.16f, box,
            )
            box.color = GOLDEN
        }
        // Outlines first, so no outline covers the next word's letters.
        if (style.outline && style.stroke > 0f) {
            stroke.alpha = a
            shadowOn(stroke)
            for (i in 0..shown) drawWord(canvas, texts[i], xs[i], ys[i], widths[i], wordScale(i), stroke)
            stroke.clearShadowLayer()
        }
        for (i in 0..shown) {
            fill.color = when {
                i == active && style.highlight == "color" -> style.active
                // Karaoke: words wait in grey and turn white as they're said.
                i > active && style.highlight == "fill" -> style.dim
                else -> style.text
            }
            fill.alpha = a
            if (!(style.outline && style.stroke > 0f)) shadowOn(fill)
            drawWord(canvas, texts[i], xs[i], ys[i], widths[i], wordScale(i), fill)
            fill.clearShadowLayer()
        }
        fill.typeface = typeface
        stroke.typeface = typeface
        fill.letterSpacing = 0f
        stroke.letterSpacing = 0f
        fill.alpha = 255
        stroke.color = BLACK
        canvas.restore()
    }

    private fun drawWord(canvas: Canvas, text: String, x: Float, y: Float, w: Float, scale: Float, paint: Paint) {
        if (scale == 1f) { canvas.drawText(text, x, y, paint); return }
        canvas.save()
        canvas.scale(scale, scale, x + w / 2f, y - paint.textSize * 0.35f)
        canvas.drawText(text, x, y, paint)
        canvas.restore()
    }

    /** Ease out with a little overshoot (a pop). */
    private fun backOut(x: Double): Double {
        val c = 1.70158
        val p = x - 1
        return 1 + (c + 1) * p * p * p + c * p * p
    }

    private fun drawPhoto(canvas: Canvas, o: com.dawray.edity.plan.Overlay, t: Double, width: Int, height: Int) {
        val bmp = photo(o.file) ?: return
        val rect = photoRect(o, width, height)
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
        if (o.look == CLUSTER) {
            // One of a group: pops up with a little bounce, leans a bit, and leaves with the shot (no fade).
            val p = (local / PHOTO_POP).coerceIn(0.0, 1.0)
            val s = (0.72 + 0.28 * backOut(p)).toFloat()
            val r = width * 0.022f
            canvas.save()
            canvas.rotate(o.tilt.toFloat(), rect.centerX(), rect.centerY())
            canvas.scale(s, s, rect.centerX(), rect.centerY())
            photoPaint.alpha = (255 * (p * 3).coerceAtMost(1.0)).toInt()
            shade.setShadowLayer(width * 0.018f, 0f, width * 0.006f, android.graphics.Color.argb((photoPaint.alpha * 0.45f).toInt(), 0, 0, 0))
            shade.alpha = photoPaint.alpha
            canvas.drawRoundRect(rect, r, r, shade)
            val clip = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
            canvas.clipPath(clip)
            canvas.drawBitmap(bmp, cropRect(bmp.width, bmp.height, rect.width() / rect.height()), rect, photoPaint)
            canvas.restore()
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
    private val hookFont: Typeface = hookStyle?.let { layerPainter.typeface(it.font, it.weight) } ?: typeface

    private fun drawHook(canvas: Canvas, t: Double, width: Int, height: Int) {
        val h = hook ?: return
        if (t < h.start || t >= h.end) return
        val style = hookStyle
        // Without a box behind it, a title can use nearly the full width (the owner's runs from 8% to 92%).
        val maxWidth = if (style != null && style.box == null) width * 0.86f else width * 0.66f
        fill.typeface = hookFont
        stroke.typeface = hookFont
        fill.textSize = width * (style?.size ?: 0.062f)
        val text = if (style?.uppercase == true) h.text.uppercase() else h.text
        // A one-line title shrinks a little before it breaks onto a second line.
        if (style?.lines == 1) {
            val w = fill.measureText(text)
            if (w > maxWidth) fill.textSize *= maxOf(maxWidth / w * 0.99f, 0.72f)
        }
        val lines = balanced(text, maxWidth)
        val lineH = fill.textSize * 1.2f
        val padX = width * 0.04f
        val padY = width * 0.025f
        val textW = lines.maxOf { fill.measureText(it) }
        val boxW = textW + padX * 2
        val boxH = lineH * lines.size + padY * 2
        val top = (h.top * height).toFloat()
        val left = (width - boxW) / 2f
        titleRect = RectF(left, top, left + boxW, top + boxH)
        val pop = Zooms.easeOutCubic((t - h.start) / POP_TIME)
        val scale = if (style?.animation == "none") 1f else (0.8 + 0.2 * pop).toFloat()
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
        stroke.strokeWidth = fill.textSize * (style?.stroke ?: 0.16f)
        stroke.color = style?.strokeColor ?: BLACK
        fill.color = style?.text ?: WHITE
        lines.forEachIndexed { i, line ->
            val lw = fill.measureText(line)
            val x = (width - lw) / 2f
            val y = top + padY + lineH * (i + 1) - lineH * 0.25f
            if (style != null && style.outline && style.stroke > 0f && style.box == null) canvas.drawText(line, x, y, stroke)
            else if (boxColor == null) fill.setShadowLayer(fill.textSize * 0.14f, 0f, fill.textSize * 0.04f, 0xB3000000.toInt())
            canvas.drawText(line, x, y, fill)
            fill.clearShadowLayer()
        }
        fill.typeface = typeface
        stroke.typeface = typeface
        canvas.restore()
    }

    /** Two lines of about the same length, so a title never leaves one word alone underneath. */
    private fun balanced(text: String, maxWidth: Float): List<String> {
        val lines = wrap(text, maxWidth)
        if (lines.size != 2) return lines
        val words = text.split(" ")
        return (1 until words.size)
            .map { listOf(words.take(it).joinToString(" "), words.drop(it).joinToString(" ")) }
            .minBy { pair -> pair.maxOf { fill.measureText(it) } }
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
        const val POP_TIME = 0.15
        const val PHOTO_POP = 0.15
        const val CLUSTER = "cluster"
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val GOLDEN = 0xFFF5B82E.toInt()
        const val NAVY = 0xFF0E1A33.toInt()
        const val HOOK_BOX = 0xCC000000.toInt()
    }
}
