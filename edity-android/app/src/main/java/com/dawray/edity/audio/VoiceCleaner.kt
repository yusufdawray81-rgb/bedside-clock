package com.dawray.edity.audio

import android.content.Context
import android.net.Uri
import android.util.Log
import com.dawray.edity.plan.Source
import com.dawray.edity.transcribe.AudioDecoder
import com.kaleyra.noise_filter.DeepFilterNet
import com.rikorose.deepfilternet.NativeDeepFilterNet
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Takes fans, traffic and room noise out from behind a voice, even while
 * someone is talking, with DeepFilterNet 3 running on the phone. Each clip is
 * cleaned once into a sound file in the project; the preview and the export
 * play that instead of the clip's own sound. Call off the main thread.
 */
class VoiceCleaner(private val context: Context) {

    /** The cleaned sound file's name, and the same sound at 16 kHz for measuring how loud it is. */
    class Cleaned(val file: String, val samples: FloatArray)

    /** Cleans [source] into [dir]. Null when it has no sound or this phone can't run the model: the edit goes on without it. */
    fun clean(source: Source, dir: File, onProgress: (Float) -> Unit = {}): Cleaned? {
        val name = "clean-${source.id}.wav"
        val part = File(dir, "$name.part")
        return try {
            val filter = load() ?: return null
            val samples = try {
                write(filter, source, part, onProgress)
            } finally {
                filter.release()
            }
            if (samples == null || !part.renameTo(File(dir, name))) null else Cleaned(name, samples)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't clean the sound", e)
            null
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "This phone can't run the noise remover", e)
            null
        } finally {
            part.delete()
        }
    }

    private fun load(): DeepFilterNet? {
        val ready = CountDownLatch(1)
        val filter = NativeDeepFilterNet(context, LIMIT_DB)
        filter.onModelLoaded { ready.countDown() }
        if (ready.await(20, TimeUnit.SECONDS)) return filter
        filter.release()
        return null
    }

    private fun write(filter: DeepFilterNet, source: Source, file: File, onProgress: (Float) -> Unit): FloatArray? {
        val frame = ByteBuffer.allocateDirect(filter.frameLength.toInt()).order(ByteOrder.LITTLE_ENDIAN)
        val hop = frame.capacity() / 2
        val total = (source.duration * RATE).coerceAtLeast(1.0)
        val quiet = ThirdRate((source.duration * AudioDecoder.SAMPLE_RATE).toInt() + 1_000)
        // The model answers a few hundredths of a second late: measured on the first seconds, then cut off the front.
        val early = FloatArray(MEASURE)
        val late = FloatArray(MEASURE)
        var fed = 0L
        var skip = -1
        var written = 0L
        RandomAccessFile(file, "rw").use { out ->
            out.setLength(0)
            out.write(ByteArray(WavHeader.BYTES))
            val bytes = ByteArray(hop * 2)
            fun save(samples: FloatArray, from: Int, to: Int) {
                if (to <= from) return
                val b = if (to - from == hop) bytes else ByteArray((to - from) * 2)
                for (i in from until to) {
                    val v = (samples[i] * 32767).toInt().coerceIn(-32768, 32767)
                    b[(i - from) * 2] = v.toByte()
                    b[(i - from) * 2 + 1] = (v shr 8).toByte()
                    quiet.push(samples[i])
                }
                out.write(b)
                written += to - from
            }
            val cleaned = FloatArray(hop)
            fun settle(upTo: Int) {
                skip = Align.lag(early.copyOf(upTo), late.copyOf(upTo), MOST_LATE)
                Log.i(TAG, "The model is $skip samples late")
                save(late, skip.coerceAtMost(upTo), upTo)
            }
            fun feed(samples: FloatArray, at: Int, count: Int) {
                frame.clear()
                for (i in 0 until hop) frame.putShort(if (i < count) (samples[at + i] * 32767).toInt().coerceIn(-32768, 32767).toShort() else 0)
                frame.rewind()
                filter.processFrame(frame)
                frame.rewind()
                for (i in 0 until hop) cleaned[i] = frame.getShort() / 32768f
                if (skip < 0) {
                    val n = minOf(hop, MEASURE - fed.toInt())
                    if (n > 0) {
                        System.arraycopy(samples, at, early, fed.toInt(), minOf(n, count))
                        System.arraycopy(cleaned, 0, late, fed.toInt(), n)
                    }
                    fed += hop
                    if (fed >= MEASURE) {
                        settle(MEASURE)
                        save(cleaned, n, hop)
                    }
                } else {
                    fed += hop
                    save(cleaned, 0, hop)
                }
            }
            var left = FloatArray(0)
            val heard = AudioDecoder.stream(context, Uri.parse(source.uri), RATE) { chunk ->
                if (Thread.interrupted()) throw InterruptedException()
                val all = left + chunk
                var at = 0
                while (at + hop <= all.size) { feed(all, at, hop); at += hop }
                left = all.copyOfRange(at, all.size)
                onProgress((fed / total).toFloat().coerceIn(0f, 1f))
            }
            if (!heard || fed == 0L) return null
            // The rest, and silence to push out the last late samples.
            if (left.isNotEmpty()) feed(left, 0, left.size)
            repeat(MOST_LATE / hop + 1) { feed(FloatArray(hop), 0, hop) }
            if (skip < 0) settle(fed.toInt().coerceAtMost(MEASURE))
            out.seek(0)
            out.write(WavHeader.mono(RATE, written))
        }
        return quiet.result()
    }

    /** 48 kHz to 16 kHz: every three samples become their average. Only for measuring loudness. */
    private class ThirdRate(expected: Int) {
        private var data = FloatArray(expected.coerceAtLeast(16))
        private var size = 0
        private var sum = 0f
        private var count = 0

        fun push(v: Float) {
            sum += v
            if (++count == 3) {
                if (size == data.size) data = data.copyOf(size * 2)
                data[size++] = sum / 3
                sum = 0f
                count = 0
            }
        }

        fun result() = data.copyOf(size)
    }

    companion object {
        const val RATE = 48_000
        private const val TAG = "VoiceCleaner"
        /** How far the noise is turned down, at most. Removing every trace makes a voice sound hollow. */
        private const val LIMIT_DB = 36f
        private const val MOST_LATE = 4_800
        private const val MEASURE = RATE * 6
    }
}

/** The 44 bytes in front of a plain mono 16-bit sound file. */
object WavHeader {
    const val BYTES = 44

    fun mono(rate: Int, samples: Long): ByteArray {
        val data = (samples * 2).toInt()
        return ByteBuffer.allocate(BYTES).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(data).array()
    }
}
