package com.dawray.edity.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.dawray.edity.transcribe.AudioDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Filmstrip pictures and sound-wave outlines for the timeline, made on the
 * phone and kept in memory while the editor is open.
 */
class MediaCache(private val context: Context) {
    private val frames = LruCache<String, ImageBitmap>(240)
    private val peaks = HashMap<String, FloatArray>()
    private val retrievers = HashMap<String, MediaMetadataRetriever>()
    private val frameLock = Mutex()
    private val peakLock = Mutex()

    /** A small picture of [uri] at [seconds] (rounded to half a second so neighbours share). */
    suspend fun frame(uri: String, seconds: Double): ImageBitmap? {
        val t = Math.round(seconds * 2) / 2.0
        val key = "$uri@$t"
        frames.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            frameLock.withLock {
                frames.get(key) ?: runCatching {
                    val r = retrievers.getOrPut(uri) { MediaMetadataRetriever().apply { setDataSource(context, Uri.parse(uri)) } }
                    val bmp = r.getFrameAtTime((t * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: return@runCatching null
                    val h = 120
                    val w = (bmp.width * h / bmp.height.toFloat()).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(bmp, w, h, true).asImageBitmap().also { frames.put(key, it) }
                }.getOrNull()
            }
        }
    }

    /** Loudness outline of [uri]: [PEAKS_PER_SECOND] values from 0 to 1. */
    suspend fun peaks(uri: String): FloatArray {
        peaks[uri]?.let { return it }
        return withContext(Dispatchers.IO) {
            peakLock.withLock {
                peaks[uri] ?: run {
                    val rate = 8000
                    val samples = runCatching { AudioDecoder.decode(context, Uri.parse(uri), rate) }.getOrDefault(FloatArray(0))
                    val step = rate / PEAKS_PER_SECOND
                    val out = FloatArray(samples.size / step + 1)
                    var max = 0f
                    for (i in out.indices) {
                        var m = 0f
                        val end = minOf(samples.size, (i + 1) * step)
                        for (j in i * step until end) m = maxOf(m, abs(samples[j]))
                        out[i] = m
                        max = maxOf(max, m)
                    }
                    if (max > 0f) for (i in out.indices) out[i] = out[i] / max
                    out.also { peaks[uri] = it }
                }
            }
        }
    }

    suspend fun release() = frameLock.withLock {
        retrievers.values.forEach { runCatching { it.release() } }
        retrievers.clear()
    }

    companion object {
        const val PEAKS_PER_SECOND = 50
    }
}
