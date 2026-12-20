package com.dawray.edity.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import com.dawray.edity.R
import com.dawray.edity.plan.Layer
import java.io.File

/** Fonts offered in the Text tool and captions: id to name (details in presets/PresetLibrary). */
val LayerFonts: List<Pair<String, String>> = com.dawray.edity.presets.PresetLibrary.fonts.map { it.id to it.name }

/** The bundled font file for a font id, or null for system fonts and Montserrat (an asset). */
fun fontRes(id: String): Int? = when (id) {
    "poppins" -> R.font.poppins_extrabold
    "bebas" -> R.font.bebas_neue
    "anton" -> R.font.anton
    "archivo" -> R.font.archivo_black
    "bangers" -> R.font.bangers
    "luckiest" -> R.font.luckiest_guy
    "lilita" -> R.font.lilita_one
    "titan" -> R.font.titan_one
    "bungee" -> R.font.bungee
    "righteous" -> R.font.righteous
    "marker" -> R.font.permanent_marker
    "pacifico" -> R.font.pacifico
    "oswald" -> R.font.oswald_bold
    "inter" -> R.font.inter_extrabold
    "playfair" -> R.font.playfair_extrabold
    "caveat" -> R.font.caveat
    "classic" -> R.font.nunito
    else -> null
}

/** Text colours offered in the Text tool. */
val LayerColors = listOf("#FFFFFF", "#000000", "#F5B82E", "#FF5A5F", "#4DA3FF", "#3DDC97", "#FF7AD9", "#FFE14D")

/**
 * Draws one layer (text, sticker, photo or doodle) into a frame. Used by the
 * preview and the export, so both look the same.
 */
class LayerPainter(private val context: Context, private val dir: File?) {
    private val typefaces = HashMap<String, Typeface>()
    private val pictures = HashMap<String, Bitmap?>()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; color = Color.BLACK }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun typeface(font: String, weight: Int = 800): Typeface = typefaces.getOrPut("$font@$weight") {
        when (font) {
            "clean" -> Typeface.create("sans-serif-medium", Typeface.BOLD)
            "serif" -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            "mono" -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            "hand" -> Typeface.create("cursive", Typeface.BOLD)
            "montserrat" -> runCatching {
                Typeface.Builder(context.assets, "fonts/montserrat.ttf").setFontVariationSettings("'wght' ${weight.coerceIn(100, 900)}").build()
            }.getOrNull() ?: Typeface.DEFAULT_BOLD
            "classic" -> {
                val base = ResourcesCompat.getFont(context, R.font.nunito) ?: Typeface.DEFAULT_BOLD
                if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, 900, false) else Typeface.create(base, Typeface.BOLD)
            }
            else -> fontRes(font)?.let { runCatching { ResourcesCompat.getFont(context, it) }.getOrNull() } ?: run {
                // Unknown id (an older project or a learned font we don't have): the classic font.
                val base = ResourcesCompat.getFont(context, R.font.nunito) ?: Typeface.DEFAULT_BOLD
                if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, 900, false) else Typeface.create(base, Typeface.BOLD)
            }
        }
    }

    /**
     * [font] at a weight (100..900). Variable fonts (Montserrat, Inter) are
     * drawn at that exact weight; other fonts keep their own.
     */
    fun typeface(font: String, weight: Int): Typeface {
        if (font !in com.dawray.edity.style.FontMatch.variable || Build.VERSION.SDK_INT < 26) return typeface(font)
        val w = (weight / 100 * 100).coerceIn(100, 900)
        return typefaces.getOrPut("$font@$w") {
            runCatching {
                Typeface.Builder(context.assets, "fonts/$font.ttf").setFontVariationSettings("'wght' $w").build()
            }.getOrNull() ?: typeface(font)
        }
    }

    private fun picture(file: String): Bitmap? = pictures.getOrPut(file) {
        dir?.let { d -> File(d, file).takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) } }
    }

    private fun lines(layer: Layer) = layer.text.ifBlank { " " }.split("\n")

    private fun setUpText(layer: Layer, width: Int) {
        text.typeface = typeface(if (layer.kind == Layer.STICKER) "clean" else layer.font)
        text.textSize = (layer.scale * width).toFloat()
        text.color = parseColor(layer.color)
        outline.typeface = text.typeface
        outline.textSize = text.textSize
        outline.strokeWidth = text.textSize * 0.14f
    }

    /** The layer's box before rotation, in pixels. */
    fun bounds(layer: Layer, width: Int, height: Int): RectF {
        val cx = (layer.x * width).toFloat()
        val cy = (layer.y * height).toFloat()
        val (w, h) = when (layer.kind) {
            Layer.TEXT, Layer.STICKER -> {
                setUpText(layer, width)
                val ls = lines(layer)
                val pad = if (layer.bg == "box") text.textSize * 0.5f else text.textSize * 0.15f
                (ls.maxOf { text.measureText(it) } + pad * 2) to (ls.size * text.textSize * 1.2f + pad)
            }
            else -> {
                val w = (layer.scale * width).toFloat()
                w to (w / layer.aspect.coerceAtLeast(0.05)).toFloat()
            }
        }
        return RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
    }

    fun draw(canvas: Canvas, layer: Layer, width: Int, height: Int) {
        val r = bounds(layer, width, height)
        canvas.save()
        canvas.rotate(layer.rotation.toFloat(), r.centerX(), r.centerY())
        when (layer.kind) {
            Layer.TEXT, Layer.STICKER -> drawText(canvas, layer, r, width)
            else -> picture(layer.file)?.let { canvas.drawBitmap(it, null, r, picturePaint) }
        }
        canvas.restore()
    }

    private fun drawText(canvas: Canvas, layer: Layer, r: RectF, width: Int) {
        setUpText(layer, width)
        val ls = lines(layer)
        val lineH = text.textSize * 1.2f
        if (layer.kind == Layer.TEXT && layer.bg == "box") {
            // Dark box behind light text, light box behind dark text.
            boxPaint.color = if (luminance(text.color) > 0.5) 0xE6000000.toInt() else 0xF2FFFFFF.toInt()
            canvas.drawRoundRect(r, text.textSize * 0.3f, text.textSize * 0.3f, boxPaint)
        }
        val pad = if (layer.bg == "box") text.textSize * 0.5f else text.textSize * 0.15f
        val top = r.top + (r.height() - ls.size * lineH) / 2
        ls.forEachIndexed { i, line ->
            val lw = text.measureText(line)
            val x = when (layer.align) {
                "left" -> r.left + pad
                "right" -> r.right - pad - lw
                else -> r.centerX() - lw / 2
            }
            val baseline = top + lineH * i + text.textSize * 0.95f
            if (layer.kind == Layer.TEXT) when (layer.bg) {
                "outline" -> canvas.drawText(line, x, baseline, outline)
                "shadow" -> text.setShadowLayer(text.textSize * 0.12f, 0f, text.textSize * 0.05f, 0x99000000.toInt())
            }
            canvas.drawText(line, x, baseline, text)
            text.clearShadowLayer()
        }
    }

    companion object {
        fun parseColor(hex: String): Int = runCatching { Color.parseColor(hex) }.getOrDefault(Color.WHITE)

        private fun luminance(c: Int): Double =
            (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255.0
    }
}
