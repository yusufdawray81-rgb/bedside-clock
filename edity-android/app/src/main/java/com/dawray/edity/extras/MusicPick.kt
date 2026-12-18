package com.dawray.edity.extras

import kotlinx.serialization.Serializable

/** What Edity knows about one track in the owner's music folder. */
@Serializable
data class TrackInfo(
    val uri: String,
    val name: String,
    val size: Long,
    val bpm: Double,
    val firstBeat: Double,
    val lufs: Double,
    val mood: String,
)

object MusicPick {
    private val energeticWords = listOf("hype", "energetic", "energy", "trap", "edm", "rock", "workout", "power", "epic", "dance", "phonk", "drill")
    private val calmWords = listOf("lofi", "lo-fi", "chill", "calm", "ambient", "piano", "acoustic", "relax", "soft", "sleep", "jazz")
    private val upbeatWords = listOf("upbeat", "happy", "fun", "pop", "summer", "bright", "positive", "corporate", "vlog")

    /** Mood from the file name if it says so; otherwise from the tempo. */
    fun mood(name: String, bpm: Double): String {
        val n = name.lowercase()
        return when {
            energeticWords.any { it in n } -> "energetic"
            calmWords.any { it in n } -> "calm"
            upbeatWords.any { it in n } -> "upbeat"
            bpm >= 125 -> "energetic"
            bpm in 1.0..95.0 -> "calm"
            else -> "upbeat"
        }
    }

    /**
     * Picks a track for [mood]. Same project, same pick ([seed]); tracks of the
     * right mood first, then neighbouring moods, then anything.
     */
    fun choose(tracks: List<TrackInfo>, mood: String, seed: Long): TrackInfo? {
        if (tracks.isEmpty()) return null
        val near = when (mood) {
            "calm" -> listOf("calm", "upbeat", "energetic")
            "energetic" -> listOf("energetic", "upbeat", "calm")
            else -> listOf("upbeat", "energetic", "calm")
        }
        val sorted = tracks.sortedBy { it.uri }
        for (m in near) {
            val pool = sorted.filter { it.mood == m }
            if (pool.isNotEmpty()) return pool[Math.floorMod(seed, pool.size.toLong()).toInt()]
        }
        return sorted.first()
    }
}
