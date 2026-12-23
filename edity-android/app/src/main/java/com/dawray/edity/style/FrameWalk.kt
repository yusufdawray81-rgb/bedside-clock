package com.dawray.edity.style

import android.graphics.ImageFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File

/**
 * Plays a video through the phone's decoder from start to finish, handing
 * over every frame (up to 30 a second) as a small grey picture. Far quicker
 * than asking for frames one at a time, and never misses the frame a cut
 * lands on. Blocking.
 */
object FrameWalk {
    class Frames(val times: List<Double>, val thumbs: List<FloatArray>)

    private const val S = FrameMath.SIZE
    /** Spots read inside each small pixel, each way. */
    private const val SPOTS = 3
    private const val MIN_GAP = 0.027

    /** Every frame, or null if this phone's decoder won't give up its pictures (then the slow way is used). */
    fun read(video: File, maxSeconds: Double, onProgress: (Float) -> Unit): Frames? = runCatching {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(video.path)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
            val length = (if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1e6 else maxSeconds).coerceIn(0.1, maxSeconds)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            val times = ArrayList<Double>()
            val thumbs = ArrayList<FloatArray>()
            val info = MediaCodec.BufferInfo()
            var fed = false
            var idle = 0
            while (true) {
                if (!fed) {
                    val i = c.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val n = extractor.readSampleData(c.getInputBuffer(i)!!, 0)
                        if (n < 0 || extractor.sampleTime / 1e6 > maxSeconds) {
                            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            fed = true
                        } else {
                            c.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 5_000)
                if (o >= 0) {
                    idle = 0
                    val t = info.presentationTimeUs / 1e6
                    if (info.size > 0 && (times.isEmpty() || t - times.last() >= MIN_GAP)) {
                        val image = c.getOutputImage(o) ?: return null
                        thumbs += small(image, rotation)
                        times += t
                        image.close()
                        if (times.size % 30 == 0) onProgress((t / length).toFloat().coerceIn(0f, 1f))
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (o == MediaCodec.INFO_TRY_AGAIN_LATER && ++idle > 1_000) {
                    return null
                }
            }
            Frames(times, thumbs).takeIf { it.times.size >= 12 }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }.getOrNull()

    /** The brightness plane, boiled down to [S] x [S] the way up it is watched. */
    private fun small(image: Image, rotation: Int): FloatArray {
        val plane = image.planes[0]
        val buf = plane.buffer
        val row = plane.rowStride
        val px = plane.pixelStride
        // 10-bit video keeps the important half of each value in the second byte.
        val skip = if (image.format == ImageFormat.YCBCR_P010 && px >= 2) 1 else 0
        val crop = image.cropRect
        val w = crop.width()
        val h = crop.height()
        val out = FloatArray(S * S)
        val n = S * SPOTS
        for (y in 0 until n) for (x in 0 until n) {
            val sx = crop.left + (x * 2 + 1) * w / (2 * n)
            val sy = crop.top + (y * 2 + 1) * h / (2 * n)
            val at = sy * row + sx * px + skip
            val v = if (at < buf.limit()) buf.get(at).toInt() and 0xFF else 0
            val i = x / SPOTS
            val j = y / SPOTS
            val k = when (rotation) {
                90 -> i * S + (S - 1 - j)
                180 -> (S - 1 - j) * S + (S - 1 - i)
                270 -> (S - 1 - i) * S + j
                else -> j * S + i
            }
            out[k] += v / 255f
        }
        for (i in out.indices) out[i] /= (SPOTS * SPOTS).toFloat()
        return out
    }
}
