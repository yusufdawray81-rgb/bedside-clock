package com.dawray.edity.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.dawray.edity.edit.Projects
import java.io.File

/**
 * Videos shared into Edity from another app (Gallery, Camera, WhatsApp...).
 * The sharing app only lends them for a moment, so each one keeps a lasting
 * permission when the app allows it, and is otherwise copied into Edity's own
 * storage so the project still opens tomorrow. Nothing leaves the phone.
 */
class Imports(private val context: Context) {
    private val dir = File(context.filesDir, "imports").apply { mkdirs() }

    fun bring(uris: List<Uri>, onProgress: (done: Int) -> Unit = {}): List<String> = uris.mapIndexed { i, uri ->
        onProgress(i)
        when {
            uri.scheme == "file" || Gallery.lasts(context, uri) -> uri.toString()
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); true }.getOrDefault(false) -> uri.toString()
            else -> runCatching { copy(uri, i) }.getOrNull() ?: uri.toString()
        }
    }

    /** The videos that open, ready to use, and why the others don't (null when they all do). */
    data class Picked(val videos: List<String>, val problem: String?)

    /** Keeps access to picked videos and makes sure each one really opens, so a bad one is explained here and not halfway through an edit. */
    fun open(uris: List<Uri>, onProgress: (done: Int) -> Unit = {}): Picked {
        val good = mutableListOf<String>()
        var full = false
        uris.forEachIndexed { i, uri ->
            onProgress(i)
            val kept = bring(listOf(uri)).first()
            var ok = Projects.durationOf(context, Uri.parse(kept)) > 0
            var use = kept
            // Some galleries hand over a link that reads fine but can't be jumped around in. A copy can.
            if (!ok && Uri.parse(kept).scheme != "file") {
                full = full || !room(uri)
                runCatching { copy(uri, i) }.getOrNull()?.let { c ->
                    if (Projects.durationOf(context, Uri.parse(c)) > 0) { use = c; ok = true } else File(Uri.parse(c).path!!).delete()
                }
            }
            if (ok) good += use
        }
        return Picked(good, problem(uris.size, good.size, full))
    }

    private fun sizeOf(uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    /** Leaves at least 500 MB free for exports. */
    private fun room(uri: Uri): Boolean = sizeOf(uri).let { it <= 0 || dir.usableSpace >= it + 500L * 1024 * 1024 }

    private fun copy(uri: Uri, i: Int): String? {
        if (!room(uri)) return null
        val ext = context.contentResolver.getType(uri)?.substringAfter('/')?.takeIf { it.length in 2..5 } ?: "mp4"
        val f = File(dir, "shared-${System.currentTimeMillis()}-$i.$ext")
        val tmp = File(dir, f.name + ".part")
        try {
            context.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } } ?: return null
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        if (!tmp.renameTo(f)) return null
        return Uri.fromFile(f).toString()
    }

    /** Deletes copied videos that no project uses any more (kept a day, in case an edit is still starting). */
    fun cleanUp(inUse: Set<String>) {
        val dayAgo = System.currentTimeMillis() - 24L * 3600 * 1000
        dir.listFiles()?.forEach { f ->
            if (f.lastModified() < dayAgo && Uri.fromFile(f).toString() !in inUse) f.delete()
        }
    }

    companion object {
        /** What to say when some of the picked videos didn't open. */
        fun problem(picked: Int, opened: Int, full: Boolean): String? {
            if (opened >= picked) return null
            val which = when {
                opened > 0 -> "${picked - opened} of your $picked videos wouldn't open, so I left ${if (picked - opened == 1) "it" else "them"} out."
                picked == 1 -> "That video wouldn't open."
                else -> "Those videos wouldn't open."
            }
            val why = if (full) "Your phone is nearly full. Free up some space and try again."
            else "If it's only in the cloud, open it in your gallery first so it downloads. Or pick it from your files instead."
            return "$which $why"
        }

        /** The videos in a share intent, or null if it isn't one. */
        fun fromIntent(intent: Intent?): List<Uri>? {
            if (intent == null) return null
            val type = intent.type.orEmpty()
            if (!type.startsWith("video/") && type != "*/*") return null
            @Suppress("DEPRECATION")
            val list = when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                else -> emptyList()
            }
            return list.takeIf { it.isNotEmpty() }
        }
    }
}
