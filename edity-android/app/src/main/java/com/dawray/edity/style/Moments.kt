package com.dawray.edity.style

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How one cut in a reference video goes from shot to shot. Kinds are the preset library's transition ids. */
@kotlinx.serialization.Serializable
data class TransitionEvent(val t: Double, val kind: String, val d: Double = 0.0)

/** Text that pops up mid-video (a key word, a number), not the captions, title or closing line. */
@kotlinx.serialization.Serializable
data class PopupEvent(val t: Double, val d: Double, val text: String, val look: com.dawray.edity.plan.CaptionLook, val y: Double, val x: Double = 0.5)

/**
 * A sound effect heard at a moment of the edit. [on] is what happened then
 * ("cut", "zoom", "picture", "popup", "transition"); [sound] is the kind of
 * sound by its shape ("whoosh" long and airy, "swipe" medium, "pop" short).
 */
@kotlinx.serialization.Serializable
data class SfxEvent(val t: Double, val on: String, val sound: String)

/**
 * Reading the moments that tie a reference video together: transitions at
 * its cuts, text pop-ups, and the sound effects on its cuts, zooms and
 * pictures. Pure Kotlin so it can be unit-tested.
 */
object Moments {
    // ---------------------------------------------------------------- transitions

    /**
     * Classifies the frames around one cut (small greyscale frames, [step]
     * seconds apart, the cut somewhere in the middle). Returns the kind and
     * how long it took.
     */
    fun transition(frames: List<FloatArray>, step: Double): Pair<String, Double> {
        if (frames.size < 3) return "cut" to 0.0
        val bright = frames.map { it.average() }
        val ends = min(bright.first(), bright.last())
        val endsMax = max(bright.first(), bright.last())
        val inner = bright.subList(1, bright.size - 1)
        val diffs = (1 until frames.size).map { FrameMath.diff(frames[it - 1], frames[it]) }
        // The whole change across the cut, and how many steps it was spread over.
        val total = max(0.02, FrameMath.diff(frames.first(), frames.last()))
        val busy = diffs.count { it > total * 0.08 }
        val d = round(busy * step)
        // Flash to white, or dip to black, in the middle.
        if (inner.maxOrNull()!! > max(0.8, endsMax + 0.25)) return "flash" to d
        if (inner.minOrNull()!! < min(0.08, ends - 0.12)) return "dip_black" to d
        // Smeared sideways (a whip): side-to-side detail drops in a middle frame.
        val smear = frames.subList(1, frames.size - 1).map(::sideways)
        val sharp = min(sideways(frames.first()), sideways(frames.last()))
        val whipAt = smear.indices.firstOrNull { smear[it] < sharp * 0.5 }
        if (whipAt != null) {
            val k = whipAt + 1
            val dir = shift(frames[k - 1], frames[k + 1])
            return (if (dir < 0) "whip_left" else "whip_right") to d
        }
        // Zooming through the cut.
        var zin = 0; var zout = 0
        for (k in 1 until frames.size) {
            val (sIn, gIn) = FrameMath.zoom(frames[k - 1], frames[k], 1.3)
            val (sOut, gOut) = FrameMath.zoom(frames[k], frames[k - 1], 1.3)
            if (sIn >= 1.04 && gIn > 0.3) zin++
            if (sOut >= 1.04 && gOut > 0.3) zout++
        }
        if (zin >= 2 && zin > zout) return "zoom_in" to d
        if (zout >= 2) return "zoom_out" to d
        // The change spread over several frames with nothing else going on: a crossfade.
        if (busy >= 3 && diffs.max() < total * 0.5) return "dissolve" to d
        return "cut" to 0.0
    }

    /** Side-to-side detail against up-and-down detail (low when smeared sideways). */
    fun sideways(f: FloatArray): Double {
        val s = FrameMath.SIZE
        var gx = 0.0; var gy = 0.0
        for (y in 0 until s - 1) for (x in 0 until s - 1) {
            gx += abs(f[y * s + x + 1] - f[y * s + x])
            gy += abs(f[(y + 1) * s + x] - f[y * s + x])
        }
        return gx / (gy + 1e-6)
    }

    /** Which way the picture moved between two frames, in pixels of the small frame (negative = left). */
    fun shift(a: FloatArray, b: FloatArray): Int {
        val s = FrameMath.SIZE
        return (-12..12).minByOrNull { dx ->
            var e = 0.0; var n = 0
            for (y in 0 until s) for (x in max(0, -dx) until min(s, s - dx)) { e += abs(b[y * s + x + dx] - a[y * s + x]); n++ }
            e / n.coerceAtLeast(1)
        } ?: 0
    }

    // ---------------------------------------------------------------- film looks

    /** Film looks seen all through a video: black bars top and bottom ("letterbox"). */
    fun filmLooks(frames: List<FloatArray>): List<String> {
        if (frames.size < 6) return emptyList()
        val s = FrameMath.SIZE
        val band = (s * 0.08).toInt().coerceAtLeast(2)
        fun rows(f: FloatArray, from: Int, to: Int) = (from until to).sumOf { y -> (0 until s).sumOf { x -> f[y * s + x].toDouble() } } / ((to - from) * s)
        val barred = frames.count { f -> rows(f, 0, band) < 0.05 && rows(f, s - band, s) < 0.05 && rows(f, s / 3, 2 * s / 3) > 0.12 }
        return if (barred >= frames.size * 0.9) listOf("letterbox") else emptyList()
    }

    // ---------------------------------------------------------------- pop-ups

    /**
     * Text that shows up for a while mid-video: not the captions (around
     * [captionY]), not in the title or closing seconds, and not text that's
     * there most of the video (a username).
     */
    fun popups(lines: List<TextLine>, captionY: Double?, duration: Double, titleEnd: Double, endingStart: Double): List<PopupEvent> {
        val frames = lines.map { it.frame }.distinct().size.coerceAtLeast(1)
        val mid = lines.filter { l ->
            l.time > titleEnd && l.time < endingStart && (captionY == null || abs(l.centerY - captionY) > 0.08)
        }
        // Text seen in most frames is a watermark.
        val common = lines.groupingBy { key(it.content) }.eachCount().filter { it.value > frames * 0.3 }.keys
        val runs = mid.filter { key(it.content) !in common && key(it.content).isNotEmpty() }
            .groupBy { key(it.content) to (it.centerY / 0.08).roundToInt() }
        val out = mutableListOf<PopupEvent>()
        for ((_, ls) in runs) {
            // Split into separate showings when there's a gap.
            var run = mutableListOf<TextLine>()
            fun flush() {
                if (run.size >= 2 || (run.size == 1 && run[0].words <= 3)) {
                    val first = run.minOf { it.time }
                    val last = run.maxOf { it.time }
                    out += PopupEvent(
                        t = round(first),
                        d = round((last - first + 0.34).coerceAtLeast(0.34)),
                        text = run.first().content,
                        look = CaptionReader.look(run),
                        y = round(StyleLearner.median(run.map { it.centerY })!!),
                        x = round(StyleLearner.median(run.map { it.centerX })!!),
                    )
                }
                run = mutableListOf()
            }
            for (l in ls.sortedBy { it.time }) {
                if (run.isNotEmpty() && l.time - run.last().time > 0.7) flush()
                run += l
            }
            flush()
        }
        return out.sortedBy { it.t }
    }

    private fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    // ---------------------------------------------------------------- sound effects

    /** Sound measured in 10 ms frames: loudness and how much of it is hiss and clicks (high sound). */
    class Envelope(val energy: DoubleArray, val high: DoubleArray) {
        val frameSeconds = FRAME
    }

    const val FRAME = 0.01

    /** Loudness and high-sound share in 10 ms frames, from mono [samples] at [rate]. */
    fun envelope(samples: FloatArray, rate: Int): Envelope {
        val n = (FRAME * rate).toInt().coerceAtLeast(1)
        val frames = samples.size / n
        val e = DoubleArray(frames)
        val h = DoubleArray(frames)
        for (f in 0 until frames) {
            var s = 0.0; var d = 0.0
            val from = f * n
            for (i in from until from + n) {
                val x = samples[i].toDouble()
                s += x * x
                if (i > 0) { val dx = x - samples[i - 1]; d += dx * dx }
            }
            e[f] = sqrt(s / n)
            h[f] = sqrt(d / n)
        }
        return Envelope(e, h)
    }

    /**
     * Is there a sound effect at [t]? Looks just before and after it for a
     * burst of high sound (whooshes, pops and swipes are hissy; speech isn't)
     * well above what's normal in this video, and says what it sounds like.
     */
    fun sfxAt(env: Envelope, t: Double, normalHigh: Double): String? {
        val f = (t / env.frameSeconds).toInt()
        val from = (f - 30).coerceAtLeast(0)
        val to = (f + 15).coerceAtMost(env.high.size - 1)
        if (to <= from) return null
        val level = max(normalHigh * 3.0, 1e-4)
        val peak = (from..to).maxByOrNull { env.high[it] } ?: return null
        if (env.high[peak] < level) return null
        // How long the burst lasts above half its peak.
        val half = env.high[peak] * 0.5
        var a = peak; var b = peak
        while (a > 0 && env.high[a - 1] > half) a--
        while (b < env.high.size - 1 && env.high[b + 1] > half) b++
        val len = (b - a + 1) * env.frameSeconds
        return when {
            len >= 0.25 -> "whoosh"
            len >= 0.09 -> "swipe"
            else -> "pop"
        }
    }

    /** The usual amount of high sound in a video (its median). */
    fun normalHigh(env: Envelope): Double = env.high.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }

    private fun round(x: Double) = Math.round(x * 1000) / 1000.0
}
