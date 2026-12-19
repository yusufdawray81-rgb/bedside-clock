package com.dawray.edity.extras

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Unsplash API (free access key). Follows Unsplash's rules: hotlinked sizes, download tracking, credit. */
class Unsplash(private val accessKey: String) {
    data class Photo(
        val rawUrl: String,
        val downloadLocation: String,
        val author: String,
        val authorUrl: String,
        val id: String = "",
        val thumbUrl: String = "",
        /** Width / height of the original. */
        val aspect: Double = 1.0,
    )

    fun search(query: String, orientation: String): Photo? = searchMany(query, 1, orientation).firstOrNull()

    /** Up to [count] photos for [query]; [orientation] is "landscape", "portrait", "squarish" or null for any. */
    fun searchMany(query: String, count: Int, orientation: String? = null): List<Photo> {
        val q = URLEncoder.encode(query, "UTF-8")
        val o = orientation?.let { "&orientation=$it" }.orEmpty()
        val body = get("https://api.unsplash.com/search/photos?query=$q&per_page=$count$o&content_filter=high")
        val results = Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return emptyList()
        return results.mapNotNull { el ->
            runCatching {
                val p = el.jsonObject
                val user = p["user"]!!.jsonObject
                val urls = p["urls"]!!.jsonObject
                val w = p["width"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 1.0
                val h = p["height"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 1.0
                Photo(
                    rawUrl = urls["raw"]!!.jsonPrimitive.content,
                    downloadLocation = p["links"]!!.jsonObject["download_location"]!!.jsonPrimitive.content,
                    author = user["name"]?.jsonPrimitive?.content.orEmpty(),
                    authorUrl = user["links"]?.jsonObject?.get("html")?.jsonPrimitive?.content.orEmpty() + "?utm_source=edity&utm_medium=referral",
                    id = p["id"]?.jsonPrimitive?.content.orEmpty(),
                    thumbUrl = urls["small"]?.jsonPrimitive?.content.orEmpty(),
                    aspect = if (h > 0) w / h else 1.0,
                )
            }.getOrNull()
        }
    }

    /** Saves a small preview of [photo] (Unsplash allows showing these hotlinked sizes). */
    fun thumb(photo: Photo, to: File) {
        if (to.isFile) return
        val conn = (URL(photo.thumbUrl).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }
        try {
            if (conn.responseCode !in 200..299) throw IOException("Preview failed (${conn.responseCode}).")
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
    }

    /** Downloads the photo cropped to exactly [w] x [h] pixels (Unsplash's image service does the crop). */
    fun download(photo: Photo, w: Int, h: Int, to: File): String {
        val sep = if ('?' in photo.rawUrl) "&" else "?"
        val url = "${photo.rawUrl}${sep}w=$w&h=$h&fit=crop&crop=entropy&fm=jpg&q=82"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }
        try {
            if (conn.responseCode !in 200..299) throw IOException("Photo download failed (${conn.responseCode}).")
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
        // Unsplash asks apps to report each download.
        runCatching { get(photo.downloadLocation) }
        return url
    }

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Client-ID $accessKey")
            setRequestProperty("Accept-Version", "v1")
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("Unsplash error ${conn.responseCode}")
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }
}
