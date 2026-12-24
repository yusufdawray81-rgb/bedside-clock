package com.dawray.edity.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.dawray.edity.audio.Bed
import com.dawray.edity.audio.Loudness
import com.dawray.edity.audio.Sfx
import com.dawray.edity.audio.VoiceCleaner
import com.dawray.edity.plan.AudioFx
import com.dawray.edity.plan.Captions
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Pauses
import com.dawray.edity.plan.Word
import com.dawray.edity.transcribe.AudioDecoder
import com.dawray.edity.transcribe.ModelStore
import com.dawray.edity.transcribe.Transcriber
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.io.File
import java.nio.ByteOrder

/**
 * The slower tool jobs, all on the phone: captions (speech to text), pause
 * removal, sound clean-up, sound effects, photos, cutouts and doodles.
 * Call these off the main thread.
 */
class EditTools(private val context: Context) {

    /** Transcribes every clip that hasn't been yet and turns captions on. */
    fun captions(plan: EditPlan, onProgress: (Float, String) -> Unit, defaults: Captions? = null, turnOn: Boolean = true): EditPlan {
        val models = ModelStore(context)
        if (!models.isReady) {
            onProgress(0f, "Downloading my ears (${models.sizeLabel}, only once)…")
            try {
                models.ensure { p -> onProgress(p * 0.3f, "Downloading my ears: ${(p * 100).toInt()}%") }
            } catch (e: Exception) {
                throw IllegalStateException("I need internet once to download the speech model. Connect to Wi-Fi and try again.")
            }
        }
        val done = plan.words.map { it.src }.toSet()
        val todo = plan.sources.filter { it.id !in done && plan.segments.any { s -> s.src == it.id } }
        val words = plan.words.toMutableList()
        if (todo.isNotEmpty()) {
            val transcriber = try {
                Transcriber(models.file.path, models.beam)
            } catch (e: IllegalStateException) {
                models.delete()
                throw e
            }
            transcriber.use { whisper ->
                todo.forEachIndexed { i, src ->
                    onProgress(0.3f + 0.7f * i / todo.size, "Listening to clip ${i + 1} of ${todo.size}…")
                    val audio = AudioDecoder.decode(context, Uri.parse(src.uri))
                    words += whisper.words(src.id, audio) { p -> onProgress(0.3f + 0.7f * (i + p) / todo.size, "Listening to every word…") }
                }
            }
        }
        onProgress(1f, "Done")
        return plan.copy(words = words, captions = if (turnOn) plan.captions ?: defaults ?: Captions() else plan.captions)
    }

    /**
     * Listens to what's said and puts groups of matching web photos on every
     * sentence that hasn't got any. Works on any project, not just AI edits.
     */
    fun findPhotos(plan: EditPlan, dir: File, onProgress: (Float, String) -> Unit): EditPlan {
        val heard = captions(plan, { p, line -> onProgress(p * 0.5f, line) }, turnOn = false)
        val timeline = com.dawray.edity.look.Timeline(heard)
        val words = timeline.words()
        if (words.isEmpty()) throw IllegalStateException("I can't hear anyone talking. Tap Photos to search for some instead.")
        onProgress(0.55f, "Looking for a spot that's clear of your face…")
        val (outW, outH) = if (plan.aspect == "16:9") 1920 to 1080 else 1080 to 1920
        val faces = plan.sources.filter { s -> plan.segments.any { it.src == s.id } }.take(4).mapNotNull { s ->
            com.dawray.edity.render.FaceFinder.find(context, Uri.parse(s.uri), s.duration)
                ?.let { com.dawray.edity.look.Layout.toOutput(it.box, it.frameW, it.frameH, outW, outH, plan.reframe?.cx ?: 0.5) }
        }
        val face = com.dawray.edity.extras.ExtrasBuilder.biggestFace(plan, faces)
        val captionY = plan.captions?.y ?: 0.745
        val like = plan.overlays.firstOrNull { it.look == "cluster" && it.box.size == 4 }?.box
        val boxes = com.dawray.edity.extras.Clusters.boxes(3, captionY, face) ?: com.dawray.edity.extras.Clusters.boxes(3, captionY, null)
        val height = like?.get(3) ?: boxes?.first()?.height ?: 0.16
        val width = like?.get(2) ?: boxes?.first()?.width ?: 0.21
        val most = Math.ceil(timeline.duration / 60.0 * 14).toInt().coerceIn(1, 20)
        val wanted = com.dawray.edity.extras.Clusters.plan(words, timeline.duration, plan.hook?.end ?: 0.0, 3, emptyList(), most, timeline.segmentStarts)
            .filter { c -> plan.overlays.none { it.t < c.end && it.t + it.d > c.at.first() } }
        if (wanted.isEmpty()) {
            throw IllegalStateException(if (plan.overlays.isEmpty()) "Nothing you said has an obvious picture. Tap Photos to search for one." else "Every sentence that suits a photo already has one.")
        }
        val found = com.dawray.edity.extras.PhotoFinder(context).fetch(
            wanted, dir, (width * outW * 1.5).toInt(), (height * outH * 1.5).toInt(), System.currentTimeMillis(), plan.overlays.map { it.creditUrl }.toSet(),
        ) { p, line -> onProgress(0.6f + 0.38f * p, line) }
        if (found.isEmpty()) throw IllegalStateException("I couldn't find good photos for this one. Tap Photos to search for some.")
        var next = heard
        for (g in found) {
            next = PhotoOps.addTimed(next, g.photos.map { NewPhoto(it.file, it.url, it.credit, it.creditUrl, it.pick.query) }, g.plan.at, g.plan.end, face)
        }
        return next
    }

    /** Cuts out quiet gaps longer than 0.6 s from every clip. */
    fun removePauses(plan: EditPlan): EditPlan {
        val rate = 8000
        val frame = rate / 50 // 20 ms
        val silences = plan.sources.associate { src ->
            val samples = runCatching { AudioDecoder.decode(context, Uri.parse(src.uri), rate) }.getOrDefault(FloatArray(0))
            val levels = Pauses.levels(samples, frame)
            src.id to Pauses.find(levels, 50.0)
        }
        return Pauses.remove(plan, silences)
    }

    /** Noise reduction, and the level set to -14 LUFS like most short videos. */
    fun cleanSound(before: EditPlan, dir: File): EditPlan {
        val cleaner = VoiceCleaner(context)
        val cleaned = before.sources.associate { it.id to cleaner.clean(it, dir) }
        val plan = before.copy(sources = before.sources.map { it.copy(voice = cleaned[it.id]?.file ?: it.voice) })
        val rate = AudioDecoder.SAMPLE_RATE
        val audio = plan.sources.associate { it.id to (cleaned[it.id]?.samples ?: runCatching { AudioDecoder.decode(context, Uri.parse(it.uri), rate) }.getOrDefault(FloatArray(0))) }
        val kept = plan.segments.flatMap { s ->
            val a = audio[s.src] ?: return@flatMap emptyList<Float>()
            val from = (s.`in` * rate).toInt().coerceIn(0, a.size)
            val to = (s.out * rate).toInt().coerceIn(from, a.size)
            a.copyOfRange(from, to).asList()
        }.toFloatArray()
        val measured = if (kept.isEmpty()) null else Loudness.integratedLufs(kept, rate)
        val floor = audio.values.filter { it.isNotEmpty() }.minOfOrNull { Loudness.noiseFloorDb(it, rate) } ?: -90.0
        return plan.copy(
            audio = AudioFx(
                measuredLufs = measured,
                gainDb = measured?.let { Loudness.gainDb(it) } ?: 0.0,
                gateDb = (floor + 6.0).coerceAtMost(-40.0),
                denoise = cleaned.values.all { it == null },
            ),
        )
    }

    /** Writes a sound effect into the project folder (once) and returns its file. */
    fun soundEffect(dir: File, id: String): File {
        val f = File(dir, "sfx-$id.wav")
        if (!f.isFile) Bed.writeWav(f, Sfx.render(id, Bed.RATE))
        return f
    }

    /** Copies a picked photo into the project folder, at most 1600 px, and returns (file name, width / height). */
    fun importPhoto(dir: File, uri: Uri): Pair<String, Double> {
        val bmp = decodeScaled(uri, 1600) ?: error("I couldn't open that photo.")
        val name = "layer-${System.currentTimeMillis()}.png"
        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name to bmp.width.toDouble() / bmp.height
    }

    /**
     * Cuts the person out of a photo (ML Kit selfie segmentation, on the phone).
     * Returns the new file name, or null if no person was found.
     */
    fun cutout(dir: File, file: String): String? {
        val src = BitmapFactory.decodeFile(File(dir, file).path) ?: return null
        val segmenter = Segmentation.getClient(
            SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build(),
        )
        try {
            val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(src, 0)))
            val buf = mask.buffer.order(ByteOrder.nativeOrder())
            buf.rewind()
            val mw = mask.width
            val mh = mask.height
            val conf = FloatArray(mw * mh) { buf.float }
            if (conf.count { it > 0.5f } < conf.size / 50) return null
            val out = src.copy(Bitmap.Config.ARGB_8888, true)
            val px = IntArray(out.width * out.height)
            out.getPixels(px, 0, out.width, 0, 0, out.width, out.height)
            for (y in 0 until out.height) {
                val my = (y * mh / out.height).coerceIn(0, mh - 1)
                for (x in 0 until out.width) {
                    val mx = (x * mw / out.width).coerceIn(0, mw - 1)
                    // Soft edge: confidence 0.3..0.7 fades in.
                    val a = ((conf[my * mw + mx] - 0.3f) / 0.4f).coerceIn(0f, 1f)
                    val i = y * out.width + x
                    px[i] = (px[i] and 0x00FFFFFF) or ((a * 255).toInt() shl 24)
                }
            }
            out.setPixels(px, 0, out.width, 0, 0, out.width, out.height)
            val name = "cutout-${System.currentTimeMillis()}.png"
            File(dir, name).outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return name
        } finally {
            segmenter.close()
        }
    }

    /** Saves a doodle drawing and returns its file name. */
    fun saveDoodle(dir: File, bitmap: Bitmap): String {
        val name = "doodle-${System.currentTimeMillis()}.png"
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }

    private fun decodeScaled(uri: Uri, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        return if (scale >= 1f) bmp else Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
    }

    /** Words in the plan that are shown as captions, by their index in plan.words. */
    fun editWord(plan: EditPlan, index: Int, text: String): EditPlan {
        val list = plan.words.toMutableList()
        val w: Word = list.getOrNull(index) ?: return plan
        list[index] = w.copy(text = text.trim().ifBlank { w.text })
        return plan.copy(words = list)
    }
}
