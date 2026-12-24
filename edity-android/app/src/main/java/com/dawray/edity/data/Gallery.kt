package com.dawray.edity.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat

/** One video or photo on the phone. */
data class GalleryItem(val uri: Uri, val album: String, val seconds: Double, val name: String)

/**
 * The phone's own list of videos and photos, read directly. Some phones never
 * show Android's picker when an app asks for it, so Edity has its own.
 */
class Gallery(private val context: Context, private val photos: Boolean = false) {

    enum class Access { All, Some, None }

    /** What to ask the owner for. Android 14 adds "only some", which has to be asked for too. */
    val permissions: Array<String> = permissionsFor(Build.VERSION.SDK_INT, photos)

    fun access(): Access = when {
        has(permissions.first()) -> Access.All
        Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.Some
        else -> Access.None
    }

    private fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    /** Newest first. */
    fun items(): List<GalleryItem> {
        val base = if (photos) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val columns = listOfNotNull(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, BUCKET, if (photos) null else DURATION,
        ).toTypedArray()
        val out = mutableListOf<GalleryItem>()
        context.contentResolver.query(base, columns, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.MediaColumns._ID} DESC")?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val name = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val album = c.getColumnIndex(BUCKET)
            val length = c.getColumnIndex(DURATION)
            while (c.moveToNext()) out += GalleryItem(
                uri = ContentUris.withAppendedId(base, c.getLong(id)),
                album = (if (album >= 0) c.getString(album) else null).orEmpty(),
                seconds = if (length >= 0) c.getLong(length) / 1000.0 else 0.0,
                name = c.getString(name).orEmpty(),
            )
        }
        return out
    }

    fun picture(item: GalleryItem): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(item.uri, Size(360, 360), null) else firstFrame(item.uri)
    }.getOrElse { if (photos) null else firstFrame(item.uri) }

    private fun firstFrame(uri: Uri): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 360) else r.frameAtTime
        } catch (_: Exception) {
            null
        } finally {
            r.release()
        }
    }

    companion object {
        private const val BUCKET = "bucket_display_name"
        private const val DURATION = "duration"

        fun permissionsFor(sdk: Int, photos: Boolean): Array<String> {
            val one = if (photos) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_MEDIA_VIDEO
            return when {
                sdk >= 34 -> arrayOf(one, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                sdk >= 33 -> arrayOf(one)
                else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        /** The albums worth a button: the ones with most in them, biggest first. */
        fun albums(names: List<String>, most: Int = 8): List<String> =
            names.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries
                .sortedByDescending { it.value }.take(most).map { it.key }

        /** True when this link keeps working later without a copy: it's from the phone's own list and Edity may read all of it. */
        fun lasts(context: Context, uri: Uri): Boolean =
            uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY && uri.pathSegments.getOrNull(0)?.startsWith("picker") != true &&
                Gallery(context).access() == Access.All
    }
}
