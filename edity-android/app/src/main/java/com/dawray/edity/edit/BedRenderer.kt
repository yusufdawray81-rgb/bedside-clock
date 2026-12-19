package com.dawray.edity.edit

import android.content.Context
import android.net.Uri
import com.dawray.edity.audio.Bed
import com.dawray.edity.data.presetById
import com.dawray.edity.extras.ExtrasBuilder
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.transcribe.AudioDecoder
import java.io.File

/**
 * Mixes everything that isn't the clips' own sound (AI music and sound
 * effects, plus the sounds on the audio track) into one WAV the length of the
 * video. Preview and export both play that file next to the clips.
 * Decoded sounds are kept in memory, so re-mixing after an edit is quick.
 */
class BedRenderer(private val context: Context) {
    private val decoded = HashMap<String, FloatArray>()

    private fun decode(uri: String): FloatArray = decoded.getOrPut(uri) {
        runCatching { AudioDecoder.decode(context, Uri.parse(uri), Bed.RATE) }.getOrDefault(FloatArray(0))
    }

    /** Returns the plan with [EditPlan.bed] pointing at a fresh mix, or at nothing if there's no extra sound. */
    fun render(plan: EditPlan, dir: File): EditPlan {
        val old = dir.listFiles { f: File -> f.name.startsWith("mix-") && f.name.endsWith(".wav") }.orEmpty()
        if (plan.music == null && plan.sfx.isEmpty() && plan.audioClips.isEmpty()) {
            old.forEach { it.delete() }
            return plan.copy(bed = null)
        }
        val duration = plan.duration
        val music = plan.music?.let { decode(it.uri) }?.takeIf { it.isNotEmpty() }
        val base = Bed.mix(
            duration = duration,
            music = music,
            musicOffset = plan.music?.offset ?: 0.0,
            musicGainDb = plan.music?.gainDb ?: 0.0,
            duckDb = plan.music?.duckDb ?: 0.0,
            speech = Bed.speechSpans(ExtrasBuilder.speech(plan)),
            sfx = plan.sfx,
            sfxGainDb = presetById(plan.styleId).sfxDb,
        )
        val mixed = Bed.addClips(base, plan.audioClips.map { it to decode(it.uri) })
        // A new name each time, so the preview player notices the change.
        val name = "mix-${System.currentTimeMillis()}.wav"
        Bed.writeWav(File(dir, name), mixed)
        old.forEach { it.delete() }
        return plan.copy(bed = name)
    }
}
