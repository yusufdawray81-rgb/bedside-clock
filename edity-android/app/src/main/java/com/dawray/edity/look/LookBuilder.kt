package com.dawray.edity.look

import com.dawray.edity.audio.Loudness
import com.dawray.edity.data.StylePreset
import com.dawray.edity.plan.AudioFx
import com.dawray.edity.plan.Captions as CaptionSettings
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Hook

/** Where the face is in a clip (fractions of the source frame), from on-device face detection. */
data class FaceInfo(
    val box: Box,
    /** The point between the eyes. */
    val eyeX: Double,
    val eyeY: Double,
    val frameW: Int,
    val frameH: Int,
)

/**
 * Phase 3 "Look": turns a clean-cut plan into one with emphasis words, zooms,
 * caption and hook placement, the hook title and audio levels. Pure Kotlin:
 * the Android parts (speech audio, face detection, Edi's on-device model) are passed in.
 */
object LookBuilder {
    const val SAMPLE_RATE = 16_000

    fun apply(
        plan: EditPlan,
        style: StylePreset,
        /** 16 kHz mono speech audio per source id. */
        audio: Map<String, FloatArray>,
        faces: Map<String, FaceInfo?>,
        /** From Edi's on-device model; null falls back to the transcript. */
        aiHook: String?,
    ): EditPlan {
        val (outW, outH) = if (style.aspect == "16:9") 1920 to 1080 else 1080 to 1920

        // Emphasis: loud words, numbers and "!" (kept words only).
        val kept = plan.words.withIndex().filter { it.value.cut == null }
        val db = kept.map { (_, w) -> audio[w.src]?.let { Emphasis.loudnessDb(it, SAMPLE_RATE, w.t, w.end) } ?: -100.0 }
        val picked = Emphasis.pick(kept.map { it.value.text }, db)
        val emphasised = plan.words.toMutableList()
        kept.forEachIndexed { k, (i, w) -> emphasised[i] = w.copy(emphasis = picked[k]) }
        val withEmphasis = plan.copy(aspect = style.aspect, words = emphasised)

        // Faces in output-frame terms.
        val cx = plan.reframe?.cx ?: 0.5
        val outFaces = faces.mapValues { (_, f) -> f?.let { Layout.toOutput(it.box, it.frameW, it.frameH, outW, outH, cx) } }
        val eyes = faces.mapValues { (_, f) ->
            f?.let { Layout.toOutput(Box(it.eyeX, it.eyeY, it.eyeX, it.eyeY), it.frameW, it.frameH, outW, outH, cx) }
                ?.let { it.left to it.top }
        }
        val placement = Layout.place(outFaces.values.filterNotNull())

        val timeline = Timeline(withEmphasis)
        val words = timeline.words()
        val hookText = aiHook?.let { HookText.tidy(it) } ?: HookText.fallback(words)
        val hook = hookText?.let {
            Hook(it, start = 0.0, end = minOf(3.0, timeline.duration), top = placement.hookTop, source = if (aiHook != null && HookText.tidy(aiHook) != null) "edi" else "transcript")
        }
        val zooms = Zooms.plan(
            words = words,
            scale = style.zoomScale,
            minGap = style.zoomEvery,
            videoEnd = timeline.duration,
            skipBefore = if (hook != null) hook.end else 0.0,
            anchor = { w -> eyes[withEmphasis.words[w.index].src] ?: (0.5 to 0.4) },
        )

        // Loudness of what's left after the cut, and the room-noise level.
        val keptAudio = withEmphasis.segments.flatMap { s ->
            val a = audio[s.src] ?: return@flatMap emptyList<Float>()
            val from = (s.`in` * SAMPLE_RATE).toInt().coerceIn(0, a.size)
            val to = (s.out * SAMPLE_RATE).toInt().coerceIn(from, a.size)
            a.copyOfRange(from, to).asList()
        }.toFloatArray()
        val measured = if (keptAudio.isEmpty()) null else Loudness.integratedLufs(keptAudio, SAMPLE_RATE)
        val floor = audio.values.filter { it.isNotEmpty() }.minOfOrNull { Loudness.noiseFloorDb(it, SAMPLE_RATE) } ?: -90.0
        val fx = AudioFx(
            measuredLufs = measured,
            gainDb = measured?.let { Loudness.gainDb(it) } ?: 0.0,
            // Just above the room noise, but never so high it eats quiet speech.
            gateDb = (floor + 6.0).coerceAtMost(-40.0),
        )

        return withEmphasis.copy(
            hook = hook,
            captions = CaptionSettings(preset = style.captionPreset, y = placement.captionY),
            zooms = zooms,
            audio = fx,
        )
    }

    /** The transcript given to the on-device model: kept words only, in play order. */
    fun transcript(plan: EditPlan): String = Timeline(plan).words().joinToString(" ") { it.text }
}
