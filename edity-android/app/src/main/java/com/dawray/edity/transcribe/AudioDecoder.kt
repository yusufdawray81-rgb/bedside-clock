package com.dawray.edity.transcribe

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/** Decodes a file's sound to mono floats (16 kHz by default, the format whisper.cpp wants). */
object AudioDecoder {
    const val SAMPLE_RATE = 16_000

    fun decode(context: Context, uri: Uri, rate: Int = SAMPLE_RATE, maxSeconds: Double = Double.MAX_VALUE): FloatArray {
        val limit = if (maxSeconds == Double.MAX_VALUE) Int.MAX_VALUE else (maxSeconds * rate).toInt()
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: run {
            extractor.release()
            return FloatArray(0) // a clip with no sound: nothing to transcribe
        }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        val out = Resampler(rate)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var inRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var floatPcm = false
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        try {
            while (true) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        inRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    outIdx >= 0 -> {
                        val buf = codec.getOutputBuffer(outIdx)!!.order(ByteOrder.nativeOrder())
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        if (floatPcm) {
                            val fb = buf.asFloatBuffer()
                            val frames = fb.remaining() / channels
                            for (i in 0 until frames) {
                                var sum = 0f
                                for (c in 0 until channels) sum += fb.get()
                                out.push(sum / channels, inRate)
                            }
                        } else {
                            val sb = buf.asShortBuffer()
                            val frames = sb.remaining() / channels
                            for (i in 0 until frames) {
                                var sum = 0f
                                for (c in 0 until channels) sum += sb.get() / 32768f
                                out.push(sum / channels, inRate)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        if (out.size >= limit) break
                    }
                }
            }
        } finally {
            codec.stop()
            codec.release()
            extractor.release()
        }
        return out.result().let { if (it.size > limit) it.copyOf(limit) else it }
    }
}

/** Streaming linear resampler to a fixed output rate. */
class Resampler(private val outRate: Int) {
    private var data = FloatArray(outRate * 60)
    var size = 0
        private set
    private var inCount = 0L
    private var prev = 0f

    fun push(sample: Float, inRate: Int) {
        // Output sample k sits at input position k * inRate / outRate.
        while (true) {
            val pos = size.toDouble() * inRate / outRate
            if (pos > inCount) break
            val frac = (pos - (inCount - 1)).toFloat().coerceIn(0f, 1f)
            add(if (inCount == 0L) sample else prev + (sample - prev) * frac)
        }
        prev = sample
        inCount++
    }

    private fun add(v: Float) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = v
    }

    fun result(): FloatArray = data.copyOf(size)
}
