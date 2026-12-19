package com.dawray.edity.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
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
            uri.scheme == "file" -> uri.toString()
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); true }.getOrDefault(false) -> uri.toString()
            else -> runCatching { copy(uri, i) }.getOrNull() ?: uri.toString()
        }
    }

    private fun copy(uri: Uri, i: Int): String? {
        val size = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
        // Leave at least 500 MB free for exports.
        if (size > 0 && dir.usableSpace < size + 500L * 1024 * 1024) return null
        val ext = context.contentResolver.getType(uri)?.substringAfter('/')?.takeIf { it.length in 2..5 } ?: "mp4"
        val f = File(dir, "shared-${System.currentTimeMillis()}-$i.$ext")
        val tmp = File(dir, f.name + ".part")
        context.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } } ?: return null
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
