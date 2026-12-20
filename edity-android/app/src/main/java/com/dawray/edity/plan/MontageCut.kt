package com.dawray.edity.plan

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The montage edit: short pieces from across every clip, each the same number
 * of beats long, so every cut lands on the beat once the music starts on one.
 * With no music, pieces are a steady [Settings.pace] long. Pure Kotlin, unit tested.
 */
object MontageCut {
    data class Settings(
        /** Seconds per beat of the chosen song; 0 when there's no music. */
        val beat: Double = 0.0,
        /** How long a piece should be, roughly (seconds). */
        val pace: Double = 2.0,
        /** The finished montage stays under this. */
        val maxLength: Double = 60.0,
        /** Skipped at the start and end of each clip, where the camera is still settling. */
        val edge: Double = 0.4,
    )

    /** A whole number of beats close to [Settings.pace], kept between 1.2 and 3.2 s; or the pace itself. */
    fun pieceLength(s: Settings): Double {
        if (s.beat <= 0.0) return s.pace
        var best = s.beat
        var bestScore = Double.MAX_VALUE
        for (k in 1..16) {
            val len = k * s.beat
            val outside = if (len < 1.2) 1.2 - len else if (len > 3.2) len - 3.2 else 0.0
            val score = outside * 10 + abs(len - s.pace)
            if (score < bestScore) { bestScore = score; best = len }
        }
        return best
    }

    fun segments(sources: List<Source>, settings: Settings = Settings()): List<Segment> {
        val len = pieceLength(settings)
        // Pieces per clip: one for every ~3 pieces' worth of footage, 1 to 4.
        val counts = sources.map { s ->
            val usable = s.duration - 2 * settings.edge
            if (s.duration <= 0.0) 0 else floor(usable / (len * 3)).toInt().coerceIn(1, 4)
        }.toMutableList()
        // Keep the whole thing under the max length: take pieces from the clips with the most first.
        val budget = max(1, floor(settings.maxLength / len).toInt())
        while (counts.sum() > budget) {
            val i = counts.indices.maxByOrNull { counts[it] } ?: break
            if (counts[i] <= 1) break
            counts[i]--
        }
        val out = mutableListOf<Segment>()
        sources.forEachIndexed { i, s ->
            val n = counts[i]
            if (n == 0) return@forEachIndexed
            val edge = if (s.duration > len + 2 * settings.edge) settings.edge else 0.0
            val usable = s.duration - 2 * edge
            if (usable <= len) {
                // A short clip: as many whole beats of it as fit, or all of it.
                val fit = if (settings.beat > 0.0) floor(usable / settings.beat) * settings.beat else usable
                val take = if (fit >= 0.5) fit else min(usable, s.duration)
                val from = edge + (usable - take) / 2
                if (take > 0.05) out += Segment(s.id, round(from), round(from + take))
                return@forEachIndexed
            }
            // n pieces spread evenly, each centred in its share of the clip.
            for (p in 0 until n) {
                val centre = edge + usable * (p + 0.5) / n
                val from = (centre - len / 2).coerceIn(edge, s.duration - edge - len)
                val seg = Segment(s.id, round(from), round(from + len))
                val prev = out.lastOrNull()
                if (prev != null && prev.src == s.id && seg.`in` < prev.out) continue
                out += seg
            }
        }
        return out
    }

    /**
     * B-roll in a talking or voiceover edit: a clip with no talking keeps its
     * middle [max] seconds instead of playing whole.
     */
    fun trimBroll(segments: List<Segment>, sources: List<Source>, silent: Set<String>, max: Double = 3.0): List<Segment> =
        segments.map { seg ->
            val src = sources.firstOrNull { it.id == seg.src }
            if (seg.src !in silent || src == null || seg.out - seg.`in` <= max + 1e-6) return@map seg
            val mid = (seg.`in` + seg.out) / 2
            Segment(seg.src, round(mid - max / 2), round(mid + max / 2))
        }

    private fun round(x: Double) = (x * 1000).roundToInt() / 1000.0
}
