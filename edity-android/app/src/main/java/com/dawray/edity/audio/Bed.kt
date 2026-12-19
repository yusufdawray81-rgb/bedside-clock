package com.dawray.edity.audio

import com.dawray.edity.plan.AudioClip
import com.dawray.edity.plan.SfxCue
import java.io.DataOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.math.pow

/**
 * The "bed": one mono track the length of the finished video with the music
 * (ducked under speech) and every sound effect already mixed in. Preview and
 * export both play this same file next to the speech, so they always match.
 */
object Bed {
    const val RATE = 44_100

    /**
     * Music level over time: [gainDb] normally, [gainDb] + [duckDb] while someone
     * is speaking, with 150 ms ramps so it breathes instead of jumping.
     */
    fun musicGain(t: Double, speech: List<Pair<Double, Double>>, gainDb: Double, duckDb: Double, ramp: Double = 0.15): Double {
        var duck = 0.0
        for ((s, e) in speech) {
            val amount = when {
                t < s - ramp || t > e + ramp -> 0.0
                t < s -> (t - (s - ramp)) / ramp
                t > e -> ((e + ramp) - t) / ramp
                else -> 1.0
            }
            if (amount > duck) duck = amount
        }
        return 10.0.pow((gainDb + duckDb * duck) / 20)
    }

    /** Speech spans merged when closer than [gap], so the music doesn't pump between words. */
    fun speechSpans(words: List<Pair<Double, Double>>, gap: Double = 0.35): List<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        for ((s, e) in words.sortedBy { it.first }) {
            val last = out.lastOrNull()
            if (last != null && s - last.second <= gap) out[out.size - 1] = last.first to maxOf(last.second, e) else out += s to e
        }
        return out
    }

    /**
     * Mixes the bed. [music] is the track (any length, looped if short) at [RATE],
     * starting from [musicOffset] seconds. [musicGainDb] already includes the
     * level that sits the music under -14 LUFS speech.
     */
    fun mix(
        duration: Double,
        music: FloatArray?,
        musicOffset: Double,
        musicGainDb: Double,
        duckDb: Double,
        speech: List<Pair<Double, Double>>,
        sfx: List<SfxCue>,
        sfxGainDb: Double,
    ): FloatArray {
        val n = (duration * RATE).toInt().coerceAtLeast(1)
        val out = FloatArray(n)
        if (music != null && music.isNotEmpty()) {
            val start = (musicOffset * RATE).toInt()
            val fadeOut = (1.5 * RATE).toInt().coerceAtMost(n)
            for (i in 0 until n) {
                val src = music[(start + i) % music.size]
                var g = musicGain(i.toDouble() / RATE, speech, musicGainDb, duckDb)
                if (i < 0.3 * RATE) g *= i / (0.3 * RATE) // short fade in
                if (i > n - fadeOut) g *= (n - i).toDouble() / fadeOut // fade out at the end
                out[i] = (src * g).toFloat()
            }
        }
        val sfxGain = 10.0.pow(sfxGainDb / 20).toFloat()
        val cache = mutableMapOf<String, FloatArray>()
        for (cue in sfx) {
            val sound = cache.getOrPut(cue.file) { Sfx.render(cue.file, RATE) }
            val at = (cue.t * RATE).toInt()
            for (j in sound.indices) {
                val k = at + j
                if (k in 0 until n) out[k] += sound[j] * sfxGain
            }
        }
        for (i in out.indices) out[i] = out[i].coerceIn(-0.98f, 0.98f)
        return out
    }

    /**
     * Adds the sounds from the audio track on top of [out] (all at [RATE]).
     * Each sound gets a 20 ms fade at both ends so cuts don't click.
     */
    fun addClips(out: FloatArray, clips: List<Pair<AudioClip, FloatArray>>, rate: Int = RATE): FloatArray {
        val fade = (0.02 * rate).toInt().coerceAtLeast(1)
        for ((clip, samples) in clips) {
            if (samples.isEmpty()) continue
            val from = (clip.`in` * rate).toInt()
            val len = (clip.length * rate).toInt()
            val at = (clip.start * rate).toInt()
            val gain = clip.volume.toFloat()
            for (j in 0 until len) {
                val k = at + j
                if (k >= out.size) break
                val src = from + j
                if (k < 0 || src >= samples.size) continue
                var g = gain
                if (j < fade) g *= j.toFloat() / fade
                if (len - j < fade) g *= (len - j).toFloat() / fade
                out[k] += samples[src] * g
            }
        }
        for (i in out.indices) out[i] = out[i].coerceIn(-0.98f, 0.98f)
        return out
    }

    /** Writes 16-bit mono PCM WAV. */
    fun writeWav(file: File, samples: FloatArray, rate: Int = RATE) {
        file.outputStream().buffered().use { writeWav(it, samples, rate) }
    }

    fun writeWav(stream: OutputStream, samples: FloatArray, rate: Int = RATE) {
        val out = DataOutputStream(stream)
        val dataBytes = samples.size * 2
        fun le32(v: Int) { out.write(v and 0xff); out.write((v shr 8) and 0xff); out.write((v shr 16) and 0xff); out.write((v shr 24) and 0xff) }
        fun le16(v: Int) { out.write(v and 0xff); out.write((v shr 8) and 0xff) }
        out.writeBytes("RIFF"); le32(36 + dataBytes); out.writeBytes("WAVE")
        out.writeBytes("fmt "); le32(16); le16(1); le16(1); le32(rate); le32(rate * 2); le16(2); le16(16)
        out.writeBytes("data"); le32(dataBytes)
        val buf = ByteArray(dataBytes)
        for (i in samples.indices) {
            val v = (samples[i] * 32767).toInt().coerceIn(-32768, 32767)
            buf[i * 2] = (v and 0xff).toByte()
            buf[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
        }
        out.write(buf)
        out.flush()
    }
}
