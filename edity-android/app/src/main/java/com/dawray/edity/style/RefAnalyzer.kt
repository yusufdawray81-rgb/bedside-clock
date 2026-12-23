package com.dawray.edity.style

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.os.Build
import com.dawray.edity.look.Box
import com.dawray.edity.render.LayerPainter
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

/**
 * Studies one reference video on the phone, frame by frame:
 * - cuts and punch-ins (when each cut happens, part by part),
 * - captions, the opening title and the closing line (text recognition:
 *   font, colours, size, position, words per line),
 * - pictures: full-screen cut-aways or cards beside the face, where they sit,
 *   how long they stay, and what they show (image labelling),
 * - the colour and mood,
 * - transitions at the cuts, text that pops up mid-video, and the sound
 *   effects on cuts, zooms, pictures and pop-ups.
 * Music is not studied. Slow (a minute or two a video) and blocking.
 */
class RefAnalyzer(private val context: Context) {
    private val painter = LayerPainter(context, null)
    private val shapes = HashMap<String, FontShape?>()

    fun analyse(video: File, onProgress: (Float) -> Unit): RefStats {
        val r = MediaMetadataRetriever()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val faceDetector = FaceDetection.getClient(
            FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setMinFaceSize(0.15f).build(),
        )
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build())
        try {
            r.setDataSource(video.path)
            val duration = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
            val length = duration.coerceAtMost(MAX_SECONDS)
            val count = (length / STEP).toInt().coerceAtLeast(1)
            val thumbs = ArrayList<FloatArray>(count)
            val faces = ArrayList<Box?>(count)
            val times = ArrayList<Double>(count)
            // Every frame, small: exact cuts and photo cards.
            val walk = FrameWalk.read(video, MAX_SECONDS) { p -> onProgress(0.3f * p) }
            val base = if (walk != null) 0.3f else 0f
            val lines = mutableListOf<TextLine>()
            var read = 0
            var sat = 0.0; var bright = 0.0; var warm = 0.0
            for (i in 0 until count) {
                onProgress(base + (0.9f - base) * i / count)
                val t = i * STEP
                val frame = frame(r, t) ?: continue
                thumbs += thumb(frame)
                times += t
                faces += face(faceDetector, frame)
                val (s, b, w) = colour(frame)
                sat += s; bright += b; warm += w
                if (i % OCR_EVERY == 0) {
                    read++
                    lines += readText(recognizer, frame, read, t)
                }
                frame.recycle()
            }
            val n = thumbs.size.coerceAtLeast(1)
            val seen = thumbs.size * STEP
            val motion = FrameMath.motion(thumbs, STEP)
            val fineCuts = walk?.let { Shots.cuts(it.thumbs, it.times) }
            val roughCaptionY = CaptionReader.summarise(lines, read)?.second
            val cards = walk?.let { Shots.cards(it.thumbs, it.times, fineCuts.orEmpty(), roughCaptionY) }
            val found = if (cards == null) {
                Structure.pictures(thumbs, faces, STEP)
            } else {
                (Structure.pictures(thumbs, faces, STEP, withCards = false) + cards.map { c ->
                    PictureEvent(c.t, c.d, false, listOf(c.box.left, c.box.top, c.box.width, c.box.height)) to ((c.t + c.d / 2) / STEP).toInt()
                }).sortedBy { it.first.t }
            }

            // Label what each picture shows, from a frame in its middle.
            onProgress(0.93f)
            val pictures = found.map { (event, index) ->
                val labels = runCatching {
                    val f = frame(r, times.getOrElse(index) { event.t }) ?: return@runCatching emptyList<String>()
                    val crop = if (event.full) f else cropTo(f, event.box)
                    val out = Tasks.await(labeler.process(InputImage.fromBitmap(crop, 0))).sortedByDescending { it.confidence }.take(3).map { it.text }
                    if (crop !== f) crop.recycle()
                    f.recycle()
                    out
                }.getOrDefault(emptyList())
                event.copy(labels = labels)
            }
            val captions = CaptionReader.summarise(lines, read)
            val cuts = if (fineCuts != null) Structure.cutsWithoutPictures(fineCuts, pictures.filter { it.full }, STEP) else Structure.cutsWithoutPictures(motion.cuts, pictures, STEP)
            val framing = Shots.framing(cuts, times.zip(faces), seen)
            // A closer or wider shot on a cut is framing, not a punch-in.
            val zooms = motion.zooms.filter { z -> cuts.none { kotlin.math.abs(it - z) <= STEP * 1.1 } }
            val title = Structure.title(lines, captions?.second, seen)
            val ending = Structure.ending(lines, captions?.second, seen)

            // Transitions: look closely at the frames around each cut.
            onProgress(0.95f)
            val looked = if (cuts.size <= MAX_TRANSITIONS) cuts else cuts.indices.filter { it % ((cuts.size + MAX_TRANSITIONS - 1) / MAX_TRANSITIONS) == 0 }.map { cuts[it] }
            val transitions = looked.map { c ->
                val frames = (0..TRANSITION_FRAMES).mapNotNull { k ->
                    val t = c - (if (fineCuts != null) STEP / 2 else STEP) - 0.05 + k * (STEP + 0.1) / TRANSITION_FRAMES
                    frame(r, t.coerceAtLeast(0.0))?.let { f -> thumb(f).also { f.recycle() } }
                }
                val (kind, d) = Moments.transition(frames, (STEP + 0.1) / TRANSITION_FRAMES)
                TransitionEvent(c, kind, d)
            }
            val popups = Moments.popups(lines, captions?.second, seen, title?.to ?: 0.0, ending?.from ?: seen)

            // Sound effects: a burst of hiss or click on a cut, zoom, picture or pop-up.
            onProgress(0.97f)
            val sound = runCatching {
                com.dawray.edity.transcribe.AudioDecoder.decode(context, android.net.Uri.fromFile(video), SFX_RATE, MAX_SECONDS)
            }.getOrNull()?.takeIf { it.size > SFX_RATE }
            val sfx = sound?.let { samples ->
                val env = Moments.envelope(samples, SFX_RATE)
                val normal = Moments.normalHigh(env)
                val moments = cuts.map { c -> c to if (transitions.any { it.t == c && it.kind != "cut" }) "transition" else "cut" } +
                    zooms.map { it to "zoom" } + pictures.map { it.t to "picture" } + popups.map { it.t to "popup" }
                moments.mapNotNull { (t, on) -> Moments.sfxAt(env, t, normal)?.let { SfxEvent(t, on, it) } }
            }.orEmpty()
            onProgress(1f)
            return RefStats(
                duration = seen,
                cuts = cuts,
                zoomsPerMinute = if (seen > 0) zooms.size / (seen / 60.0) else 0.0,
                zoomScale = StyleLearner.median(motion.zoomScales),
                caption = captions?.first,
                captionY = captions?.second,
                title = title,
                ending = ending,
                pictures = pictures,
                faceShare = faces.count { it != null }.toDouble() / n,
                saturation = sat / n,
                brightness = bright / n,
                warmth = warm / n,
                zooms = zooms,
                framing = framing,
                cluster = cards?.let(Shots::cluster) ?: 1,
                pause = sound?.let { s -> Shots.pause(com.dawray.edity.plan.Speech.spans(com.dawray.edity.plan.Speech.levels(s, SFX_RATE)), seen) },
                transitions = transitions,
                popups = popups,
                sfx = sfx,
                heard = sound != null,
                looks = Moments.filmLooks(thumbs),
            )
        } finally {
            r.release()
            recognizer.close()
            faceDetector.close()
            labeler.close()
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

    private fun cropTo(bmp: Bitmap, box: List<Double>): Bitmap {
        val x = (box[0] * bmp.width).toInt().coerceIn(0, bmp.width - 2)
        val y = (box[1] * bmp.height).toInt().coerceIn(0, bmp.height - 2)
        val w = (box[2] * bmp.width).toInt().coerceIn(2, bmp.width - x)
        val h = (box[3] * bmp.height).toInt().coerceIn(2, bmp.height - y)
        return Bitmap.createBitmap(bmp, x, y, w, h)
    }

    /** The biggest face, as frame fractions. */
    private fun face(detector: com.google.mlkit.vision.face.FaceDetector, frame: Bitmap): Box? = runCatching {
        val found = Tasks.await(detector.process(InputImage.fromBitmap(frame, 0)))
        found.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.boundingBox?.let { b ->
            Box(b.left.toDouble() / frame.width, b.top.toDouble() / frame.height, b.right.toDouble() / frame.width, b.bottom.toDouble() / frame.height)
        }
    }.getOrNull()

    /** A small greyscale copy for cut, zoom and picture detection. */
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

    /** Lines of text in a frame, with their colours read from the pixels and their font matched. */
    private fun readText(recognizer: com.google.mlkit.vision.text.TextRecognizer, frame: Bitmap, index: Int, time: Double): List<TextLine> {
        val result = runCatching { Tasks.await(recognizer.process(InputImage.fromBitmap(frame, 0))) }.getOrNull() ?: return emptyList()
        val w = frame.width
        val h = frame.height
        val found = result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            if (box.height() < w * 0.02 || line.text.count { it.isLetter() } < 2) return@mapNotNull null
            // The ring of pixels just outside the line is the background (or the caption box).
            val pad = (box.height() * 0.25f).toInt().coerceAtLeast(2)
            val ring = ring(frame, box.left - pad, box.top - pad, box.right + pad, box.bottom + pad)
            val far = box.height()
            val boxColor = CaptionReader.box(ring, ring(frame, box.left - far, box.top - far, box.right + far, box.bottom + far))
            val bg = boxColor ?: CaptionReader.average(ring)
            class Read(val ink: WordInk, val sample: WordSample, val wordBox: Int?, val height: Int)
            val words = line.elements.mapNotNull { e ->
                val b = e.boundingBox ?: return@mapNotNull null
                // A box behind just this word (the word being said): an even colour right around it, unlike the line's.
                val wpad = (b.height() * 0.12f).toInt().coerceAtLeast(1)
                val own = CaptionReader.box(ring(frame, b.left - wpad, b.top - wpad, b.right + wpad, b.bottom + wpad))
                val wordBox = own?.takeIf { FrameMath.distance(it, bg) > 80 }
                val ink = CaptionReader.word(pixels(frame, b.left, b.top, b.right, b.bottom), wordBox ?: bg, b.width().coerceAtLeast(1)) ?: return@mapNotNull null
                Read(ink, WordSample(e.text, b.width().toDouble(), b.height().toDouble(), ink.ink), wordBox, b.height())
            }
            if (words.isEmpty()) return@mapNotNull null
            val inks = words.map { it.ink }
            val waiting = CaptionReader.waiting(inks.map { it.color })
            val main = if (waiting != null) CaptionReader.quantise(inks.first().color) else inks.groupingBy { CaptionReader.quantise(it.color) }.eachCount().maxByOrNull { it.value }!!.key
            val accent = if (waiting != null) null else inks.map { CaptionReader.quantise(it.color) }.firstOrNull { FrameMath.distance(it, main) > 90 }
            val letters = line.text.filter { it.isLetter() }
            val outline = inks.count { it.outline } * 2 >= inks.size
            val shadow = !outline && inks.count { it.shadow } * 2 >= inks.size
            val fit = FontMatch.fit(words.map { it.sample }, ::shape)
            val font = fit?.font ?: if (inks.count { it.heavy } * 2 >= inks.size) "classic" else "clean"
            val weight = fit?.weight ?: 800
            val edge = StyleLearner.median(inks.filter { it.outline }.map { it.edge }) ?: 0.0
            val sample = words.map { it.sample.text }.filter { t -> t.count { it.isLetter() } >= 3 }.maxByOrNull { it.length }
            val stroke = if (outline && sample != null) CaptionReader.strokeWidth(edge) { s -> edgeRatio(font, weight, sample, s) } ?: 0.12 else 0.0
            val heights = words.map { it.height }.sorted()
            val medianH = heights[heights.size / 2].toDouble()
            TextLine(
                frame = index,
                centerY = box.exactCenterY().toDouble() / h,
                height = box.height().toDouble() / w,
                words = line.elements.size,
                uppercase = letters.isNotEmpty() && letters.count { it.isUpperCase() } >= letters.length * 0.8,
                text = main,
                accent = accent,
                outline = outline,
                box = boxColor,
                font = font,
                time = time,
                content = line.text,
                em = fit?.em?.let { it / w },
                weight = weight,
                stroke = stroke,
                strokeColor = inks.filter { it.outline }.map { CaptionReader.quantise(it.edgeColor) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 0xFF000000.toInt(),
                shadow = if (shadow) CaptionReader.shadowStrength(StyleLearner.median(inks.map { it.edge }) ?: 0.3) else 0.0,
                wordBox = words.firstNotNullOfOrNull { it.wordBox },
                bigWord = words.size >= 2 && heights.last() > medianH * 1.25,
                centerX = box.exactCenterX().toDouble() / w,
                waiting = waiting,
            )
        }
        return CaptionReader.stack(found, w.toDouble() / h)
    }

    /** [text] drawn in [font] at [weight]: its tight box and how much of it is ink. */
    private fun shape(font: String, weight: Int, text: String): FontShape? = shapes.getOrPut("$font|$weight|$text") {
        runCatching {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = painter.typeface(font, weight); textSize = FontMatch.MEASURE_SIZE.toFloat(); color = 0xFFFFFFFF.toInt() }
            val bounds = Rect()
            paint.getTextBounds(text, 0, text.length, bounds)
            if (bounds.width() <= 0 || bounds.height() <= 0) return@runCatching null
            val bmp = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawText(text, -bounds.left.toFloat(), -bounds.top.toFloat(), paint)
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            bmp.recycle()
            FontShape(bounds.width().toDouble(), bounds.height().toDouble(), px.count { (it ushr 24) > 128 }.toDouble() / px.size)
        }.getOrNull()
    }

    /** Dark outline pixels for each fill pixel when [text] is drawn with an outline [stroke] x the letter size thick. */
    private fun edgeRatio(font: String, weight: Int, text: String, stroke: Double): Double? = runCatching {
        val size = FontMatch.MEASURE_SIZE.toFloat()
        val face = painter.typeface(font, weight)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size; color = 0xFFFFFFFF.toInt() }
        val line = Paint(fill).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeWidth = (size * stroke).toFloat(); color = 0xFF000000.toInt() }
        val bounds = Rect()
        fill.getTextBounds(text, 0, text.length, bounds)
        val pad = (size * stroke).toInt() + 2
        val bmp = Bitmap.createBitmap(bounds.width() + pad * 2, bounds.height() + pad * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val x = -bounds.left.toFloat() + pad
        val y = -bounds.top.toFloat() + pad
        c.drawText(text, x, y, line)
        c.drawText(text, x, y, fill)
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        bmp.recycle()
        var dark = 0; var light = 0
        for (p in px) {
            if ((p ushr 24) < 128) continue
            if (FrameMath.luminance(p) < 55) dark++ else light++
        }
        if (light == 0) null else dark.toDouble() / light
    }.getOrNull()

    private fun pixels(bmp: Bitmap, l: Int, t: Int, r: Int, b: Int): IntArray {
        val left = l.coerceIn(0, bmp.width - 1)
        val top = t.coerceIn(0, bmp.height - 1)
        val w = (r.coerceIn(left + 1, bmp.width) - left)
        val h = (b.coerceIn(top + 1, bmp.height) - top)
        val out = IntArray(w * h)
        bmp.getPixels(out, 0, w, left, top, w, h)
        return out
    }

    /** Pixels along the edge of a rectangle. */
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
        /** Read text on every frame, so captions are seen coming in (one word at a time, popping in…). */
        const val OCR_EVERY = 1
        const val MAX_SECONDS = 120.0
        const val FRAME_W = 540
        /** Most cuts looked at closely for their transition. */
        const val MAX_TRANSITIONS = 24
        const val TRANSITION_FRAMES = 10
        /** Sound is read at this rate for finding sound effects (hiss and clicks show up well). */
        const val SFX_RATE = 22_050
    }
}
