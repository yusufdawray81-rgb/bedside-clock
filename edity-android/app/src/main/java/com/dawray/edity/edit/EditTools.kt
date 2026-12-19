package com.dawray.edity.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.dawray.edity.audio.Bed
import com.dawray.edity.audio.Loudness
import com.dawray.edity.audio.Sfx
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
                    words += whisper.words(src.id, audio)
                }
            }
        }
        onProgress(1f, "Done")
        return plan.copy(words = words, captions = if (turnOn) plan.captions ?: defaults ?: Captions() else plan.captions)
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
    fun cleanSound(plan: EditPlan): EditPlan {
        val rate = AudioDecoder.SAMPLE_RATE
        val audio = plan.sources.associate { it.id to runCatching { AudioDecoder.decode(context, Uri.parse(it.uri), rate) }.getOrDefault(FloatArray(0)) }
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
