package com.dawray.edity.transcribe

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The whisper "base" speech model (multilingual, 5-bit, about 57 MB). It is
 * downloaded once, free, from the whisper.cpp project's Hugging Face page, then
 * every transcription runs offline on the phone.
 */
class ModelStore(context: Context) {
    val file = File(context.filesDir, "models/ggml-base-q5_1.bin")

    val isReady: Boolean get() = file.isFile && file.length() > MIN_BYTES

    /** Downloads the model if needed. [onProgress] gets 0..1. Blocking: call from a background thread. */
    fun ensure(onProgress: (Float) -> Unit) {
        if (isReady) return
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        val conn = (URL(URL_BASE_Q5).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode !in 200..299) error("Download failed (HTTP ${conn.responseCode}).")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: APPROX_BYTES
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (part.length() < MIN_BYTES) error("The download was cut short. Try again on Wi-Fi.")
            if (!part.renameTo(file)) error("Couldn't save the speech model.")
        } finally {
            conn.disconnect()
            part.delete()
        }
    }

    fun delete() {
        file.delete()
    }

    private companion object {
        const val URL_BASE_Q5 = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin"
        const val APPROX_BYTES = 57_000_000L
        const val MIN_BYTES = 40_000_000L
    }
}
