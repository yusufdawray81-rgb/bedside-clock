package com.dawray.edity.ai

import android.content.Context
import android.os.StatFs
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/**
 * Edi's brain: Qwen 2.5 (1.5 billion parameters, Apache 2.0 licence), an open
 * model like Google's Gemma that runs fully on the phone through Google's
 * MediaPipe LLM runtime. Downloaded once (about 1.6 GB, no account needed);
 * after that nothing you say or film leaves the phone.
 *
 * Not retrained: Edi adapts by reading your learned style and your latest
 * fixes in every request (see [Prompts]).
 */
class Brain(private val context: Context) {
    val file = File(context.filesDir, "models/$FILE_NAME")
    private val part = File(file.path + ".part")

    val isReady: Boolean get() = file.isFile && file.length() > MIN_BYTES

    /** Bytes downloaded so far by an unfinished download (it resumes from here). */
    val partialBytes: Long get() = if (part.isFile) part.length() else 0L

    /** Free space on the phone's storage, in bytes. */
    fun freeBytes(): Long = StatFs(context.filesDir.path).availableBytes

    /**
     * Downloads the model, resuming where a cut-off download stopped.
     * Blocking: call from a background thread. [onProgress] gets 0..1.
     * [cancelled] is checked often so the download can be stopped.
     */
    fun download(onProgress: (Float) -> Unit, cancelled: () -> Boolean = { false }) {
        if (isReady) return
        file.parentFile?.mkdirs()
        val have = partialBytes
        if (freeBytes() < (APPROX_BYTES - have) + 300_000_000L) {
            throw IOException("Not enough space: Edi's brain needs about 1.9 GB free. Free up some space and try again.")
        }
        val conn = (URL(URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Download failed (HTTP $code). Try again later.")
            val resumed = code == 206
            val start = if (resumed) have else 0L
            val total = start + (conn.contentLengthLong.takeIf { it > 0 } ?: (APPROX_BYTES - start))
            RandomAccessFile(part, "rw").use { out ->
                if (!resumed) out.setLength(0)
                out.seek(start)
                conn.inputStream.use { input ->
                    val buf = ByteArray(256 * 1024)
                    var done = start
                    var lastReport = 0L
                    while (true) {
                        if (cancelled()) throw IOException("Download paused. It will carry on from here next time.")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - lastReport > 4_000_000) {
                            lastReport = done
                            onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (part.length() < MIN_BYTES) throw IOException("The download was cut short. Tap download again to carry on.")
            if (!part.renameTo(file)) throw IOException("Couldn't save Edi's brain.")
            onProgress(1f)
        } finally {
            conn.disconnect()
        }
    }

    /** Removes the model (and any half-finished download) to free space. */
    fun delete() {
        close()
        file.delete()
        part.delete()
    }

    /**
     * Asks the model one question and returns its answer. Slow (seconds to a
     * minute) and blocking. Returns null if the model isn't downloaded or fails
     * to run, so callers fall back to the offline rules.
     */
    fun ask(prompt: String, temperature: Float = 0.3f): String? {
        if (!isReady) return null
        return synchronized(lock) {
            runCatching {
                val llm = engine ?: LlmInference.createFromOptions(
                    context,
                    LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(file.path)
                        .setMaxTokens(MAX_TOKENS)
                        .build(),
                ).also { engine = it }
                val session = LlmInferenceSession.createFromOptions(
                    llm,
                    LlmInferenceSession.LlmInferenceSessionOptions.builder()
                        .setTopK(20)
                        .setTemperature(temperature)
                        .setRandomSeed(7)
                        .build(),
                )
                try {
                    session.addQueryChunk(prompt)
                    session.generateResponse()
                } finally {
                    session.close()
                }
            }.onFailure { close() }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    /** Frees the model's memory. It loads again on the next [ask]. */
    fun close() {
        synchronized(lock) {
            runCatching { engine?.close() }
            engine = null
        }
    }

    companion object {
        const val FILE_NAME = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
        /** Hugging Face, litert-community (Google's on-device model page). Public, no login. */
        const val URL = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/$FILE_NAME"
        const val APPROX_BYTES = 1_597_913_616L
        const val MIN_BYTES = 1_500_000_000L
        /** Prompt plus answer; the model was built for 1280. */
        const val MAX_TOKENS = 1280
        const val SIZE_LABEL = "1.6 GB"

        // One loaded model for the whole app.
        private val lock = Any()
        @Volatile private var engine: LlmInference? = null
    }
}
