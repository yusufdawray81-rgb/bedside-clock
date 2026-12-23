package com.dawray.edity.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File

/** One reference video: a copy kept in the app, so it stays even if the original is deleted. */
data class Reference(val file: File, val cover: File?)

/**
 * The videos the owner wants Edity to learn their editing style from.
 * style/StyleStore studies them on the phone.
 */
class References(private val context: Context) {
    private val root = File(context.filesDir, "references").apply { mkdirs() }

    fun list(): List<Reference> =
        root.listFiles { f: File -> f.extension == "mp4" }.orEmpty()
            .sortedBy { it.name }
            .map { Reference(it, File(root, it.nameWithoutExtension + ".jpg").takeIf(File::isFile)) }

    /** Copies a picked video in. Returns false if it couldn't be read. */
    fun add(uri: Uri): Boolean = runCatching {
        val file = File(root, "ref-${System.currentTimeMillis()}.mp4")
        // Under another name until it's all here, so a copy that stops halfway never shows up as a video.
        val part = File(root, file.name + ".part")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(file))
        } finally {
            part.delete()
        }
        writeCover(file)
        true
    }.getOrDefault(false)

    fun remove(ref: Reference) {
        ref.file.delete()
        ref.cover?.delete()
        // What was measured in it (see style/StyleStore).
        root.listFiles { f: File -> f.name.startsWith(ref.file.nameWithoutExtension) && f.extension == "json" }?.forEach { it.delete() }
    }

    private fun writeCover(video: File) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(video.path)
            val frame = r.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return
            val scale = 360f / maxOf(frame.width, frame.height)
            val small = Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true)
            File(root, video.nameWithoutExtension + ".jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        } catch (_: Exception) {
        } finally {
            r.release()
        }
    }
}
