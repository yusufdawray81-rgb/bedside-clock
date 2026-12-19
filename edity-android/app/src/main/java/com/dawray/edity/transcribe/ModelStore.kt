package com.dawray.edity.transcribe

import android.content.Context
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.data.SpeechQuality
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/**
 * The whisper speech models, downloaded once, free, from the whisper.cpp
 * project's Hugging Face page; every transcription then runs offline.
 *
 * - Best (default): large-v3-turbo, 5-bit, about 550 MB. Far fewer wrong words
 *   and better punctuation; slower (roughly the length of the clip).
 * - Fast: base, 5-bit, about 57 MB.
 *
 * If the best model can't be downloaded right now but the fast one is there,
 * the fast one is used so editing still works offline.
 */
class ModelStore(private val context: Context, quality: SpeechQuality = SettingsStore(context).prefs.speechQuality) {
    private class Model(val name: String, val url: String, val minBytes: Long, val approxBytes: Long, val label: String, val beam: Int)

    private val wanted = if (quality == SpeechQuality.Best) BEST else FAST

    private fun fileOf(m: Model) = File(context.filesDir, "models/${m.name}")
    private fun ready(m: Model) = fileOf(m).let { it.isFile && it.length() > m.minBytes }

    /** The model to use now: the chosen one, or the fast one if only that is downloaded. */
    private val current: Model get() = if (!ready(wanted) && ready(FAST)) FAST else wanted

    val file: File get() = fileOf(current)

    /** Beam search for the big model (more accurate), greedy for the small one. */
    val beam: Int get() = current.beam

    /** True when the chosen model is downloaded. */
    val isReady: Boolean get() = ready(wanted)

    val sizeLabel: String get() = wanted.label

    /** Downloads the chosen model if needed (resuming a cut-off download). [onProgress] gets 0..1. Blocking. */
    fun ensure(onProgress: (Float) -> Unit) {
        if (ready(wanted)) return
        try {
            download(wanted, onProgress)
        } catch (e: Exception) {
            // Offline with the fast model already here: carry on with it.
            if (wanted !== FAST && ready(FAST)) return
            throw e
        }
    }

    private fun download(m: Model, onProgress: (Float) -> Unit) {
        val target = fileOf(m)
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        val have = if (part.isFile) part.length() else 0L
        val conn = (URL(m.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("Download failed (HTTP ${conn.responseCode}).")
            val resumed = conn.responseCode == 206
            val start = if (resumed) have else 0L
            val total = start + (conn.contentLengthLong.takeIf { it > 0 } ?: (m.approxBytes - start))
            RandomAccessFile(part, "rw").use { out ->
                if (!resumed) out.setLength(0)
                out.seek(start)
                conn.inputStream.use { input ->
                    val buf = ByteArray(128 * 1024)
                    var done = start
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (part.length() < m.minBytes) throw IOException("The download was cut short. Try again on Wi-Fi.")
            if (!part.renameTo(target)) throw IOException("Couldn't save the speech model.")
        } finally {
            conn.disconnect()
        }
    }

    /** Deletes the model in use (a broken file); the next edit downloads it again. */
    fun delete() {
        file.delete()
    }

    private companion object {
        const val BASE_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/"
        val FAST = Model("ggml-base-q5_1.bin", BASE_URL + "ggml-base-q5_1.bin", 40_000_000L, 57_000_000L, "about 57 MB", beam = 1)
        val BEST = Model("ggml-large-v3-turbo-q5_0.bin", BASE_URL + "ggml-large-v3-turbo-q5_0.bin", 450_000_000L, 574_000_000L, "about 550 MB", beam = 5)
    }
}
