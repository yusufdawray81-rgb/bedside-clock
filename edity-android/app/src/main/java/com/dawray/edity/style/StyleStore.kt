package com.dawray.edity.style

import android.content.Context
import com.dawray.edity.ai.Brain
import com.dawray.edity.ai.Prompts
import com.dawray.edity.data.AppPrefs
import com.dawray.edity.data.Reference
import com.dawray.edity.data.References
import com.dawray.edity.data.SettingsStore
import com.dawray.edity.plan.EditPlan
import java.io.File

/**
 * Keeps the owner's style on the phone: style.json, plus what was measured in
 * each reference video (so only new videos are studied), plus a copy of each
 * AI edit to compare the owner's fixes against.
 */
class StyleStore(private val context: Context, val source: String = SettingsStore(context).prefs.styleSource) {
    /** Each choice keeps its own file, so a fix to "My style" never leaks into a copied video, or back. */
    private val file = File(
        context.filesDir,
        when {
            source == AppPrefs.STYLE_MIX -> "style.json"
            source.startsWith(AppPrefs.STYLE_REF) -> "style-${source.removePrefix(AppPrefs.STYLE_REF)}.json"
            else -> "style-house.json"
        },
    )
    private val house: Boolean get() = source == AppPrefs.STYLE_HOUSE

    /** The style AI edits use now. "My style" is always there; the others once their videos are studied. */
    fun load(): StyleProfile? =
        runCatching { StyleProfile.fromJson(file.readText()) }.getOrNull() ?: if (house) MyStyle.profile else null

    fun save(profile: StyleProfile) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(profile.toJson())
        tmp.renameTo(file)
    }

    /** The videos this choice learns from. */
    private fun videos(): List<Reference> {
        val all = References(context).list()
        return when {
            house -> emptyList()
            source.startsWith(AppPrefs.STYLE_REF) -> all.filter { it.file.nameWithoutExtension == source.removePrefix(AppPrefs.STYLE_REF) }
            else -> all
        }
    }

    /** True when there are reference videos that haven't been studied yet (or one was removed). */
    fun needsLearning(): Boolean {
        val refs = videos()
        if (house) return false
        return refs.any { !statsFile(it.file).isFile } || (load()?.references ?: 0) != refs.size
    }

    /**
     * Studies any new reference videos and rebuilds the style. Keeps what was
     * learned from fixes. Blocking; [onProgress] gets 0..1 and a line to show.
     */
    fun learn(onProgress: (Float, String) -> Unit): StyleProfile {
        if (house) return MyStyle.profile.also(::save)
        val refs = videos()
        // Measurements from an older version of Edity are studied again.
        refs.forEach { r ->
            r.file.parentFile?.listFiles { f: File -> f.extension == "json" && f.name.startsWith(r.file.nameWithoutExtension + ".") && f != statsFile(r.file) }
                ?.forEach { it.delete() }
        }
        val analyzer = RefAnalyzer(context)
        val stats = refs.mapIndexedNotNull { i, ref ->
            val cached = statsFile(ref.file)
            runCatching { StyleProfile.statsFromJson(cached.readText()) }.getOrNull() ?: runCatching {
                analyzer.analyse(ref.file) { p ->
                    onProgress((i + p) / refs.size * 0.9f, "Studying video ${i + 1} of ${refs.size}…")
                }.also { cached.writeText(StyleProfile.statsToJson(it)) }
            }.getOrNull()
        }
        var profile = StyleLearner.combine(stats, load() ?: StyleProfile())
        // Edi's brain (if downloaded) puts the style in its own words.
        val brain = Brain(context)
        if (brain.isReady && profile.references > 0) {
            onProgress(0.95f, "Putting your style into words…")
            brain.ask(Prompts.feel(profile))?.let(Prompts::readFeel)?.let { profile = profile.copy(feel = it) }
        }
        save(profile)
        onProgress(1f, "Done")
        return profile
    }

    /** Forget the reference measurements and fixes (the videos stay). */
    fun reset() {
        file.delete()
        File(context.filesDir, "references").listFiles { f: File -> f.extension == "json" }?.forEach { it.delete() }
    }

    /** Remembers the AI's edit of a project, to learn from what the owner changes. */
    fun rememberAiEdit(projectDir: File, plan: EditPlan) {
        File(projectDir, AI_FILE).writeText(plan.toJson())
    }

    /**
     * After an export: learns from what changed since the AI's edit (or since
     * the last export), then moves the baseline so nothing is counted twice.
     * Returns a short line for Edi, or null if there was nothing to learn.
     */
    fun learnFromExport(projectDir: File, finished: EditPlan): String? {
        val baseFile = File(projectDir, AI_FILE)
        val before = runCatching { EditPlan.fromJson(baseFile.readText()) }.getOrNull() ?: return null
        val profile = load() ?: MyStyle.profile
        val updated = StyleLearner.learnFromFix(profile, before, finished)
        baseFile.writeText(finished.toJson())
        if (updated == profile) return null
        save(updated)
        return "Noted: you ${updated.notes.last()}. I'll do that next time."
    }

    private fun statsFile(video: File) = File(video.parentFile, "${video.nameWithoutExtension}.v${StyleProfile.STATS_VERSION}.json")

    companion object {
        const val AI_FILE = "ai.json"
    }
}
