package com.dawray.edity.plan

/** The three kinds of video Edity edits differently (an idea from Cobble). */
enum class Kind(val id: String, val label: String) {
    /** Someone talking to the camera: cut pauses and ums, zoom on the face, captions clear of it. */
    Talking("talking", "talking to camera"),
    /** A voice over other footage: cut the talking the same way, but no face zooms and more full-screen pictures. */
    Voiceover("voiceover", "a voiceover"),
    /** Little or no talking: short pieces of every clip, cut to the beat of the music. */
    Montage("montage", "a montage");

    companion object {
        fun fromId(id: String?): Kind = entries.firstOrNull { it.id == id } ?: Talking
    }
}

/**
 * Works out which [Kind] a set of clips is, from what was heard and whether a
 * face is on screen. Pure Kotlin, unit tested.
 */
object VideoKind {
    /** One clip: its length and the height of the face found in it (fraction of the frame), null when none. */
    data class Clip(val src: String, val duration: Double, val faceHeight: Double?)

    data class Verdict(val kind: Kind, val why: String)

    /** Below this share of the footage with talking in it, it's a montage. */
    const val MONTAGE_SPEECH = 0.15
    /** A face smaller than this (share of frame height) is someone far away, not talking to camera. */
    const val MIN_FACE = 0.12

    fun detect(clips: List<Clip>, words: List<Word>): Verdict {
        val total = clips.sumOf { it.duration.coerceAtLeast(0.0) }
        if (total <= 0.0) return Verdict(Kind.Talking, "")
        val speech = clips.associate { it.src to speechSeconds(words.filter { w -> w.src == it.src }) }
        val heard = speech.values.sum()
        val wordCount = words.count { CleanCut.normalize(it.text).isNotEmpty() }
        val share = heard / total
        if (wordCount < 6 || share < MONTAGE_SPEECH) {
            val pct = Math.round(share * 100)
            return Verdict(
                Kind.Montage,
                if (wordCount == 0) "I heard no talking, so I edited it as a montage: short pieces of each clip, cut to the beat."
                else "There's almost no talking ($pct% of the footage), so I edited it as a montage: short pieces of each clip, cut to the beat.",
            )
        }
        // Of the talking, how much happens with a face big enough to be talking to camera?
        val withFace = clips.filter { (it.faceHeight ?: 0.0) >= MIN_FACE }.sumOf { speech[it.src] ?: 0.0 }
        return if (withFace >= heard * 0.5) {
            Verdict(Kind.Talking, "You're talking to the camera, so I cut the pauses and ums, zoomed on your face and kept captions clear of it.")
        } else {
            Verdict(
                Kind.Voiceover,
                "I can hear you but I can't see you talking to the camera, so I edited it as a voiceover: pauses cut, no face zooms, and full-screen pictures over your voice.",
            )
        }
    }

    /** Seconds with speech in them: word spans merged, so overlapping words count once. */
    fun speechSeconds(words: List<Word>): Double {
        var total = 0.0
        var end = Double.NEGATIVE_INFINITY
        for (w in words.sortedBy { it.t }) {
            if (w.d <= 0.0) continue
            val from = maxOf(w.t, end)
            if (w.end > from) total += w.end - from
            end = maxOf(end, w.end)
        }
        return total
    }

    /** Clips with no talking in them: b-roll inside a talking or voiceover edit. */
    fun silentSources(sources: List<Source>, words: List<Word>): Set<String> =
        sources.filter { s -> words.none { it.src == s.id && it.cut == null } }.map { it.id }.toSet()
}
