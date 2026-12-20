package com.dawray.edity.style

import com.dawray.edity.data.StylePreset
import com.dawray.edity.plan.CaptionLook
import kotlinx.serialization.Serializable

/**
 * The owner's answers to the quick questions before an AI edit. Each one is
 * -1, 0 (like my style) or +1, so "like my style" changes nothing.
 */
@Serializable
data class EditAnswers(
    /** Calmer (-1) or more energy (+1): cut pace, zooms, transitions, sound effects. */
    val energy: Int = 0,
    /** Keep more (-1) or tighter (+1): how much of the pauses is cut. */
    val length: Int = 0,
    /** Fewer (-1) or more (+1) pictures and pop-up words. */
    val extras: Int = 0,
    /** Smaller (-1) or bigger (+1) captions. */
    val captions: Int = 0,
    /** No title (-1), a title (+1), or as the style does (0). */
    val title: Int = 0,
) {
    val isDefault: Boolean get() = this == EditAnswers()

    /** Multiplier for things that come more often with more energy. */
    private val busier: Double get() = when (energy) { -1 -> 0.6; 1 -> 1.4; else -> 1.0 }
    private val extrasRate: Double get() = when (extras) { -1 -> 0.5; 1 -> 1.6; else -> 1.0 }
    private val captionScale: Double get() = when (captions) { -1 -> 0.87; 1 -> 1.15; else -> 1.0 }

    /** Longest pause kept inside a sentence, from what the style would keep. */
    fun silence(base: Double): Double = when (length) {
        -1 -> base * 1.5
        1 -> base * 0.6
        else -> base
    }.coerceIn(0.12, 1.0)

    fun caption(look: CaptionLook): CaptionLook =
        if (captions == 0) look else look.copy(size = Math.round((look.size * captionScale).coerceIn(0.03, 0.12) * 1000) / 1000.0)

    /** The learned style, nudged by the answers for this one edit (the saved style doesn't change). */
    fun apply(p: StyleProfile): StyleProfile {
        if (isDefault) return p
        fun shot(x: Double) = (x / busier).coerceIn(0.6, 20.0)
        return p.copy(
            shotLength = shot(p.shotLength),
            introShot = shot(p.introShot),
            middleShot = shot(p.middleShot),
            outroShot = shot(p.outroShot),
            zoomsPerMinute = if (energy == 1 && p.zoomsPerMinute < 0.5) 4.0 else p.zoomsPerMinute * busier,
            caption = p.caption?.let(::caption),
            transitions = p.transitions.copy(share = p.transitions.share.mapValues { (it.value * busier).coerceAtMost(1.0) }),
            sfx = p.sfx.copy(rate = p.sfx.rate.mapValues { (it.value * busier).coerceAtMost(1.0) }),
            pictures = p.pictures.copy(perMinute = if (extras == 1 && p.pictures.perMinute < 0.5) 2.0 else p.pictures.perMinute * extrasRate),
            popups = p.popups.copy(perMinute = p.popups.perMinute * extrasRate),
            title = when (title) {
                -1 -> null
                1 -> p.title ?: TextStyle(p.caption ?: CaptionLook(), 0.2, 3.0)
                else -> p.title
            },
        )
    }

    /** A preset (no learned style yet), nudged by the answers. */
    fun apply(s: StylePreset): StylePreset = if (isDefault) s else s.copy(
        zoomEvery = (s.zoomEvery / busier).coerceIn(1.5, 30.0),
        photosPerMinute = (s.photosPerMinute * extrasRate).coerceIn(0.0, 8.0),
        sfxDb = s.sfxDb + when (energy) { -1 -> -4.0; 1 -> 2.0; else -> 0.0 },
    )

    companion object {
        /** The questions, in order: the field, the question and its three answers (-1, 0, +1). */
        val questions = listOf(
            Question("energy", "How should it feel?", listOf("Calmer", "Like my style", "More energy")),
            Question("length", "How much should I cut?", listOf("Keep more", "Like my style", "Tighter")),
            Question("extras", "Pictures and pop-up words?", listOf("Fewer", "Like my style", "More")),
            Question("captions", "Caption size?", listOf("Smaller", "Like my style", "Bigger")),
            Question("title", "A title at the start?", listOf("No title", "Like my style", "Yes, a title")),
        )
    }

    fun with(field: String, value: Int): EditAnswers = when (field) {
        "energy" -> copy(energy = value)
        "length" -> copy(length = value)
        "extras" -> copy(extras = value)
        "captions" -> copy(captions = value)
        "title" -> copy(title = value)
        else -> this
    }

    fun get(field: String): Int = when (field) {
        "energy" -> energy
        "length" -> length
        "extras" -> extras
        "captions" -> captions
        "title" -> title
        else -> 0
    }
}

data class Question(val field: String, val text: String, val answers: List<String>)
