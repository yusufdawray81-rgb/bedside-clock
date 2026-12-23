package com.dawray.edity.edit

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.dawray.edity.plan.EditPlan
import com.dawray.edity.plan.Source
import java.io.File

/** One saved project: a folder in app storage holding plan.json and a cover picture. */
data class Project(val id: String, val plan: EditPlan, val createdAt: Long, val exportedAt: Long?)

/** What the Projects grid shows for each project. */
data class ProjectCard(
    val id: String,
    val name: String,
    val cover: File?,
    val updatedAt: Long,
    val createdAt: Long,
    val sizeBytes: Long,
    val duration: Double,
)

/** Projects are small JSON files in the app's own storage. Nothing leaves the phone. */
class Projects(private val context: Context) {
    private val root = File(context.filesDir, "projects").apply { mkdirs() }

    fun newId(): String = System.currentTimeMillis().toString()

    /** The project's folder, for its photos, cover and sound mix. */
    fun dir(id: String): File = File(root, id).apply { mkdirs() }

    fun save(plan: EditPlan, id: String = newId()): String {
        val dir = dir(id)
        File(dir, "plan.json.tmp").apply { writeText(plan.toJson()) }.renameTo(File(dir, "plan.json"))
        if (!File(dir, COVER).isFile) writeCover(plan, dir)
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

    /** Starts a project from picked clips and returns its id. */
    fun create(uris: List<String>): String {
        val sources = uris.mapIndexed { i, uri -> Source("c${i + 1}", uri, durationOf(context, Uri.parse(uri))) }
            .filter { it.duration > 0.0 }
        require(sources.isNotEmpty()) { "Those clips couldn't be opened." }
        val plan = TimelineOps.addSources(EditPlan(name = "", sources = emptyList(), segments = emptyList()), sources)
        return save(plan)
    }

    fun markExported(id: String) {
        File(dir(id), "exported.txt").writeText(System.currentTimeMillis().toString())
    }

    fun rename(id: String, name: String) {
        val p = load(id) ?: return
        save(p.plan.copy(name = name.trim()), id)
    }

    fun duplicate(id: String): String? {
        val from = File(root, id).takeIf { it.isDirectory } ?: return null
        val newId = newId()
        from.copyRecursively(File(root, newId))
        File(root, "$newId/exported.txt").delete()
        load(newId)?.let { save(it.plan.copy(name = (it.plan.name.ifBlank { "Untitled" }) + " copy"), newId) }
        return newId
    }

    fun delete(id: String) {
        File(root, id).deleteRecursively()
    }

    fun recent(limit: Int = 500): List<Project> =
        (root.listFiles()?.toList() ?: emptyList())
            .sortedByDescending { it.name }
            .asSequence()
            .mapNotNull { load(it.name) }
            .take(limit)
            .toList()

    /** Everything the grid needs, newest edit first. Sizes come from the clips themselves. */
    fun cards(): List<ProjectCard> =
        (root.listFiles()?.toList() ?: emptyList()).mapNotNull { dir ->
            val p = load(dir.name) ?: return@mapNotNull null
            ProjectCard(
                id = p.id,
                name = p.plan.name,
                cover = File(dir, COVER).takeIf { it.isFile },
                updatedAt = File(dir, "plan.json").lastModified(),
                createdAt = p.createdAt,
                sizeBytes = p.plan.sources.sumOf { sizeOf(Uri.parse(it.uri)) },
                duration = p.plan.duration,
            )
        }.sortedByDescending { it.updatedAt }

    private fun sizeOf(uri: Uri): Long = if (uri.scheme == "file") File(uri.path.orEmpty()).length() else runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    /** The first frame of the first clip, saved small for the grid. */
    private fun writeCover(plan: EditPlan, dir: File) {
        val seg = plan.segments.firstOrNull() ?: return
        val uri = plan.sources.firstOrNull { it.id == seg.src }?.uri ?: return
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, Uri.parse(uri))
            val frame = r.getFrameAtTime((seg.`in` * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return
            val scale = 360f / maxOf(frame.width, frame.height)
            val small = Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true)
            File(dir, COVER).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        } catch (_: Exception) {
            // No cover: the grid shows a plain tile.
        } finally {
            r.release()
        }
    }

    companion object {
        const val COVER = "cover.jpg"

        /** How long a video or sound is in seconds, or 0 if it can't be opened. */
        fun durationOf(context: Context, uri: Uri): Double {
            val r = MediaMetadataRetriever()
            val said = try {
                r.setDataSource(context, uri)
                (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
            } catch (_: Exception) {
                0.0
            } finally {
                r.release()
            }
            return if (said > 0) said else trackLength(context, uri)
        }

        /** Some files don't say their length up front; their tracks do. */
        private fun trackLength(context: Context, uri: Uri): Double {
            val x = android.media.MediaExtractor()
            return try {
                x.setDataSource(context, uri, null)
                (0 until x.trackCount).maxOfOrNull { i ->
                    val f = x.getTrackFormat(i)
                    if (f.containsKey(android.media.MediaFormat.KEY_DURATION)) f.getLong(android.media.MediaFormat.KEY_DURATION) / 1_000_000.0 else 0.0
                } ?: 0.0
            } catch (_: Exception) {
                0.0
            } finally {
                x.release()
            }
        }
    }
}
