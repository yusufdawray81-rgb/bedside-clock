package com.dawray.edity.edit

import android.content.Context
import com.dawray.edity.plan.EditPlan
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields

/** One saved edit: a folder in app storage holding plan.json (and exported.txt once exported). */
data class Project(val id: String, val plan: EditPlan, val createdAt: Long, val exportedAt: Long?)

/**
 * Projects are kept as small JSON files. That's all Phase 2 needs; the PRD's
 * Room database arrives with styles and lessons in later phases.
 */
class Projects(context: Context) {
    private val root = File(context.filesDir, "projects").apply { mkdirs() }

    fun newId(): String = System.currentTimeMillis().toString()

    /** The project's folder, for its photos and the music/effects bed. */
    fun dir(id: String): File = File(root, id).apply { mkdirs() }

    fun save(plan: EditPlan, id: String = newId()): String {
        val dir = File(root, id).apply { mkdirs() }
        File(dir, "plan.json").writeText(plan.toJson())
        return id
    }

    fun load(id: String): Project? {
        val dir = File(root, id)
        val planFile = File(dir, "plan.json")
        if (!planFile.isFile) return null
        val plan = runCatching { EditPlan.fromJson(planFile.readText()) }.getOrNull() ?: return null
        val exported = File(dir, "exported.txt").takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull()
        return Project(id, plan, id.toLongOrNull() ?: dir.lastModified(), exported)
    }

    fun markExported(id: String) {
        File(File(root, id), "exported.txt").writeText(System.currentTimeMillis().toString())
    }

    fun recent(limit: Int = 20): List<Project> =
        (root.listFiles()?.toList() ?: emptyList())
            .sortedByDescending { it.name }
            .asSequence()
            .mapNotNull { load(it.name) }
            .take(limit)
            .toList()

    /** Videos exported since Monday, for Home's weekly streak. */
    fun madeThisWeek(): Int {
        val zone = ZoneId.systemDefault()
        val monday = LocalDate.now(zone).with(WeekFields.ISO.dayOfWeek(), 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return recent(limit = 500).count { (it.exportedAt ?: 0) >= monday }
    }
}
