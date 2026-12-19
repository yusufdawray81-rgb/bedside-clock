package com.dawray.edity.style

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.dawray.edity.audio.Beats
import com.dawray.edity.transcribe.AudioDecoder
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

/**
 * Studies one reference video on the phone: cut speed and punch-ins from the
 * frames, caption look with on-device text recognition, music level and tempo
 * from the sound, and the colour. Slow (about a minute a video) and blocking.
 */
class RefAnalyzer(private val context: Context) {
    fun analyse(video: File, onProgress: (Float) -> Unit): RefStats {
        val r = MediaMetadataRetriever()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            r.setDataSource(video.path)
            val duration = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
            val length = duration.coerceAtMost(MAX_SECONDS)
            val count = (length / STEP).toInt().coerceAtLeast(1)
            val thumbs = ArrayList<FloatArray>(count)
            val lines = mutableListOf<TextLine>()
            var read = 0
            var sat = 0.0; var bright = 0.0; var warm = 0.0
            for (i in 0 until count) {
                onProgress(0.85f * i / count)
                val t = i * STEP
                val frame = frame(r, t) ?: continue
                thumbs += thumb(frame)
                val (s, b, w) = colour(frame)
                sat += s; bright += b; warm += w
                if (i % OCR_EVERY == 0) {
                    read++
                    lines += readText(recognizer, frame, read)
                }
                frame.recycle()
            }
            val n = thumbs.size.coerceAtLeast(1)
            val motion = FrameMath.motion(thumbs, STEP)
            val seen = thumbs.size * STEP
            val captions = CaptionReader.summarise(lines, read)

            onProgress(0.9f)
            val audio = runCatching { AudioDecoder.decode(context, Uri.fromFile(video), AUDIO_RATE, MAX_SECONDS) }.getOrDefault(FloatArray(0))
            val musicDb = if (audio.isEmpty()) null else FrameMath.musicDb(FrameMath.levels(audio, AUDIO_RATE / 10))
            val bpm = if (musicDb != null && audio.size > AUDIO_RATE * 8) runCatching { Beats.detect(audio, AUDIO_RATE).bpm }.getOrNull() else null
            onProgress(1f)
            return RefStats(
                duration = duration,
                shotLength = FrameMath.shotLength(motion.cuts, seen),
                zoomsPerMinute = if (seen > 0) motion.zooms.size / (seen / 60.0) else 0.0,
                zoomScale = StyleLearner.median(motion.zoomScales),
                caption = captions?.first,
                captionY = captions?.second,
                musicDb = musicDb,
                bpm = bpm,
                saturation = sat / n,
                brightness = bright / n,
                warmth = warm / n,
            )
        } finally {
            r.release()
            recognizer.close()
        }
    }

    private fun frame(r: MediaMetadataRetriever, t: Double): Bitmap? = runCatching {
        val us = (t * 1_000_000).toLong()
        if (Build.VERSION.SDK_INT >= 27) {
            r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, FRAME_W, FRAME_W * 2)
        } else {
            r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)?.let { full ->
                val h = (full.height * FRAME_W.toFloat() / full.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(full, FRAME_W, h, true).also { if (it !== full) full.recycle() }
            }
        }
    }.getOrNull()

    /** A small greyscale copy for cut and zoom detection. */
    private fun thumb(frame: Bitmap): FloatArray {
        val s = FrameMath.SIZE
        val small = Bitmap.createScaledBitmap(frame, s, s, true)
        val px = IntArray(s * s)
        small.getPixels(px, 0, s, 0, 0, s, s)
        if (small !== frame) small.recycle()
        return FloatArray(px.size) { (FrameMath.luminance(px[it]) / 255.0).toFloat() }
    }

    /** Average saturation, brightness and warmth of a frame. */
    private fun colour(frame: Bitmap): Triple<Double, Double, Double> {
        val small = Bitmap.createScaledBitmap(frame, 24, 24, true)
        val px = IntArray(24 * 24)
        small.getPixels(px, 0, 24, 0, 0, 24, 24)
        if (small !== frame) small.recycle()
        var s = 0.0; var b = 0.0; var w = 0.0
        for (c in px) {
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val bl = c and 0xFF
            s += FrameMath.saturation(r, g, bl)
            b += FrameMath.luminance(c) / 255.0
            w += FrameMath.warmth(r, bl)
        }
        return Triple(s / px.size, b / px.size, w / px.size)
    }

    /** Lines of text in a frame, with their colours read from the pixels. */
    private fun readText(recognizer: com.google.mlkit.vision.text.TextRecognizer, frame: Bitmap, index: Int): List<TextLine> {
        val result = runCatching { Tasks.await(recognizer.process(InputImage.fromBitmap(frame, 0))) }.getOrNull() ?: return emptyList()
        val w = frame.width
        val h = frame.height
        return result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            if (box.height() < w * 0.02 || line.text.count { it.isLetter() } < 2) return@mapNotNull null
            // The ring of pixels just outside the line is the background (or the caption box).
            val pad = (box.height() * 0.25f).toInt().coerceAtLeast(2)
            val ring = ring(frame, box.left - pad, box.top - pad, box.right + pad, box.bottom + pad)
            val boxColor = CaptionReader.box(ring)
            val bg = boxColor ?: CaptionReader.average(ring)
            val inks = line.elements.mapNotNull { e ->
                val b = e.boundingBox ?: return@mapNotNull null
                CaptionReader.word(pixels(frame, b.left, b.top, b.right, b.bottom), bg)
            }
            if (inks.isEmpty()) return@mapNotNull null
            val main = inks.groupingBy { CaptionReader.quantise(it.color) }.eachCount().maxByOrNull { it.value }!!.key
            val accent = inks.map { CaptionReader.quantise(it.color) }.firstOrNull { FrameMath.distance(it, main) > 90 }
            val letters = line.text.filter { it.isLetter() }
            TextLine(
                frame = index,
                centerY = box.exactCenterY().toDouble() / h,
                height = box.height().toDouble() / w,
                words = line.elements.size,
                uppercase = letters.isNotEmpty() && letters.count { it.isUpperCase() } >= letters.length * 0.8,
                text = main,
                accent = accent,
                outline = inks.count { it.outline } * 2 >= inks.size,
                box = boxColor,
                heavy = inks.count { it.heavy } * 2 >= inks.size,
            )
        }
    }

    private fun pixels(bmp: Bitmap, l: Int, t: Int, r: Int, b: Int): IntArray {
        val left = l.coerceIn(0, bmp.width - 1)
        val top = t.coerceIn(0, bmp.height - 1)
        val w = (r.coerceIn(left + 1, bmp.width) - left)
        val h = (b.coerceIn(top + 1, bmp.height) - top)
        val out = IntArray(w * h)
        bmp.getPixels(out, 0, w, left, top, w, h)
        return out
    }

    /** Pixels along the edge of a rectangle (2 px thick). */
    private fun ring(bmp: Bitmap, l: Int, t: Int, r: Int, b: Int): IntArray {
        val left = l.coerceIn(0, bmp.width - 1)
        val top = t.coerceIn(0, bmp.height - 1)
        val right = r.coerceIn(left + 1, bmp.width)
        val bottom = b.coerceIn(top + 1, bmp.height)
        val out = ArrayList<Int>()
        for (x in left until right step 2) {
            out += bmp.getPixel(x, top)
            out += bmp.getPixel(x, bottom - 1)
        }
        for (y in top until bottom step 2) {
            out += bmp.getPixel(left, y)
            out += bmp.getPixel(right - 1, y)
        }
        return out.toIntArray()
    }

    companion object {
        /** Seconds between frames looked at. */
        const val STEP = 1.0 / 3
        /** Read text on every third frame (once a second). */
        const val OCR_EVERY = 3
        const val MAX_SECONDS = 90.0
        const val FRAME_W = 540
        const val AUDIO_RATE = 16_000
    }
}
